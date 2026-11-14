'use strict';
// Sauvegardes, dérive après mise à jour, mises à jour.
const { test, assert, fs, path, tmp, build, adb, device, debloat, tweaks, security, snapshot, updates, S, mock, resetSnapshots } = require('./helpers');

test('sauvegarde complète : état d\'origine écrit avant le premier changement, retour en arrière', async () => {
  resetSnapshots();
  assert.equal(snapshot.list().length, 0);
  const s = await debloat.scan(S);
  const r = await debloat.apply(S, s.profiles.balanced.pkgs);
  assert.ok(r.results.every((x) => x.status === 'disabled'));
  const kinds = snapshot.list().map((x) => x.kind).sort();
  assert.deepEqual(kinds, ['cleaned', 'original']);
  const orig = snapshot.load(await snapshot.pick(S, { original: true }));
  assert.equal(orig.packages['com.miui.tv.analytics'], 'enabled', 'l\'origine a été prise avant la désactivation');
  assert.equal(orig.home, 'com.google.android.tvlauncher/.MainActivity');
  // « sync --original » remet tout comme avant.
  const back = await snapshot.restore(S, orig);
  assert.equal(back.after.clean, true);
  assert.deepEqual(mock().disabled, []);
  // Un second debloat ne réécrit pas l'origine.
  const before = fs.readFileSync(path.join(snapshot.dir(), await snapshot.pick(S, { original: true })), 'utf8');
  await debloat.apply(S, s.profiles.light.pkgs);
  assert.equal(fs.readFileSync(path.join(snapshot.dir(), await snapshot.pick(S, { original: true })), 'utf8'), before);
});

test('sauvegarde complète avant toute modification, pas seulement le debloat', async () => {
  const orig = () => snapshot.list().filter((x) => x.kind === 'original');
  // Réglages : l'origine est prise avec les valeurs d'avant.
  resetSnapshots();
  await tweaks.apply(S, ['wifi_scan']);
  assert.equal(orig().length, 1, 'tweaks');
  const o = snapshot.load(await snapshot.pick(S, { original: true }));
  assert.notEqual(o.settings.find((x) => x.key === 'wifi_scan_always_enabled').value, '0', 'valeur avant le réglage');
  // DNS, verrouillage ADB : chacun écrit l'origine sur une TV neuve.
  resetSnapshots();
  await tweaks.setDns(S, 'off', 33);
  assert.equal(orig().length, 1, 'dns');
  resetSnapshots();
  await security.lock(S);
  assert.equal(orig().length, 1, 'lock');
  // Sauvegarde impossible : rien n'est envoyé à la TV.
  resetSnapshots();
  fs.writeFileSync(snapshot.dir(), 'x'); // un fichier à la place du dossier : écriture impossible
  const calls = mock().calls.length;
  await assert.rejects(tweaks.apply(S, ['wifi_scan']));
  assert.ok(!mock().calls.slice(calls).some((c) => /settings put/.test(c)), 'aucun réglage écrit');
  fs.rmSync(snapshot.dir(), { force: true });
});

test('sauvegardes nommées par numéro de série : une nouvelle IP ne crée pas un faux état d\'origine', async () => {
  resetSnapshots();
  process.env.FREETV_MOCK_SERIALNO = 'TV0SERIAL42';
  snapshot.forgetIds();
  try {
    // Anciens fichiers nommés par IP : la vraie origine (IP d'avant, rien de désactivé) puis une
    // fausse origine prise après un changement d'IP, alors que la TV était déjà nettoyée.
    const base = await snapshot.capture(S);
    fs.mkdirSync(snapshot.dir(), { recursive: true });
    const put = (name, created, disabled) => fs.writeFileSync(path.join(snapshot.dir(), name), JSON.stringify({
      ...base, hwid: undefined, created, serial: name.replace(/^\w+-|\.json$/g, ''),
      packages: Object.fromEntries(Object.keys(base.packages).map((p) => [p, disabled.includes(p) ? 'disabled' : 'enabled'])),
    }));
    put('original-10.0.0.7_5555.json', '2026-01-01T00:00:00.000Z', []);
    put('original-192.168.1.50_5555.json', '2026-02-01T00:00:00.000Z', ['com.miui.tv.analytics']);
    put('cleaned-10.0.0.7_5555.json', '2026-01-01T00:01:00.000Z', ['com.xiaomi.statistic']);
    put('cleaned-192.168.1.50_5555.json', '2026-02-01T00:01:00.000Z', ['com.miui.tv.analytics']);
    const orig = await snapshot.pick(S, { original: true });
    assert.equal(orig, 'original-sn_TV0SERIAL42.json');
    const o = snapshot.load(orig);
    assert.equal(o.migratedFrom, 'original-10.0.0.7_5555.json', 'la plus ancienne origine est la vraie');
    assert.equal(o.packages['com.miui.tv.analytics'], 'enabled');
    assert.equal(snapshot.load(await snapshot.pick(S)).migratedFrom, 'cleaned-192.168.1.50_5555.json', 'la référence nettoyée la plus récente');
    // Les changements suivants n'écrivent plus de fichiers par IP, et l'origine n'est pas réécrite.
    await tweaks.apply(S, ['wifi_scan']);
    assert.equal(snapshot.load(orig).migratedFrom, 'original-10.0.0.7_5555.json');
    const s = await debloat.scan(S);
    await debloat.apply(S, s.profiles.light.pkgs);
    const files = snapshot.list().map((x) => x.file);
    assert.ok(files.includes('cleaned-sn_TV0SERIAL42.json'));
    assert.equal(snapshot.load('cleaned-sn_TV0SERIAL42.json').hwid, 'TV0SERIAL42');
  } finally {
    delete process.env.FREETV_MOCK_SERIALNO;
    snapshot.forgetIds();
  }
});

test('mise à jour système simulée : la dérive est détectée puis corrigée', async () => {
  resetSnapshots();
  const s = await debloat.scan(S);
  await debloat.apply(S, s.profiles.balanced.pkgs);
  const cleaned = snapshot.load(await snapshot.pick(S));
  assert.equal((await snapshot.diff(S, cleaned)).clean, true);
  // La MAJ remet en route deux paquets et un nouveau traceur apparaît.
  await adb.sh(S, 'pm enable --user 0 com.miui.tv.analytics');
  await adb.sh(S, 'pm enable --user 0 com.xiaomi.statistic');
  const d = await snapshot.diff(S, cleaned);
  assert.equal(d.clean, false);
  assert.deepEqual(d.toDisable.sort(), ['com.miui.tv.analytics', 'com.xiaomi.statistic']);
  assert.ok(snapshot.describe(d).some((l) => /désactiver\s+com\.miui\.tv\.analytics/.test(l)));
  const up = await updates.status(S);
  assert.equal(up.drift.clean, false);
  assert.equal((await snapshot.restore(S, cleaned, { dryRun: true })).dryRun, true);
  assert.ok(!mock().disabled.includes('com.miui.tv.analytics'), 'dry-run : rien n\'est modifié');
  const fixed = await snapshot.restore(S, cleaned);
  assert.equal(fixed.after.clean, true);
  assert.ok(mock().disabled.includes('com.miui.tv.analytics'));
  const rep = snapshot.report('test.json', d, fixed.after);
  const md = fs.readFileSync(rep, 'utf8');
  assert.match(md, /## Avant/);
  assert.match(md, /## Après/);
  assert.match(md, /com\.miui\.tv\.analytics/);
});

test('firmware : un changement de build est signalé par check', async () => {
  resetSnapshots();
  const name = await snapshot.create(S, 'avant-maj');
  const snap = snapshot.load(name);
  assert.equal((await snapshot.diff(S, snap)).firmware.changed, false);
  snap.device.fingerprint = 'Xiaomi/tarzan/tarzan:9/OLD.190101.001/1:user/release-keys';
  snap.device.patch = '2020-01-01';
  const d = await snapshot.diff(S, snap);
  assert.equal(d.firmware.changed, true);
  assert.ok(snapshot.describe(d).some((l) => /^firmware/.test(l)));
  assert.ok(snapshot.describe(d).some((l) => /2020-01-01 -> 2021-03-05/.test(l)));
});

test('sauvegarde manuelle : validée avant tout envoi à la TV', async () => {
  resetSnapshots();
  const name = await snapshot.create(S, 'Avant le salon !');
  assert.match(name, /^snapshot-[0-9TZ-]+-avant-le-salon\.json$/);
  const snap = snapshot.load(name);
  assert.equal(snap.device.model, 'MiTV-MOOQ1');
  assert.ok(snap.third.includes('deezer.android.tv'));
  assert.ok(snap.settings.some((x) => x.key === 'window_animation_scale' && x.value === '1.0'));
  assert.equal(snapshot.list()[0].file, name);
  assert.throws(() => snapshot.load('..\\..\\evil.json'), /invalide/);
  assert.throws(() => snapshot.load('snapshot-1.json/../x.json'), /invalide/);
  const evil = { ...snap, packages: { ...snap.packages, 'a b; reboot': 'enabled' } };
  assert.throws(() => snapshot.load(path.join(tmp, 'x.json'), { allowPath: true }), /invalide/);
  const f = path.join(tmp, 'evil.json');
  fs.writeFileSync(f, JSON.stringify(evil));
  assert.throws(() => snapshot.load(f, { allowPath: true }), /corrompue/);
  fs.writeFileSync(f, JSON.stringify({ ...snap, settings: [{ ns: 'global', key: 'x; reboot', value: '1' }] }));
  assert.throws(() => snapshot.load(f, { allowPath: true }), /corrompue/);
  // Autre modèle de TV : refusé sans --force.
  fs.writeFileSync(f, JSON.stringify({ ...snap, device: { ...snap.device, model: 'Autre-TV' } }));
  await assert.rejects(() => snapshot.restore(S, snapshot.load(f, { allowPath: true })), /autre modèle/);
});

test('mises à jour : rien de bloqué par défaut, blocage détecté puis levé', async () => {
  let u = await updates.status(S);
  assert.deepEqual(u.blocked, []);
  assert.ok(u.items.some((i) => i.pkg === 'com.android.vending' && i.state === 'enabled'));
  // Le Play Store et le config-updater ne peuvent jamais être coupés ; l'updater constructeur demande une confirmation.
  const r = await debloat.apply(S, ['com.android.vending', 'com.google.android.configupdater', 'com.xiaomi.mitv.updateservice']);
  assert.deepEqual(r.results.map((x) => x.status), ['protected', 'protected', 'needs-confirm']);
  assert.deepEqual(mock().disabled, []);
  const forced = await debloat.apply(S, ['com.xiaomi.mitv.updateservice'], { confirm: ['com.xiaomi.mitv.updateservice'] });
  assert.equal(forced.results[0].status, 'disabled');
  u = await updates.status(S);
  assert.deepEqual(u.blocked, ['com.xiaomi.mitv.updateservice']);
  assert.ok(u.advice.some((a) => a.level === 'bad'));
  const a = await updates.allow(S);
  assert.equal(a.results[0].status, 'enabled');
  assert.deepEqual((await updates.status(S)).blocked, []);
});
