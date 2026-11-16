'use strict';
// Tableau de bord local. N'écoute que sur 127.0.0.1, exige un jeton aléatoire par session
// et vérifie l'en-tête Host (anti DNS-rebinding) : aucune autre machine ni aucun site web
// ouvert dans ton navigateur ne peut piloter la TV à travers lui.
//
// Le jeton n'est jamais écrit dans la page : il n'existe que dans le lien ouvert au lancement
// (/?t=<jeton>), échangé aussitôt contre un cookie HttpOnly + SameSite=Strict. Un autre programme
// du PC qui ferait un simple GET / ne récupère plus rien. L'API exige en plus l'en-tête X-FreeTV,
// qu'un formulaire venu d'un autre site ne peut pas ajouter.
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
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

const STATE_FILE = path.join(adb.ROOT, '.freetv-state.json');
const state = { serial: null, sdk: 99 };

function loadLast() {
  try { return JSON.parse(fs.readFileSync(STATE_FILE, 'utf8')); } catch { return {}; }
}
function saveLast(data) {
  try { fs.writeFileSync(STATE_FILE, JSON.stringify(data)); } catch { /* sans importance */ }
}

async function target() {
  const list = await adb.devices();
  let dev = list.find((d) => d.serial === state.serial && d.state === 'device');
  if (!dev) {
    const ready = list.filter((d) => d.state === 'device');
    if (ready.length === 1) { dev = ready[0]; state.serial = dev.serial; }
  }
  if (!dev) {
    const un = list.find((d) => d.state === 'unauthorized');
    throw new Error(un ? 'La TV attend ton accord : accepte « Autoriser le débogage » sur son écran (coche « Toujours autoriser »).' : 'Aucune TV connectée. Va dans DEVICE.');
  }
  return dev.serial;
}

async function select(serial) {
  state.serial = serial;
  try { state.sdk = (await device.info(serial)).sdk || 99; } catch { state.sdk = 99; }
}

const routes = {
  'GET /api/state': async () => {
    const adbPath = adb.findAdb();
    const list = adbPath ? await adb.devices() : [];
    if (state.serial && !list.some((d) => d.serial === state.serial && d.state === 'device')) state.serial = null;
    if (!state.serial) {
      const ready = list.filter((d) => d.state === 'device');
      if (ready.length === 1) await select(ready[0].serial);
    }
    return { adb: !!adbPath, devices: list, serial: state.serial, lastHost: loadLast().host || '' };
  },
  'POST /api/find': async () => ({ hosts: await adb.scanLan() }),
  'POST /api/connect': async (b) => {
    const r = await adb.connect(b.host, b.port || 5555);
    if (r.ok) { await select(r.target); saveLast({ host: b.host, port: b.port || 5555 }); }
    return r;
  },
  'POST /api/pair': async (b) => adb.pair(b.host, b.port, b.code),
  'POST /api/select': async (b) => { await select(adb.checkSerial(b.serial)); return { serial: state.serial }; },
  'POST /api/disconnect': async () => { const s = await target(); state.serial = null; return { message: await adb.disconnect(s) }; },

  'GET /api/device': async () => { const i = await device.info(await target()); delete i.props; return i; },

  'GET /api/debloat': async () => debloat.scan(await target()),
  'POST /api/debloat/apply': async (b) => debloat.apply(await target(), Array.isArray(b.pkgs) ? b.pkgs : [], { confirm: Array.isArray(b.confirm) ? b.confirm : [], acceptUntested: b.acceptUntested === true }),
  'POST /api/debloat/enable': async (b) => debloat.enable(await target(), Array.isArray(b.pkgs) ? b.pkgs : []),

  'GET /api/tweaks': async () => {
    const s = await target();
    return { tweaks: await tweaks.status(s, state.sdk), dns: await tweaks.dnsStatus(s), manual: tweaks.MANUAL, sdk: state.sdk };
  },
  'POST /api/tweaks/apply': async (b) => tweaks.apply(await target(), Array.isArray(b.ids) ? b.ids.map(String) : [], state.sdk),
  'POST /api/dns': async (b) => tweaks.setDns(await target(), String(b.choice || ''), state.sdk, { allowBlocked: b.allowBlocked === true }),
  'POST /api/action': async (b) => tweaks.action(await target(), String(b.id || '')),

  'GET /api/perf': async () => perf.diagnose(await target()),
  'GET /api/security': async () => security.audit(await target()),
  'POST /api/security/lock': async () => { const r = await security.lock(await target()); state.serial = null; return r; },

  'GET /api/apps': async () => { const s = await target(); return { apps: await apps.list(s), launcher: await apps.launcherStatus(s) }; },
  'POST /api/apps/launch': async (b) => apps.launch(await target(), b.pkg),
  'POST /api/apps/stop': async (b) => apps.stop(await target(), b.pkg),
  'POST /api/apps/uninstall': async (b) => apps.uninstall(await target(), b.pkg),
  'POST /api/apps/install': async (b) => apps.install(await target(), b.file),
  'POST /api/launcher/install': async () => apps.installLauncher(await target()),

  'POST /api/remote/key': async (b) => apps.key(await target(), String(b.key || '')),
  'POST /api/remote/text': async (b) => apps.text(await target(), b.text),

  'GET /api/snapshots': async () => ({ snapshots: snapshot.list() }),
  // Dérive depuis la sauvegarde de référence (un constructeur peut réactiver ses applis au redémarrage).
  'GET /api/drift': async () => {
    const s = await target();
    let file;
    try { file = await snapshot.pick(s); } catch { return { file: null, clean: true, lines: [] }; }
    const d = await snapshot.diff(s, snapshot.load(file));
    return { file, clean: d.clean, lines: snapshot.describe(d), firmware: !!(d.firmware && d.firmware.changed) };
  },
  'POST /api/snapshots/create': async (b) => ({ file: await snapshot.create(await target(), String(b.label || '')) }),
  'POST /api/snapshots/check': async (b) => snapshot.diff(await target(), snapshot.load(String(b.file || ''))),
  'POST /api/snapshots/sync': async (b) => snapshot.restore(await target(), snapshot.load(String(b.file || '')), { force: b.force === true }),
  'GET /api/updates': async () => updates.status(await target()),
  'POST /api/updates/allow': async () => updates.allow(await target()),
  'GET /api/streaming': async () => ({ apps: await streaming.status(await target()), hosts: streaming.hostList() }),
  'POST /api/streaming/hosts': async () => ({ hosts: await streaming.checkHosts(await target()) }),
  'POST /api/streaming/fix': async () => streaming.fix(await target()),

  'GET /api/backups': async () => ({ backups: journal.list() }),
  'POST /api/backups/restore': async (b) => ({ log: await journal.restore(await target(), String(b.file || '')) }),
};

function readBody(req) {
  return new Promise((resolve, reject) => {
    let size = 0; const chunks = [];
    req.on('data', (c) => { size += c.length; if (size > 1e6) { reject(new Error('Requête trop grosse.')); req.destroy(); } else chunks.push(c); });
    req.on('end', () => {
      if (!chunks.length) return resolve({});
      try { const v = JSON.parse(Buffer.concat(chunks).toString('utf8')); resolve(v && typeof v === 'object' ? v : {}); }
      catch { reject(new Error('JSON invalide.')); }
    });
    req.on('error', reject);
  });
}

function cookieValue(header, name) {
  for (const part of String(header || '').split(';')) {
    const i = part.indexOf('=');
    if (i > 0 && part.slice(0, i).trim() === name) return part.slice(i + 1).trim();
  }
  return '';
}

function start(port = 7878) {
  const token = crypto.randomBytes(24).toString('hex');
  const same = (given) => {
    const g = String(given || '');
    return g.length === token.length && crypto.timingSafeEqual(Buffer.from(g), Buffer.from(token));
  };
  const send = (res, code, body, type = 'application/json; charset=utf-8', extra = {}) => {
    res.writeHead(code, {
      'Content-Type': type, 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff',
      'X-Frame-Options': 'DENY', 'Referrer-Policy': 'no-referrer',
      'Content-Security-Policy': "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self'; img-src 'self' blob: data:; connect-src 'self'; frame-ancestors 'none'; form-action 'none'; base-uri 'none'",
      ...extra,
    });
    res.end(Buffer.isBuffer(body) || typeof body === 'string' ? body : JSON.stringify(body));
  };

  const server = http.createServer(async (req, res) => {
    const actualPort = server.address().port;
    const hostOk = [`127.0.0.1:${actualPort}`, `localhost:${actualPort}`].includes(req.headers.host);
    if (!hostOk) return send(res, 403, { ok: false, error: 'Hôte refusé.' });
    const url = new URL(req.url, 'http://127.0.0.1');
    const cookieName = `freetv_${actualPort}`; // un cookie par port : la démo (7879) ne se mélange pas au vrai (7878)
    const cookieOk = same(cookieValue(req.headers.cookie, cookieName));

    if (req.method === 'GET' && url.pathname === '/') {
      if (url.searchParams.has('t')) {
        if (!same(url.searchParams.get('t'))) return send(res, 401, 'Lien périmé : utilise celui affiché par « freetv ui ».', 'text/plain; charset=utf-8');
        // Échange le jeton contre le cookie, puis le retire de la barre d'adresse et de l'historique.
        return send(res, 303, '', 'text/plain; charset=utf-8', {
          'Set-Cookie': `${cookieName}=${token}; HttpOnly; SameSite=Strict; Path=/`,
          Location: '/',
        });
      }
      if (!cookieOk) return send(res, 401, 'Session absente : ouvre le lien affiché dans le terminal par « freetv ui ».', 'text/plain; charset=utf-8');
      const html = fs.readFileSync(path.join(adb.ROOT, 'ui', 'index.html'), 'utf8');
      return send(res, 200, html, 'text/html; charset=utf-8');
    }
    // Script de la page : même session que la page (la CSP interdit tout script en ligne).
    if (req.method === 'GET' && url.pathname === '/app.js') {
      if (!cookieOk) return send(res, 401, '// session absente', 'text/javascript; charset=utf-8');
      return send(res, 200, fs.readFileSync(path.join(adb.ROOT, 'ui', 'app.js'), 'utf8'), 'text/javascript; charset=utf-8');
    }
    if (!url.pathname.startsWith('/api/')) return send(res, 404, { ok: false, error: 'Introuvable.' });
    // Scripts : en-tête X-FreeTV-Token. Navigateur : cookie + en-tête X-FreeTV (anti-CSRF).
    const valid = same(req.headers['x-freetv-token']) || (cookieOk && req.headers['x-freetv'] === '1');
    if (!valid) return send(res, 401, { ok: false, error: 'Jeton invalide.' });

    try {
      if (req.method === 'GET' && url.pathname === '/api/screenshot') {
        return send(res, 200, await apps.screenshot(await target()), 'image/png');
      }
      const handler = routes[`${req.method} ${url.pathname}`];
      if (!handler) return send(res, 404, { ok: false, error: 'Route inconnue.' });
      const body = req.method === 'POST' ? await readBody(req) : {};
      return send(res, 200, { ok: true, data: await handler(body) });
    } catch (e) {
      return send(res, e instanceof adb.AdbError ? 400 : 500, { ok: false, error: e.message || String(e) });
    }
  });

  return new Promise((resolve, reject) => {
    server.once('error', reject);
    server.listen(port, '127.0.0.1', () => {
      const url = `http://127.0.0.1:${server.address().port}/`;
      resolve({ server, token, url, openUrl: `${url}?t=${token}` });
    });
  });
}

module.exports = { start };
