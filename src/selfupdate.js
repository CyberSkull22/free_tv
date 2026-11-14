'use strict';
// Mise à jour de FREE_TV lui-même (code + listes de paquets) : git pull --ff-only, rien d'autre.
// Refuse si le dossier contient des modifications locales, et refuse un code dont le dernier
// commit n'est pas signé par une clé de confiance : un compte GitHub piraté ne suffit pas
// à pousser du code chez les utilisateurs.
//
// Clés de confiance : le fichier allowed_signers à la racine (clés SSH, format git), tel qu'il est
// AVANT la mise à jour, plus le trousseau GPG local. Une mise à jour ne peut donc pas ajouter
// sa propre clé pour se faire accepter.
const { execFile } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const { ROOT } = require('./adb');

const SIGNERS = path.join(ROOT, 'allowed_signers');

function git(...args) {
  return new Promise((resolve) => {
    execFile('git', ['-C', ROOT, ...args], { timeout: 60000, windowsHide: true }, (err, stdout, stderr) => {
      resolve({ code: err ? (typeof err.code === 'number' ? err.code : 1) : 0, out: String(stdout || '').trim(), err: String(stderr || '').trim() });
    });
  });
}

/** Le commit distant suivi est-il signé par une clé de confiance ? */
async function verifyUpstream(ref = '@{u}') {
  const cfg = [];
  try {
    const keys = fs.readFileSync(SIGNERS, 'utf8').split('\n').filter((l) => l.trim() && !l.trim().startsWith('#'));
    if (keys.length) cfg.push('-c', `gpg.ssh.allowedSignersFile=${SIGNERS}`);
  } catch { /* pas de fichier : seul le trousseau GPG local compte */ }
  const r = await git(...cfg, 'verify-commit', ref);
  return { ok: r.code === 0, detail: (r.err || r.out).split('\n').filter(Boolean).pop() || '' };
}

const UNSIGNED_HELP = 'Le dernier commit distant n\'est pas signé par une clé de confiance (allowed_signers). '
  + 'Ça peut venir d\'un dépôt piraté. Vérifie l\'historique sur GitHub ; si tu lui fais confiance : freetv update --allow-unsigned';

const version = () => { try { return require('../package.json').version; } catch { return '?'; } };

async function run({ checkOnly = false, allowUnsigned = false } = {}) {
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
  // On vérifie puis on intègre CE commit précis : pas de second téléchargement entre les deux.
  const sha = (await git('rev-parse', '@{u}')).out;
  const signed = await verifyUpstream(sha);
  if (checkOnly) {
    return { ok: true, updated: false, behind, signed: signed.ok,
      message: `${behind} mise(s) à jour disponible(s)${signed.ok ? ', signée(s)' : ', NON SIGNÉE(S)'}. Lance : freetv update` };
  }
  if (!signed.ok && !allowUnsigned) return { ok: false, signed: false, message: `${UNSIGNED_HELP}${signed.detail ? ` (${signed.detail})` : ''}` };
  const dirty = await git('status', '--porcelain', '--untracked-files=no');
  if (dirty.out) return { ok: false, message: 'Modifications locales non enregistrées : commit ou stash avant de mettre à jour.' };
  const pulled = await git('merge', '--ff-only', '--quiet', sha);
  if (pulled.code !== 0) return { ok: false, message: `Mise à jour impossible (historique divergent ?) : ${pulled.err.split('\n')[0]}` };
  return { ok: true, updated: true, behind, version: version(), message: `Mis à jour (${behind} commit(s), v${version()}). Relance FREE_TV. Après une mise à jour des listes, lance « freetv check » pour voir ce qui change sur la TV.` };
}

module.exports = { run, verifyUpstream, SIGNERS };
