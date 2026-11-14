'use strict';
// Appareil, applis, sécurité, performance.
const { test, assert, build, adb, device, security, apps, perf, S, mock } = require('./helpers');

test('détecte l\'appareil et sa marque', async () => {
  const list = await adb.devices();
  assert.equal(list[0].serial, S);
  assert.equal(list[0].state, 'device');
  const i = await device.info(S);
  assert.equal(i.brandKey, 'xiaomi');
  assert.equal(i.sdk, 29);
  assert.equal(i.isTv, true);
  assert.equal(i.mem.totalKb, 1433600);
  assert.equal(i.storage.freeKb, 372736);
});

test('audit de sécurité et diagnostic de performance', async () => {
  const a = await security.audit(S);
  const by = Object.fromEntries(a.checks.map((c) => [c.id, c.status]));
  assert.equal(by.adb_auth, 'ok');
  assert.equal(by.patch, 'bad');
  assert.equal(by.build, 'ok');
  assert.equal(by.unknown_sources, 'warn');
  assert.equal(by.dns, 'warn');
  assert.equal(by.sideload, 'info');
  assert.ok(a.score < 100 && a.score > 0);
  const d = await perf.diagnose(S);
  assert.equal(d.storage.freePct, 7);
  assert.ok(d.advice.some((x) => x.level === 'bad' && /Stockage/.test(x.text)));
  assert.ok(d.advice.some((x) => /RAM/.test(x.text)));
  assert.ok(d.advice.some((x) => /jours sans redémarrage/.test(x.text)));
});

test('applis : liste TV + Android, lancement, télécommande', async () => {
  const list = await apps.list(S);
  assert.equal(list.find((a) => a.pkg === 'com.termux').kind, 'android');
  assert.equal(list.find((a) => a.pkg === 'org.videolan.vlc').kind, 'tv');
  assert.equal(list.find((a) => a.pkg === 'org.videolan.vlc').label, 'VLC');
  assert.equal((await apps.launch(S, 'com.termux')).ok, true);
  await assert.rejects(() => apps.uninstall(S, 'com.netflix.ninja'), /installées par l'utilisateur/);
  await apps.key(S, 'home');
  await assert.rejects(() => apps.key(S, 'rm -rf'), /inconnue/);
  await apps.text(S, "it's a test");
  assert.ok(mock().calls.includes("input text 'it'\\''s%sa%stest'"));
  await assert.rejects(() => apps.text(S, 'été'), /ASCII/);
  const png = await apps.screenshot(S);
  assert.equal(png[0], 0x89);
});

test('perf : %CPU lu dans top, y compris l\'en-tête « S[%CPU] » de toybox', () => {
  const top = [
    '  PID USER         PR  NI VIRT  RES  SHR S[%CPU] %MEM     TIME+ ARGS',
    ' 2215 u0_a63       20   0 1.2G 135M  40M S 13.1   9.6  28:09.39 com.netflix.ninja',
    ' 7554 u0_a71       10 -10 914M  65M  43M S 39.3   4.6   0:23.53 dev.freetv.launcher',
  ].join('\n');
  const m = perf.cpuByName(top);
  assert.equal(m.get('com.netflix.ninja'), 13.1);
  assert.equal(m.get('dev.freetv.launcher'), 39.3);
  assert.equal(perf.cpuByName('rien').size, 0);
});
