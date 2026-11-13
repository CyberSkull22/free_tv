'use strict';
// Réglages système (vie privée / performances / sécurité), DNS anti-pub et actions de maintenance.
const { sh, q, exec, checkSerial, HOST_RE } = require('./adb');
const journal = require('./journal');

const TWEAKS = [
  { id: 'wifi_scan', group: 'privacy', risk: 'safe', label: 'Couper le scan Wi-Fi permanent',
    note: 'Android scanne les réseaux en continu pour la géolocalisation, même quand tu ne le demandes pas.',
    settings: [['global', 'wifi_scan_always_enabled', '0']] },
  { id: 'ble_scan', group: 'privacy', risk: 'safe', label: 'Couper le scan Bluetooth permanent',
    note: 'Même mécanisme côté Bluetooth. La télécommande reste appairée.',
    settings: [['global', 'ble_scan_always_enabled', '0']] },
  { id: 'crash_reports', group: 'privacy', risk: 'safe', label: 'Ne plus proposer l\'envoi de rapports d\'erreur',
    note: '', settings: [['global', 'send_action_app_error', '0']] },
  { id: 'net_reco', group: 'privacy', risk: 'safe', label: 'Désactiver les recommandations de réseaux',
    note: 'Service de notation des réseaux Wi-Fi ouverts.', settings: [['global', 'network_recommendations_enabled', '0']] },

  { id: 'anim_fast', group: 'perf', risk: 'safe', label: 'Animations x0.5',
    note: 'L\'interface répond deux fois plus vite, sans rien casser.',
    settings: [['global', 'window_animation_scale', '0.5'], ['global', 'transition_animation_scale', '0.5'], ['global', 'animator_duration_scale', '0.5']] },
  { id: 'anim_off', group: 'perf', risk: 'caution', label: 'Animations coupées',
    note: 'Le plus rapide, mais quelques applis affichent des transitions brutales.',
    settings: [['global', 'window_animation_scale', '0'], ['global', 'transition_animation_scale', '0'], ['global', 'animator_duration_scale', '0']] },
  { id: 'freezer', group: 'perf', risk: 'caution', minSdk: 30, label: 'Geler les applis en arrière-plan',
    note: 'Les applis en cache ne consomment plus de CPU (Android 11+, effectif après redémarrage).',
    settings: [['global', 'cached_apps_freezer', 'enabled']] },

  { id: 'verify_apps', group: 'security', risk: 'safe', label: 'Vérifier toutes les applis installées (Play Protect)',
    note: 'Analyse aussi les APK installés par ADB ou clé USB.',
    settings: [['global', 'package_verifier_enable', '1'], ['global', 'verifier_verify_adb_installs', '1']] },
];

const DNS_PROVIDERS = {
  adguard: { label: 'AdGuard DNS', host: 'dns.adguard-dns.com', desc: 'Bloque pubs et traceurs. Le plus répandu.' },
  mullvad: { label: 'Mullvad DNS (adblock)', host: 'adblock.dns.mullvad.net', desc: 'Bloque pubs et traceurs, sans journaux.' },
};

const MANUAL = [
  'Paramètres > Préférences de l\'appareil > À propos > Mentions légales > Annonces : réinitialise puis désactive l\'identifiant publicitaire.',
  'Paramètres > Préférences de l\'appareil > Utilisation et diagnostics : désactive.',
  'Paramètres > Comptes > Google : coupe « Activité sur le Web et les applications » et la personnalisation des annonces.',
  'Paramètres > Préférences de l\'appareil > Localisation : désactive si tu n\'utilises pas la météo.',
  'Le DNS ne retire pas les pubs intégrées aux vidéos YouTube : seul un client alternatif le fait (à installer depuis l\'onglet APPS).',
];

async function getAll(serial, pairs) {
  if (!pairs.length) return [];
  const out = await sh(serial, pairs.map(([ns, key]) => `settings get ${ns} ${key}`).join('; '));
  const lines = out.split('\n');
  return pairs.map((_, i) => (lines[i] === undefined ? 'null' : lines[i].trim()));
}

async function status(serial, sdk = 99) {
  const pairs = TWEAKS.flatMap((t) => t.settings.map(([ns, key]) => [ns, key]));
  const values = await getAll(serial, pairs);
  let i = 0;
  return TWEAKS.map((t) => {
    const cur = t.settings.map(() => values[i++]);
    return {
      id: t.id, group: t.group, risk: t.risk, label: t.label, note: t.note,
      supported: !t.minSdk || sdk >= t.minSdk,
      active: t.settings.every(([, , v], k) => Number(cur[k]) === Number(v) || cur[k] === v),
      current: cur.join(' / '),
    };
  });
}

async function apply(serial, ids, sdk = 99) {
  const chosen = TWEAKS.filter((t) => ids.includes(t.id) && (!t.minSdk || sdk >= t.minSdk));
  if (chosen.length) await require('./snapshot').ensureOriginal(serial); // sauvegarde complète d'origine avant tout changement
  const record = [];
  const results = [];
  for (const t of chosen) {
    const before = await getAll(serial, t.settings);
    for (let k = 0; k < t.settings.length; k++) {
      const [ns, key, value] = t.settings[k];
      record.push({ ns, key, before: before[k] === 'null' ? null : before[k], after: value });
      await sh(serial, `settings put ${ns} ${key} ${q(value)}`);
    }
    const after = await getAll(serial, t.settings);
    results.push({ id: t.id, label: t.label, ok: t.settings.every(([, , v], k) => after[k] === v) });
  }
  const file = record.length ? journal.write(serial, 'tweaks', { settings: record }) : null;
  return { results, journal: file };
}

async function dnsStatus(serial) {
  const [mode, host] = await getAll(serial, [['global', 'private_dns_mode'], ['global', 'private_dns_specifier']]);
  return { mode: mode === 'null' ? 'opportunistic' : mode, host: host === 'null' ? '' : host, providers: DNS_PROVIDERS };
}

async function setDns(serial, choice, sdk = 99, opts = {}) {
  if (sdk < 28) throw new Error('Le DNS privé demande Android 9 ou plus. Sur cette TV, règle le DNS anti-pub sur ta box/routeur.');
  const [mode, host] = await getAll(serial, [['global', 'private_dns_mode'], ['global', 'private_dns_specifier']]);
  const before = [
    { ns: 'global', key: 'private_dns_specifier', before: host === 'null' ? null : host },
    { ns: 'global', key: 'private_dns_mode', before: mode === 'null' ? null : mode },
  ];
  await require('./snapshot').ensureOriginal(serial); // sauvegarde complète d'origine avant tout changement
  if (choice === 'off') {
    await sh(serial, 'settings put global private_dns_mode opportunistic');
    const file = journal.write(serial, 'dns', { settings: before });
    return { ok: true, host: '', verified: true, message: 'DNS privé remis en automatique.', journal: file };
  }
  const target = DNS_PROVIDERS[choice] ? DNS_PROVIDERS[choice].host : String(choice || '').trim().toLowerCase();
  if (!HOST_RE.test(target) || !target.includes('.') || /^[\d.]+$/.test(target)) {
    throw new Error('Nom d\'hôte DNS-over-TLS invalide (exemple : dns.adguard-dns.com).');
  }
  const streaming = require('./streaming');
  // Serveurs de Netflix, Deezer, etc. qui répondaient AVANT le changement : s'ils ne répondent
  // plus après, le filtre casse une appli de streaming.
  const baseline = opts.allowBlocked ? [] : (await streaming.checkHosts(serial)).filter((h) => h.state === 'ok').map((h) => h.host);
  const revert = async () => {
    await sh(serial, before[0].before === null ? 'settings delete global private_dns_specifier' : `settings put global private_dns_specifier ${q(before[0].before)}`);
    await sh(serial, `settings put global private_dns_mode ${q(before[1].before || 'opportunistic')}`);
  };
  await sh(serial, `settings put global private_dns_specifier ${q(target)}`);
  await sh(serial, 'settings put global private_dns_mode hostname');
  // Le mode « hostname » est strict : si le résolveur est injoignable, la TV n'a plus d'internet.
  // On teste donc une résolution et on revient en arrière en cas d'échec avéré.
  await new Promise((r) => setTimeout(r, Number(process.env.FREETV_DNS_WAIT || 3500)));
  const ping = await sh(serial, 'ping -c 1 -W 5 google.com', { timeout: 15000 });
  if (/unknown host|bad address|Name or service not known/i.test(ping)) {
    await revert();
    return { ok: false, host: target, verified: true, blocked: [], message: `La TV ne résout plus les noms avec ${target} : réglage annulé.`, journal: null };
  }
  const verified = /bytes from|1 received|1 packets received/i.test(ping);
  const blocked = baseline.length ? (await streaming.checkHosts(serial, baseline)).filter((h) => h.state === 'blocked').map((h) => h.host) : [];
  if (blocked.length) {
    await revert();
    return {
      ok: false, host: target, verified, blocked, journal: null,
      message: `${target} bloque ${blocked.join(', ')} (Netflix, Deezer… ne fonctionneraient plus) : réglage annulé. Choisis un autre résolveur.`,
    };
  }
  const file = journal.write(serial, 'dns', { settings: before });
  return {
    ok: true, host: target, verified, blocked: [], journal: file,
    message: verified ? `DNS anti-pub actif : ${target} (résolution testée, serveurs de streaming joignables).` : `DNS réglé sur ${target}. Test de connexion impossible depuis ADB : vérifie qu'une appli charge bien.`,
  };
}

const ACTIONS = {
  trim: { label: 'Vider les caches des applis', cmd: 'pm trim-caches 999999999999', timeout: 120000 },
  killbg: { label: 'Tuer les processus en arrière-plan', cmd: 'am kill-all', timeout: 30000 },
  dexopt: { label: 'Recompiler les applis (optimisation profonde, 5-15 min)', cmd: 'cmd package bg-dexopt-job', timeout: 20 * 60000 },
};

async function action(serial, id) {
  if (id === 'reboot') {
    await exec(['-s', checkSerial(serial), 'reboot'], { timeout: 15000 });
    return { ok: true, message: 'Redémarrage lancé. Reconnecte-toi dans une minute.' };
  }
  const a = ACTIONS[id];
  if (!a) throw new Error('Action inconnue.');
  const r = await sh(serial, a.cmd, { timeout: a.timeout });
  return { ok: !/exception|error|denied/i.test(r), message: r.split('\n').slice(0, 3).join(' ') || 'Terminé.' };
}

module.exports = { TWEAKS, DNS_PROVIDERS, MANUAL, ACTIONS, status, apply, dnsStatus, setDns, action, readSettings: getAll };
