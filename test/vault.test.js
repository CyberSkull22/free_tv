'use strict';
const { test, assert, fs, path, tmp } = require('./helpers');
const vault = require('../src/vault');

const PASS = 'une phrase de passe assez longue';

test('coffre : aller-retour d\'un dossier, contenu identique', () => {
  const src = path.join(tmp, 'src-vault');
  fs.mkdirSync(path.join(src, 'sub'), { recursive: true });
  fs.writeFileSync(path.join(src, 'a.json'), '{"serial":"SECRET123"}');
  fs.writeFileSync(path.join(src, 'sub', 'b.bin'), Buffer.from([0, 1, 2, 255]));
  const out = path.join(tmp, 'x.fvault');
  const r = vault.seal([src], out, PASS);
  assert.equal(r.files, 2);
  const dest = path.join(tmp, 'restored');
  const written = vault.open(out, dest, PASS);
  assert.equal(written.length, 2);
  assert.equal(fs.readFileSync(path.join(dest, 'src-vault', 'a.json'), 'utf8'), '{"serial":"SECRET123"}');
  assert.deepEqual([...fs.readFileSync(path.join(dest, 'src-vault', 'sub', 'b.bin'))], [0, 1, 2, 255]);
});

test('coffre : rien de lisible dans le fichier chiffré', () => {
  const f = path.join(tmp, 'plain.txt');
  fs.writeFileSync(f, 'MOT-SECRET-TRES-IDENTIFIABLE');
  const out = path.join(tmp, 'p.fvault');
  vault.seal([f], out, PASS);
  const raw = fs.readFileSync(out);
  assert.ok(!raw.includes('MOT-SECRET'));
  assert.ok(!raw.includes('plain.txt'), 'les noms de fichiers sont chiffrés aussi');
});

test('coffre : mauvaise phrase de passe, fichier modifié ou tronqué : même refus', () => {
  const buf = vault.sealFiles([{ path: 'a', data: Buffer.from('x') }], PASS);
  assert.throws(() => vault.openFiles(buf, 'une autre phrase de passe'), /incorrecte, ou coffre modifié/);
  const flipped = Buffer.from(buf); flipped[flipped.length - 1] ^= 1;
  assert.throws(() => vault.openFiles(flipped, PASS), /incorrecte, ou coffre modifié/);
  const header = Buffer.from(buf); header[8] ^= 1; // le sel fait partie de la clé : modifié = refus
  assert.throws(() => vault.openFiles(header, PASS), /incorrecte, ou coffre modifié/);
  assert.throws(() => vault.openFiles(buf.subarray(0, 20), PASS), /pas un coffre/);
  assert.throws(() => vault.openFiles(Buffer.from('autre chose entièrement, long assez pour passer'.repeat(3)), PASS), /pas un coffre/);
});

test('coffre : deux scellés du même contenu diffèrent (sel et IV aléatoires)', () => {
  const f = [{ path: 'a', data: Buffer.from('x') }];
  assert.ok(!vault.sealFiles(f, PASS).equals(vault.sealFiles(f, PASS)));
});

test('coffre : phrase de passe trop courte refusée', () => {
  assert.throws(() => vault.sealFiles([{ path: 'a', data: Buffer.from('x') }], 'court'), /trop courte/);
});

test('coffre : un coffre piégé ne peut pas écrire hors du dossier cible', () => {
  const dest = path.join(tmp, 'safe-dest');
  for (const bad of ['../evil.txt', '/etc/evil', 'C:\\evil', 'a/../../evil', 'a//b', '']) {
    const buf = vault.sealFiles([{ path: bad, data: Buffer.from('x') }], PASS);
    assert.throws(() => vault.open(writeTmp(buf), dest, PASS), /Chemin refusé/, `« ${bad} » aurait dû être refusé`);
  }
  assert.ok(!fs.existsSync(path.join(tmp, 'evil.txt')));
});

test('coffre : n\'écrase rien sans --overwrite', () => {
  const buf = vault.sealFiles([{ path: 'r/a.txt', data: Buffer.from('nouveau') }], PASS);
  const file = writeTmp(buf);
  const dest = path.join(tmp, 'dest-overwrite');
  vault.open(file, dest, PASS);
  assert.throws(() => vault.open(file, dest, PASS), /Existe déjà/);
  vault.open(file, dest, PASS, { overwrite: true });
});

let n = 0;
function writeTmp(buf) { const f = path.join(tmp, `t${n++}.fvault`); fs.writeFileSync(f, buf); return f; }
