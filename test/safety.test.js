'use strict';
// Garde-fous du debloat : appareil jamais essayé sur du vrai matériel, TV qui lâche en cours d'opération.
const { test, assert, fs, debloat, device, snapshot, journal, S, mock, resetSnapshots } = require('./helpers');

const saveState = (patch) => {
  let cur;
  try { cur = JSON.parse(fs.readFileSync(process.env.FREETV_MOCK_STATE, 'utf8')); } catch { cur = require('./mock-adb').fresh(); }
  fs.writeFileSync(process.env.FREETV_MOCK_STATE, JSON.stringify({ ...cur, ...patch }));
};

test('appareil validé : le debloat passe sans --force', async () => {
  const s = await debloat.scan(S);
  assert.equal(s.validated.ok, true);
  const r = await debloat.apply(S, s.profiles.light.pkgs.slice(0, 1));
  assert.ok(r.results.some((x) => x.status === 'disabled'));
});

test('appareil jamais essayé : refus net tant que l\'appel ne l\'accepte pas, et rien n\'est modifié', async () => {
  process.env.FREETV_MOCK_PROPS = JSON.stringify({ 'ro.product.brand': 'Skyworth', 'ro.product.manufacturer': 'Skyworth' });
  try {
    const s = await debloat.scan(S);
    assert.equal(s.validated.ok, false);
    assert.match(s.validated.name, /Skyworth/);
    await assert.rejects(() => debloat.apply(S, ['com.google.android.feedback']), (e) => e.code === 'UNTESTED_DEVICE' && /--force/.test(e.message));
    assert.deepEqual(mock().calls, [], 'aucune commande qui change la TV ne doit être partie');
    const r = await debloat.apply(S, ['com.google.android.feedback'], { acceptUntested: true });
    assert.equal(r.results[0].status, 'disabled');
  } finally { delete process.env.FREETV_MOCK_PROPS; }
});

test('même marque, autre version d\'Android : pas validé', () => {
  const props = { 'ro.product.brand': 'Xiaomi', 'ro.build.version.release': '13' };
  assert.equal(device.validation(props).ok, false);
  assert.equal(device.validation({ ...props, 'ro.build.version.release': '10' }).ok, true);
});

test('data/devices.json : la TV réellement essayée y figure, et il n\'y a rien de plus', () => {
  delete process.env.FREETV_DEVICES; // le vrai fichier, pas celui des tests
  try {
    const v = device.loadValidated();
    assert.ok(v.some((d) => d.brandKey === 'tcl' && d.android === '9'));
    for (const d of v) assert.ok(d.brandKey && d.android && d.note, 'marque, version et preuve obligatoires');
  } finally { process.env.FREETV_DEVICES = require('node:path').join(require('./helpers').tmp, 'devices.json'); }
});

test('TV injoignable avant de commencer : rien n\'est lu ni modifié', async () => {
  saveState({ offline: true });
  await assert.rejects(() => debloat.apply(S, ['com.google.android.feedback']), /injoignable/);
  assert.deepEqual(mock().calls, []);
});

test('la TV lâche en plein lot : le paquet coupé reste annulable, le reste est signalé', async () => {
  const pkgs = ['com.google.android.feedback', 'com.miui.tv.analytics', 'com.xiaomi.statistic'];
  saveState({ dropAfterChanges: 1 });
  const r = await debloat.apply(S, pkgs, { noSnapshot: true });
  const by = Object.fromEntries(r.results.map((x) => [x.pkg, x.status]));
  assert.equal(by['com.google.android.feedback'], 'disabled');
  // Les deux autres n'ont jamais été exécutés mais on ne peut pas le savoir : « incertain », jamais « échec » silencieux.
  assert.equal(by['com.miui.tv.analytics'], 'uncertain');
  assert.equal(by['com.xiaomi.statistic'], 'uncertain');
  assert.match(r.warning, /Connexion perdue/);
  // Tout est dans le journal : UNDO peut réactiver même ce qui n'a peut-être pas été coupé.
  const entry = journal.list().find((j) => j.file === r.journal);
  assert.deepEqual([...entry.packages].sort(), [...pkgs].sort());
});

test('la TV revient après la coupure : on relit l\'état réel au lieu de deviner', async () => {
  // Coupure puis reconnexion avant la relecture : on simule en relançant la connexion dans la sortie.
  saveState({ dropAfterChanges: 1 });
  let reconnected = false;
  // Après le lot, la TV « revient » : le faux ADB est remis en ligne dès la première lecture suivante.
  const orig = require('../test/mock-adb').run;
  const wrapped = (args) => {
    if (!reconnected && args[2] === 'shell' && /^pm list packages/.test(args[3]) && JSON.parse(fs.readFileSync(process.env.FREETV_MOCK_STATE, 'utf8')).offline) {
      reconnected = true; orig(['connect', S]);
    }
    return orig(args);
  };
  require('../test/mock-adb').run = wrapped;
  try {
    const r = await debloat.apply(S, ['com.google.android.feedback', 'com.miui.tv.analytics'], { noSnapshot: true });
    const by = Object.fromEntries(r.results.map((x) => [x.pkg, x.status]));
    assert.equal(by['com.google.android.feedback'], 'disabled');
    assert.equal(by['com.miui.tv.analytics'], 'failed', 'relu : jamais coupé');
    assert.match(r.results.find((x) => x.pkg === 'com.miui.tv.analytics').detail, /resté actif/);
  } finally { require('../test/mock-adb').run = orig; }
});

test('TV muette : aucune sauvegarde « d\'origine » vide n\'est écrite', async () => {
  resetSnapshots();
  snapshot.forgetIds();
  saveState({ offline: true });
  await assert.rejects(() => snapshot.ensureOriginal(S), /Sauvegarde préalable impossible, rien n'a été modifié/);
  assert.ok(!snapshot.list().some((x) => x.kind === 'original'), 'pas de faux état d\'origine');
  await assert.rejects(() => snapshot.create(S, 'vide'), /rien répondu/);
});
