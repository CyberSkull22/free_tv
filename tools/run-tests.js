#!/usr/bin/env node
'use strict';
// Lance tous les fichiers test/*.test.js avec node --test, sans avoir à les lister à la main.
//   npm test                    tous les tests
//   npm test -- snapshot        seulement les fichiers dont le nom contient « snapshot »
// (node --test test/ ne marche pas partout : Node 22+ attend des motifs, et les motifs par défaut
// prendraient aussi test/demo.js et test/mock-adb.js.)
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..');
const only = process.argv.slice(2);
const files = fs.readdirSync(path.join(root, 'test'))
  .filter((f) => f.endsWith('.test.js'))
  .filter((f) => !only.length || only.some((o) => f.includes(o)))
  .sort()
  .map((f) => path.join('test', f));

if (!files.length) {
  console.error('Aucun fichier de test trouvé.');
  process.exit(1);
}
const r = spawnSync(process.execPath, ['--test', ...files], { cwd: root, stdio: 'inherit' });
process.exit(r.status === null ? 1 : r.status);
