'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'freetv-test-'));
process.env.FREETV_ADB = path.join(__dirname, 'mock-adb.js');
process.env.FREETV_MOCK_STATE = path.join(tmp, 'state.json');
process.env.FREETV_BACKUPS = path.join(tmp, 'backups');
process.env.FREETV_DNS_WAIT = '1';
// Listes communautaires de test (format de tools/import-cleanyourtv.js), au lieu de data/community.json.
const { parseList, build } = require('../tools/import-cleanyourtv');
process.env.FREETV_COMMUNITY = path.join(tmp, 'community.json');
fs.writeFileSync(process.env.FREETV_COMMUNITY, JSON.stringify(build([
  { id: 'xiaomi-mitv-a', tv: 'Mi TV A', brand: 'Redmi', os: 'Android TV 10', list: 'com.google.android.feedback # feedback\norg.videolan.vlc # lecteur\ncom.android.systemui # ne doit jamais sortir\n' },
  { id: 'sony-x', tv: 'Sony X', brand: 'Sony', os: 'Android TV 9', list: 'org.videolan.vlc\ndeezer.android.tv # Deezer\ncom.google.android.feedback # feedback\n' },
  { id: 'tcl-y', tv: 'TCL Y', brand: 'TCL', os: 'Google TV 11', list: '# org.videolan.vlc # gardé\ndeezer.android.tv # Deezer\n' },
], { name: 'CleanYourTV', repo: 'https://example.invalid', license: 'MIT' })));

const adb = require('../src/adb');
const device = require('../src/device');
const debloat = require('../src/debloat');
const tweaks = require('../src/tweaks');
const security = require('../src/security');
const apps = require('../src/apps');
const perf = require('../src/perf');
const journal = require('../src/journal');
const snapshot = require('../src/snapshot');
const updates = require('../src/updates');
const streaming = require('../src/streaming');
const selfupdate = require('../src/selfupdate');
const { start } = require('../src/server');

const S = '192.168.1.50:5555';
const mock = () => { try { return JSON.parse(fs.readFileSync(process.env.FREETV_MOCK_STATE, 'utf8')); } catch { return { disabled: [], calls: [], settings: {} }; } };
const reset = () => { try { fs.unlinkSync(process.env.FREETV_MOCK_STATE); } catch { /* neuf */ } };

test.beforeEach(reset);
test.after(() => fs.rmSync(tmp, { recursive: true, force: true }));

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

test('réglages : application, état, annulation', async () => {
  const r = await tweaks.apply(S, ['anim_fast', 'wifi_scan', 'freezer'], 29);
  assert.equal(r.results.length, 2, 'freezer ignoré sous Android 11');
  assert.equal(mock().settings['global/window_animation_scale'], '0.5');
  assert.equal(mock().settings['global/wifi_scan_always_enabled'], '0');
  const st = await tweaks.status(S, 29);
  assert.equal(st.find((t) => t.id === 'anim_fast').active, true);
  assert.equal(st.find((t) => t.id === 'freezer').supported, false);
  await journal.restore(S, r.journal);
  assert.equal(mock().settings['global/window_animation_scale'], '1.0');
  assert.equal(mock().settings['global/wifi_scan_always_enabled'], undefined, 'réglage absent à l\'origine : supprimé');
});

test('DNS : activation vérifiée, annulation automatique si plus de résolution', async () => {
  const ok = await tweaks.setDns(S, 'adguard', 29);
  assert.equal(ok.ok, true);
  assert.equal(ok.verified, true);
  assert.equal(mock().settings['global/private_dns_mode'], 'hostname');
  assert.equal(mock().settings['global/private_dns_specifier'], 'dns.adguard-dns.com');
  const ko = await tweaks.setDns(S, 'broken.example.net', 29);
  assert.equal(ko.ok, false);
  assert.equal(mock().settings['global/private_dns_specifier'], 'dns.adguard-dns.com', 'retour au résolveur précédent');
  await assert.rejects(() => tweaks.setDns(S, 'evil host; reboot', 29), /invalide/);
  await assert.rejects(() => tweaks.setDns(S, '8.8.8.8', 29), /invalide/);
  await assert.rejects(() => tweaks.setDns(S, 'adguard', 27), /Android 9/);
  const off = await tweaks.setDns(S, 'off', 29);
  assert.equal(off.ok, true);
  assert.equal(mock().settings['global/private_dns_mode'], 'opportunistic');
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

const resetSnapshots = () => fs.rmSync(path.join(tmp, 'backups', 'snapshots'), { recursive: true, force: true });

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

test('streaming : Netflix et Deezer protégés, détectés, réparables', async () => {
  // Ce qui fait marcher Netflix n'est jamais coupé ; l'appli elle-même demande une confirmation explicite.
  const r = await debloat.apply(S, ['com.netflix.partner.activation', 'com.netflix.ninja', 'deezer.android.tv']);
  assert.deepEqual(r.results.map((x) => x.status), ['protected', 'needs-confirm', 'needs-confirm']);
  assert.deepEqual(mock().disabled, []);
  const sc = await debloat.scan(S);
  assert.ok(sc.candidates.find((c) => c.pkg === 'com.netflix.ninja').confirm);
  assert.ok(!sc.profiles.max.pkgs.includes('com.netflix.ninja'), 'aucun profil ne coupe Netflix');

  let st = Object.fromEntries((await streaming.status(S)).map((a) => [a.id, a]));
  assert.equal(st.netflix.state, 'ok');
  assert.equal(st.deezer.state, 'ok');
  assert.equal(st.spotify.state, 'absent');
  // Coupé volontairement (confirmé), puis réparé.
  await debloat.apply(S, ['com.netflix.ninja'], { confirm: ['com.netflix.ninja'] });
  st = Object.fromEntries((await streaming.status(S)).map((a) => [a.id, a]));
  assert.equal(st.netflix.state, 'off');
  assert.deepEqual((await streaming.fix(S)).results.map((x) => x.status), ['enabled']);
  assert.equal((await streaming.status(S)).find((a) => a.id === 'netflix').state, 'ok');
  // Applis nommées correctement dans la liste.
  assert.equal((await apps.list(S)).find((a) => a.pkg === 'deezer.android.tv').label, 'Deezer');
  assert.equal((await apps.launch(S, 'deezer.android.tv')).ok, true);
  // Serveurs joignables avec le DNS par défaut.
  const hosts = await streaming.checkHosts(S);
  assert.ok(hosts.some((h) => h.host === 'api.deezer.com'));
  assert.ok(hosts.every((h) => h.state === 'ok'));
  assert.equal(streaming.classify('ping: unknown host api.deezer.com'), 'blocked');
  assert.equal(streaming.classify('PING x (0.0.0.0) 56(84) bytes'), 'blocked');
  assert.equal(streaming.classify('no answer'), 'unknown');
});

test('DNS anti-pub : annulé s\'il bloque Deezer, sauf --force', async () => {
  process.env.FREETV_MOCK_BLOCKED = 'api.deezer.com';
  try {
    const ko = await tweaks.setDns(S, 'filter.example.net', 29);
    assert.equal(ko.ok, false);
    assert.deepEqual(ko.blocked, ['api.deezer.com']);
    assert.match(ko.message, /Deezer/);
    assert.notEqual(mock().settings['global/private_dns_specifier'], 'filter.example.net', 'réglage précédent remis');
    const forced = await tweaks.setDns(S, 'filter.example.net', 29, { allowBlocked: true });
    assert.equal(forced.ok, true);
    assert.equal(mock().settings['global/private_dns_specifier'], 'filter.example.net');
  } finally { delete process.env.FREETV_MOCK_BLOCKED; }
});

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
  assert.throws(() => parseArgs(['debloat', '--force']), UsageError, 'option d\'une autre commande refusée');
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
