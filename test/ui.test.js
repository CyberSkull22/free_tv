'use strict';
// Cohérence du tableau de bord (ui/index.html + ui/app.js) sans navigateur ni dépendance :
// le script se compile, chaque élément cherché existe, chaque route appelée existe côté serveur.
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const html = fs.readFileSync(path.join(__dirname, '..', 'ui', 'index.html'), 'utf8');
const server = fs.readFileSync(path.join(__dirname, '..', 'src', 'server.js'), 'utf8');
const js = fs.readFileSync(path.join(__dirname, '..', 'ui', 'app.js'), 'utf8');

test('tableau de bord : le script se compile', () => {
  assert.doesNotThrow(() => new vm.Script(js, { filename: 'ui/app.js' }));
  // La CSP interdit les scripts en ligne : tout doit passer par app.js.
  assert.doesNotMatch(html, /<script>|\son[a-z]+="/i, 'script ou gestionnaire en ligne dans index.html');
  assert.match(html, /<script src="\/app\.js"><\/script>/);
});

test('tableau de bord : aucune ressource externe (tout reste en local)', () => {
  assert.doesNotMatch(html, /<script[^>]+src=["']https?:/i, 'script externe');
  assert.doesNotMatch(html, /<link[^>]+href=["']https?:/i, 'feuille de style externe');
});

test('tableau de bord : chaque #id recherché existe dans la page', () => {
  const ids = new Set([...(html + js).matchAll(/\bid="([\w-]+)"/g)].map((m) => m[1]));
  const refs = new Set([...js.matchAll(/\$\('#([\w-]+)'\)|getElementById\('([\w-]+)'\)/g)].map((m) => m[1] || m[2]));
  assert.ok(refs.size > 0);
  const missing = [...refs].filter((r) => !ids.has(r));
  assert.deepEqual(missing, [], `éléments introuvables : ${missing.join(', ')}`);
});

test('tableau de bord : chaque route /api appelée existe dans le serveur', () => {
  const routes = new Set([...server.matchAll(/'(?:GET|POST) (\/api\/[^']+)'/g)].map((m) => m[1]));
  const calls = new Set([...js.matchAll(/api\('(\/api\/[^'?]+)/g)].map((m) => m[1]));
  assert.ok(calls.size > 0 && routes.size > 0);
  const unknown = [...calls].filter((c) => !routes.has(c));
  assert.deepEqual(unknown, [], `routes inconnues du serveur : ${unknown.join(', ')}`);
});
