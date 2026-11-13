'use strict';
// Journal des changements : chaque action écrit AVANT/APRES dans backups/,
// ce qui permet de tout annuler (paquets réactivés, réglages remis à leur valeur d'origine).
const fs = require('node:fs');
const path = require('node:path');
const { ROOT, sh, q, checkPkg } = require('./adb');

const DIR = process.env.FREETV_BACKUPS || path.join(ROOT, 'backups');
const FILE_RE = /^[0-9TZ-]+_[a-z]+\.json$/;
const SETTING_RE = /^[A-Za-z0-9_.:]+$/;

function write(serial, action, data) {
  fs.mkdirSync(DIR, { recursive: true });
  const ts = new Date().toISOString().replace(/[:.]/g, '-');
  const name = `${ts}_${action}.json`;
  const entry = { serial, action, date: new Date().toISOString(), packages: [], settings: [], ...data };
  fs.writeFileSync(path.join(DIR, name), JSON.stringify(entry, null, 2));
  return name;
}

function list() {
  if (!fs.existsSync(DIR)) return [];
  return fs.readdirSync(DIR).filter((f) => FILE_RE.test(f)).sort().reverse().map((file) => {
    try {
      const e = JSON.parse(fs.readFileSync(path.join(DIR, file), 'utf8'));
      return {
        file, serial: e.serial, action: e.action, date: e.date, restoredAt: e.restoredAt || null,
        packages: e.packages || [], settings: (e.settings || []).map((s) => `${s.ns}/${s.key}`),
      };
    } catch { return null; }
  }).filter(Boolean);
}

async function restore(serial, file) {
  if (!FILE_RE.test(String(file))) throw new Error('Nom de sauvegarde invalide.');
  const full = path.join(DIR, file);
  const e = JSON.parse(fs.readFileSync(full, 'utf8'));
  const log = [];
  for (const pkg of e.packages || []) {
    const out = await sh(serial, `pm enable --user 0 ${checkPkg(pkg)}`);
    log.push({ what: pkg, ok: /new state: enabled/.test(out), detail: out });
  }
  for (const s of (e.settings || []).slice().reverse()) {
    if (!['global', 'secure', 'system'].includes(s.ns) || !SETTING_RE.test(s.key)) continue;
    const cmd = s.before === null || s.before === 'null'
      ? `settings delete ${s.ns} ${s.key}`
      : `settings put ${s.ns} ${s.key} ${q(s.before)}`;
    const out = await sh(serial, cmd);
    log.push({ what: `${s.ns}/${s.key}`, ok: !/exception|error/i.test(out), detail: out || `→ ${s.before}` });
  }
  e.restoredAt = new Date().toISOString();
  fs.writeFileSync(full, JSON.stringify(e, null, 2));
  return log;
}

module.exports = { write, list, restore, DIR };
