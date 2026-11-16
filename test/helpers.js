'use strict';
// Environnement commun des tests : faux ADB, dossier temporaire, listes communautaires de test.
// Chaque fichier *.test.js tourne dans son propre processus (node --test) : il a donc son propre
// dossier temporaire et son propre état de TV simulée.
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'freetv-test-'));
process.env.FREETV_ADB = path.join(__dirname, 'mock-adb.js');
process.env.FREETV_MOCK_STATE = path.join(tmp, 'state.json');
process.env.FREETV_BACKUPS = path.join(tmp, 'backups');
process.env.FREETV_DNS_WAIT = '1';
// Appareils « validés » de test : le faux Xiaomi (Android 10) passe le garde-fou des appareils non essayés.
// Les tests de ce garde-fou changent de marque avec FREETV_MOCK_PROPS.
process.env.FREETV_DEVICES = path.join(tmp, 'devices.json');
fs.writeFileSync(process.env.FREETV_DEVICES, JSON.stringify({ validated: [{ brandKey: 'xiaomi', android: '10', note: 'faux ADB des tests' }] }));
// Listes communautaires de test (format de tools/import-cleanyourtv.js), au lieu de data/community.json.
const { parseList, build } = require('../tools/import-cleanyourtv');
process.env.FREETV_COMMUNITY = path.join(tmp, 'community.json');
fs.writeFileSync(process.env.FREETV_COMMUNITY, JSON.stringify(build([
  { id: 'xiaomi-mitv-a', tv: 'Mi TV A', brand: 'Redmi', os: 'Android TV 10', list: 'com.google.android.feedback # feedback\norg.videolan.vlc # lecteur\ncom.android.systemui # ne doit jamais sortir\n' },
  { id: 'sony-x', tv: 'Sony X', brand: 'Sony', os: 'Android TV 9', list: 'org.videolan.vlc\ndeezer.android.tv # Deezer\ncom.google.android.feedback # feedback\n' },
  { id: 'tcl-y', tv: 'TCL Y', brand: 'TCL', os: 'Google TV 11', list: '# org.videolan.vlc # gardé\ndeezer.android.tv # Deezer\n' },
], { name: 'CleanYourTV', repo: 'https://example.invalid', license: 'MIT' })));

const adb = require('../src/adb');
const device = require('../src/device');
const debloat = require('../src/debloat');
const tweaks = require('../src/tweaks');
const security = require('../src/security');
const apps = require('../src/apps');
const perf = require('../src/perf');
const journal = require('../src/journal');
const snapshot = require('../src/snapshot');
const updates = require('../src/updates');
const streaming = require('../src/streaming');
const selfupdate = require('../src/selfupdate');
const { start } = require('../src/server');

const S = '192.168.1.50:5555';
const mock = () => { try { return JSON.parse(fs.readFileSync(process.env.FREETV_MOCK_STATE, 'utf8')); } catch { return { disabled: [], calls: [], settings: {} }; } };
const reset = () => { try { fs.unlinkSync(process.env.FREETV_MOCK_STATE); } catch { /* neuf */ } };

test.beforeEach(reset);
test.after(() => fs.rmSync(tmp, { recursive: true, force: true }));
const resetSnapshots = () => fs.rmSync(path.join(tmp, 'backups', 'snapshots'), { recursive: true, force: true });

module.exports = { test, assert, fs, os, path, tmp, parseList, build, adb, device, debloat, tweaks, security, apps, perf, journal, snapshot, updates, streaming, selfupdate, start, S, mock, reset, resetSnapshots };
