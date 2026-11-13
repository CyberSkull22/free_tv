'use strict';
// Mise à jour de FREE_TV lui-même (code + listes de paquets) : git pull --ff-only, rien d'autre.
// Refuse si le dossier contient des modifications locales.
const { execFile } = require('node:child_process');
const { ROOT } = require('./adb');

function git(...args) {
  return new Promise((resolve) => {
    execFile('git', ['-C', ROOT, ...args], { timeout: 60000, windowsHide: true }, (err, stdout, stderr) => {
      resolve({ code: err ? (typeof err.code === 'number' ? err.code : 1) : 0, out: String(stdout || '').trim(), err: String(stderr || '').trim() });
    });
  });
}

const version = () => { try { return require('../package.json').version; } catch { return '?'; } };

async function run({ checkOnly = false } = {}) {
  const inside = await git('rev-parse', '--is-inside-work-tree');
  if (inside.code !== 0) return { ok: false, message: 'Ce dossier n\'est pas un dépôt git (installé par archive ?). Re-télécharge FREE_TV pour le mettre à jour.' };
  const remote = await git('remote');
  if (!remote.out) return { ok: false, message: 'Aucun dépôt distant configuré. Ajoute-le : git remote add origin <url>' };
  const upstream = await git('rev-parse', '--abbrev-ref', '--symbolic-full-name', '@{u}');
  if (upstream.code !== 0) return { ok: false, message: 'La branche n\'a pas de branche distante suivie. Fais : git branch --set-upstream-to=origin/main' };
  const fetched = await git('fetch', '--quiet');
  if (fetched.code !== 0) return { ok: false, message: `Impossible de joindre le dépôt distant : ${fetched.err.split('\n')[0]}` };
  const behind = Number((await git('rev-list', '--count', 'HEAD..@{u}')).out) || 0;
  const ahead = Number((await git('rev-list', '--count', '@{u}..HEAD')).out) || 0;
  if (!behind) return { ok: true, updated: false, version: version(), message: `Déjà à jour (v${version()})${ahead ? `, ${ahead} commit(s) local(aux) non publiés` : ''}.` };
  if (checkOnly) return { ok: true, updated: false, behind, message: `${behind} mise(s) à jour disponible(s). Lance : freetv update` };
  const dirty = await git('status', '--porcelain', '--untracked-files=no');
  if (dirty.out) return { ok: false, message: 'Modifications locales non enregistrées : commit ou stash avant de mettre à jour.' };
  const pulled = await git('pull', '--ff-only', '--quiet');
  if (pulled.code !== 0) return { ok: false, message: `Mise à jour impossible (historique divergent ?) : ${pulled.err.split('\n')[0]}` };
  return { ok: true, updated: true, behind, version: version(), message: `Mis à jour (${behind} commit(s), v${version()}). Relance FREE_TV. Après une mise à jour des listes, lance « freetv check » pour voir ce qui change sur la TV.` };
}

module.exports = { run };
