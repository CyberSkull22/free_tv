'use strict';
// Diagnostic de lenteur : mémoire, stockage, uptime, processus gourmands, et conseils chiffrés.
const { sh } = require('./adb');
const device = require('./device');

const gb = (kb) => (kb / 1048576).toFixed(1);

async function diagnose(serial) {
  const [info, pkgs, top] = await Promise.all([
    device.info(serial),
    device.packages(serial),
    sh(serial, 'top -b -n 1 -m 8', { timeout: 15000 }),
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

  const enabledSystem = [...pkgs.system].filter((p) => !pkgs.disabled.has(p)).length;
  if (!advice.length) advice.push({ level: 'ok', text: 'Aucun goulot évident. Les animations x0.5 et le debloat donneront quand même un gain sensible.' });

  return {
    mem: { ...info.mem, freePct: memPct },
    storage: info.storage ? { ...info.storage, freePct: stoPct } : null,
    uptimeSec: info.uptimeSec,
    counts: { total: pkgs.all.size, system: pkgs.system.size, enabledSystem, third: pkgs.third.size, disabled: pkgs.disabled.size },
    top: /not found|inaccessible|Unknown option|usage:/i.test(top) ? '' : top.split('\n').slice(0, 16).join('\n'),
    advice,
  };
}

module.exports = { diagnose };
