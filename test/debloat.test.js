'use strict';
// Debloat : scan, listes communautaires, garde-fous, restauration.
const { test, assert, fs, os, path, tmp, parseList, build, adb, device, debloat, apps, journal, streaming, S, mock, reset } = require('./helpers');

test('scan : ne propose que les paquets installés et de la bonne marque', async () => {
  const s = await debloat.scan(S);
  const names = s.candidates.map((c) => c.pkg);
  assert.ok(names.includes('com.miui.tv.analytics'));
  assert.ok(names.includes('com.google.android.tvrecommendations'));
  assert.ok(!names.includes('com.sony.dtv.sonyselect'), 'paquet Sony ignoré sur une Xiaomi');
  assert.ok(!names.includes('com.nvidia.stats'), 'paquet non installé ignoré');
  assert.ok(s.suspects.some((x) => x.pkg === 'com.vendor.adservice.core'), 'suspect repéré par son nom');
  assert.ok(!s.profiles.balanced.pkgs.includes('com.xiaomi.mitv.updateservice'), 'le service de mise à jour n\'est dans aucun profil');
  assert.ok(!s.profiles.max.pkgs.includes('com.google.android.tvlauncher'), 'le launcher n\'est dans aucun profil');
  assert.ok(s.profiles.light.pkgs.length < s.profiles.balanced.pkgs.length);
});

test('import CleanYourTV : lignes commentées et noms invalides ignorés', () => {
  const l = parseList('# entête\n\ncom.a.b   # Pub  \n# com.kept.pkg # gardé\nrm -rf /\n$(reboot)\ncom.c.d\r\n');
  assert.deepEqual(l, [{ pkg: 'com.a.b', note: 'Pub' }, { pkg: 'com.c.d', note: '' }]);
  const c = build([{ id: 'b-1', tv: 'B', brand: 'Thomson', os: '', list: 'com.a.b # x\n' }, { id: 'A b', tv: 'mauvais id', brand: 'X', os: '', list: 'com.a.b\n' }], {});
  assert.equal(c.models.length, 1, 'identifiant de modèle invalide écarté');
  assert.equal(c.models[0][2], 'tcl', 'Thomson rattaché à TCL');
  assert.deepEqual(c.packages['com.a.b'], ['x', [0]]);
});

test('scan : listes communautaires montrées à part, jamais présélectionnées', async () => {
  const s = await debloat.scan(S);
  assert.equal(s.brandId, 'xiaomi');
  const com = s.community.map((c) => c.pkg);
  assert.deepEqual(com, ['org.videolan.vlc', 'deezer.android.tv'], 'trié par modèles de la même marque ; systemui exclu');
  assert.deepEqual(s.community[0].seen, { total: 2, brand: 1 });
  assert.ok(s.community.find((c) => c.pkg === 'deezer.android.tv').confirm, 'appli de streaming : confirmation exigée');
  assert.ok(!com.includes('com.google.android.feedback'), 'déjà dans la base vérifiée');
  assert.deepEqual(s.candidates.find((c) => c.pkg === 'com.google.android.feedback').seen, { total: 2, brand: 1 });
  for (const p of Object.values(s.profiles)) for (const x of com) assert.ok(!p.pkgs.includes(x), `${x} hors profil`);
  const w = debloat.why('org.videolan.vlc', 'sony');
  assert.equal(w.entry, null);
  assert.equal(w.community.total, 2);
  assert.equal(w.community.brand, 1);
  assert.equal(debloat.why('com.android.systemui', null).core, true);
});

test('garde-fous : système vital, HDMI, launcher unique, noms invalides', async () => {
  const r = await debloat.apply(S, ['com.android.systemui', 'com.google.android.gms', 'com.mediatek.tv.service', 'com.xiaomi.mitv.tvplayer', 'com.google.android.tvlauncher', 'com.android.tv.settings']);
  for (const x of r.results) assert.equal(x.status, 'protected', `${x.pkg} doit rester actif`);
  assert.deepEqual(mock().disabled, []);
  assert.equal(r.journal, null);
  await assert.rejects(() => debloat.apply(S, ['com.ok.pkg; reboot']), /Liste refusée/);
  await assert.rejects(() => debloat.apply(S, ['$(reboot)']), /Liste refusée/);
  assert.ok(!mock().calls.some((c) => /reboot/.test(c)), 'rien d\'injecté dans le shell');
});

test('garde-fou HDMI : seules les permissions demandées comptent, pas celles héritées de l\'uid système', () => {
  // Appli constructeur TCL (uid 1000) : TV_INPUT_HARDWARE accordée par l'identité partagée, jamais demandée.
  const shared = [
    '  Package [com.tcl.tvweishi] (ea6cb87):', '    userId=1000', '    sharedUser=SharedUserSetting{d285467 android.uid.system/1000}',
    '    requested permissions:', '      android.permission.INTERNET', '      android.permission.READ_LOGS',
    '    install permissions:', '      android.permission.TV_INPUT_HARDWARE: granted=true',
  ].join('\n');
  assert.equal(debloat.drivesTvInput(shared), false);
  // Appli qui pilote vraiment les entrées : elle la demande elle-même.
  assert.equal(debloat.drivesTvInput(shared.replace('android.permission.READ_LOGS', 'android.permission.TV_INPUT_HARDWARE')), true);
  // Service d'entrée TV déclaré : protégé même sans la permission.
  assert.equal(debloat.drivesTvInput(`${shared}\n      android.media.tv.TvInputService:`), true);
  // Sortie de dumpsys inconnue : on reste prudent.
  assert.equal(debloat.drivesTvInput('android.permission.TV_INPUT_HARDWARE: granted=true'), true);
});

test('debloat puis restauration', async () => {
  const s = await debloat.scan(S);
  const r = await debloat.apply(S, s.profiles.balanced.pkgs);
  assert.ok(r.results.every((x) => x.status === 'disabled'));
  assert.ok(mock().disabled.includes('com.miui.tv.analytics'));
  assert.ok(r.journal);
  const again = await debloat.scan(S);
  assert.equal(again.candidates.find((c) => c.pkg === 'com.miui.tv.analytics').state, 'disabled');
  const log = await journal.restore(S, r.journal);
  assert.ok(log.every((l) => l.ok));
  assert.deepEqual(mock().disabled, []);
  assert.ok(journal.list().find((b) => b.file === r.journal).restoredAt);
  await assert.rejects(() => journal.restore(S, '..\\..\\evil.json'), /invalide/);
});

test('le launcher stock devient désactivable une fois FREE_TV installé', async () => {
  const before = await debloat.apply(S, ['com.google.android.tvlauncher']);
  assert.equal(before.results[0].status, 'protected');
  const apk = path.join(tmp, 'fake.apk');
  fs.writeFileSync(apk, 'x');
  assert.equal((await apps.install(S, apk)).ok, true);
  const after = await debloat.apply(S, ['com.google.android.tvlauncher']);
  assert.equal(after.results[0].status, 'disabled');
  const g = await debloat.guards(S);
  assert.equal(g.home, 'dev.freetv.launcher');
  // …et FREE_TV, devenu le seul launcher, est à son tour protégé.
  const last = await debloat.apply(S, ['dev.freetv.launcher']);
  assert.equal(last.results[0].status, 'protected');
});

test('packages.json : format valide', () => {
  const raw = JSON.parse(fs.readFileSync(path.join(__dirname, '..', 'data', 'packages.json'), 'utf8'));
  const CATS = ['ads', 'telemetry', 'bloat', 'assistant', 'screensaver', 'apps', 'launcher', 'updater'];
  const RISKS = ['safe', 'caution', 'expert'];
  const brands = device.BRANDS.map(([k]) => k);
  const seen = new Set();
  for (const row of raw.packages) {
    const where = JSON.stringify(row).slice(0, 80);
    assert.equal(row.length, 6, `6 champs attendus : ${where}`);
    const [pkg, label, cat, risk, br, note] = row;
    assert.match(pkg, /^[a-zA-Z][\w]*(\.[\w]+)+$/, `nom de paquet invalide : ${where}`);
    assert.ok(!seen.has(pkg), `paquet en double : ${pkg}`); seen.add(pkg);
    assert.ok(label && typeof label === 'string', `libellé manquant : ${where}`);
    assert.ok(CATS.includes(cat), `catégorie inconnue « ${cat} » : ${where}`);
    assert.ok(RISKS.includes(risk), `risque inconnu « ${risk} » : ${where}`);
    assert.ok(br === '*' || (Array.isArray(br) && br.length && br.every((b) => brands.includes(b))), `marques invalides : ${where}`);
    assert.equal(typeof note, 'string', `note : chaîne attendue (éventuellement vide) : ${where}`);
  }
});

test('shBatch : une sortie par commande, dans l\'ordre, même découpé en plusieurs lots', async () => {
  const cmds = ['getprop ro.product.brand', 'pm disable-user --user 0 com.xiaomi.statistic', 'getprop ro.build.version.sdk', 'pm enable --user 0 com.xiaomi.statistic', 'getenforce'];
  for (const chunk of [1, 2, 25]) {
    reset();
    const outs = await adb.shBatch(S, cmds, { chunk });
    assert.equal(outs.length, cmds.length);
    assert.equal(outs[0], 'Xiaomi');
    assert.match(outs[1], /new state: disabled/);
    assert.equal(outs[2], '29');
    assert.match(outs[3], /new state: enabled/);
    assert.equal(outs[4], 'Enforcing');
  }
  assert.deepEqual(await adb.shBatch(S, []), []);
});
