'use strict';
// Garde-fous sur les données : une erreur dans data/*.json (contribution, import) ne doit jamais
// pouvoir proposer la désactivation d'un composant dont la TV a besoin pour démarrer.
const test = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

const debloat = require('../src/debloat');

const PKG_RE = /^[a-zA-Z][\w]*(\.[\w]+)+$/;
const db = require(path.join(__dirname, '..', 'data', 'packages.json'));
const community = require(path.join(__dirname, '..', 'data', 'community.json'));

// Composants sans lesquels une Android TV ne démarre plus ou ne se répare plus à la télécommande.
const VITAL = [
  'android', 'com.android.systemui', 'com.android.settings', 'com.android.tv.settings',
  'com.android.providers.settings', 'com.android.packageinstaller', 'com.google.android.packageinstaller',
  'com.android.shell', 'com.android.phone', 'com.android.inputmethod.latin', 'com.google.android.gms',
  'com.google.android.gsf', 'com.android.vending', 'com.android.tv', 'com.android.externalstorage',
];

test('packages.json : aucun composant vital (CORE_RE ou liste fixe)', () => {
  for (const [pkg] of db.packages) {
    assert.ok(!debloat.CORE_RE.test(pkg), `composant système vital dans la base : ${pkg}`);
    assert.ok(!VITAL.includes(pkg), `composant vital dans la base : ${pkg}`);
  }
});

test('packages.json : les garde-fous refusent bien chaque composant vital', () => {
  const g = { settingsHandlers: new Set(), homeHandlers: new Set(), imes: new Set() };
  for (const pkg of ['com.android.systemui', 'com.android.settings', 'com.android.providers.settings']) {
    assert.ok(debloat.CORE_RE.test(pkg) || debloat.protectReason(pkg, g), `${pkg} devrait être protégé`);
  }
});

test('packages.json : un accueil (launcher) n\'est jamais classé « safe »', () => {
  for (const [pkg, , cat, risk] of db.packages) {
    if (cat === 'launcher') assert.notEqual(risk, 'safe', `${pkg} : désactiver un accueil n'est jamais sans effet`);
  }
});

test('packages.json : chaque paquet « caution » ou « expert » explique ce qui disparaît', () => {
  for (const [pkg, , , risk, , note] of db.packages) {
    if (risk !== 'safe') assert.ok(note.trim().length > 10, `${pkg} : note manquante pour un paquet ${risk}`);
  }
});

test('packages.json : profils cohérents avec les catégories et risques connus', () => {
  const cats = new Set(db.packages.map((r) => r[2]));
  const risks = new Set(db.packages.map((r) => r[3]));
  for (const [name, prof] of Object.entries(debloat.PROFILES || {})) {
    for (const c of prof.cats || []) assert.ok(cats.has(c), `profil ${name} : catégorie inconnue ${c}`);
    for (const r of prof.risks || []) assert.ok(risks.has(r), `profil ${name} : risque inconnu ${r}`);
  }
});

test('community.json : structure valide, index de modèles dans les bornes', () => {
  assert.ok(Array.isArray(community.models) && community.models.length > 0, 'models vide');
  for (const m of community.models) {
    assert.equal(m.length, 4, `modèle : 4 champs attendus ${JSON.stringify(m)}`);
    assert.ok(m.every((f) => typeof f === 'string'), `modèle : champs texte attendus ${JSON.stringify(m)}`);
  }
  const n = community.models.length;
  for (const [pkg, entry] of Object.entries(community.packages)) {
    assert.match(pkg, PKG_RE, `nom de paquet invalide : ${pkg}`);
    const [desc, idx] = entry;
    assert.equal(typeof desc, 'string');
    assert.ok(Array.isArray(idx) && idx.length > 0, `${pkg} : aucun modèle`);
    for (const i of idx) assert.ok(Number.isInteger(i) && i >= 0 && i < n, `${pkg} : index de modèle hors bornes ${i}`);
  }
});

test('profils : LIGHT et BALANCED ne touchent que des paquets « safe », jamais un accueil', () => {
  for (const name of ['light', 'balanced']) {
    const prof = debloat.PROFILES[name];
    assert.deepEqual(prof.risks, ['safe'], `${name} doit rester sans effet visible`);
    assert.ok(!prof.cats.includes('launcher'), `${name} ne doit jamais retirer l'accueil`);
  }
});
