'use strict';
// Debloat réversible avec garde-fous anti-brick (inspirés de cleanyourtv/tools/disable.sh).
const fs = require('node:fs');
const path = require('node:path');
const { ROOT, sh, shBatch, checkPkg, PKG_RE } = require('./adb');
const device = require('./device');
const journal = require('./journal');
const snapshot = require('./snapshot');
const { STREAMING_PKGS } = require('./streaming');

// Jamais désactivés, quoi qu'il arrive : les toucher peut empêcher la TV de démarrer,
// couper les entrées HDMI, le Wi-Fi ou le Play Store.
const CORE_RE = new RegExp('^(' + [
  'android', 'android\\.ext\\.(services|shared)',
  'com\\.android\\.(sdksandbox|location\\.fused|systemui|shell|phone|settings|tv\\.settings|bluetooth|keychain|certinstaller|se|vending)',
  'com\\.android\\.(server\\.telecom|networkstack.*|wifi.*|inputmethod\\..*|webview|proxyhandler|vpndialogs|externalstorage|mtp|statementservice)',
  'com\\.(google\\.)?android\\.(permissioncontroller|packageinstaller|ext\\.services|ext\\.shared|modulemetadata)',
  'com\\.google\\.android\\.(gms|gsf|webview|networkstack.*|inputmethod\\.latin|tungsten\\.setupwraith|tv\\.remote\\.service|apps\\.mediashell)',
  'com\\.google\\.android\\.overlay\\.modules\\..*',
  'com\\.android\\.providers\\.(?!calendar$|contacts$|userdictionary$|blockednumber$).*',
  'com\\.cltv\\.mal',
  // Mises à jour de configuration Google, et activation de Netflix (bouton de la télécommande, connexion).
  'com\\.google\\.android\\.configupdater', 'com\\.netflix\\.partner\\.activation',
  // Couches matérielles des fabricants de puces : tuner, HDMI, image, son.
  'com\\.(mediatek|droidlogic|realtek|amlogic|mstar|hisilicon|rockchip)\\..*',
  // TCL : application TV (chaînes, entrées), service d'entrées, passthrough HDMI, choix de la source.
  'com\\.tcl\\.(tv|tvinput|tvpassthrough|sourcemananger|sourcemanager)',
].join('|') + ')$');

const FALLBACK_HOME = new Set([
  'android', 'com.android.settings', 'com.android.tv.settings', 'com.android.provision',
  'com.google.android.setupwizard', 'com.duokan.factorytest', 'com.google.android.tungsten.setupwraith',
]);

const SUSPECT_RE = /(analytic|statistic|telemetry|tracking|tracker|advert|\.ads?(\.|$)|adservice|recommend|promo|\.demo|demomode|samba|\.acr|logkit|bugreport|feedback|diagnos|usagestat|datacollect|\.bi(\.|$))/i;

const PROFILES = {
  light: { label: 'LIGHT', desc: 'Pubs et traceurs uniquement, zéro effet visible.', cats: ['ads', 'telemetry'], risks: ['safe'] },
  balanced: { label: 'BALANCED', desc: 'Pubs, traceurs et bloatware inutile. Recommandé.', cats: ['ads', 'telemetry', 'bloat'], risks: ['safe'] },
  max: { label: 'MAX', desc: 'Tout le superflu, y compris assistant vocal et services constructeur.', cats: ['ads', 'telemetry', 'bloat', 'assistant'], risks: ['safe', 'caution'] },
};

function loadDb() {
  const raw = JSON.parse(fs.readFileSync(path.join(ROOT, 'data', 'packages.json'), 'utf8'));
  return raw.packages.map(([pkg, label, cat, risk, brands, note]) => ({ pkg, label, cat, risk, brands, note: note || '' }));
}

// Listes par modèle importées de CleanYourTV (tools/import-cleanyourtv.js). Facultatives : sans le
// fichier, FREE_TV fonctionne comme avant. Jamais présélectionnées : simple indication « d'autres l'ont fait ».
let communityCache;
function loadCommunity() {
  if (communityCache !== undefined) return communityCache;
  try {
    const raw = JSON.parse(fs.readFileSync(process.env.FREETV_COMMUNITY || path.join(ROOT, 'data', 'community.json'), 'utf8'));
    communityCache = { source: raw.source || {}, models: raw.models || [], packages: raw.packages || {} };
  } catch { communityCache = null; }
  return communityCache;
}

// Qui désactive ce paquet ? { total, brand, note, models: [{ id, tv, brand, os }] } ou null.
function communityInfo(pkg, brand) {
  const c = loadCommunity();
  const e = c && Object.prototype.hasOwnProperty.call(c.packages, pkg) ? c.packages[pkg] : null;
  if (!e) return null;
  const models = e[1].map((i) => c.models[i]).filter(Boolean).map(([id, tv, b, os]) => ({ id, tv, brand: b, os }));
  return { total: models.length, brand: brand ? models.filter((m) => m.brand === brand).length : 0, note: e[0] || '', models };
}

const seenText = (ci, brand) => ci ? `désactivé sur ${ci.total} modèle(s)${ci.brand ? ` dont ${ci.brand} ${brand}` : ''} (CleanYourTV)` : '';

const comps = (out) => [...new Set([...out.matchAll(/^\s*([A-Za-z0-9_.]+)\/[A-Za-z0-9_.$]+\s*$/gm)].map((m) => m[1]))];

async function guards(serial) {
  const HOME = '-a android.intent.action.MAIN -c android.intent.category.HOME';
  const [res, all, settings, ime] = await Promise.all([
    sh(serial, `cmd package resolve-activity --brief ${HOME}`),
    sh(serial, `cmd package query-activities --brief ${HOME}`),
    sh(serial, 'cmd package query-activities --brief -a android.settings.SETTINGS'),
    sh(serial, 'settings get secure default_input_method'),
  ]);
  return {
    home: comps(res)[0] || null,
    launchers: comps(all).filter((p) => !FALLBACK_HOME.has(p)),
    settingsHandlers: new Set(comps(settings)),
    ime: (ime.split('/')[0] || '').trim(),
  };
}

/**
 * Le paquet pilote-t-il les entrées HDMI / le tuner ? On lit seulement SES permissions demandées
 * (bloc « requested permissions: » de dumpsys). Les permissions accordées ne suffisent pas : sur
 * TCL et d'autres, toutes les applis du constructeur partagent l'identité système (uid 1000) et
 * héritent de TV_INPUT_HARDWARE sans s'en servir, ce qui bloquait tout le bloatware constructeur.
 */
function drivesTvInput(dump) {
  const text = String(dump || '');
  if (/android\.media\.tv\.TvInputService|android\.permission\.BIND_TV_INPUT/.test(text)) return true;
  const lines = text.split('\n');
  const start = lines.findIndex((l) => /^\s*requested permissions:\s*$/.test(l));
  if (start < 0) return /android\.permission\.TV_INPUT_HARDWARE/.test(text); // format inconnu : prudence
  const indent = lines[start].match(/^\s*/)[0].length;
  for (const l of lines.slice(start + 1)) {
    if (l.trim() && l.match(/^\s*/)[0].length <= indent) break;
    if (/android\.permission\.TV_INPUT_HARDWARE/.test(l)) return true;
  }
  return false;
}

function protectReason(pkg, g) {
  if (CORE_RE.test(pkg)) return 'composant système vital';
  if (g.settingsHandlers.has(pkg)) return 'gère l\'écran Paramètres';
  if (g.ime && g.ime === pkg) return 'clavier actif';
  if (g.launchers.includes(pkg) && g.launchers.filter((p) => p !== pkg).length === 0) {
    return 'seul launcher disponible — installe d\'abord un autre accueil';
  }
  return null;
}

// Garde-fous « souples » : autorisés seulement si l'appelant les confirme explicitement (opts.confirm).
// Mises à jour coupées = plus de correctifs de sécurité ; applis de streaming = ce que tu regardes.
function softReasons(db) {
  const m = new Map();
  for (const e of db) {
    if (e.cat === 'updater') m.set(e.pkg, 'bloque les mises à jour du système (donc les correctifs de sécurité)');
    else if (e.cat === 'apps') m.set(e.pkg, 'appli de streaming / musique : à ne couper que si tu ne l\'utilises pas');
  }
  for (const p of STREAMING_PKGS) if (!m.has(p)) m.set(p, 'appli de streaming / musique : à ne couper que si tu ne l\'utilises pas');
  return m;
}

// Erreur d'un appareil jamais essayé pour de vrai : le tableau de bord la reconnaît à `code`.
class UntestedDevice extends Error {
  constructor(name) {
    super(`${name} n'a jamais été essayé avec FREE_TV sur du vrai matériel (seul le faux ADB des tests a tourné). `
      + 'Les garde-fous restent actifs, mais fais d\'abord « freetv backup » et garde la télécommande à portée. Pour continuer : --force (ligne de commande) ou confirmation dans le tableau de bord.');
    this.code = 'UNTESTED_DEVICE';
  }
}

async function alive(serial) {
  try { return (await sh(serial, 'echo ok')) === 'ok'; } catch { return false; }
}

async function scan(serial) {
  const [info, pkgs, g] = await Promise.all([device.info(serial), device.packages(serial), guards(serial)]);
  const db = loadDb();
  const known = new Set(db.map((e) => e.pkg));
  const soft = softReasons(db);
  const community = loadCommunity();
  const brand = info.brandId || info.brandKey;
  const seen = (pkg) => { const ci = communityInfo(pkg, brand); return ci ? { total: ci.total, brand: ci.brand } : null; };
  const candidates = db
    .filter((e) => pkgs.all.has(e.pkg) && (e.brands === '*' || e.brands.includes(info.brandKey)))
    .map((e) => ({
      ...e,
      state: pkgs.disabled.has(e.pkg) ? 'disabled' : 'enabled',
      protected: protectReason(e.pkg, g),
      confirm: soft.get(e.pkg) || null,
      seen: seen(e.pkg),
    }));
  // Paquets absents de la base vérifiée mais désactivés par d'autres sur leur modèle (CleanYourTV).
  // Montrés à part, triés par nombre de modèles de la même marque, jamais présélectionnés.
  const communityList = community ? [...pkgs.all]
    .filter((p) => !known.has(p) && !CORE_RE.test(p) && Object.prototype.hasOwnProperty.call(community.packages, p))
    .map((pkg) => {
      const ci = communityInfo(pkg, brand);
      return {
        pkg, label: ci.note || 'Liste communautaire', cat: 'community', risk: 'expert', note: seenText(ci, brand),
        state: pkgs.disabled.has(pkg) ? 'disabled' : 'enabled', protected: protectReason(pkg, g), confirm: soft.get(pkg) || null,
        seen: { total: ci.total, brand: ci.brand },
      };
    })
    .sort((a, b) => b.seen.brand - a.seen.brand || b.seen.total - a.seen.total || a.pkg.localeCompare(b.pkg)) : [];
  const inCommunity = new Set(communityList.map((c) => c.pkg));
  // Paquets système inconnus de la base mais au nom évocateur : montrés pour revue manuelle,
  // jamais présélectionnés.
  const suspects = [...pkgs.system]
    .filter((p) => !known.has(p) && !inCommunity.has(p) && SUSPECT_RE.test(p) && !CORE_RE.test(p))
    .sort()
    .map((pkg) => ({
      pkg, label: 'Non répertorié — nom évocateur', cat: 'suspect', risk: 'expert', note: 'À vérifier avant de désactiver.',
      state: pkgs.disabled.has(pkg) ? 'disabled' : 'enabled', protected: protectReason(pkg, g), confirm: null,
    }));
  const profiles = {};
  for (const [id, p] of Object.entries(PROFILES)) {
    profiles[id] = {
      label: p.label, desc: p.desc,
      pkgs: candidates.filter((c) => !c.protected && c.state === 'enabled' && p.cats.includes(c.cat) && p.risks.includes(c.risk)).map((c) => c.pkg),
    };
  }
  const source = community ? { name: community.source.name, repo: community.source.repo, commit: community.source.commit, models: community.models.length } : null;
  return { brandKey: info.brandKey, brandId: brand, validated: device.validation(info.props), home: g.home, launchers: g.launchers, candidates, community: communityList, communitySource: source, suspects, profiles };
}

async function apply(serial, list, opts = {}) {
  const wanted = [...new Set(list)];
  if (!wanted.length) return { results: [], journal: null };
  for (const p of wanted) if (!PKG_RE.test(String(p))) throw new Error(`Liste refusée : « ${String(p).slice(0, 60)} » n'est pas un nom de paquet.`);
  const confirmed = new Set(Array.isArray(opts.confirm) ? opts.confirm.map(String) : []);
  const soft = softReasons(loadDb());
  // TV injoignable : on s'arrête avant de lire quoi que ce soit (une lecture vide ferait croire que rien n'est installé).
  if (!(await alive(serial))) throw new Error('TV injoignable : rien n\'a été modifié. Reconnecte-la puis relance.');
  if (!opts.acceptUntested) {
    const v = device.validation(await device.props(serial));
    if (!v.ok) throw new UntestedDevice(v.name);
  }
  const [pkgs, g] = await Promise.all([device.packages(serial), guards(serial)]);
  const results = [];
  const done = [];
  const uncertain = [];
  let warning = '';
  // Suivi facultatif (barre de progression de la CLI) : une erreur d'affichage ne doit rien casser.
  const tick = (ev) => { if (typeof opts.onProgress === 'function') { try { opts.onProgress(ev); } catch { /* affichage seulement */ } } };
  const total = wanted.length;
  // Une case par paquet, remplie dans l'ordre de la liste. Les commandes partent par lots
  // (shBatch) : un aller-retour pour lire les permissions, un pour désactiver.
  const slots = new Array(total);
  const push = (index, r) => { slots[index] = r; tick({ phase: 'result', index, total, ...r }); };

  // 1. Garde-fous qui ne demandent rien à la TV. Les launchers sont décomptés dès qu'ils sont
  //    retenus (avant même la désactivation) : en cas de doute, on en garde un de trop, jamais zéro.
  let launchersLeft = g.launchers.slice();
  const candidates = [];
  for (const [index, pkg] of wanted.entries()) {
    tick({ phase: 'start', index, total, pkg });
    if (!pkgs.all.has(pkg)) { push(index, { pkg, status: 'absent', detail: 'non installé' }); continue; }
    if (pkgs.disabled.has(pkg)) { push(index, { pkg, status: 'already', detail: 'déjà désactivé' }); continue; }
    const reason = protectReason(pkg, { ...g, launchers: launchersLeft });
    if (reason) { push(index, { pkg, status: 'protected', detail: reason }); continue; }
    if (soft.has(pkg) && !confirmed.has(pkg)) { push(index, { pkg, status: 'needs-confirm', detail: soft.get(pkg) }); continue; }
    launchersLeft = launchersLeft.filter((p) => p !== pkg);
    candidates.push({ index, pkg });
  }

  // 2. Paquets qui pilotent les entrées HDMI / tuner : lus en un lot.
  const dumps = await shBatch(serial, candidates.map((c) => `dumpsys package ${checkPkg(c.pkg)}`));
  const go = [];
  candidates.forEach((c, i) => {
    if (drivesTvInput(dumps[i])) push(c.index, { pkg: c.pkg, status: 'protected', detail: 'pilote les entrées HDMI/tuner' });
    else go.push(c);
  });

  // 3. Sauvegarde de l'état d'origine AVANT la première désactivation (échec = on s'arrête), puis un lot.
  if (go.length) {
    if (!opts.noSnapshot) await snapshot.ensureOriginal(serial);
    const outs = await shBatch(serial, go.map((c) => `pm disable-user --user 0 ${c.pkg}`));
    // Aucune réponse (ou « device offline ») : la commande est peut-être partie quand même. On relit l'état réel ;
    // si la TV ne répond plus, on journalise le paquet par précaution : réactiver un paquet déjà actif est sans effet,
    // alors qu'un paquet coupé mais absent du journal ne pourrait plus être annulé.
    const silent = (o) => !o || /offline|no devices|not found|closed/i.test(o);
    const unanswered = go.filter((c, i) => !/new state: disabled/.test(outs[i]) && silent(outs[i]));
    let truth = null;
    if (unanswered.length) { try { truth = await device.packages(serial); if (!truth.all.size) truth = null; } catch { truth = null; } }
    go.forEach((c, i) => {
      if (/new state: disabled/.test(outs[i])) {
        done.push(c.pkg);
        push(c.index, { pkg: c.pkg, status: 'disabled', detail: '' });
      } else if (silent(outs[i])) {
        if (truth && truth.disabled.has(c.pkg)) { done.push(c.pkg); push(c.index, { pkg: c.pkg, status: 'disabled', detail: 'confirmé après une coupure de connexion' }); }
        else if (truth) push(c.index, { pkg: c.pkg, status: 'failed', detail: 'connexion coupée, paquet resté actif' });
        else { done.push(c.pkg); uncertain.push(c.pkg); push(c.index, { pkg: c.pkg, status: 'uncertain', detail: 'connexion perdue : état inconnu, ajouté au journal par précaution' }); }
      } else {
        push(c.index, { pkg: c.pkg, status: 'failed', detail: (outs[i] || 'pas de réponse').split('\n')[0].slice(0, 200) });
      }
    });
  }
  results.push(...slots.filter(Boolean));
  // Vérification finale : la touche Home doit toujours mener quelque part. Sinon on annule.
  let rolledBack = [];
  if (done.length) {
    tick({ phase: 'verify', total });
    const after = await guards(serial);
    // Une lecture vide parce que la TV a lâché n'est pas « plus d'accueil » : on ne réactive rien à l'aveugle.
    if ((!after.home || !after.launchers.length) && !(await alive(serial))) {
      warning = 'Connexion perdue avant la vérification finale : vérifie à la télécommande que la touche Home répond, puis lance « freetv check ».';
    } else if (!after.home || !after.launchers.length) {
      for (const pkg of done.filter((p) => g.launchers.includes(p))) {
        await sh(serial, `pm enable --user 0 ${pkg}`);
        rolledBack.push(pkg);
      }
      for (const r of results) if (rolledBack.includes(r.pkg)) { r.status = 'rolledback'; r.detail = 'plus aucun accueil valide — réactivé'; }
    }
    // Un launcher stock vient d'être coupé : on désigne explicitement FREE_TV comme accueil.
    else if (done.some((p) => g.launchers.includes(p)) && after.launchers.includes('dev.freetv.launcher')) {
      await sh(serial, 'cmd package set-home-activity --user 0 dev.freetv.launcher/.MainActivity');
    }
  }
  const kept = done.filter((p) => !rolledBack.includes(p));
  const file = kept.length ? journal.write(serial, opts.action === 'sync' ? 'sync' : 'debloat', { packages: kept }) : null;
  // Référence « nettoyée » : sert à détecter ce qu'une mise à jour système a remis en route.
  if (kept.length && !opts.noSnapshot) {
    try { await snapshot.saveCleaned(serial); } catch { /* la sauvegarde d'origine existe déjà ; la référence se refera au prochain debloat */ }
  }
  if (uncertain.length) warning = `${warning ? `${warning} ` : ''}Connexion perdue en cours de route : ${uncertain.length} paquet(s) dans un état inconnu (journalisés, annulables).`;
  return { results, journal: file, warning };
}

async function enable(serial, list) {
  const pkgs = [...new Set(list)];
  const outs = await shBatch(serial, pkgs.map((pkg) => `pm enable --user 0 ${checkPkg(pkg)}`));
  const results = pkgs.map((pkg, i) => ({ pkg, status: /new state: enabled/.test(outs[i]) ? 'enabled' : 'failed', detail: outs[i].split('\n')[0].slice(0, 200) }));
  return { results };
}

// Explication pour `freetv why` : base vérifiée, garde-fous statiques, listes communautaires.
function why(pkg, brand) {
  const entry = loadDb().find((e) => e.pkg === pkg) || null;
  const soft = softReasons(loadDb()).get(pkg) || null;
  const c = loadCommunity();
  return {
    pkg, entry, core: CORE_RE.test(pkg), soft, community: communityInfo(pkg, brand),
    source: c ? c.source : null, models: c ? c.models.length : 0,
  };
}

module.exports = { UntestedDevice, drivesTvInput, scan, apply, enable, why, communityInfo, loadCommunity, guards, protectReason, softReasons, loadDb, CORE_RE, SUSPECT_RE, FALLBACK_HOME, PROFILES };
