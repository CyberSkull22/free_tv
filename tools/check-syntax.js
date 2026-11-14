#!/usr/bin/env node
'use strict';
// Vérifie la syntaxe de tous les fichiers JavaScript du projet (node --check), sans dépendance.
//   npm run check
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..');
const files = [];
for (const dir of ['src', 'tools', 'test', 'ui']) {
  for (const f of fs.readdirSync(path.join(root, dir))) {
    if (f.endsWith('.js')) files.push(path.join(dir, f));
  }
}

let bad = 0;
for (const f of files) {
  const r = spawnSync(process.execPath, ['--check', path.join(root, f)], { encoding: 'utf8' });
  if (r.status !== 0) {
    bad++;
    process.stderr.write(`✖ ${f}\n${r.stderr}\n`);
  }
}
console.log(bad ? `${bad} fichier(s) en erreur sur ${files.length}` : `syntaxe OK : ${files.length} fichiers`);
process.exit(bad ? 1 : 0);
