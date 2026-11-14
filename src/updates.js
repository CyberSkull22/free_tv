'use strict';
// Les mises à jour restent-elles possibles ? Applis (Play Store), firmware (updater constructeur),
// et ce qu'une mise à jour système a remis en route par rapport au dernier nettoyage.
const { sh, checkPkg } = require('./adb');
const device = require('./device');
const debloat = require('./debloat');
const snapshot = require('./snapshot');

const BASE = [
  ['com.android.vending', 'Play Store (mises à jour des applis)'],
  ['com.google.android.gms', 'Services Google Play (mises à jour système et applis)'],
  ['com.google.android.configupdater', 'Mises à jour de configuration Google'],
];

async function status(serial) {
  const [info, pkgs] = await Promise.all([device.info(serial), device.packages(serial)]);
  const db = debloat.loadDb().filter((e) => e.cat === 'updater' && (e.brands === '*' || e.brands.includes(info.brandKey)));
  const items = [...BASE, ...db.map((e) => [e.pkg, e.label])]
    .filter(([p]) => pkgs.all.has(p))
    .map(([pkg, label]) => ({ pkg, label, state: pkgs.disabled.has(pkg) ? 'disabled' : 'enabled' }));
  const blocked = items.filter((i) => i.state === 'disabled');

  const months = info.patch ? Math.floor((Date.now() - new Date(info.patch).getTime()) / (30.44 * 86400000)) : null;
  const advice = [];
  if (blocked.length) advice.push({ level: 'bad', text: `Mises à jour bloquées : ${blocked.map((b) => b.label).join(' ; ')}. Clique « Autoriser les mises à jour ».` });
  else advice.push({ level: 'ok', text: 'Aucun service de mise à jour désactivé : applis et firmware peuvent se mettre à jour.' });
  if (months !== null && !Number.isNaN(months) && months > 12) advice.push({ level: 'warn', text: `Dernier correctif de sécurité : ${info.patch} (${months} mois). Cherche une mise à jour sur la TV : Paramètres > Préférences de l'appareil > À propos > Mise à jour du système.` });
  advice.push({ level: 'info', text: 'Les applis (Netflix, Deezer, Spotify…) se mettent à jour par le Play Store, que FREE_TV ne désactive jamais.' });

  let drift = null; let reference = null;
  try {
    reference = await snapshot.pick(serial);
    drift = await snapshot.diff(serial, snapshot.load(reference));
    drift = { file: reference, clean: drift.clean, toEnable: drift.toEnable, toDisable: drift.toDisable, home: drift.home, settings: drift.settings.length, addedSuspects: drift.addedSuspects };
  } catch { /* pas encore de sauvegarde */ }
  return { items, blocked: blocked.map((b) => b.pkg), months, patch: info.patch, advice, drift };
}

/** Réactive les services de mise à jour coupés, pour pouvoir installer un firmware. */
async function allow(serial) {
  const st = await status(serial);
  const results = [];
  if (st.blocked.length) await snapshot.ensureOriginal(serial); // sauvegarde complète d'origine avant tout changement
  for (const pkg of st.blocked) {
    const out = await sh(serial, `pm enable --user 0 ${checkPkg(pkg)}`);
    results.push({ pkg, status: /new state: enabled/.test(out) ? 'enabled' : 'failed', detail: out.split('\n')[0].slice(0, 200) });
  }
  return {
    results,
    message: results.length
      ? 'Mises à jour réactivées. Installe-les sur la TV, redémarre, puis lance « Vérifier » (onglet BACKUP) pour réappliquer ton nettoyage.'
      : 'Rien à réactiver : aucun service de mise à jour n\'était coupé.',
  };
}

module.exports = { status, allow };
