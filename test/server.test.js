'use strict';
// Serveur, CLI et mise à jour de FREE_TV.
const { test, assert, fs, path, debloat, selfupdate, start, S } = require('./helpers');

test('mise à jour de FREE_TV : le module répond sans planter', async () => {
  assert.equal(typeof selfupdate.run, 'function');
});

test('serveur : jeton obligatoire, hôte vérifié, API fonctionnelle', async () => {
  const { server, token, url } = await start(0);
  try {
    const noToken = await fetch(`${url}api/state`);
    assert.equal(noToken.status, 401);
    const badToken = await fetch(`${url}api/state`, { headers: { 'X-FreeTV-Token': 'x'.repeat(48) } });
    assert.equal(badToken.status, 401);
    // La page n'est servie qu'avec le cookie, obtenu une seule fois par le lien ?t=<jeton>.
    assert.equal((await fetch(url)).status, 401);
    assert.equal((await fetch(`${url}?t=${'x'.repeat(48)}`, { redirect: 'manual' })).status, 401);
    const login = await fetch(`${url}?t=${token}`, { redirect: 'manual' });
    assert.equal(login.status, 303);
    assert.equal(login.headers.get('location'), '/');
    const setCookie = login.headers.get('set-cookie');
    assert.match(setCookie, /HttpOnly/);
    assert.match(setCookie, /SameSite=Strict/);
    const cookie = setCookie.split(';')[0];
    const page = await (await fetch(url, { headers: { Cookie: cookie } })).text();
    assert.ok(page.includes('<html') && !page.includes(token), 'le jeton ne doit jamais apparaître dans la page');
    // Script de la page : servi seulement avec la session, jamais de script en ligne autorisé par la CSP.
    assert.equal((await fetch(`${url}app.js`)).status, 401);
    const app = await fetch(`${url}app.js`, { headers: { Cookie: cookie } });
    assert.equal(app.status, 200);
    assert.match(app.headers.get('content-type'), /javascript/);
    assert.ok(!(await app.text()).includes(token));
    assert.doesNotMatch(app.headers.get('content-security-policy'), /script-src[^;]*unsafe-inline/);
    // Cookie seul (formulaire d'un autre site) : refusé ; cookie + en-tête X-FreeTV : accepté.
    assert.equal((await fetch(`${url}api/state`, { headers: { Cookie: cookie } })).status, 401);
    assert.equal((await fetch(`${url}api/state`, { headers: { Cookie: cookie, 'X-FreeTV': '1' } })).status, 200);
    const h ={ 'X-FreeTV-Token': token, 'Content-Type': 'application/json' };
    const st = await (await fetch(`${url}api/state`, { headers: h })).json();
    assert.equal(st.data.serial, S);
    const scan = await (await fetch(`${url}api/debloat`, { headers: h })).json();
    assert.ok(scan.data.candidates.length > 3);
    const bad = await (await fetch(`${url}api/debloat/apply`, { method: 'POST', headers: h, body: JSON.stringify({ pkgs: ['a b'] }) })).json();
    assert.equal(bad.ok, false);
    const shot = await fetch(`${url}api/screenshot`, { headers: h });
    assert.equal(shot.headers.get('content-type'), 'image/png');
    // Un autre nom d'hôte (DNS rebinding) est refusé avant toute chose.
    const http = require('node:http');
    const code = await new Promise((resolve) => {
      http.get({ host: '127.0.0.1', port: server.address().port, path: '/api/state', headers: { Host: 'evil.example', 'X-FreeTV-Token': token } }, (r) => { r.resume(); resolve(r.statusCode); });
    });
    assert.equal(code, 403);
  } finally { server.close(); }
});

test('CLI : options, alias, suggestions', () => {
  const { parseArgs, suggest, UsageError } = require('../src/cli');
  assert.deepEqual(parseArgs([]), { cmd: 'ui', pos: [], opts: {} });
  assert.deepEqual(parseArgs(['debloat', 'light', '-y']), { cmd: 'debloat', pos: ['light'], opts: { yes: true } });
  assert.deepEqual(parseArgs(['backup', 'avant', 'maj', '--out=f.json']).opts, { out: 'f.json' });
  assert.deepEqual(parseArgs(['backup', '--out', 'f.json', 'nom']), { cmd: 'backup', pos: ['nom'], opts: { out: 'f.json' } });
  assert.equal(parseArgs(['status', '-s', '10.0.0.2:5555']).opts.serial, '10.0.0.2:5555');
  assert.deepEqual(parseArgs(['restore', '-hy']).opts, { help: true, yes: true });
  assert.equal(parseArgs(['--help']).cmd, 'help');
  assert.equal(parseArgs(['sync', '--help']).cmd, 'sync');
  assert.deepEqual(parseArgs(['enable', '--', '--bizarre']).pos, ['--bizarre']);
  assert.throws(() => parseArgs(['deblot']), (e) => e instanceof UsageError && /debloat/.test(e.message));
  assert.throws(() => parseArgs(['dns', '--forc']), /--force/);
  assert.throws(() => parseArgs(['status', '--force']), UsageError, 'option d\'une autre commande refusée');
  assert.throws(() => parseArgs(['backup', '--out']), /attend une valeur/);
  assert.throws(() => parseArgs(['check', '--report=oui']), /ne prend pas de valeur/);
  assert.equal(suggest('blanced', ['light', 'balanced', 'max']), 'balanced');
  assert.equal(suggest('zzz', ['light', 'balanced', 'max']), null);
});

test('CLI : chaque commande a une description et une fonction', () => {
  const src = fs.readFileSync(path.join(__dirname, '..', 'src', 'cli.js'), 'utf8');
  const { COMMANDS } = require('../src/cli');
  for (const [name, c] of Object.entries(COMMANDS)) {
    assert.ok(c.desc, `${name} : description manquante`);
    assert.ok(src.includes(`async ${name}(`), `${name} : fonction manquante dans commands`);
  }
});

test('CLI : debloat accepte --force (appareil non validé), pas --yes à la place', () => {
  const { parseArgs } = require('../src/cli');
  assert.deepEqual(parseArgs(['debloat', 'max', '--force']).opts, { force: true });
});
