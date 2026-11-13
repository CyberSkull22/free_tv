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

const INV = (s) => `\x1b[7m${s}\x1b[0m`;
const DIM = (s) => `\x1b[2m${s}\x1b[0m`;
const BANNER = `
  ┌──────────────────────────────────────────┐
  │ █▀▀ █▀█ █▀▀ █▀▀   ▀█▀ █ █                │
  │ █▀  █▀▄ ██▄ ██▄ ▄  █  ▀▄▀   android tv   │
  │ debloat · privacy · perf · security      │
  └──────────────────────────────────────────┘`;

const HELP = `${BANNER}

  freetv                      ouvre le tableau de bord (défaut)
  freetv find                 cherche les TV sur le réseau (port 5555)
  freetv connect <ip> [port]  se connecte à la TV
  freetv pair <ip> <port> <code>   appairage « débogage sans fil » (Google TV)
  freetv status               infos appareil
  freetv scan                 liste ce qui peut être désactivé
  freetv debloat [light|balanced|max] [--yes]
  freetv enable <paquet...>   réactive des paquets
  freetv dns <adguard|mullvad|off|hôte> [--force]
  freetv tweak [id...]        sans id : liste ; avec : applique
  freetv perf                 diagnostic de lenteur
  freetv audit                audit de sécurité
  freetv apps                 liste les applis lançables
  freetv streaming [--fix]    Netflix, Deezer, Spotify… : installées, actives, serveurs joignables
  freetv backup [nom] [--out fichier.json]   sauvegarde complète de la TV (paquets, accueil, réglages)
  freetv backups              liste les sauvegardes complètes
  freetv check [fichier|--original] [--report] compare la TV à une sauvegarde (code 1 = différences ;
                                             --report écrit un rapport daté dans backups/reports/)
  freetv sync [fichier|--original] [--yes] [--force]   remet la TV dans l'état d'une sauvegarde
  freetv updates [--allow]    mises à jour possibles ? --allow réactive les services coupés
  freetv update [--check]     met à jour FREE_TV lui-même (git pull)
  freetv restore [fichier|--all]   annule des changements (journal)
  freetv lock                 coupe le débogage ADB (fin de session)
`;

const MARK = { ok: '[ OK ]', warn: '[WARN]', bad: '[FAIL]', info: '[INFO]' };

function ask(question) {
  const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
  return new Promise((r) => rl.question(question, (a) => { rl.close(); r(a.trim().toLowerCase()); }));
}

async function serial() {
  const ready = (await adb.devices()).filter((d) => d.state === 'device');
  if (ready.length === 1) return ready[0].serial;
  if (!ready.length) throw new Error('Aucune TV connectée. Fais : freetv connect <ip>');
  if (process.env.FREETV_SERIAL) return process.env.FREETV_SERIAL;
  throw new Error(`Plusieurs appareils : ${ready.map((d) => d.serial).join(', ')}. Choisis avec FREETV_SERIAL.`);
}

const commands = {
  async ui(args) {
    const { start } = require('./server');
    const { url } = await start(Number(process.env.FREETV_PORT) || 7878);
    console.log(BANNER);
    console.log(`\n  Tableau de bord : ${INV(` ${url} `)}\n  ${DIM('Accessible uniquement depuis ce PC. Ctrl+C pour arrêter.')}\n`);
    if (!args.includes('--no-open') && process.platform === 'win32') execFile('cmd', ['/c', 'start', '', url], { windowsHide: true });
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
  },
  async pair([host, port, code]) {
    const r = await adb.pair(host, port, code);
    console.log(`  ${r.ok ? MARK.ok : MARK.bad} ${r.message}`);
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
    for (const c of [...s.candidates, ...s.suspects]) {
      const st = c.state === 'disabled' ? '[off]' : c.protected ? '[lock]' : '[ on]';
      console.log(`  ${st} ${c.cat.padEnd(11)} ${c.risk.padEnd(8)} ${c.pkg}  ${DIM(c.label)}`);
    }
    for (const [id, p] of Object.entries(s.profiles)) console.log(`\n  ${id.padEnd(9)} ${p.pkgs.length} paquet(s) — ${p.desc}`);
  },
  async debloat(args) {
    const profile = args.find((a) => !a.startsWith('-')) || 'balanced';
    const s = await debloat.scan(await serial());
    const p = s.profiles[profile];
    if (!p) throw new Error('Profil inconnu : light, balanced ou max.');
    if (!p.pkgs.length) return console.log('  Rien à désactiver pour ce profil.');
    console.log(`\n  Profil ${profile.toUpperCase()} — ${p.pkgs.length} paquet(s) :\n${p.pkgs.map((x) => `    ${x}`).join('\n')}\n`);
    if (!args.includes('--yes') && (await ask('  Désactiver ? (o/N) ')) !== 'o') return console.log('  Annulé.');
    const target = await serial();
    const bar = require('./progress').create({ title: `DEBLOAT ${profile.toUpperCase()}`, target, total: p.pkgs.length });
    bar.start();
    const r = await debloat.apply(target, p.pkgs, { onProgress: bar.update });
    bar.finish(r.results);
    if (r.journal) console.log(`\n  Annulable avec : freetv restore ${r.journal}`);
  },
  async enable(args) {
    const r = await debloat.enable(await serial(), args);
    for (const x of r.results) console.log(`  ${x.status === 'enabled' ? MARK.ok : MARK.bad} ${x.pkg}`);
  },
  async dns(args) {
    const choice = args.find((a) => !a.startsWith('--'));
    const s = await serial();
    if (!choice) {
      const d = await tweaks.dnsStatus(s);
      return console.log(`  DNS privé : ${d.mode}${d.host ? ` (${d.host})` : ''}`);
    }
    const i = await device.info(s);
    const r = await tweaks.setDns(s, choice, i.sdk, { allowBlocked: args.includes('--force') });
    console.log(`  ${r.ok ? MARK.ok : MARK.bad} ${r.message}`);
  },
  async tweak(ids) {
    const s = await serial();
    const i = await device.info(s);
    if (!ids.length) {
      for (const t of await tweaks.status(s, i.sdk)) console.log(`  ${t.active ? '[x]' : '[ ]'} ${t.id.padEnd(14)} ${t.group.padEnd(9)} ${t.label}${t.supported ? '' : DIM(' (non supporté)')}`);
      return;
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
  async streaming(args) {
    const s = await serial();
    if (args.includes('--fix')) {
      const r = await streaming.fix(s);
      console.log(r.results.length ? r.results.map((x) => `  ${x.status === 'enabled' ? MARK.ok : MARK.bad} ${x.pkg}`).join('\n') : '  Rien à réactiver.');
    }
    const ST = { ok: MARK.ok, off: MARK.bad, warn: MARK.warn, absent: MARK.info };
    console.log('');
    for (const a of await streaming.status(s)) console.log(`  ${ST[a.state]} ${a.label.padEnd(12)} ${DIM(a.detail)}`);
    console.log('\n  Serveurs (DNS actuel) :');
    for (const h of await streaming.checkHosts(s)) console.log(`  ${h.state === 'ok' ? MARK.ok : h.state === 'blocked' ? MARK.bad : MARK.info} ${h.host} ${DIM(h.state === 'unknown' ? 'pas de réponse au ping (pas forcément bloqué)' : '')}`);
  },
  async backup(args) {
    const s = await serial();
    const iOut = args.indexOf('--out');
    const out = iOut >= 0 ? args[iOut + 1] : null;
    const label = args.filter((a, i) => !a.startsWith('--') && i !== iOut + 1).join(' ');
    const file = await snapshot.create(s, label);
    console.log(`  ${MARK.ok} Sauvegarde complète : backups/snapshots/${file}`);
    if (out) {
      if (!/\.json$/i.test(out)) throw new Error('--out doit se terminer par .json');
      require('node:fs').copyFileSync(require('node:path').join(snapshot.dir(), file), out);
      console.log(`  ${MARK.ok} Copie : ${out}`);
    }
    console.log(DIM('  Remise en état : freetv sync ' + file));
  },
  async backups() {
    const l = snapshot.list();
    if (!l.length) return console.log('  Aucune sauvegarde complète. Crée-en une : freetv backup');
    const KIND = { original: 'origine ', cleaned: 'nettoyée', snapshot: 'manuelle' };
    for (const b of l) console.log(`  [${KIND[b.kind]}] ${b.file}  ${DIM(`${b.model || '?'} · ${b.total} paquets dont ${b.disabled} désactivé(s) · ${b.third} appli(s) utilisateur`)}`);
  },
  async check(args) {
    const s = await serial();
    const file = args.find((a) => !a.startsWith('--')) || snapshot.pick(s, { original: args.includes('--original') });
    const d = await snapshot.diff(s, snapshot.load(file, { allowPath: true }));
    console.log(`\n  Référence : ${file}`);
    const lines = snapshot.describe(d);
    console.log(lines.length ? lines.map((l) => `  ${l}`).join('\n') : '  Rien à signaler.');
    if (d.firmware.changed) console.log(`\n  ${MARK.warn} Mise à jour système détectée depuis cette sauvegarde : vérifie les lignes « réactiver » ci-dessus.`);
    console.log(`\n  ${d.clean ? `${MARK.ok} La TV correspond à la sauvegarde.` : `${MARK.warn} Différences. Pour les corriger : freetv sync ${file}`}`);
    if (args.includes('--report')) console.log(DIM(`  Rapport : ${snapshot.report(file, d)}`));
    console.log('');
    if (!d.clean) process.exitCode = 1;
  },
  async sync(args) {
    const s = await serial();
    const file = args.find((a) => !a.startsWith('--')) || snapshot.pick(s, { original: args.includes('--original') });
    const snap = snapshot.load(file, { allowPath: true });
    const force = args.includes('--force');
    const plan = await snapshot.restore(s, snap, { dryRun: true, force: true });
    const lines = snapshot.describe(plan.before);
    if (plan.before.clean) return console.log(`  ${MARK.ok} Déjà conforme à ${file}.`);
    console.log(`\n  Référence : ${file}\n${lines.map((l) => `  ${l}`).join('\n')}\n`);
    if (!args.includes('--yes') && (await ask('  Appliquer ? (o/N) ')) !== 'o') return console.log('  Annulé.');
    const r = await snapshot.restore(s, snap, { force });
    for (const l of r.log) console.log(`  ${l.ok ? MARK.ok : MARK.warn} ${l.what} ${DIM(l.detail || '')}`);
    console.log(`\n  ${r.after.clean ? `${MARK.ok} La TV correspond maintenant à la sauvegarde.` : `${MARK.warn} Il reste des différences (paquets protégés ?) : freetv check ${file}`}`);
    console.log(DIM(`  Rapport avant / après : ${snapshot.report(file, r.before, r.after)}\n`));
  },
  async updates(args) {
    const s = await serial();
    if (args.includes('--allow')) {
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
  async update(args) {
    const r = await selfupdate.run({ checkOnly: args.includes('--check') });
    console.log(`  ${r.ok ? MARK.ok : MARK.bad} ${r.message}`);
  },
  async restore([file]) {
    const list = journal.list();
    if (!file) {
      if (!list.length) return console.log('  Aucune sauvegarde.');
      for (const b of list) console.log(`  ${b.restoredAt ? '[annulé]' : '[actif ]'} ${b.file}  ${DIM(`${b.packages.length} paquet(s), ${b.settings.length} réglage(s)`)}`);
      return;
    }
    const files = file === '--all' ? list.filter((b) => !b.restoredAt).map((b) => b.file) : [file];
    const s = await serial();
    for (const f of files) for (const l of await journal.restore(s, f)) console.log(`  ${l.ok ? MARK.ok : MARK.bad} ${l.what}`);
  },
  async lock() {
    const r = await security.lock(await serial());
    console.log(`  ${MARK.ok} ${r.message}`);
  },
  async help() { console.log(HELP); },
};

async function main() {
  const [cmd = 'ui', ...args] = process.argv.slice(2);
  const fn = commands[cmd === '--help' || cmd === '-h' ? 'help' : cmd];
  if (!fn) { console.log(HELP); process.exitCode = 1; return; }
  try { await fn(args); } catch (e) { console.error(`\n  ${MARK.bad} ${e.message}\n`); process.exitCode = 1; }
}

main();
