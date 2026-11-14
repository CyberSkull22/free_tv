'use strict';
// Mode démo : lance le tableau de bord contre une TV simulée (aucun matériel touché).
//   node test/demo.js
const os = require('node:os');
const path = require('node:path');
const fs = require('node:fs');

const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'freetv-demo-'));
process.env.FREETV_ADB = path.join(__dirname, 'mock-adb.js');
process.env.FREETV_MOCK_STATE = path.join(dir, 'state.json');
process.env.FREETV_BACKUPS = path.join(dir, 'backups');
process.env.FREETV_DNS_WAIT = '300';
process.env.FREETV_PORT = process.env.FREETV_PORT || '7879';
require('../src/cli.js').main(['ui', '--no-open', ...process.argv.slice(2)]);
