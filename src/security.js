'use strict';
// Audit de sécurité en lecture seule + verrouillage d'ADB en fin de session.
const { sh } = require('./adb');
const device = require('./device');

async function audit(serial) {
  const [p, settingsOut, installers, sideload, enforce] = await Promise.all([
    device.props(serial),
    sh(serial, [
      'settings get global package_verifier_enable',
      'settings get global verifier_verify_adb_installs',
      'settings get secure enabled_accessibility_services',
      'settings get global private_dns_mode',
      'settings get global private_dns_specifier',
      'settings get global adb_wifi_enabled',
    ].join('; ')),
    sh(serial, 'appops query-op REQUEST_INSTALL_PACKAGES allow'),
    sh(serial, 'pm list packages -3 -i --user 0'),
    sh(serial, 'getenforce'),
  ]);
  const [verifier, verifyAdb, a11y, dnsMode, dnsHost] = settingsOut.split('\n').map((l) => l.trim());
  const checks = [];
  const add = (id, label, status, detail, fix = '') => checks.push({ id, label, status, detail, fix });

  // 1. Authentification ADB
  if (p['ro.adb.secure'] === '1') add('adb_auth', 'Authentification ADB', 'ok', 'Chaque ordinateur doit être autorisé sur l\'écran de la TV.');
  else add('adb_auth', 'Authentification ADB', 'bad', 'ro.adb.secure=0 : n\'importe quel appareil du réseau peut prendre la main sans confirmation.', 'Coupe le débogage dès que tu as fini (bouton VERROUILLER).');

  // 2. Exposition réseau d'ADB
  const tcp = p['service.adb.tcp.port'] || p['persist.adb.tcp.port'] || '';
  add('adb_net', 'Débogage réseau', 'warn', `ADB écoute sur le réseau${tcp && tcp !== '-1' ? ` (port ${tcp})` : ''} tant que la session est ouverte.`, 'Normal pendant l\'utilisation de FREE_TV. Verrouille en fin de session.');

  // 3. Correctifs de sécurité
  const patch = p['ro.build.version.security_patch'] || '';
  const months = patch ? Math.floor((Date.now() - new Date(patch).getTime()) / (30.44 * 86400000)) : null;
  if (months === null || Number.isNaN(months)) add('patch', 'Correctifs de sécurité', 'info', 'Niveau de correctif inconnu.');
  else if (months > 24) add('patch', 'Correctifs de sécurité', 'bad', `Dernier correctif : ${patch} (${months} mois).`, 'Cherche une mise à jour firmware. Sinon : n\'installe que des applis de confiance.');
  else if (months > 12) add('patch', 'Correctifs de sécurité', 'warn', `Dernier correctif : ${patch} (${months} mois).`, 'Cherche une mise à jour firmware.');
  else add('patch', 'Correctifs de sécurité', 'ok', `Dernier correctif : ${patch}.`);

  // 4. Intégrité du système
  const tags = p['ro.build.tags'] || '';
  const vb = p['ro.boot.verifiedbootstate'] || '';
  if (p['ro.debuggable'] === '1' || p['ro.secure'] === '0' || /test-keys/.test(tags)) {
    add('build', 'Intégrité du firmware', 'bad', `Firmware de développement (tags=${tags || '?'}, debuggable=${p['ro.debuggable'] || '?'}). Fréquent sur les box no-name, parfois livrées avec des malwares.`, 'Évite d\'y connecter un compte Google principal ou des moyens de paiement.');
  } else if (vb && vb !== 'green') {
    add('build', 'Intégrité du firmware', 'warn', `Démarrage vérifié : ${vb}.`);
  } else add('build', 'Intégrité du firmware', 'ok', `Firmware de production${vb ? `, démarrage vérifié ${vb}` : ''}.`);

  // 5. SELinux
  if (/enforcing/i.test(enforce)) add('selinux', 'SELinux', 'ok', 'Enforcing.');
  else add('selinux', 'SELinux', /permissive|disabled/i.test(enforce) ? 'bad' : 'info', `État : ${enforce.split('\n')[0] || 'inconnu'}.`);

  // 6. Chiffrement
  const crypto = p['ro.crypto.state'] || '';
  add('crypto', 'Chiffrement du stockage', crypto === 'encrypted' ? 'ok' : 'info', crypto ? `État : ${crypto}.` : 'Non renseigné par l\'appareil.');

  // 7. Play Protect
  if (verifier === '0') add('verifier', 'Vérification des applis', 'bad', 'Play Protect est désactivé.', 'Active le réglage « Vérifier toutes les applis » ci-dessous.');
  else if (verifyAdb === '0') add('verifier', 'Vérification des applis', 'warn', 'Les APK installés par ADB ne sont pas analysés.', 'Active le réglage « Vérifier toutes les applis » ci-dessous.');
  else add('verifier', 'Vérification des applis', 'ok', 'Play Protect analyse les installations.');

  // 8. Sources inconnues
  const allowed = [...installers.matchAll(/^([A-Za-z0-9_.]+)\s*$/gm)].map((m) => m[1]).filter((x) => x.includes('.'));
  if (allowed.length) add('unknown_sources', 'Sources inconnues', 'warn', `Peuvent installer des APK : ${allowed.join(', ')}.`, 'Retire l\'autorisation dans Paramètres > Applis > Accès spécifiques > Installer des applis inconnues, sauf pour celles que tu utilises vraiment.');
  else add('unknown_sources', 'Sources inconnues', 'ok', 'Aucune appli n\'a le droit d\'installer des APK.');

  // 9. Services d'accessibilité (vecteur classique de malware)
  const services = a11y && a11y !== 'null' ? a11y.split(':').filter(Boolean) : [];
  if (services.length) add('a11y', 'Services d\'accessibilité', 'warn', `Actifs : ${services.join(', ')}. Ces services voient tout ce qui s'affiche et peuvent cliquer à ta place.`, 'Vérifie que tu les reconnais tous.');
  else add('a11y', 'Services d\'accessibilité', 'ok', 'Aucun service actif.');

  // 10. Applis hors Play Store
  const side = [];
  for (const m of sideload.matchAll(/^package:(\S+)\s+installer=(\S+)/gm)) {
    if (m[2] !== 'com.android.vending') side.push(m[1]);
  }
  if (side.length) add('sideload', 'Applis hors Play Store', 'info', `${side.length} appli(s) : ${side.join(', ')}.`, 'Normal si c\'est toi qui les as installées. Désinstalle celles que tu ne reconnais pas.');
  else add('sideload', 'Applis hors Play Store', 'ok', 'Toutes les applis viennent du Play Store.');

  // 11. DNS filtrant
  if (dnsMode === 'hostname' && dnsHost && dnsHost !== 'null') add('dns', 'DNS chiffré et filtrant', 'ok', `DNS-over-TLS : ${dnsHost}.`);
  else add('dns', 'DNS chiffré et filtrant', 'warn', 'Les requêtes DNS passent en clair par le fournisseur d\'accès, sans filtrage.', 'Active un DNS anti-pub dans l\'onglet PRIVACY.');

  const bad = checks.filter((c) => c.status === 'bad').length;
  const warn = checks.filter((c) => c.status === 'warn').length;
  return { score: Math.max(0, 100 - bad * 15 - warn * 6), bad, warn, checks };
}

/** Coupe le débogage. La connexion se ferme : il faudra le réactiver sur la TV pour revenir. */
async function lock(serial) {
  await require('./snapshot').ensureOriginal(serial); // sauvegarde complète d'origine avant tout changement
  await sh(serial, 'settings put global adb_wifi_enabled 0');
  await sh(serial, 'settings put global adb_enabled 0', { timeout: 8000 });
  return { ok: true, message: 'Débogage coupé. Pour réutiliser FREE_TV, réactive « Débogage USB/réseau » dans les options pour les développeurs de la TV.' };
}

module.exports = { audit, lock };
