'use strict';
// Applications : liste (y compris les applis « téléphone » invisibles sur l'accueil TV),
// lancement, arrêt, installation d'APK, télécommande et capture d'écran.
const fs = require('node:fs');
const path = require('node:path');
const { ROOT, sh, q, exec, checkPkg, checkSerial } = require('./adb');
const device = require('./device');

const LAUNCHER_PKG = 'dev.freetv.launcher';
const LAUNCHER_APK = path.join(ROOT, 'launcher', 'build', 'freetv-launcher.apk');

const LABELS = {
  'com.google.android.youtube.tv': 'YouTube', 'com.netflix.ninja': 'Netflix', 'com.amazon.amazonvideo.livingroom': 'Prime Video',
  'com.disney.disneyplus': 'Disney+', 'com.spotify.tv.android': 'Spotify', 'org.videolan.vlc': 'VLC', 'org.xbmc.kodi': 'Kodi',
  'com.plexapp.android': 'Plex', 'com.android.vending': 'Play Store', 'com.android.tv.settings': 'Paramètres',
  'com.google.android.youtube.tvmusic': 'YouTube Music', 'tv.twitch.android.app': 'Twitch', 'com.canal.android.canal': 'myCANAL',
  'com.molotov.app': 'Molotov', 'fr.francetv.pluzz': 'france.tv', 'com.arte.arteplus7': 'ARTE', 'com.android.chrome': 'Chrome',
  'org.mozilla.firefox': 'Firefox', 'org.jellyfin.androidtv': 'Jellyfin', 'com.google.android.videos': 'Google TV',
  'deezer.android.tv': 'Deezer', 'deezer.android.app': 'Deezer', 'com.netflix.mediaclient': 'Netflix',
  'com.spotify.music': 'Spotify', 'com.amazon.avod.thirdpartyclient': 'Prime Video', 'com.apple.atve.androidtv.appletv': 'Apple TV',
  [LAUNCHER_PKG]: 'FREE_TV Launcher',
};

function pretty(pkg) {
  if (LABELS[pkg]) return LABELS[pkg];
  const parts = pkg.split('.').filter((s) => !/^(com|org|net|tv|android|app|apps|google|fr|io|de|air)$/.test(s));
  const s = parts[parts.length - 1] || pkg;
  return s.charAt(0).toUpperCase() + s.slice(1);
}

const parseComps = (out) => [...out.matchAll(/^\s*([A-Za-z0-9_.]+)\/([A-Za-z0-9_.$]+)\s*$/gm)].map((m) => ({ pkg: m[1], comp: `${m[1]}/${m[2]}` }));

async function list(serial) {
  const Q = 'cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.';
  const [tv, phone, pkgs] = await Promise.all([
    sh(serial, `${Q}LEANBACK_LAUNCHER`), sh(serial, `${Q}LAUNCHER`), device.packages(serial),
  ]);
  const map = new Map();
  for (const a of parseComps(tv)) if (!map.has(a.pkg)) map.set(a.pkg, { ...a, kind: 'tv' });
  for (const a of parseComps(phone)) if (!map.has(a.pkg)) map.set(a.pkg, { ...a, kind: 'android' });
  return [...map.values()]
    .map((a) => ({ ...a, label: pretty(a.pkg), system: pkgs.system.has(a.pkg) }))
    .sort((a, b) => a.label.localeCompare(b.label));
}

async function launch(serial, pkg) {
  checkPkg(pkg);
  const app = (await list(serial)).find((a) => a.pkg === pkg);
  if (!app) throw new Error('Cette appli n\'a pas d\'écran de lancement.');
  const cat = app.kind === 'tv' ? 'LEANBACK_LAUNCHER' : 'LAUNCHER';
  const out = await sh(serial, `am start -a android.intent.action.MAIN -c android.intent.category.${cat} -n ${q(app.comp)}`);
  return { ok: !/Error|Exception/.test(out), message: out.split('\n')[0] };
}

async function stop(serial, pkg) {
  await sh(serial, `am force-stop ${checkPkg(pkg)}`);
  return { ok: true, message: `${pkg} arrêté.` };
}

async function uninstall(serial, pkg) {
  checkPkg(pkg);
  const pkgs = await device.packages(serial);
  if (!pkgs.third.has(pkg)) throw new Error('Seules les applis installées par l\'utilisateur peuvent être désinstallées. Les applis système se désactivent dans DEBLOAT.');
  await require('./snapshot').ensureOriginal(serial); // sauvegarde complète d'origine avant tout changement
  const r = await exec(['-s', checkSerial(serial), 'uninstall', pkg], { timeout: 60000 });
  const txt = (r.out + r.err).trim();
  return { ok: /Success/.test(txt), message: txt.split('\n').pop() };
}

async function install(serial, file) {
  const full = path.resolve(String(file || '').replace(/^"|"$/g, ''));
  if (!/\.apk$/i.test(full) || !fs.existsSync(full) || !fs.statSync(full).isFile()) throw new Error('Fichier .apk introuvable.');
  await require('./snapshot').ensureOriginal(serial); // sauvegarde complète d'origine avant tout changement
  const r = await exec(['-s', checkSerial(serial), 'install', '-r', full], { timeout: 300000 });
  const txt = (r.out + r.err).trim();
  return { ok: /Success/.test(txt), message: txt.split('\n').pop().slice(0, 300) };
}

async function launcherStatus(serial) {
  const pkgs = await device.packages(serial);
  const home = await sh(serial, 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME');
  return {
    built: fs.existsSync(LAUNCHER_APK),
    installed: pkgs.all.has(LAUNCHER_PKG),
    isHome: new RegExp(`^\\s*${LAUNCHER_PKG.replace(/\./g, '\\.')}/`, 'm').test(home),
  };
}

async function installLauncher(serial) {
  if (!fs.existsSync(LAUNCHER_APK)) throw new Error('Le launcher n\'est pas encore compilé. Lance : powershell -ExecutionPolicy Bypass -File launcher\\build.ps1');
  const ins = await install(serial, LAUNCHER_APK);
  if (!ins.ok) return { ok: false, message: `Installation refusée : ${ins.message}` };
  const comp = `${LAUNCHER_PKG}/.MainActivity`;
  await sh(serial, `cmd package compile -m speed -f ${LAUNCHER_PKG}`, { timeout: 120000 });
  await sh(serial, `cmd package set-home-activity --user 0 ${comp}`);
  await sh(serial, `am start -a android.intent.action.MAIN -c android.intent.category.HOME -n ${comp}`);
  const st = await launcherStatus(serial);
  return {
    ok: st.installed, isHome: st.isHome,
    message: st.isHome
      ? 'FREE_TV est installé et répond à la touche Home.'
      : 'FREE_TV est installé et ouvert. Ta TV garde son accueil d\'origine sur la touche Home : pour basculer, désactive l\'accueil stock dans DEBLOAT (catégorie launcher). Le garde-fou l\'autorise maintenant qu\'un second launcher existe.',
  };
}

const KEYS = {
  up: 19, down: 20, left: 21, right: 22, ok: 23, back: 4, home: 3, menu: 82, play: 85,
  rew: 89, ff: 90, volup: 24, voldown: 25, mute: 164, power: 26, settings: 176, search: 84,
};

async function key(serial, name) {
  if (!(name in KEYS)) throw new Error('Touche inconnue.');
  await sh(serial, `input keyevent ${KEYS[name]}`);
  return { ok: true };
}

async function text(serial, value) {
  const s = String(value || '');
  if (!s || s.length > 200 || !/^[\x20-\x7E]+$/.test(s)) throw new Error('Texte ASCII uniquement (200 caractères max) : `input text` ne gère pas les accents.');
  await sh(serial, `input text ${q(s.replace(/ /g, '%s'))}`);
  return { ok: true };
}

async function screenshot(serial) {
  const r = await exec(['-s', checkSerial(serial), 'exec-out', 'screencap', '-p'], { binary: true, timeout: 20000 });
  if (!r.out || r.out.length < 8 || r.out[0] !== 0x89) throw new Error('Capture impossible (certaines applis vidéo bloquent la capture).');
  return r.out;
}

module.exports = { list, launch, stop, uninstall, install, installLauncher, launcherStatus, key, text, screenshot, KEYS, LAUNCHER_PKG };
