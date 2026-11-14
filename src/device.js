'use strict';
const { sh } = require('./adb');

function parseProps(out) {
  const props = {};
  for (const m of out.matchAll(/^\[([^\]]+)\]: \[(.*)\]$/gm)) props[m[1]] = m[2];
  return props;
}

const BRANDS = [
  ['xiaomi', /xiaomi|redmi|mitv|^mi$|poco/i],
  ['sony', /sony|bravia/i],
  ['philips', /philips|tpv|tpvision/i],
  ['tcl', /tcl|thomson|iffalcon/i],
  ['hisense', /hisense|vidaa/i],
  ['amazon', /amazon/i],
  ['nvidia', /nvidia/i],
  ['google', /google|chromecast/i],
];

function brandKey(props) {
  const s = `${props['ro.product.brand'] || ''} ${props['ro.product.manufacturer'] || ''}`;
  for (const [key, re] of BRANDS) if (re.test(s)) return key;
  return 'generic';
}

// Identifiant de marque plus fin, pour les listes communautaires (data/community.json) :
// la clé connue si elle existe (« Redmi » → xiaomi), sinon le premier mot de la marque (« Skyworth » → skyworth).
function brandId(name) {
  const key = brandKey({ 'ro.product.brand': name || '' });
  if (key !== 'generic') return key;
  const w = String(name || '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').match(/[a-z0-9]+/);
  return w ? w[0] : 'generic';
}

async function props(serial) {
  return parseProps(await sh(serial, 'getprop'));
}

async function info(serial) {
  const [p, mem, df, up, feat] = await Promise.all([
    props(serial),
    sh(serial, 'cat /proc/meminfo'),
    sh(serial, 'df /data'),
    sh(serial, 'cat /proc/uptime'),
    sh(serial, 'pm list features'),
  ]);
  const kb = (k) => { const m = mem.match(new RegExp(`^${k}:\\s+(\\d+)`, 'm')); return m ? Number(m[1]) : 0; };
  // df : dernière ligne = "<fs> <1K-blocks> <used> <available> <use%> <mount>"
  let storage = null;
  const last = df.split('\n').filter(Boolean).pop() || '';
  const f = last.trim().split(/\s+/);
  if (f.length >= 4 && /^\d+$/.test(f[1])) {
    storage = { totalKb: Number(f[1]), usedKb: Number(f[2]), freeKb: Number(f[3]) };
  }
  return {
    serial,
    brand: p['ro.product.brand'] || '?',
    manufacturer: p['ro.product.manufacturer'] || '?',
    model: p['ro.product.model'] || '?',
    device: p['ro.product.device'] || '?',
    brandKey: brandKey(p),
    brandId: brandId(p['ro.product.brand'] || p['ro.product.manufacturer']),
    android: p['ro.build.version.release'] || '?',
    sdk: Number(p['ro.build.version.sdk'] || 0),
    patch: p['ro.build.version.security_patch'] || '',
    fingerprint: p['ro.build.fingerprint'] || '',
    isTv: /android\.software\.leanback/.test(feat) || /tv/.test(p['ro.build.characteristics'] || ''),
    mem: { totalKb: kb('MemTotal'), availKb: kb('MemAvailable') || kb('MemFree') },
    storage,
    uptimeSec: Math.round(Number((up.split(/\s+/)[0]) || 0)),
    props: p,
  };
}

const strip = (out) => out.split('\n').map((l) => l.trim().replace(/^package:/, '')).filter((l) => /^[\w.]+$/.test(l));

async function packages(serial) {
  const [all, disabled, system, third] = await Promise.all([
    sh(serial, 'pm list packages --user 0'),
    sh(serial, 'pm list packages -d --user 0'),
    sh(serial, 'pm list packages -s --user 0'),
    sh(serial, 'pm list packages -3 --user 0'),
  ]);
  return {
    all: new Set(strip(all)),
    disabled: new Set(strip(disabled)),
    system: new Set(strip(system)),
    third: new Set(strip(third)),
  };
}

module.exports = { info, props, packages, brandKey, brandId, parseProps, BRANDS };
