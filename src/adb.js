'use strict';
// Couche basse : trouve le binaire adb, exécute les commandes sans jamais passer
// par un shell local (execFile + tableau d'arguments), valide tout ce qui part vers la TV.
const { execFile } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const net = require('node:net');
const crypto = require('node:crypto');

const ROOT = path.resolve(__dirname, '..');
const PKG_RE = /^[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$/;
const HOST_RE = /^(?=.{1,253}$)[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?(\.[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*$/;
const SERIAL_RE = /^[A-Za-z0-9._:\-]{1,128}$/;

class AdbError extends Error {}

/**
 * Binaire adb à utiliser, dans cet ordre :
 *   1. FREETV_ADB : choix explicite de l'utilisateur (ou faux adb des tests) ;
 *   2. vendor\ : installé par setup.ps1, signature Google vérifiée ;
 *   3. le PATH, seulement si FREETV_ADB_FROM_PATH=1. Sinon un « adb.exe » déposé par un autre
 *      programme dans un dossier du PATH serait lancé à chaque action sans aucun contrôle.
 */
function findAdb() {
  const exe = process.platform === 'win32' ? 'adb.exe' : 'adb';
  const cands = [
    process.env.FREETV_ADB,
    path.join(ROOT, 'vendor', 'platform-tools', exe),
    path.join(ROOT, 'vendor', 'android-sdk', 'platform-tools', exe),
  ];
  if (process.env.FREETV_ADB_FROM_PATH === '1') {
    for (const dir of (process.env.PATH || '').split(path.delimiter)) {
      if (dir && path.isAbsolute(dir)) cands.push(path.join(dir, exe));
    }
  }
  for (const c of cands) {
    try { if (c && path.isAbsolute(c) && fs.statSync(c).isFile()) return c; } catch { /* suivant */ }
  }
  return null;
}

function exec(args, opts = {}) {
  const adb = findAdb();
  if (!adb) throw new AdbError('ADB introuvable. Lance d\'abord setup.ps1 (installe les platform-tools officiels et vérifie leur signature). Pour prendre l\'adb du PATH : FREETV_ADB_FROM_PATH=1.');
  if (adb.endsWith('.js')) {
    // Faux adb des tests : chargé dans ce processus (un processus Node par commande rendait
    // les tests très lents). Même résultat que s'il était lancé comme programme.
    return new Promise((resolve) => setImmediate(() => {
      try {
        const r = require(adb).run(args.map(String));
        const out = opts.binary ? Buffer.from(r.out) : String(r.out);
        resolve({ code: r.code, out, err: '', timedOut: false });
      } catch (e) {
        resolve({ code: 1, out: opts.binary ? Buffer.alloc(0) : '', err: String(e && e.message), timedOut: false });
      }
    }));
  }
  return new Promise((resolve) => {
    execFile(adb, args, {
      timeout: opts.timeout || 20000,
      maxBuffer: 64 * 1024 * 1024,
      windowsHide: true,
      encoding: opts.binary ? 'buffer' : 'utf8',
    }, (err, stdout, stderr) => {
      resolve({
        code: err ? (typeof err.code === 'number' ? err.code : 1) : 0,
        out: opts.binary ? stdout : String(stdout).replace(/\r\n/g, '\n'),
        err: String(stderr || '').replace(/\r\n/g, '\n'),
        timedOut: !!(err && err.killed),
      });
    });
  });
}

function checkSerial(serial) {
  if (!SERIAL_RE.test(String(serial || ''))) throw new AdbError('Identifiant d\'appareil invalide.');
  return serial;
}

/** Exécute une commande dans le shell de la TV. Renvoie { code, out, err }. */
function shell(serial, cmd, opts) {
  return exec(['-s', checkSerial(serial), 'shell', cmd], opts);
}

/** Variante courte : sortie texte, sans espaces de fin. */
async function sh(serial, cmd, opts) {
  const r = await shell(serial, cmd, opts);
  return (r.out + (r.code !== 0 && !r.out ? r.err : '')).trim();
}

/**
 * Plusieurs commandes (déjà validées) en un seul aller-retour adb, par paquets de `chunk`.
 * Renvoie la sortie de chacune, dans l'ordre. En Wi-Fi, chaque appel adb coûte 100 à 300 ms :
 * 17 paquets à désactiver passaient par 34 appels, contre 1 ou 2 maintenant.
 * Les sorties sont séparées par une marque aléatoire, impossible à produire par une commande.
 */
async function shBatch(serial, cmds, { chunk = 25, timeout } = {}) {
  const outs = [];
  for (let i = 0; i < cmds.length; i += chunk) {
    const part = cmds.slice(i, i + chunk);
    const mark = `__FREETV_${crypto.randomBytes(8).toString('hex')}__`;
    const r = await shell(serial, part.map((c) => `${c} 2>&1; echo ${mark}`).join('; '), { timeout: timeout || 20000 + 3000 * part.length });
    const pieces = r.out.split(`${mark}\n`);
    for (let j = 0; j < part.length; j++) outs.push((pieces[j] || '').trim());
  }
  return outs;
}

/** Guillemets simples pour le shell distant. */
function q(s) {
  return `'${String(s).replace(/'/g, `'\\''`)}'`;
}

function checkPkg(pkg) {
  if (!PKG_RE.test(String(pkg || ''))) throw new AdbError(`Nom de paquet invalide : ${String(pkg).slice(0, 80)}`);
  return pkg;
}

async function devices() {
  const r = await exec(['devices', '-l']);
  const list = [];
  for (const line of r.out.split('\n').slice(1)) {
    const m = line.trim().match(/^(\S+)\s+(device|unauthorized|offline|authorizing|connecting)\b(.*)$/);
    if (!m) continue;
    const extra = {};
    for (const kv of m[3].trim().split(/\s+/)) {
      const i = kv.indexOf(':');
      if (i > 0) extra[kv.slice(0, i)] = kv.slice(i + 1);
    }
    list.push({ serial: m[1], state: m[2], model: extra.model || '', product: extra.product || '' });
  }
  return list;
}

function checkEndpoint(host, port) {
  if (!HOST_RE.test(String(host || ''))) throw new AdbError('Adresse IP / nom d\'hôte invalide.');
  const p = Number(port);
  if (!Number.isInteger(p) || p < 1 || p > 65535) throw new AdbError('Port invalide.');
  return `${host}:${p}`;
}

async function connect(host, port = 5555) {
  const target = checkEndpoint(host, port);
  const r = await exec(['connect', target], { timeout: 15000 });
  const txt = (r.out + r.err).trim();
  const list = await devices();
  const dev = list.find((d) => d.serial === target);
  return { target, ok: !!dev && dev.state === 'device', state: dev ? dev.state : 'absent', message: txt };
}

async function pair(host, port, code) {
  const target = checkEndpoint(host, port);
  if (!/^\d{6}$/.test(String(code || ''))) throw new AdbError('Le code d\'appairage fait 6 chiffres.');
  const r = await exec(['pair', target, String(code)], { timeout: 20000 });
  const txt = (r.out + r.err).trim();
  return { ok: /success/i.test(txt), message: txt };
}

async function disconnect(serial) {
  const r = await exec(['disconnect', checkSerial(serial)]);
  return (r.out + r.err).trim();
}

/** Cherche sur le réseau local (/24) les appareils qui écoutent sur le port ADB 5555. */
async function scanLan(port = 5555, timeoutMs = 450) {
  const bases = new Set();
  for (const addrs of Object.values(os.networkInterfaces())) {
    for (const a of addrs || []) {
      if (a.family === 'IPv4' && !a.internal && a.netmask === '255.255.255.0') {
        bases.add(a.address.split('.').slice(0, 3).join('.'));
      }
    }
  }
  const probe = (ip) => new Promise((resolve) => {
    const s = net.connect({ host: ip, port });
    const done = (ok) => { s.destroy(); resolve(ok ? ip : null); };
    s.setTimeout(timeoutMs, () => done(false));
    s.once('connect', () => done(true));
    s.once('error', () => done(false));
  });
  const jobs = [];
  for (const b of bases) for (let i = 1; i < 255; i++) jobs.push(probe(`${b}.${i}`));
  return (await Promise.all(jobs)).filter(Boolean);
}

module.exports = {
  ROOT, PKG_RE, HOST_RE, AdbError,
  findAdb, exec, shell, sh, shBatch, q, checkPkg, checkSerial,
  devices, connect, pair, disconnect, scanLan,
};
