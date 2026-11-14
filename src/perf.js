'use strict';
// Diagnostic de lenteur : mémoire, stockage, uptime, processus gourmands, et conseils chiffrés.
const { sh } = require('./adb');
const device = require('./device');
const { STREAMING_PKGS } = require('./streaming');

const gb = (kb) => (kb / 1048576).toFixed(1);

async function diagnose(serial) {
  const [info, pkgs, top] = await Promise.all([
    device.info(serial),
    device.packages(serial),
    sh(serial, 'top -b -n 1 -m 15', { timeout: 15000 }),
  ]);
  const advice = [];
  const memPct = info.mem.totalKb ? Math.round((info.mem.availKb / info.mem.totalKb) * 100) : null;
  const stoPct = info.storage && info.storage.totalKb ? Math.round((info.storage.freeKb / info.storage.totalKb) * 100) : null;

  if (stoPct !== null && stoPct < 10) advice.push({ level: 'bad', text: `Stockage presque plein (${stoPct}% libre, ${gb(info.storage.freeKb)} Go). C'est la première cause de lenteur sur Android TV : vide les caches et désinstalle des applis.` });
  else if (stoPct !== null && stoPct < 20) advice.push({ level: 'warn', text: `Stockage serré (${stoPct}% libre). Vide les caches.` });

  if (memPct !== null && memPct < 15) advice.push({ level: 'bad', text: `Mémoire saturée (${memPct}% disponible sur ${gb(info.mem.totalKb)} Go). Désactive le bloatware (DEBLOAT) puis redémarre.` });
  else if (memPct !== null && memPct < 30) advice.push({ level: 'warn', text: `Mémoire sous tension (${memPct}% disponible). Le debloat libérera des processus permanents.` });

  if (info.mem.totalKb && info.mem.totalKb < 1.6 * 1048576) advice.push({ level: 'warn', text: `Seulement ${gb(info.mem.totalKb)} Go de RAM : chaque service en moins compte. Vise le profil BALANCED ou MAX et un launcher léger.` });

  const days = Math.floor(info.uptimeSec / 86400);
  if (days >= 7) advice.push({ level: 'warn', text: `Allumée depuis ${days} jours sans redémarrage (la mise en veille n'en est pas un). Redémarre.` });

  // Applis lancées puis quittées qui continuent de tourner (Netflix garde souvent son lecteur actif).
  const background = await backgroundApps(serial, top, pkgs.third).catch(() => []);
  if (background.length) {
    const names = background.slice(0, 4).map((b) => `${b.label}${b.cpu !== null ? ` (${b.cpu}% CPU)` : ''}`).join(', ');
    const busy = background.some((b) => (b.cpu || 0) >= 10);
    advice.push({ level: busy ? 'warn' : 'info', text: `${background.length} appli(s) tournent en arrière-plan : ${names}${background.length > 4 ? '…' : ''}. Arrête-les dans APPS (bouton STOP) si tu ne t'en sers pas.` });
  }

  const enabledSystem = [...pkgs.system].filter((p) => !pkgs.disabled.has(p)).length;
  if (!advice.length) advice.push({ level: 'ok', text: 'Aucun goulot évident. Les animations x0.5 et le debloat donneront quand même un gain sensible.' });

  return {
    mem: { ...info.mem, freePct: memPct },
    storage: info.storage ? { ...info.storage, freePct: stoPct } : null,
    uptimeSec: info.uptimeSec,
    counts: { total: pkgs.all.size, system: pkgs.system.size, enabledSystem, third: pkgs.third.size, disabled: pkgs.disabled.size },
    top: /not found|inaccessible|Unknown option|usage:/i.test(top) ? '' : top.split('\n').slice(0, 16).join('\n'),
    background,
    advice,
  };
}

/** %CPU par nom de processus, lu dans la sortie de top (colonnes variables selon la version). */
function cpuByName(top) {
  const lines = String(top || '').split('\n');
  const h = lines.findIndex((l) => /PID/.test(l) && /CPU/.test(l));
  if (h < 0) return new Map();
  // « S[%CPU] » (toybox) colle deux colonnes dans l'en-tête : on les sépare.
  const cols = lines[h].trim().replace(/\[/g, ' ').replace(/\]/g, '').split(/\s+/);
  const ci = cols.findIndex((c) => /%?CPU/.test(c));
  const map = new Map();
  for (const l of lines.slice(h + 1)) {
    const f = l.trim().split(/\s+/);
    if (f.length < cols.length || ci < 0) continue;
    const name = f[f.length - 1];
    const v = Number(f[ci]);
    if (!Number.isNaN(v)) map.set(name, Math.max(v, map.get(name) || 0));
  }
  return map;
}

/**
 * Applis qui tournent alors qu'elles ne sont ni à l'écran ni l'accueil. Seulement les applis
 * installées par l'utilisateur et les applis de streaming : les services du constructeur
 * (entrées TV, télécommande…) doivent tourner, il ne faut surtout pas conseiller de les arrêter.
 */
async function backgroundApps(serial, top, third) {
  const [ps, resumed, home, launchable] = await Promise.all([
    sh(serial, 'ps -A -o NAME'),
    sh(serial, 'dumpsys activity activities | grep mResumedActivity'),
    sh(serial, 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME'),
    require('./apps').list(serial),
  ]);
  const running = new Set(ps.split('\n').map((l) => l.trim().split(':')[0]).filter(Boolean));
  const fg = (resumed.match(/ u0 ([\w.]+)\//) || [])[1] || '';
  const homePkg = ((home.match(/^\s*([\w.]+)\//m) || [])[1]) || '';
  const keep = new Set([fg, homePkg, 'com.android.vending', 'com.android.tv.settings', 'com.android.settings']);
  const cpu = cpuByName(top);
  return launchable
    .filter((a) => running.has(a.pkg) && !keep.has(a.pkg) && (third.has(a.pkg) || STREAMING_PKGS.has(a.pkg)))
    .map((a) => ({ pkg: a.pkg, label: a.label, cpu: cpu.has(a.pkg) ? cpu.get(a.pkg) : null }))
    .sort((a, b) => (b.cpu || 0) - (a.cpu || 0));
}

module.exports = { diagnose, cpuByName };
