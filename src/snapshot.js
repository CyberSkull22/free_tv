'use strict';
// Sauvegarde complète de l'état de la TV (comme tools/recovery.py de cleanyourtv) :
// état de chaque paquet, accueil par défaut, réglages touchés par FREE_TV.
// Trois sortes de fichiers dans backups/snapshots/ :
//   original-<tv>.json  premier état vu, écrit AVANT le premier changement, jamais écrasé
//   cleaned-<tv>.json   état voulu après le dernier debloat (sert à détecter la dérive après une MAJ)
// <tv> est le numéro de série matériel (ro.serialno), pas l'adresse IP : si la box change d'IP,
// c'est toujours la même TV et son état d'origine reste le bon.
//   snapshot-<date>.json sauvegardes manuelles
// Un fichier de sauvegarde est une donnée non fiable : tout est revalidé avant d'être envoyé à la TV.
const fs = require('node:fs');
const path = require('node:path');
const { sh, shBatch, q, checkPkg, PKG_RE } = require('./adb');
const device = require('./device');
const journal = require('./journal');
const tweaks = require('./tweaks');

const NAME_RE = /^(?:(?:original|cleaned)-[A-Za-z0-9._-]{1,100}|snapshot-[0-9TZ-]+(?:-[a-z0-9-]{1,30})?)\.json$/;
const SETTING_RE = /^[A-Za-z0-9_.:]+$/;
const VALUE_RE = /^[\x20-\x7E]{0,200}$/;
const COMP_RE = /^[A-Za-z0-9_.]+\/[A-Za-z0-9_.$]+$/;
// Lecture : accepte aussi « android » (un seul segment). Écriture vers la TV : PKG_RE (au moins un point) seulement.
const SNAP_PKG_RE = /^[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)*$/;

const dir = () => path.join(journal.DIR, 'snapshots');
const safe = (serial) => String(serial).replace(/[^A-Za-z0-9._-]/g, '_').slice(0, 100);

const SETTINGS = [...new Map([
  ...tweaks.TWEAKS.flatMap((t) => t.settings.map(([ns, key]) => [ns, key])),
  ['global', 'private_dns_mode'], ['global', 'private_dns_specifier'],
].map((p) => [p.join('/'), p])).values()];

async function homeComp(serial) {
  const out = await sh(serial, 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME');
  const m = out.match(/^\s*([A-Za-z0-9_.]+)\/([A-Za-z0-9_.$]+)\s*$/m);
  return m ? `${m[1]}/${m[2]}` : null;
}

// Identifiant stable de la TV pour nommer ses fichiers. L'adresse IP:port d'ADB réseau change au gré
// du DHCP : nommer les fichiers avec elle créait une « nouvelle » TV, et un faux état d'origine
// (déjà nettoyé) dès que l'IP changeait.
const HWID_RE = /^[A-Za-z0-9._-]{4,64}$/;
const BAD_HWID = new Set(['unknown', '0123456789abcdef', '0123456789ABCDEF', '00000000', '000000000000']);
const hwids = new Map();

async function tvId(serial) {
  if (hwids.has(serial)) return hwids.get(serial);
  let id = '';
  try {
    const out = await sh(serial, 'getprop ro.serialno; getprop ro.boot.serialno');
    id = out.split('\n').map((l) => l.trim()).find((l) => HWID_RE.test(l) && !BAD_HWID.has(l)) || '';
  } catch { /* repli sur l'adresse */ }
  const key = id ? `sn_${id}` : safe(serial);
  hwids.set(serial, key);
  return key;
}

const readSnap = (file) => { try { return JSON.parse(fs.readFileSync(path.join(dir(), file), 'utf8')); } catch { return null; } };

/**
 * Anciennes sauvegardes nommées par adresse IP : on les rattache à l'identifiant matériel.
 * Origine = la PLUS ANCIENNE origine du même firmware (c'est le vrai état d'avant FREE_TV) ;
 * nettoyée = la plus récente. Les anciens fichiers restent en place.
 */
async function migrate(serial, fingerprint) {
  const id = await tvId(serial);
  if (!id.startsWith('sn_') || !fingerprint || !fs.existsSync(dir())) return id;
  const hw = id.slice(3);
  for (const kind of ['original', 'cleaned']) {
    const name = `${kind}-${id}.json`;
    if (exists(name)) continue;
    const cands = fs.readdirSync(dir())
      .filter((f) => NAME_RE.test(f) && f.startsWith(`${kind}-`) && !f.startsWith(`${kind}-sn_`))
      .map((f) => ({ f, d: readSnap(f) }))
      .filter((c) => c.d && c.d.device && c.d.device.fingerprint === fingerprint && (!c.d.hwid || c.d.hwid === hw))
      .sort((a, b) => String(a.d.created).localeCompare(String(b.d.created)));
    if (!cands.length) continue;
    const chosen = kind === 'original' ? cands[0] : cands[cands.length - 1];
    try { write(name, validate({ ...chosen.d, hwid: hw, migratedFrom: chosen.f })); } catch { /* fichier ancien illisible : ignoré */ }
  }
  return id;
}

/** Identifiant de fichier de la TV, après rattachement des anciennes sauvegardes. */
async function fileId(serial) {
  let fp = '';
  try { fp = (await device.props(serial))['ro.build.fingerprint'] || ''; } catch { /* sans migration */ }
  return migrate(serial, fp);
}

async function capture(serial, label = '') {
  const [info, pkgs, home, vals, id] = await Promise.all([
    device.info(serial), device.packages(serial), homeComp(serial), tweaks.readSettings(serial, SETTINGS), tvId(serial),
  ]);
  // Une TV muette (coupure, adb qui répond « offline ») donne une liste vide : jamais une sauvegarde « d'origine » vide.
  if (!pkgs.all.size) throw new Error('La TV n\'a rien répondu (liste de paquets vide) : connexion perdue ?');
  const packages = {};
  for (const p of [...pkgs.all].sort()) packages[p] = pkgs.disabled.has(p) ? 'disabled' : 'enabled';
  return {
    version: 1, label, created: new Date().toISOString(), serial, hwid: id.startsWith('sn_') ? id.slice(3) : null,
    device: { brand: info.brand, model: info.model, android: info.android, sdk: info.sdk, patch: info.patch, fingerprint: info.fingerprint },
    home,
    settings: SETTINGS.map(([ns, key], i) => ({ ns, key, value: vals[i] === 'null' ? null : vals[i] })),
    packages,
    third: [...pkgs.third].sort(),
  };
}

function write(name, data) {
  fs.mkdirSync(dir(), { recursive: true });
  const full = path.join(dir(), name);
  const tmp = `${full}.${process.pid}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(data, null, 2));
  fs.renameSync(tmp, full);
  return name;
}

const exists = (name) => fs.existsSync(path.join(dir(), name));

/** Sauvegarde manuelle. Renvoie le nom du fichier. */
async function create(serial, label = '') {
  const slug = String(label || '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 30);
  const ts = new Date().toISOString().replace(/[:.]/g, '-');
  return write(`snapshot-${ts}${slug ? `-${slug}` : ''}.json`, await capture(serial, String(label || '').slice(0, 60)));
}

/** État d'origine : écrit une seule fois, avant le tout premier changement. Une panne ici stoppe l'opération. */
async function ensureOriginal(serial) {
  let name;
  try {
    name = `original-${await fileId(serial)}.json`;
    if (exists(name)) return null;
    return write(name, await capture(serial, 'état d\'origine, avant FREE_TV'));
  } catch (e) {
    throw new Error(`Sauvegarde préalable impossible, rien n'a été modifié : ${e.message}`);
  }
}

/** État voulu après nettoyage : réécrit à chaque debloat réussi. */
async function saveCleaned(serial) {
  return write(`cleaned-${await fileId(serial)}.json`, await capture(serial, 'état nettoyé (référence après mise à jour)'));
}

function kindOf(name) { return name.split('-')[0]; }

function list() {
  if (!fs.existsSync(dir())) return [];
  return fs.readdirSync(dir()).filter((f) => NAME_RE.test(f)).map((file) => {
    try {
      const d = JSON.parse(fs.readFileSync(path.join(dir(), file), 'utf8'));
      const states = Object.values(d.packages || {});
      return {
        file, kind: kindOf(file), label: d.label || '', created: d.created, serial: d.serial,
        model: (d.device && d.device.model) || '', total: states.length, disabled: states.filter((s) => s === 'disabled').length, third: (d.third || []).length,
      };
    } catch { return null; }
  }).filter(Boolean).sort((a, b) => String(b.created).localeCompare(String(a.created)));
}

/** Nom du fichier à utiliser par défaut : état nettoyé, sinon dernière sauvegarde manuelle, sinon origine. */
async function pick(serial, { original = false } = {}) {
  const id = await fileId(serial);
  const cleaned = `cleaned-${id}.json`;
  const orig = `original-${id}.json`;
  if (original) { if (exists(orig)) return orig; throw new Error('Aucun état d\'origine enregistré pour cette TV.'); }
  if (exists(cleaned)) return cleaned;
  const manual = list().find((s) => s.kind === 'snapshot' && s.serial === serial) || list().find((s) => s.kind === 'snapshot');
  if (manual) return manual.file;
  if (exists(orig)) return orig;
  throw new Error('Aucune sauvegarde. Crée-en une avec : freetv backup');
}

function validate(d) {
  const bad = (m) => { throw new Error(`Sauvegarde corrompue ou modifiée : ${m}`); };
  if (!d || typeof d !== 'object' || d.version !== 1 || !d.packages || typeof d.packages !== 'object' || Array.isArray(d.packages)) bad('format inconnu.');
  for (const [p, s] of Object.entries(d.packages)) {
    if (!SNAP_PKG_RE.test(p) || (s !== 'enabled' && s !== 'disabled')) bad(`paquet « ${p.slice(0, 60)} ».`);
  }
  if (!Array.isArray(d.settings)) bad('réglages.');
  for (const s of d.settings) {
    if (!['global', 'secure', 'system'].includes(s.ns) || !SETTING_RE.test(String(s.key)) || !(s.value === null || (typeof s.value === 'string' && VALUE_RE.test(s.value)))) bad('réglage invalide.');
  }
  if (d.home !== null && !(typeof d.home === 'string' && COMP_RE.test(d.home))) bad('accueil invalide.');
  return d;
}

/** Charge une sauvegarde par nom (dossier backups/snapshots) ou, en ligne de commande seulement, par chemin. */
function load(file, { allowPath = false } = {}) {
  const name = String(file || '');
  let full;
  if (NAME_RE.test(name)) full = path.join(dir(), name);
  else if (allowPath && /\.json$/i.test(name) && fs.existsSync(path.resolve(name))) full = path.resolve(name);
  else throw new Error('Nom de sauvegarde invalide.');
  let data;
  try { data = JSON.parse(fs.readFileSync(full, 'utf8')); } catch { throw new Error('Sauvegarde illisible.'); }
  return validate(data);
}

const sameValue = (a, b) => a === b || (a !== null && b !== null && a !== '' && b !== '' && Number(a) === Number(b));

/** Compare la TV à une sauvegarde. Lecture seule. */
async function diff(serial, snap) {
  const [pkgs, home, info, vals] = await Promise.all([
    device.packages(serial), homeComp(serial), device.info(serial),
    tweaks.readSettings(serial, snap.settings.map((s) => [s.ns, s.key])),
  ]);
  const { SUSPECT_RE, CORE_RE } = require('./debloat');
  const toEnable = []; const toDisable = []; const missing = [];
  for (const [p, st] of Object.entries(snap.packages)) {
    if (!pkgs.all.has(p)) { missing.push(p); continue; }
    if (!PKG_RE.test(p)) continue; // « android » et assimilés : jamais modifiés
    const cur = pkgs.disabled.has(p) ? 'disabled' : 'enabled';
    if (st === 'enabled' && cur === 'disabled') toEnable.push(p);
    else if (st === 'disabled' && cur === 'enabled') toDisable.push(p);
  }
  const added = [...pkgs.all].filter((p) => !Object.prototype.hasOwnProperty.call(snap.packages, p)).sort();
  const settings = snap.settings
    .map((s, i) => ({ ns: s.ns, key: s.key, want: s.value, have: vals[i] === 'null' ? null : vals[i] }))
    .filter((s) => !sameValue(s.want, s.have));
  const homeChanged = !!snap.home && (!home || home.split('/')[0] !== snap.home.split('/')[0]);
  const d = snap.device || {};
  const mismatch = !!(d.model && info.model && d.model !== info.model);
  // Mise à jour système depuis la sauvegarde : l'empreinte du build a changé (même modèle).
  const firmware = {
    want: d.fingerprint || '', have: info.fingerprint || '',
    wantPatch: d.patch || '', havePatch: info.patch || '',
    changed: !!(d.fingerprint && info.fingerprint && d.fingerprint !== info.fingerprint),
  };
  return {
    firmware,
    toEnable, toDisable, missing, added,
    addedSuspects: added.filter((p) => SUSPECT_RE.test(p) && !CORE_RE.test(p)),
    settings,
    home: { want: snap.home, have: home, changed: homeChanged },
    device: { want: d.model || '', have: info.model, mismatch },
    clean: !toEnable.length && !toDisable.length && !settings.length && !homeChanged,
  };
}

/** Résumé en lignes de texte (CLI). */
function describe(d) {
  const L = [];
  if (d.device.mismatch) L.push(`!! sauvegarde d'un autre modèle : ${d.device.want} (cette TV : ${d.device.have})`);
  if (d.firmware && d.firmware.changed) {
    L.push(`firmware    mis à jour depuis la sauvegarde : ${d.firmware.want} -> ${d.firmware.have}`);
    if (d.firmware.wantPatch !== d.firmware.havePatch) L.push(`            correctif de sécurité ${d.firmware.wantPatch || '?'} -> ${d.firmware.havePatch || '?'}`);
  }
  for (const p of d.toEnable) L.push(`réactiver   ${p}`);
  for (const p of d.toDisable) L.push(`désactiver  ${p}`);
  for (const s of d.settings) L.push(`réglage     ${s.ns}/${s.key} : ${s.have === null ? '(absent)' : s.have} -> ${s.want === null ? '(absent)' : s.want}`);
  if (d.home.changed) L.push(`accueil     ${d.home.have || '?'} -> ${d.home.want}`);
  if (d.addedSuspects.length) L.push(`nouveaux paquets au nom évocateur : ${d.addedSuspects.join(', ')}`);
  else if (d.added.length) L.push(`${d.added.length} paquet(s) apparu(s) depuis la sauvegarde (non touchés)`);
  if (d.missing.length) L.push(`${d.missing.length} paquet(s) de la sauvegarde ne sont plus installés (ignorés)`);
  return L;
}

/**
 * Remet la TV dans l'état de la sauvegarde : réactive ce qui était actif, remet les réglages et l'accueil,
 * puis désactive (avec tous les garde-fous du debloat) ce qui était désactivé. Les autres paquets ne sont pas touchés.
 */
async function restore(serial, snap, { dryRun = false, force = false } = {}) {
  const before = await diff(serial, snap);
  if (before.device.mismatch && !force) {
    throw new Error(`Cette sauvegarde vient d'un autre modèle (${before.device.want}, cette TV : ${before.device.have}). Ajoute --force si tu sais ce que tu fais.`);
  }
  if (dryRun) return { before, after: before, log: [], dryRun: true };
  await ensureOriginal(serial); // sauvegarde complète d'origine avant tout changement
  const debloat = require('./debloat');
  const log = [];
  // Réactivations et réglages en un seul lot d'allers-retours adb.
  const cmds = [
    ...before.toEnable.map((p) => `pm enable --user 0 ${checkPkg(p)}`),
    ...before.settings.map((s) => (s.want === null ? `settings delete ${s.ns} ${s.key}` : `settings put ${s.ns} ${s.key} ${q(s.want)}`)),
  ];
  const outs = await shBatch(serial, cmds);
  before.toEnable.forEach((p, i) => log.push({ what: p, ok: /new state: enabled/.test(outs[i]), detail: 'réactivé' }));
  const undo = [];
  before.settings.forEach((s, i) => {
    const out = outs[before.toEnable.length + i];
    undo.push({ ns: s.ns, key: s.key, before: s.have, after: s.want });
    log.push({ what: `${s.ns}/${s.key}`, ok: !/exception|error/i.test(out), detail: `-> ${s.want === null ? '(absent)' : s.want}` });
  });
  if (undo.length) journal.write(serial, 'sync', { settings: undo });
  if (before.home.changed && before.home.want) {
    const pkg = before.home.want.split('/')[0];
    const now = await device.packages(serial);
    if (debloat.FALLBACK_HOME.has(pkg) || !now.all.has(pkg) || now.disabled.has(pkg)) {
      log.push({ what: 'accueil', ok: true, detail: `${pkg} indisponible ou générique : accueil inchangé` });
    } else {
      await sh(serial, `cmd package set-home-activity --user 0 ${q(before.home.want)}`);
      log.push({ what: 'accueil', ok: true, detail: before.home.want });
    }
  }
  if (before.toDisable.length) {
    // Ce sont des choix que l'utilisateur avait déjà faits : pas de nouvelle confirmation, mais les garde-fous durs restent.
    const r = await debloat.apply(serial, before.toDisable, { confirm: before.toDisable, noSnapshot: true, action: 'sync', acceptUntested: true });
    for (const x of r.results) log.push({ what: x.pkg, ok: ['disabled', 'already'].includes(x.status), detail: x.status + (x.detail ? ` — ${x.detail}` : '') });
  }
  return { before, after: await diff(serial, snap), log };
}

/**
 * Rapport daté avant / après (Markdown) dans backups/reports/. Renvoie le chemin du fichier.
 * `before` est le diff d'avant l'opération, `after` celui d'après (optionnel, pour sync).
 */
function report(file, before, after = null, now = new Date()) {
  const stamp = now.toISOString().replace(/[:T]/g, '-').slice(0, 19);
  const out = path.join(journal.DIR, 'reports');
  fs.mkdirSync(out, { recursive: true });
  const section = (title, d) => {
    const lines = describe(d);
    return [`## ${title}`, '', d.clean ? 'La TV correspond à la sauvegarde.' : `${lines.length} différence(s) :`, '',
      ...lines.map((l) => `- \`${l.replace(/`/g, "'")}\``), ''];
  };
  const md = [`# Rapport FREE_TV — ${now.toLocaleString('fr-FR')}`, '', `Référence : \`${file}\``, '',
    ...(before.firmware && before.firmware.changed ? ['**Le firmware a changé depuis la sauvegarde** : vérifier les applis réactivées par la mise à jour.', ''] : []),
    ...section(after ? 'Avant' : 'État', before), ...(after ? section('Après', after) : [])].join('\n');
  const full = path.join(out, `${after ? 'sync' : 'check'}-${stamp}.md`);
  fs.writeFileSync(full, md, 'utf8');
  return full;
}

module.exports = { forgetIds: () => hwids.clear(), report, create, ensureOriginal, tvId, fileId, saveCleaned, list, pick, load, diff, describe, restore, capture, NAME_RE, dir };
