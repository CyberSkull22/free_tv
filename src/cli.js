#!/usr/bin/env node
'use strict';
const { execFile } = require('node:child_process');
const readline = require('node:readline');
const adb = require('./adb');
const device = require('./device');
const debloat = require('./debloat');
const tweaks = require('./tweaks');
const security = require('./security');
const apps = require('./apps');
const perf = require('./perf');
const journal = require('./journal');
const snapshot = require('./snapshot');
const updates = require('./updates');
const streaming = require('./streaming');
const selfupdate = require('./selfupdate');
const { version: VERSION } = require('../package.json');

let COLOR = Boolean(process.stdout.isTTY) && !process.env.NO_COLOR;
const INV = (s) => (COLOR ? `\x1b[7m${s}\x1b[0m` : `[${s}]`);
const DIM = (s) => (COLOR ? `\x1b[2m${s}\x1b[0m` : s);
const BANNER = `
  ┌──────────────────────────────────────────┐
  │ █▀▀ █▀█ █▀▀ █▀▀   ▀█▀ █ █                │
  │ █▀  █▀▄ ██▄ ██▄ ▄  █  ▀▄▀   android tv   │
  │ debloat · privacy · perf · security      │
  └──────────────────────────────────────────┘`;

const MARK = { ok: '[ OK ]', warn: '[WARN]', bad: '[FAIL]', info: '[INFO]' };

// ── Options ────────────────────────────────────────────────────────────────────
// Options communes à toutes les commandes. Chaque commande déclare les siennes dans COMMANDS.
// type : 'bool' (drapeau) ou 'string' (attend une valeur : --out f.json ou --out=f.json).
const GLOBAL_FLAGS = {
  serial: { type: 'string', alias: 's', desc: 'TV à piloter si plusieurs sont connectées (ou FREETV_SERIAL)' },
  yes: { type: 'bool', alias: 'y', desc: 'ne pas demander de confirmation' },
  'no-color': { type: 'bool', desc: 'sortie sans couleurs (ou NO_COLOR=1)' },
  help: { type: 'bool', alias: 'h', desc: 'aide (générale ou de la commande)' },
  version: { type: 'bool', alias: 'v', desc: 'version de FREE_TV' },
};

// Une entrée par commande : groupe (pour l'aide), arguments, options propres, résumé, détails.
const COMMANDS = {
  ui: { group: 'base', args: '', desc: 'ouvre le tableau de bord (défaut)',
    flags: { port: { type: 'string', desc: 'port local (défaut 7878, ou FREETV_PORT)' }, 'no-open': { type: 'bool', desc: 'ne pas ouvrir le navigateur' } },
    more: 'Le tableau de bord écoute uniquement sur 127.0.0.1 et exige un jeton : rien n\'est exposé au réseau.' },
  find: { group: 'connexion', args: '', desc: 'cherche les TV sur le réseau (port 5555)' },
  connect: { group: 'connexion', args: '<ip> [port]', desc: 'se connecte à la TV', min: 1,
    more: 'Accepte ensuite « Autoriser le débogage » sur l\'écran de la TV. Port par défaut : 5555.' },
  pair: { group: 'connexion', args: '<ip> <port> <code>', desc: 'appairage « débogage sans fil » (Google TV)', min: 3 },
  status: { group: 'connexion', args: '', desc: 'infos appareil (modèle, Android, RAM, stockage)' },
  scan: { group: 'nettoyage', args: '', desc: 'liste ce qui peut être désactivé, avec les profils' },
  debloat: { group: 'nettoyage', args: '[light|balanced|max]', desc: 'désactive pubs, traceurs, bloatware (défaut : balanced)',
    flags: { force: { type: 'bool', desc: 'continuer sur un appareil jamais essayé sur du vrai matériel (voir data/devices.json)' } },
    more: 'Rien n\'est désinstallé. Chaque passage écrit un journal : freetv restore pour annuler.' },
  why: { group: 'nettoyage', args: '<paquet>', desc: 'que fait ce paquet, qui le désactive (base FREE_TV et listes CleanYourTV)', min: 1,
    flags: { all: { type: 'bool', desc: 'lister tous les modèles, pas seulement les 15 premiers' }, brand: { type: 'string', desc: 'marque à mettre en avant (défaut : celle de la TV connectée, sinon aucune)' } },
    more: 'Fonctionne sans TV. Les listes communautaires viennent de data/community.json (tools/import-cleanyourtv.js) : elles indiquent ce que d\'autres ont désactivé sur leur modèle, pas ce qui est sûr sur le tien.' },
  enable: { group: 'nettoyage', args: '<paquet...>', desc: 'réactive des paquets', min: 1 },
  dns: { group: 'nettoyage', args: '[adguard|mullvad|off|hôte]', desc: 'DNS anti-pub chiffré ; sans argument : état',
    flags: { force: { type: 'bool', desc: 'garder le DNS même s\'il bloque un service de streaming' } } },
  tweak: { group: 'nettoyage', args: '[id...]', desc: 'réglages système ; sans id : liste' },
  perf: { group: 'diagnostic', args: '', desc: 'diagnostic de lenteur' },
  audit: { group: 'diagnostic', args: '', desc: 'audit de sécurité noté sur 100' },
  apps: { group: 'diagnostic', args: '', desc: 'liste les applis lançables (TV et Android)' },
  streaming: { group: 'diagnostic', args: '', desc: 'Netflix, Deezer, Spotify… : installées, actives, joignables',
    flags: { fix: { type: 'bool', desc: 'réactive ce qui a été coupé' } } },
  backup: { group: 'sauvegarde', args: '[nom]', desc: 'sauvegarde complète (paquets, accueil, réglages)',
    flags: { out: { type: 'string', desc: 'copie aussi vers ce fichier .json' } } },
  backups: { group: 'sauvegarde', args: '', desc: 'liste les sauvegardes complètes' },
  check: { group: 'sauvegarde', args: '[fichier]', desc: 'compare la TV à une sauvegarde (code 1 = différences)',
    flags: { original: { type: 'bool', desc: 'comparer à l\'état d\'avant FREE_TV' }, report: { type: 'bool', desc: 'écrit un rapport daté dans backups/reports/' } } },
  sync: { group: 'sauvegarde', args: '[fichier]', desc: 'remet la TV dans l\'état d\'une sauvegarde',
    flags: { original: { type: 'bool', desc: 'revenir à l\'état d\'avant FREE_TV' }, force: { type: 'bool', desc: 'accepter une sauvegarde d\'un autre modèle' } } },
  restore: { group: 'sauvegarde', args: '[fichier]', desc: 'annule des changements du journal ; sans argument : liste',
    flags: { all: { type: 'bool', desc: 'annule tout ce qui est encore actif' } } },
  updates: { group: 'sauvegarde', args: '', desc: 'les mises à jour de la TV sont-elles possibles ?',
    flags: { allow: { type: 'bool', desc: 'réactive les services de mise à jour coupés' } } },
  update: { group: 'base', args: '', desc: 'met à jour FREE_TV lui-même (git pull --ff-only, commit signé exigé)',
    flags: { check: { type: 'bool', desc: 'vérifie seulement' }, 'allow-unsigned': { type: 'bool', desc: 'accepter un commit distant non signé (déconseillé)' } } },
  vault: { group: 'sauvegarde', args: '<seal|open> <chemin...>', desc: 'coffre chiffré pour les copies hors du PC', min: 2,
    flags: { out: { type: 'string', desc: 'seal : fichier .fvault à écrire' }, to: { type: 'string', desc: 'open : dossier où extraire' }, overwrite: { type: 'bool', desc: 'open : écraser les fichiers existants' } },
    more: 'seal : freetv vault seal backups launcher\\keystore --out secrets.fvault   open : freetv vault open secrets.fvault --to restauration\n  Chiffrement AES-256-GCM, clé dérivée par scrypt. Phrase de passe : 12 caractères minimum, saisie masquée (ou FREETV_VAULT_PASS).' },
  lock: { group: 'base', args: '', desc: 'coupe le débogage ADB (fin de session)' },
  help: { group: 'base', args: '[commande]', desc: 'aide générale ou d\'une commande' },
  version: { group: 'base', args: '', desc: 'affiche la version' },
};
const GROUPS = { connexion: 'CONNEXION', nettoyage: 'NETTOYAGE', diagnostic: 'DIAGNOSTIC', sauvegarde: 'SAUVEGARDE ET ANNULATION', base: 'OUTIL' };

// Distance d'édition, pour proposer « debloat » quand on tape « deblot ».
function distance(a, b) {
  const d = Array.from({ length: a.length + 1 }, (_, i) => [i, ...Array(b.length).fill(0)]);
  for (let j = 1; j <= b.length; j++) d[0][j] = j;
  for (let i = 1; i <= a.length; i++) {
    for (let j = 1; j <= b.length; j++) {
      d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
      if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1); // lettres inversées
    }
  }
  return d[a.length][b.length];
}
function suggest(word, candidates) {
  let best = null, score = Infinity;
  for (const c of candidates) {
    const s = c.startsWith(word) ? 0 : distance(word, c);
    if (s < score) { best = c; score = s; }
  }
  return score <= Math.max(1, Math.floor(word.length / 3)) ? best : null;
}

class UsageError extends Error {}

// Analyse argv : commande, arguments positionnels, options. Lève UsageError avec une suggestion.
function parseArgs(argv) {
  const words = [...argv];
  let cmd = 'ui', explicit = false;
  if (words.length && !words[0].startsWith('-')) { cmd = words.shift(); explicit = true; }
  if (!COMMANDS[cmd]) {
    const s = suggest(cmd, Object.keys(COMMANDS));
    throw new UsageError(`Commande inconnue : ${cmd}.${s ? ` Tu voulais dire « freetv ${s} » ?` : ''} Voir : freetv help`);
  }
  const spec = { ...GLOBAL_FLAGS, ...(COMMANDS[cmd].flags || {}) };
  const byAlias = Object.fromEntries(Object.entries(spec).filter(([, f]) => f.alias).map(([n, f]) => [f.alias, n]));
  const opts = {}, pos = [];
  for (let i = 0; i < words.length; i++) {
    const w = words[i];
    if (w === '--') { pos.push(...words.slice(i + 1)); break; }
    if (!w.startsWith('-') || w === '-' || /^-\d/.test(w)) { pos.push(w); continue; }
    let name, value;
    if (w.startsWith('--')) [name, value] = w.slice(2).split(/=(.*)/s, 2);
    else {
      // -yh : drapeaux courts groupés
      const letters = w.slice(1).split('');
      for (const l of letters.slice(0, -1)) {
        const n = byAlias[l];
        if (!n || spec[n].type !== 'bool') throw new UsageError(`Option inconnue : -${l}. Voir : freetv help ${cmd}`);
        opts[n] = true;
      }
      name = byAlias[letters.at(-1)];
      if (!name) throw new UsageError(`Option inconnue : -${letters.at(-1)}. Voir : freetv help ${cmd}`);
    }
    const f = spec[name];
    if (!f) {
      const s = suggest(name, Object.keys(spec));
      throw new UsageError(`Option inconnue pour « ${cmd} » : --${name}.${s ? ` Tu voulais dire --${s} ?` : ''} Voir : freetv help ${cmd}`);
    }
    if (f.type === 'bool') {
      if (value !== undefined) throw new UsageError(`--${name} ne prend pas de valeur.`);
      opts[name] = true;
    } else {
      if (value === undefined) value = words[++i];
      if (value === undefined || value === '') throw new UsageError(`--${name} attend une valeur.`);
      opts[name] = value;
    }
  }
  // « freetv --help » seul = aide générale ; « freetv debloat --help » = aide de debloat.
  if (opts.help && !explicit) cmd = 'help';
  if (cmd === 'help') delete opts.help;
  return { cmd, pos, opts };
}

function usage(name) {
  const c = COMMANDS[name];
  const flags = Object.entries(c.flags || {});
  const line = (n, f) => `    ${(`--${n}${f.alias ? `, -${f.alias}` : ''}${f.type === 'string' ? ' <valeur>' : ''}`).padEnd(26)} ${f.desc}`;
  return `
  freetv ${name}${c.args ? ` ${c.args}` : ''}${flags.length ? ' [options]' : ''}

  ${c.desc}${c.more ? `\n  ${DIM(c.more)}` : ''}
${flags.length ? `\n  OPTIONS\n${flags.map(([n, f]) => line(n, f)).join('\n')}\n` : ''}
  OPTIONS COMMUNES
${Object.entries(GLOBAL_FLAGS).map(([n, f]) => line(n, f)).join('\n')}
`;
}

function help() {
  const rows = Object.entries(GROUPS).map(([g, title]) => `  ${title}\n${Object.entries(COMMANDS).filter(([, c]) => c.group === g)
    .map(([n, c]) => `    ${`${n}${c.args ? ` ${c.args}` : ''}`.padEnd(34)} ${c.desc}`).join('\n')}`).join('\n\n');
  return `${BANNER}  v${VERSION}

  freetv <commande> [arguments] [options]

${rows}

  OPTIONS COMMUNES
${Object.entries(GLOBAL_FLAGS).map(([n, f]) => `    ${`--${n}${f.alias ? `, -${f.alias}` : ''}${f.type === 'string' ? ' <valeur>' : ''}`.padEnd(34)} ${f.desc}`).join('\n')}

  VARIABLES D'ENVIRONNEMENT
    FREETV_SERIAL   TV par défaut          FREETV_PORT     port du tableau de bord
    FREETV_ADB      chemin d'adb           FREETV_BACKUPS  dossier des sauvegardes
    NO_COLOR        désactive les couleurs

  Détail d'une commande : freetv help <commande>   (ou freetv <commande> --help)
`;
}

// ── Exécution ──────────────────────────────────────────────────────────────────

let OPTS = {};

function ask(question) {
  if (!process.stdin.isTTY) throw new Error('Confirmation impossible hors d\'un terminal : relance avec --yes.');
  const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
  return new Promise((r) => rl.question(question, (a) => { rl.close(); r(a.trim().toLowerCase()); }));
}
async function confirm(question) {
  if (OPTS.yes) return true;
  return ['o', 'oui', 'y', 'yes'].includes(await ask(`  ${question} (o/N) `));
}

async function serial() {
  const ready = (await adb.devices()).filter((d) => d.state === 'device');
  const wanted = OPTS.serial || process.env.FREETV_SERIAL;
  if (wanted) {
    if (ready.some((d) => d.serial === wanted)) return wanted;
    throw new Error(`TV ${wanted} non connectée. Connectées : ${ready.map((d) => d.serial).join(', ') || 'aucune'}.`);
  }
  if (ready.length === 1) return ready[0].serial;
  if (!ready.length) throw new Error('Aucune TV connectée. Fais : freetv connect <ip>');
  throw new Error(`Plusieurs appareils : ${ready.map((d) => d.serial).join(', ')}. Choisis avec --serial <série>.`);
}

const commands = {
  async ui(args, o) {
    const { start } = require('./server');
    const port = Number(o.port ?? process.env.FREETV_PORT ?? 7878);
    if (!Number.isInteger(port) || port < 0 || port > 65535) throw new UsageError(`Port invalide : ${o.port}`);
    const { openUrl } = await start(port);
    console.log(BANNER);
    console.log(`\n  Tableau de bord : ${INV(` ${openUrl} `)}\n  ${DIM('Lien personnel, accessible uniquement depuis ce PC : ne le partage pas. Ctrl+C pour arrêter.')}\n`);
    if (!o['no-open'] && process.platform === 'win32') execFile('cmd', ['/c', 'start', '', openUrl], { windowsHide: true });
  },
  async find() {
    console.log('  Scan du réseau local…');
    const hosts = await adb.scanLan();
    console.log(hosts.length ? hosts.map((h) => `  > ${h}:5555`).join('\n') : '  Rien trouvé. Vérifie que le débogage réseau est activé sur la TV.');
  },
  async connect([host, port]) {
    const r = await adb.connect(host, port || 5555);
    console.log(`  ${r.ok ? MARK.ok : MARK.warn} ${r.message}`);
    if (r.state === 'unauthorized') console.log('  Accepte « Autoriser le débogage » sur l\'écran de la TV puis relance.');
    if (!r.ok) process.exitCode = 1;
  },
  async pair([host, port, code]) {
    const r = await adb.pair(host, port, code);
    console.log(`  ${r.ok ? MARK.ok : MARK.bad} ${r.message}`);
    if (!r.ok) process.exitCode = 1;
  },
  async status() {
    const i = await device.info(await serial());
    const gb = (kb) => (kb / 1048576).toFixed(1);
    console.log(`
  APPAREIL  ${i.brand} ${i.model} (${i.device})
  ANDROID   ${i.android} · SDK ${i.sdk} · correctif ${i.patch || '?'}
  RAM       ${gb(i.mem.availKb)} / ${gb(i.mem.totalKb)} Go disponibles
  STOCKAGE  ${i.storage ? `${gb(i.storage.freeKb)} / ${gb(i.storage.totalKb)} Go libres` : '?'}
  UPTIME    ${Math.floor(i.uptimeSec / 3600)} h
  PROFIL    ${i.brandKey}${i.isTv ? '' : '  (attention : ne se déclare pas comme une TV)'}`);
  },
  async scan() {
    const s = await debloat.scan(await serial());
    console.log(`\n  Marque détectée : ${s.brandKey} · accueil actuel : ${s.home || '?'}\n`);
    const line = (c) => {
      const st = c.state === 'disabled' ? '[off]' : c.protected ? '[lock]' : '[ on]';
      const seen = c.seen ? DIM(` · ${c.seen.total} modèle(s)${c.seen.brand ? `, ${c.seen.brand} ${s.brandId}` : ''}`) : '';
      console.log(`  ${st} ${c.cat.padEnd(11)} ${c.risk.padEnd(8)} ${c.pkg}  ${DIM(c.label)}${seen}`);
    };
    s.candidates.forEach(line);
    if (s.community.length) {
      console.log(`\n  Listes communautaires (${s.communitySource.name}, ${s.communitySource.models} modèles) — jamais présélectionnées, voir : freetv why <paquet>`);
      s.community.forEach(line);
    }
    if (s.suspects.length) { console.log('\n  À vérifier (nom évocateur, inconnu des listes)'); s.suspects.forEach(line); }
    for (const [id, p] of Object.entries(s.profiles)) console.log(`\n  ${id.padEnd(9)} ${p.pkgs.length} paquet(s) — ${p.desc}`);
  },
  async debloat([profile = 'balanced'], o) {
    const target = await serial();
    const s = await debloat.scan(target);
    // --yes ne suffit pas ici : ce n'est pas une confirmation de routine, l'appareil est inconnu.
    if (!s.validated.ok && !o.force) {
      throw new UsageError(`Appareil non validé : ${s.validated.name}. FREE_TV n'a jamais été essayé sur ce modèle (seul le faux ADB des tests). `
        + 'Fais d\'abord « freetv backup », garde la télécommande à portée, puis relance avec --force. Appareils validés : data/devices.json.');
    }
    const p = s.profiles[profile];
    if (!p) {
      const sg = suggest(profile, Object.keys(s.profiles));
      throw new UsageError(`Profil inconnu : ${profile}.${sg ? ` Tu voulais dire ${sg} ?` : ''} Profils : ${Object.keys(s.profiles).join(', ')}.`);
    }
    if (!p.pkgs.length) return console.log('  Rien à désactiver pour ce profil.');
    console.log(`\n  Profil ${profile.toUpperCase()} — ${p.pkgs.length} paquet(s) :\n${p.pkgs.map((x) => `    ${x}`).join('\n')}\n`);
    if (!(await confirm('Désactiver ?'))) return console.log('  Annulé.');
    const bar = require('./progress').create({ title: `DEBLOAT ${profile.toUpperCase()}`, target, total: p.pkgs.length });
    bar.start();
    const r = await debloat.apply(target, p.pkgs, { onProgress: bar.update, acceptUntested: Boolean(o.force) });
    bar.finish(r.results);
    if (r.warning) console.log(`\n  ${MARK.warn} ${r.warning}`);
    if (r.journal) console.log(`\n  Annulable avec : freetv restore ${r.journal}`);
  },
  async why([pkg], o) {
    if (!adb.PKG_RE.test(pkg)) throw new UsageError(`« ${pkg} » n'est pas un nom de paquet.`);
    let brand = o.brand ? device.brandId(o.brand) : null;
    if (!brand) {
      try {
        const ready = (await adb.devices()).filter((d) => d.state === 'device');
        if (ready.length) brand = (await device.info(await serial())).brandId;
      } catch { /* pas de TV : pas de marque mise en avant */ }
    }
    const w = debloat.why(pkg, brand);
    console.log(`\n  ${pkg}\n`);
    if (w.core) console.log(`  ${MARK.bad} Composant vital : FREE_TV refuse toujours de le désactiver.`);
    if (w.entry) console.log(`  BASE FREE_TV  ${w.entry.label} · ${w.entry.cat} · ${w.entry.risk} · marques : ${w.entry.brands}${w.entry.note ? `\n               ${w.entry.note}` : ''}`);
    else console.log('  BASE FREE_TV  absent (jamais présélectionné)');
    if (w.soft) console.log(`  CONFIRMATION ${w.soft}`);
    if (!w.source) return console.log('\n  Listes communautaires absentes : node tools/import-cleanyourtv.js --fetch');
    const c = w.community;
    if (!c) return console.log(`\n  ${w.source.name} : désactivé sur aucun des ${w.models} modèles.`);
    console.log(`\n  ${w.source.name} : désactivé sur ${c.total} des ${w.models} modèles${brand ? ` (${c.brand} de marque ${brand})` : ''}${c.note ? `\n  « ${c.note} »` : ''}\n`);
    const list = c.models.slice().sort((a, b) => (b.brand === brand) - (a.brand === brand) || a.id.localeCompare(b.id));
    for (const m of (o.all ? list : list.slice(0, 15))) console.log(`    ${m.brand === brand ? '>' : ' '} ${m.id.padEnd(34)} ${DIM(`${m.tv}${m.os ? ` · ${m.os}` : ''}`)}`);
    if (!o.all && list.length > 15) console.log(DIM(`    … et ${list.length - 15} autre(s) : --all`));
    console.log(DIM(`\n  Source : ${w.source.repo}${w.source.commit ? ` @ ${w.source.commit.slice(0, 7)}` : ''} (licence ${w.source.license})`));
  },
  async enable(pkgs) {
    const r = await debloat.enable(await serial(), pkgs);
    for (const x of r.results) console.log(`  ${x.status === 'enabled' ? MARK.ok : MARK.bad} ${x.pkg}`);
  },
  async dns([choice], o) {
    const s = await serial();
    if (!choice) {
      const d = await tweaks.dnsStatus(s);
      return console.log(`  DNS privé : ${d.mode}${d.host ? ` (${d.host})` : ''}`);
    }
    const i = await device.info(s);
    const r = await tweaks.setDns(s, choice, i.sdk, { allowBlocked: Boolean(o.force) });
    console.log(`  ${r.ok ? MARK.ok : MARK.bad} ${r.message}`);
    if (!r.ok) process.exitCode = 1;
  },
  async tweak(ids) {
    const s = await serial();
    const i = await device.info(s);
    const list = await tweaks.status(s, i.sdk);
    if (!ids.length) {
      for (const t of list) console.log(`  ${t.active ? '[x]' : '[ ]'} ${t.id.padEnd(14)} ${t.group.padEnd(9)} ${t.label}${t.supported ? '' : DIM(' (non supporté)')}`);
      return;
    }
    const known = list.map((t) => t.id);
    for (const id of ids) {
      if (!known.includes(id)) { const sg = suggest(id, known); throw new UsageError(`Réglage inconnu : ${id}.${sg ? ` Tu voulais dire ${sg} ?` : ''} Liste : freetv tweak`); }
    }
    const r = await tweaks.apply(s, ids, i.sdk);
    for (const x of r.results) console.log(`  ${x.ok ? MARK.ok : MARK.bad} ${x.label}`);
  },
  async perf() {
    const d = await perf.diagnose(await serial());
    console.log(`\n  RAM libre ${d.mem.freePct}% · stockage libre ${d.storage ? d.storage.freePct : '?'}% · ${d.counts.enabledSystem} paquets système actifs · ${d.counts.third} applis utilisateur\n`);
    for (const a of d.advice) console.log(`  ${MARK[a.level]} ${a.text}`);
    if (d.top) console.log(`\n${DIM(d.top)}`);
  },
  async audit() {
    const a = await security.audit(await serial());
    console.log(`\n  SCORE SÉCURITÉ : ${INV(` ${a.score}/100 `)}\n`);
    for (const c of a.checks) console.log(`  ${MARK[c.status]} ${c.label} — ${c.detail}${c.fix ? `\n         ${DIM(`→ ${c.fix}`)}` : ''}`);
  },
  async apps() {
    for (const a of await apps.list(await serial())) console.log(`  ${a.kind === 'tv' ? '[TV ]' : '[APK]'} ${a.label.padEnd(24)} ${DIM(a.pkg)}`);
  },
  async streaming(args, o) {
    const s = await serial();
    if (o.fix) {
      const r = await streaming.fix(s);
      console.log(r.results.length ? r.results.map((x) => `  ${x.status === 'enabled' ? MARK.ok : MARK.bad} ${x.pkg}`).join('\n') : '  Rien à réactiver.');
    }
    const ST = { ok: MARK.ok, off: MARK.bad, warn: MARK.warn, absent: MARK.info };
    console.log('');
    for (const a of await streaming.status(s)) console.log(`  ${ST[a.state]} ${a.label.padEnd(12)} ${DIM(a.detail)}`);
    console.log('\n  Serveurs (DNS actuel) :');
    for (const h of await streaming.checkHosts(s)) console.log(`  ${h.state === 'ok' ? MARK.ok : h.state === 'blocked' ? MARK.bad : MARK.info} ${h.host} ${DIM(h.state === 'unknown' ? 'pas de réponse au ping (pas forcément bloqué)' : '')}`);
  },
  async backup(words, o) {
    if (o.out && !/\.json$/i.test(o.out)) throw new UsageError('--out doit se terminer par .json');
    const file = await snapshot.create(await serial(), words.join(' '));
    console.log(`  ${MARK.ok} Sauvegarde complète : backups/snapshots/${file}`);
    if (o.out) {
      require('node:fs').copyFileSync(require('node:path').join(snapshot.dir(), file), o.out);
      console.log(`  ${MARK.ok} Copie : ${o.out}`);
    }
    console.log(DIM('  Remise en état : freetv sync ' + file));
  },
  async backups() {
    const l = snapshot.list();
    if (!l.length) return console.log('  Aucune sauvegarde complète. Crée-en une : freetv backup');
    const KIND = { original: 'origine ', cleaned: 'nettoyée', snapshot: 'manuelle' };
    for (const b of l) console.log(`  [${KIND[b.kind]}] ${b.file}  ${DIM(`${b.model || '?'} · ${b.total} paquets dont ${b.disabled} désactivé(s) · ${b.third} appli(s) utilisateur`)}`);
  },
  async check([fileArg], o) {
    const s = await serial();
    const file = fileArg || await snapshot.pick(s, { original: Boolean(o.original) });
    const d = await snapshot.diff(s, snapshot.load(file, { allowPath: true }));
    console.log(`\n  Référence : ${file}`);
    const lines = snapshot.describe(d);
    console.log(lines.length ? lines.map((l) => `  ${l}`).join('\n') : '  Rien à signaler.');
    if (d.firmware.changed) console.log(`\n  ${MARK.warn} Mise à jour système détectée depuis cette sauvegarde : vérifie les lignes « réactiver » ci-dessus.`);
    console.log(`\n  ${d.clean ? `${MARK.ok} La TV correspond à la sauvegarde.` : `${MARK.warn} Différences. Pour les corriger : freetv sync ${file}`}`);
    if (o.report) console.log(DIM(`  Rapport : ${snapshot.report(file, d)}`));
    console.log('');
    if (!d.clean) process.exitCode = 1;
  },
  async sync([fileArg], o) {
    const s = await serial();
    const file = fileArg || await snapshot.pick(s, { original: Boolean(o.original) });
    const snap = snapshot.load(file, { allowPath: true });
    const plan = await snapshot.restore(s, snap, { dryRun: true, force: true });
    const lines = snapshot.describe(plan.before);
    if (plan.before.clean) return console.log(`  ${MARK.ok} Déjà conforme à ${file}.`);
    console.log(`\n  Référence : ${file}\n${lines.map((l) => `  ${l}`).join('\n')}\n`);
    if (!(await confirm('Appliquer ?'))) return console.log('  Annulé.');
    const r = await snapshot.restore(s, snap, { force: Boolean(o.force) });
    for (const l of r.log) console.log(`  ${l.ok ? MARK.ok : MARK.warn} ${l.what} ${DIM(l.detail || '')}`);
    console.log(`\n  ${r.after.clean ? `${MARK.ok} La TV correspond maintenant à la sauvegarde.` : `${MARK.warn} Il reste des différences (paquets protégés ?) : freetv check ${file}`}`);
    console.log(DIM(`  Rapport avant / après : ${snapshot.report(file, r.before, r.after)}\n`));
  },
  async updates(args, o) {
    const s = await serial();
    if (o.allow) {
      const r = await updates.allow(s);
      for (const x of r.results) console.log(`  ${x.status === 'enabled' ? MARK.ok : MARK.bad} ${x.pkg}`);
      return console.log(`  ${r.message}`);
    }
    const u = await updates.status(s);
    console.log('');
    for (const i of u.items) console.log(`  ${i.state === 'enabled' ? MARK.ok : MARK.bad} ${i.label} ${DIM(i.pkg)}`);
    console.log('');
    for (const a of u.advice) console.log(`  ${MARK[a.level]} ${a.text}`);
    if (u.drift) {
      console.log(`\n  Dérive par rapport à ${u.drift.file} : ${u.drift.clean ? 'aucune' : `${u.drift.toDisable.length} paquet(s) remis en route, ${u.drift.toEnable.length} coupé(s), ${u.drift.settings} réglage(s)`}`);
      if (!u.drift.clean) console.log(`  Corriger : freetv sync ${u.drift.file}`);
    }
  },
  async update(args, o) {
    const r = await selfupdate.run({ checkOnly: Boolean(o.check), allowUnsigned: Boolean(o['allow-unsigned']) });
    console.log(`  ${r.ok ? MARK.ok : MARK.bad} ${r.message}`);
    if (!r.ok) process.exitCode = 1;
  },
  async restore([file], o) {
    const list = journal.list();
    if (!file && !o.all) {
      if (!list.length) return console.log('  Aucune sauvegarde.');
      for (const b of list) console.log(`  ${b.restoredAt ? '[annulé]' : '[actif ]'} ${b.file}  ${DIM(`${b.packages.length} paquet(s), ${b.settings.length} réglage(s)`)}`);
      return console.log(DIM('\n  Annuler : freetv restore <fichier>   ou tout : freetv restore --all'));
    }
    const files = o.all ? list.filter((b) => !b.restoredAt).map((b) => b.file) : [file];
    if (!files.length) return console.log('  Rien à annuler.');
    if (o.all && !(await confirm(`Annuler ${files.length} changement(s) ?`))) return console.log('  Annulé.');
    const s = await serial();
    for (const f of files) for (const l of await journal.restore(s, f)) console.log(`  ${l.ok ? MARK.ok : MARK.bad} ${l.what}`);
  },
  async vault([action, ...paths], o) {
    const vault = require('./vault');
    if (action === 'seal') {
      if (!o.out) throw new UsageError('--out <fichier.fvault> est obligatoire.');
      const pass = await vault.readSecret('  Phrase de passe : ');
      if (!process.env.FREETV_VAULT_PASS && pass !== await vault.readSecret('  Encore une fois : ')) throw new Error('Les deux phrases ne correspondent pas.');
      const r = vault.seal(paths, o.out, pass);
      console.log(`  ${MARK.ok} ${r.files} fichier(s) chiffrés dans ${o.out} (${r.bytes} octets).`);
      console.log(DIM('  Garde la phrase de passe ailleurs que sur ce PC : sans elle, le coffre est perdu. Supprime ensuite les copies en clair poussées sur GitHub.'));
    } else if (action === 'open') {
      if (paths.length !== 1) throw new UsageError('Usage : freetv vault open <fichier.fvault> --to <dossier>');
      if (!o.to) throw new UsageError('--to <dossier> est obligatoire (rien n\'est extrait par défaut).');
      const written = vault.open(paths[0], o.to, await vault.readSecret('  Phrase de passe : '), { overwrite: Boolean(o.overwrite) });
      console.log(`  ${MARK.ok} ${written.length} fichier(s) extraits dans ${o.to}.`);
    } else throw new UsageError('Action inconnue. Usage : freetv vault seal|open …');
  },
  async lock() {
    if (!(await confirm('Couper le débogage ADB ? FREE_TV sera déconnecté.'))) return console.log('  Annulé.');
    const r = await security.lock(await serial());
    console.log(`  ${MARK.ok} ${r.message}`);
  },
  async help([name]) {
    if (!name) return console.log(help());
    if (!COMMANDS[name]) {
      const s = suggest(name, Object.keys(COMMANDS));
      throw new UsageError(`Commande inconnue : ${name}.${s ? ` Tu voulais dire « ${s} » ?` : ''}`);
    }
    console.log(usage(name));
  },
  async version() { console.log(VERSION); },
};

async function main(argv = process.argv.slice(2)) {
  try {
    const { cmd, pos, opts } = parseArgs(argv);
    OPTS = opts;
    if (opts['no-color']) COLOR = false;
    if (opts.version) return commands.version();
    if (opts.help) return commands.help(cmd === 'help' ? pos : [cmd]);
    const min = COMMANDS[cmd].min || 0;
    if (pos.length < min) throw new UsageError(`Arguments manquants. Usage : freetv ${cmd} ${COMMANDS[cmd].args}`);
    await commands[cmd](pos, opts);
  } catch (e) {
    console.error(`\n  ${MARK.bad} ${e.message}\n`);
    process.exitCode = e instanceof UsageError ? 2 : 1;
  }
}

module.exports = { main, parseArgs, suggest, COMMANDS, GLOBAL_FLAGS, UsageError };
if (require.main === module) main();
