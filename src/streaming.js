'use strict';
// Applis de streaming (Netflix, Deezer, Spotify…) : sont-elles installées, actives, lançables,
// et leurs serveurs répondent-ils avec le DNS actuel ? Sert aussi de garde-fou au debloat
// et au DNS anti-pub.
const { sh, checkPkg } = require('./adb');
const device = require('./device');
const apps = require('./apps');

// hosts : serveurs sans lesquels l'appli ne démarre pas ou ne lit rien.
const CATALOG = [
  { id: 'netflix', label: 'Netflix', pkgs: ['com.netflix.ninja', 'com.netflix.mediaclient'], helpers: ['com.netflix.partner.activation'], hosts: ['www.netflix.com', 'api-global.netflix.com'] },
  { id: 'deezer', label: 'Deezer', pkgs: ['deezer.android.tv', 'deezer.android.app'], hosts: ['api.deezer.com', 'www.deezer.com'] },
  { id: 'spotify', label: 'Spotify', pkgs: ['com.spotify.tv.android', 'com.spotify.music'], hosts: ['apresolve.spotify.com', 'spclient.wg.spotify.com'] },
  { id: 'prime', label: 'Prime Video', pkgs: ['com.amazon.amazonvideo.livingroom', 'com.amazon.avod.thirdpartyclient'], hosts: ['www.primevideo.com'] },
  { id: 'disney', label: 'Disney+', pkgs: ['com.disney.disneyplus'], hosts: ['www.disneyplus.com', 'disney.api.edge.bamgrid.com'] },
  { id: 'youtube', label: 'YouTube', pkgs: ['com.google.android.youtube.tv', 'com.google.android.youtube.tvmusic'], hosts: ['www.youtube.com', 'youtubei.googleapis.com'] },
  { id: 'appletv', label: 'Apple TV', pkgs: ['com.apple.atve.androidtv.appletv'], hosts: ['tv.apple.com'] },
  { id: 'canal', label: 'myCANAL', pkgs: ['com.canal.android.canal'], hosts: ['www.canalplus.com'] },
];
// Communs à toutes : test de connexion d'Android et fourniture des licences DRM (Widevine).
const GENERAL_HOSTS = ['connectivitycheck.gstatic.com', 'www.googleapis.com'];

const STREAMING_PKGS = new Set(CATALOG.flatMap((a) => a.pkgs));

function hostList() {
  return [...new Set([...GENERAL_HOSTS, ...CATALOG.flatMap((a) => a.hosts)])];
}

/** Une résolution refusée (NXDOMAIN, 0.0.0.0) = bloquée ; pas de réponse ICMP = inconnu, jamais alarmant. */
function classify(out) {
  if (/unknown host|bad address|Name or service not known|could not resolve|temporary failure in name resolution/i.test(out)) return 'blocked';
  if (/\(0\.0\.0\.0\)|from 0\.0\.0\.0/.test(out)) return 'blocked';
  if (/bytes from|1 received|1 packets received/i.test(out)) return 'ok';
  return 'unknown';
}

async function checkHosts(serial, hosts = hostList()) {
  return Promise.all(hosts.map(async (host) => {
    const out = await sh(serial, `ping -c 1 -W 3 ${host}`, { timeout: 12000 });
    return { host, state: classify(out) };
  }));
}

async function status(serial) {
  const [pkgs, list] = await Promise.all([device.packages(serial), apps.list(serial)]);
  const launchable = new Set(list.map((a) => a.pkg));
  const view = (p) => ({ pkg: p, state: pkgs.disabled.has(p) ? 'disabled' : 'enabled', launchable: launchable.has(p) });
  return CATALOG.map((a) => {
    const found = a.pkgs.filter((p) => pkgs.all.has(p)).map(view);
    const helpers = (a.helpers || []).filter((p) => pkgs.all.has(p)).map(view);
    let state; let detail;
    if (!found.length) { state = 'absent'; detail = 'Non installée (Play Store).'; }
    else if (found.every((f) => f.state === 'disabled')) { state = 'off'; detail = 'Désactivée : réactive-la.'; }
    else if (helpers.some((h) => h.state === 'disabled')) { state = 'warn'; detail = `Composant désactivé (${helpers.filter((h) => h.state === 'disabled').map((h) => h.pkg).join(', ')}) : la connexion ou le bouton de la télécommande peut échouer.`; }
    else if (!found.some((f) => f.state === 'enabled' && f.launchable)) { state = 'warn'; detail = 'Installée mais sans écran de lancement visible.'; }
    else { state = 'ok'; detail = 'Installée et lançable.'; }
    return { id: a.id, label: a.label, state, detail, packages: found, helpers };
  });
}

/** Réactive tout ce qui appartient aux applis de streaming et qui a été désactivé. */
async function fix(serial) {
  const pkgs = await device.packages(serial);
  const results = [];
  for (const a of CATALOG) {
    for (const p of [...a.pkgs, ...(a.helpers || [])]) {
      if (!pkgs.all.has(p) || !pkgs.disabled.has(p)) continue;
      if (!results.length) await require('./snapshot').ensureOriginal(serial);
      const out = await sh(serial, `pm enable --user 0 ${checkPkg(p)}`);
      results.push({ pkg: p, status: /new state: enabled/.test(out) ? 'enabled' : 'failed', detail: out.split('\n')[0].slice(0, 200) });
    }
  }
  return { results };
}

module.exports = { CATALOG, GENERAL_HOSTS, STREAMING_PKGS, hostList, classify, checkHosts, status, fix };
