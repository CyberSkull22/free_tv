'use strict';
// Coffre chiffré pour ce qui quitte le PC : sauvegardes de la TV, keystore du launcher, clé de signature.
// Un dépôt GitHub privé protège contre les curieux, pas contre un compte volé : avec ce coffre, ce qui est
// poussé n'est lisible qu'avec une phrase de passe qui, elle, ne quitte jamais ta tête (ou ton gestionnaire).
//
// Format d'un fichier .fvault : « FTVV1\n » | sel (16) | IV (12) | étiquette GCM (16) | données chiffrées.
// Clé : scrypt (N=2^15, r=8, p=1) -> AES-256-GCM. L'en-tête est authentifié (AAD) : le modifier invalide tout.
// Contenu : un petit JSON { files: [{ path, data (base64) }] } — des dossiers entiers, sans dépendance (pas de tar).
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

const MAGIC = Buffer.from('FTVV1\n');
const SALT = 16, IV = 12, TAG = 16;
const SCRYPT = { N: 1 << 15, r: 8, p: 1, maxmem: 128 * 1024 * 1024 };
const MIN_PASS = 12;
const MAX_FILES = 5000;

function key(pass, salt) {
  return crypto.scryptSync(String(pass), salt, 32, SCRYPT);
}

function checkPass(pass) {
  if (typeof pass !== 'string' || pass.length < MIN_PASS) throw new Error(`Phrase de passe trop courte : ${MIN_PASS} caractères minimum (une phrase, pas un mot).`);
}

/** Chiffre une liste de fichiers [{ path, data: Buffer }]. */
function sealFiles(files, pass) {
  checkPass(pass);
  const payload = Buffer.from(JSON.stringify({ files: files.map((f) => ({ path: f.path, data: Buffer.from(f.data).toString('base64') })) }));
  const salt = crypto.randomBytes(SALT);
  const iv = crypto.randomBytes(IV);
  const c = crypto.createCipheriv('aes-256-gcm', key(pass, salt), iv);
  c.setAAD(MAGIC);
  const body = Buffer.concat([c.update(payload), c.final()]);
  return Buffer.concat([MAGIC, salt, iv, c.getAuthTag(), body]);
}

/** Déchiffre. Une mauvaise phrase de passe et un fichier modifié donnent la même erreur, volontairement. */
function openFiles(buf, pass) {
  if (!Buffer.isBuffer(buf) || buf.length < MAGIC.length + SALT + IV + TAG + 2 || !buf.subarray(0, MAGIC.length).equals(MAGIC)) {
    throw new Error('Ce fichier n\'est pas un coffre FREE_TV (.fvault).');
  }
  let o = MAGIC.length;
  const salt = buf.subarray(o, o += SALT);
  const iv = buf.subarray(o, o += IV);
  const tag = buf.subarray(o, o += TAG);
  let plain;
  try {
    const d = crypto.createDecipheriv('aes-256-gcm', key(pass, salt), iv);
    d.setAAD(MAGIC);
    d.setAuthTag(tag);
    plain = Buffer.concat([d.update(buf.subarray(o)), d.final()]);
  } catch { throw new Error('Phrase de passe incorrecte, ou coffre modifié.'); }
  const doc = JSON.parse(plain.toString('utf8'));
  if (!doc || !Array.isArray(doc.files)) throw new Error('Coffre illisible.');
  return doc.files.map((f) => ({ path: String(f.path), data: Buffer.from(String(f.data), 'base64') }));
}

/** Parcourt fichiers et dossiers ; chemins relatifs au dossier parent. Les liens symboliques sont ignorés. */
function collect(inputs) {
  const files = [];
  const walk = (full, rel) => {
    const st = fs.lstatSync(full);
    if (st.isSymbolicLink()) return;
    if (st.isDirectory()) { for (const n of fs.readdirSync(full).sort()) walk(path.join(full, n), `${rel}/${n}`); return; }
    if (st.isFile()) {
      if (files.length >= MAX_FILES) throw new Error(`Trop de fichiers (${MAX_FILES} maximum) : cible un dossier plus précis.`);
      files.push({ path: rel, data: fs.readFileSync(full) });
    }
  };
  for (const input of inputs) {
    const full = path.resolve(input);
    if (!fs.existsSync(full)) throw new Error(`Introuvable : ${input}`);
    walk(full, path.basename(full));
  }
  return files;
}

/** Chemin d'un fichier du coffre sous `dest`, refusé s'il en sort (coffre piégé : « ../x », « C:\ », …). */
function safeTarget(dest, rel) {
  const parts = String(rel).split(/[\\/]/);
  if (!rel || path.isAbsolute(rel) || /^[A-Za-z]:/.test(rel) || parts.some((p) => p === '..' || p === '' || p === '.')) {
    throw new Error(`Chemin refusé dans le coffre : « ${String(rel).slice(0, 80)} ».`);
  }
  const full = path.resolve(dest, ...parts);
  if (full !== path.resolve(dest) && !full.startsWith(path.resolve(dest) + path.sep)) throw new Error(`Chemin refusé dans le coffre : « ${String(rel).slice(0, 80)} ».`);
  return full;
}

/** Écrit les fichiers sous `dest`. N'écrase rien sans { overwrite: true }. Renvoie les chemins écrits. */
function extract(files, dest, { overwrite = false } = {}) {
  const targets = files.map((f) => ({ f, full: safeTarget(dest, f.path) }));
  if (!overwrite) for (const t of targets) if (fs.existsSync(t.full)) throw new Error(`Existe déjà : ${t.full} (ajoute --overwrite pour écraser).`);
  for (const t of targets) {
    fs.mkdirSync(path.dirname(t.full), { recursive: true });
    fs.writeFileSync(t.full, t.f.data, { mode: 0o600 });
  }
  return targets.map((t) => t.full);
}

function seal(inputs, outFile, pass) {
  const files = collect(inputs);
  if (!files.length) throw new Error('Rien à mettre dans le coffre.');
  const buf = sealFiles(files, pass);
  fs.writeFileSync(outFile, buf, { mode: 0o600 });
  return { files: files.length, bytes: buf.length };
}

function open(file, dest, pass, opts) {
  const files = openFiles(fs.readFileSync(file), pass);
  return extract(files, dest, opts);
}

/** Phrase de passe : FREETV_VAULT_PASS (scripts, moins sûr : visible dans l'environnement) ou saisie masquée. */
function readSecret(prompt) {
  if (process.env.FREETV_VAULT_PASS) return Promise.resolve(process.env.FREETV_VAULT_PASS);
  if (!process.stdin.isTTY) return Promise.reject(new Error('Saisie impossible hors d\'un terminal : définis FREETV_VAULT_PASS.'));
  return new Promise((resolve) => {
    process.stdout.write(prompt);
    let s = '';
    process.stdin.setRawMode(true);
    process.stdin.resume();
    process.stdin.setEncoding('utf8');
    const onData = (ch) => {
      for (const c of ch) {
        if (c === '\r' || c === '\n') { process.stdin.setRawMode(false); process.stdin.pause(); process.stdin.off('data', onData); process.stdout.write('\n'); return resolve(s); }
        if (c === '') { process.stdin.setRawMode(false); process.exit(130); }
        if (c === '' || c === '\b') s = s.slice(0, -1); else s += c;
      }
    };
    process.stdin.on('data', onData);
  });
}

module.exports = { sealFiles, openFiles, collect, extract, safeTarget, seal, open, readSecret, MIN_PASS };
