#!/usr/bin/env node
'use strict';
// Importe les listes par modèle de CleanYourTV (https://github.com/Gathin23/cleanyourtv, licence MIT)
// dans data/community.json. Ces paquets ne sont JAMAIS présélectionnés par FREE_TV : ils apparaissent
// dans DEBLOAT > « Listes communautaires » et dans `freetv why <paquet>`, avec le nombre de modèles
// (et de modèles de la même marque) qui les désactivent. data/packages.json reste la base vérifiée.
//
// Usage :
//   node tools/import-cleanyourtv.js <dossier>        dossier = un clone de cleanyourtv (lit examples/*/)
//   node tools/import-cleanyourtv.js --fetch [commit] télécharge les listes depuis GitHub (défaut : main)
// Options : --out <fichier> (défaut data/community.json), --dry-run (n'écrit rien, affiche le bilan),
//           --commit <sha> (commit source à noter quand le dossier n'est pas un clone git).
// Jeton GitHub facultatif : GITHUB_TOKEN (sinon 60 requêtes d'API par heure, une seule est utilisée).
const fs = require('node:fs');
const path = require('node:path');
const { brandId } = require('../src/device');

const REPO = 'Gathin23/cleanyourtv';
const ROOT = path.join(__dirname, '..');
const PKG_RE = /^[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$/;
const MODEL_RE = /^[a-z0-9][a-z0-9._-]{0,80}$/;
const clean = (s, max) => String(s || '').replace(/[\u0000-\u001f\u007f]/g, ' ').replace(/\s+/g, ' ').trim().slice(0, max);

// Une ligne utile = « paquet   # commentaire ». Les lignes commentées (« # paquet # gardé ») sont ignorées :
// ce sont les paquets que l'auteur de la liste a choisi de garder.
function parseList(text) {
  const out = [];
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.trim();
    if (!line || line.startsWith('#')) continue;
    const m = line.match(/^(\S+)\s*(?:#\s*(.*))?$/);
    if (m && PKG_RE.test(m[1])) out.push({ pkg: m[1], note: clean(m[2], 160) });
  }
  return out;
}

// models : [{ id, tv, brand, os, list }] → structure compacte de data/community.json.
function build(models, source) {
  models = models.filter((m) => MODEL_RE.test(m.id)).sort((a, b) => a.id.localeCompare(b.id));
  const pkgs = new Map();
  models.forEach((m, i) => {
    for (const { pkg, note } of parseList(m.list)) {
      if (!pkgs.has(pkg)) pkgs.set(pkg, { notes: new Map(), models: new Set() });
      const e = pkgs.get(pkg);
      e.models.add(i);
      if (note) e.notes.set(note, (e.notes.get(note) || 0) + 1);
    }
  });
  const packages = {};
  for (const pkg of [...pkgs.keys()].sort()) {
    const e = pkgs.get(pkg);
    // Le commentaire le plus fréquent (à égalité, le plus court) décrit le paquet.
    const note = [...e.notes].sort((a, b) => b[1] - a[1] || a[0].length - b[0].length)[0];
    packages[pkg] = [note ? note[0] : '', [...e.models].sort((a, b) => a - b)];
  }
  return {
    _doc: 'Généré par tools/import-cleanyourtv.js, ne pas modifier à la main. models : [dossier, TV, marque (device.brandId), système]. packages : { paquet: [description la plus fréquente, [index des modèles qui le désactivent]] }. Ces paquets ne sont jamais présélectionnés : la base vérifiée reste data/packages.json.',
    source,
    models: models.map((m) => [m.id, clean(m.tv, 120), brandId(m.brand), clean(m.os, 40)]),
    packages,
  };
}

function readDir(dir) {
  const ex = path.join(dir, 'examples');
  if (!fs.existsSync(ex)) throw new Error(`${ex} introuvable : donne le dossier racine d'un clone de cleanyourtv.`);
  const models = [];
  for (const id of fs.readdirSync(ex)) {
    const list = path.join(ex, id, 'debloat.txt');
    if (!fs.existsSync(list)) continue;
    let tv = {};
    try { tv = JSON.parse(fs.readFileSync(path.join(ex, id, 'tv.json'), 'utf8')); } catch { /* tv.json facultatif */ }
    models.push({ id, tv: tv.tv || id, brand: tv.brand || id.split('-')[0], os: tv.os || '', list: fs.readFileSync(list, 'utf8') });
  }
  let commit = null;
  try {
    const head = fs.readFileSync(path.join(dir, '.git', 'HEAD'), 'utf8').trim();
    commit = head.startsWith('ref: ') ? fs.readFileSync(path.join(dir, '.git', head.slice(5)), 'utf8').trim() : head;
  } catch { /* pas un clone git */ }
  return { models, commit };
}

async function get(url, json) {
  const headers = { 'User-Agent': 'freetv-import', ...(process.env.GITHUB_TOKEN && url.startsWith('https://api.github.com') ? { Authorization: `Bearer ${process.env.GITHUB_TOKEN}` } : {}) };
  let last;
  for (let a = 0; a < 4; a++) {
    try {
      const r = await fetch(url, { headers, signal: AbortSignal.timeout(60000) });
      if (!r.ok) throw new Error(`HTTP ${r.status} sur ${url}`);
      return json ? r.json() : r.text();
    } catch (e) { last = e; }
  }
  throw last;
}

async function fetchRemote(ref) {
  const c = await get(`https://api.github.com/repos/${REPO}/commits/${encodeURIComponent(ref)}`, true);
  const commit = c.sha;
  const tree = await get(`https://api.github.com/repos/${REPO}/git/trees/${commit}?recursive=1`, true);
  if (tree.truncated) throw new Error('Arborescence GitHub tronquée : utilise plutôt un clone local.');
  const ids = tree.tree.map((x) => x.path.match(/^examples\/([^/]+)\/debloat\.txt$/)).filter(Boolean).map((m) => m[1]);
  const raw = (p) => get(`https://raw.githubusercontent.com/${REPO}/${commit}/${p}`, false);
  const models = [];
  let i = 0;
  const worker = async () => {
    while (i < ids.length) {
      const id = ids[i++];
      const [list, tvText] = await Promise.all([raw(`examples/${id}/debloat.txt`), raw(`examples/${id}/tv.json`).catch(() => '{}')]);
      let tv = {};
      try { tv = JSON.parse(tvText); } catch { /* ignoré */ }
      models.push({ id, tv: tv.tv || id, brand: tv.brand || id.split('-')[0], os: tv.os || '', list });
      if (process.stderr.isTTY) process.stderr.write(`\r  ${models.length}/${ids.length} listes`);
    }
  };
  await Promise.all(Array.from({ length: 12 }, worker));
  if (process.stderr.isTTY) process.stderr.write('\n');
  return { models, commit, date: c.commit && c.commit.committer ? c.commit.committer.date.slice(0, 10) : null };
}

async function main(argv) {
  const opt = { out: path.join(ROOT, 'data', 'community.json'), dry: false, fetch: null, dir: null, commit: null };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === '--out') opt.out = path.resolve(argv[++i]);
    else if (a === '--dry-run') opt.dry = true;
    else if (a === '--commit') opt.commit = argv[++i];
    else if (a === '--fetch') opt.fetch = argv[i + 1] && !argv[i + 1].startsWith('-') ? argv[++i] : 'main';
    else if (a === '--help' || a === '-h') return console.log(fs.readFileSync(__filename, 'utf8').split('\n').slice(2, 14).map((l) => l.replace(/^\/\/ ?/, '')).join('\n'));
    else opt.dir = path.resolve(a);
  }
  if (!opt.dir && !opt.fetch) throw new Error('Donne un dossier (clone de cleanyourtv) ou --fetch. Voir --help.');
  const got = opt.fetch ? await fetchRemote(opt.fetch) : readDir(opt.dir);
  if (!got.models.length) throw new Error('Aucune liste trouvée.');
  const data = build(got.models, {
    name: 'CleanYourTV', repo: `https://github.com/${REPO}`, commit: opt.commit || got.commit || null, date: got.date || null,
    license: 'MIT', copyright: 'Copyright (c) 2026 Gathin', imported: new Date().toISOString().slice(0, 10),
  });
  const brands = new Set(data.models.map((m) => m[2]));
  console.log(`  ${data.models.length} modèles, ${brands.size} marques, ${Object.keys(data.packages).length} paquets distincts.`);
  if (opt.dry) return;
  fs.writeFileSync(opt.out, JSON.stringify(data) + '\n');
  console.log(`  Écrit : ${path.relative(process.cwd(), opt.out)} (${Math.round(fs.statSync(opt.out).size / 1024)} Ko)`);
}

module.exports = { parseList, build };
if (require.main === module) main(process.argv.slice(2)).catch((e) => { console.error(`  ✗ ${e.message}`); process.exitCode = 1; });
