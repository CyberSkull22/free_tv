'use strict';
// Faux binaire adb : simule une Xiaomi Mi TV (Android 10) pour tester sans matériel.
// L'état est conservé dans le fichier indiqué par FREETV_MOCK_STATE.
// Deux façons de l'appeler : comme un programme (node mock-adb.js devices), ou chargé dans le
// processus des tests par src/adb.js (run(args)) : bien plus rapide qu'un processus Node par commande.
const fs = require('node:fs');

const file = () => process.env.FREETV_MOCK_STATE;
const SERIAL = '192.168.1.50:5555';

function fresh() {
  const sys = [
    'android', 'com.android.systemui', 'com.android.tv.settings', 'com.android.providers.settings', 'com.android.vending',
    'com.google.android.gms', 'com.google.android.tvlauncher', 'com.google.android.tvrecommendations',
    'com.google.android.feedback', 'com.google.android.play.games', 'com.google.android.katniss',
    'com.google.android.inputmethod.latin', 'com.google.android.youtube.tv', 'com.netflix.ninja',
    'com.miui.tv.analytics', 'com.xiaomi.statistic', 'com.mitv.tvhome.atv', 'com.xiaomi.mitv.tvmanager',
    'com.xiaomi.mitv.updateservice', 'com.xiaomi.mitv.tvplayer', 'com.mediatek.tv.service', 'com.vendor.adservice.core',
    'com.sony.dtv.sonyselect', 'com.netflix.partner.activation', 'com.google.android.configupdater',
  ];
  return {
    connected: true, authorized: true, dnsWorks: true,
    system: sys, third: ['org.videolan.vlc', 'com.termux', 'deezer.android.tv'], disabled: [],
    settings: { 'secure/default_input_method': 'com.google.android.inputmethod.latin/.LatinIME', 'global/window_animation_scale': '1.0' },
    calls: [],
  };
}
const load = () => { try { return JSON.parse(fs.readFileSync(file(), 'utf8')); } catch { return fresh(); } };
const save = (s, before) => {
  const next = JSON.stringify(s);
  if (next === before) return;
  const tmp = file() + '.' + process.pid + '.tmp';
  fs.writeFileSync(tmp, next);
  for (let i = 0; i < 20; i++) { try { fs.renameSync(tmp, file()); return; } catch { /* lecteur concurrent : on retente */ } }
};
const READ_ONLY = /^(echo |getprop|cat |df |top |getenforce|pm list|settings get|cmd package (query|resolve)|dumpsys|appops|ping )/;

const PROPS = {
  'ro.product.brand': 'Xiaomi', 'ro.product.manufacturer': 'Xiaomi', 'ro.product.model': 'MiTV-MOOQ1', 'ro.product.device': 'tarzan',
  'ro.build.version.release': '10', 'ro.build.version.sdk': '29', 'ro.build.version.security_patch': '2021-03-05',
  'ro.build.fingerprint': 'Xiaomi/tarzan/tarzan:10/QTG3.200305.006/2591:user/release-keys', 'ro.build.tags': 'release-keys',
  'ro.build.characteristics': 'tv', 'ro.adb.secure': '1', 'ro.debuggable': '0', 'ro.secure': '1', 'ro.crypto.state': 'encrypted',
  'service.adb.tcp.port': '5555',
};
const LAUNCHABLE = {
  LEANBACK_LAUNCHER: { 'com.google.android.youtube.tv': '.MainActivity', 'com.netflix.ninja': '.MainActivity', 'org.videolan.vlc': '.StartActivity', 'deezer.android.tv': '.MainActivity', 'com.android.tv.settings': '.MainSettings', 'dev.freetv.launcher': '.MainActivity' },
  LAUNCHER: { 'com.termux': '.app.TermuxActivity', 'org.videolan.vlc': '.StartActivity' },
  HOME: { 'com.google.android.tvlauncher': '.MainActivity', 'com.android.tv.settings': '.FallbackHome', 'dev.freetv.launcher': '.MainActivity' },
};

function one(s, cmd) {
  const all = () => [...s.system, ...s.third];
  const enabled = (p) => all().includes(p) && !s.disabled.includes(p);
  const brief = (table) => Object.entries(table).filter(([p]) => enabled(p)).map(([p, c]) => `priority=0 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=false\n${p}/${c}`).join('\n');
  let m;
  // Numéro de série matériel : absent par défaut (comme certaines box), fixé par FREETV_MOCK_SERIALNO.
  // FREETV_MOCK_PROPS : JSON qui remplace des propriétés (autre marque, autre version d'Android).
  const props = { ...PROPS, ...(process.env.FREETV_MOCK_SERIALNO ? { 'ro.serialno': process.env.FREETV_MOCK_SERIALNO } : {}), ...JSON.parse(process.env.FREETV_MOCK_PROPS || '{}') };
  if ((m = cmd.match(/^echo (\S+)$/))) return m[1];
  if (cmd === 'getprop') return Object.entries(props).map(([k, v]) => `[${k}]: [${v}]`).join('\n');
  if ((m = cmd.match(/^getprop ([\w.]+)$/))) return props[m[1]] || '';
  if (cmd === 'cat /proc/meminfo') return 'MemTotal:        1433600 kB\nMemFree:           61200 kB\nMemAvailable:     180400 kB';
  if (cmd === 'df /data') return 'Filesystem     1K-blocks    Used Available Use% Mounted on\n/dev/block/dm-2  4980736 4608000    372736  93% /data';
  if (cmd === 'cat /proc/uptime') return '950400.12 1200000.00';
  if (cmd === 'pm list features') return 'feature:android.software.leanback\nfeature:android.hardware.wifi';
  if (cmd === 'getenforce') return 'Enforcing';
  if (cmd.startsWith('top ')) return 'Tasks: 300 total\n  PID USER  [%CPU] RES ARGS\n 1234 system 12.0 210M system_server';
  if ((m = cmd.match(/^pm list packages(.*)$/))) {
    const f = m[1];
    let list = all();
    if (/ -d\b/.test(f)) list = s.disabled.slice();
    if (/ -s\b/.test(f)) list = s.system.slice();
    if (/ -3\b/.test(f)) list = s.third.slice();
    if (/ -i\b/.test(f)) return list.map((p) => `package:${p}  installer=${p === 'com.termux' ? 'null' : 'com.android.vending'}`).join('\n');
    return list.map((p) => `package:${p}`).join('\n');
  }
  if ((m = cmd.match(/^pm disable-user --user 0 (\S+)$/))) {
    if (!all().includes(m[1])) return `Error: Unknown package: ${m[1]}`;
    if (!s.disabled.includes(m[1])) s.disabled.push(m[1]);
    // Coupure simulée : la connexion tombe après N changements d'état réussis (dropAfterChanges).
    if (typeof s.dropAfterChanges === 'number' && --s.dropAfterChanges <= 0) s.cutNext = true;
    return `Package ${m[1]} new state: disabled-user`;
  }
  if ((m = cmd.match(/^pm enable --user 0 (\S+)$/))) {
    s.disabled = s.disabled.filter((p) => p !== m[1]);
    return `Package ${m[1]} new state: enabled`;
  }
  if ((m = cmd.match(/^settings get (\w+) (\S+)$/))) return s.settings[`${m[1]}/${m[2]}`] ?? 'null';
  if ((m = cmd.match(/^settings put (\w+) (\S+) (.+)$/))) { s.settings[`${m[1]}/${m[2]}`] = m[3].replace(/^'|'$/g, ''); return ''; }
  if ((m = cmd.match(/^settings delete (\w+) (\S+)$/))) { delete s.settings[`${m[1]}/${m[2]}`]; return 'Deleted 1 rows'; }
  if (/^cmd package resolve-activity .*category\.HOME/.test(cmd)) {
    const pref = s.settings['mock/home'];
    const cands = Object.keys(LAUNCHABLE.HOME).filter(enabled);
    const pick = pref && enabled(pref) ? pref : (cands.find((p) => p !== 'com.android.tv.settings') || cands[0]);
    return pick ? `priority=0 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true\n${pick}/${LAUNCHABLE.HOME[pick]}` : 'No activity found';
  }
  if ((m = cmd.match(/^cmd package query-activities .*category\.(\w+)$/))) return brief(LAUNCHABLE[m[1]] || {});
  if (/^cmd package query-activities .*android\.settings\.SETTINGS$/.test(cmd)) return brief({ 'com.android.tv.settings': '.MainSettings' });
  if ((m = cmd.match(/^cmd package set-home-activity --user 0 (\S+)\/\S+$/))) { s.settings['mock/home'] = m[1]; return 'Success'; }
  if ((m = cmd.match(/^dumpsys package (\S+)$/))) return m[1] === 'com.xiaomi.mitv.tvplayer' ? 'requested permissions:\n  android.permission.TV_INPUT_HARDWARE: granted=true' : 'requested permissions:\n  android.permission.INTERNET';
  if (cmd.startsWith('appops query-op')) return 'com.termux';
  if (cmd.startsWith('ping ') && s.settings['global/private_dns_specifier'] === 'filter.example.net'
    && (process.env.FREETV_MOCK_BLOCKED || '').split(',').includes(cmd.split(' ').pop())) return `ping: unknown host ${cmd.split(' ').pop()}`;
  if (cmd.startsWith('ping ')) return s.dnsWorks && s.settings['global/private_dns_specifier'] !== 'broken.example.net' ? '64 bytes from 142.250.1.1: icmp_seq=1 ttl=115 time=9 ms\n1 packets transmitted, 1 received' : 'ping: unknown host google.com';
  if (/^(pm trim-caches|am kill-all|am force-stop|input |cmd package compile|cmd package bg-dexopt-job)/.test(cmd)) return '';
  if (cmd.startsWith('am start')) return 'Starting: Intent { act=android.intent.action.MAIN }';
  return `/system/bin/sh: ${cmd.split(' ')[0]}: not found`;
}

/** Exécute une commande adb simulée. Renvoie { code, out } ; out est un Buffer pour exec-out. */
function run(args) {
  const s = load();
  const before = JSON.stringify(s);
  let out = '';
  let code = 0;
  if (args[0] === 'devices') {
    out = `List of devices attached\n${s.connected && !s.offline ? `${SERIAL}\t${s.authorized ? 'device' : 'unauthorized'} product:tarzan model:MiTV_MOOQ1 device:tarzan transport_id:1\n` : ''}`;
  } else if (args[0] === 'connect') {
    s.connected = true; s.offline = false; out = `connected to ${args[1]}`;
  } else if (args[0] === 'disconnect') {
    s.connected = false; out = `disconnected ${args[1]}`;
  } else if (args[0] === 'pair') {
    out = `Successfully paired to ${args[1]}`;
  } else if (args[0] === '-s' && args[2] === 'shell') {
    if (s.offline) {
      out = 'error: device offline'; code = 1;
    } else {
      // Les commandes s'exécutent une à une : si la connexion tombe en route, le reste n'est jamais exécuté
      // et la sortie est tronquée, comme avec un vrai adb sur un Wi-Fi capricieux.
      const cmds = args[3].split(';');
      const outs = [];
      let ran = 0;
      for (const c of cmds) {
        if (s.cutNext && /^pm /.test(c.trim())) { s.offline = true; s.cutNext = false; break; }
        outs.push(one(s, c.trim().replace(/ 2>&1$/, '')));
        ran++;
      }
      const executed = cmds.slice(0, ran);
      if (!executed.every((c) => READ_ONLY.test(c.trim()))) s.calls.push(executed.join(';'));
      out = outs.join('\n');
      if (s.offline) code = 1;
    }
  } else if (args[0] === '-s' && args[2] === 'install') {
    if (!s.third.includes('dev.freetv.launcher')) s.third.push('dev.freetv.launcher');
    out = 'Performing Streamed Install\nSuccess';
  } else if (args[0] === '-s' && args[2] === 'uninstall') {
    s.third = s.third.filter((p) => p !== args[3]); out = 'Success';
  } else if (args[0] === '-s' && args[2] === 'exec-out') {
    // PNG 1x1 valide
    save(s, before);
    return { code: 0, out: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAAAAAA6fptVAAAACklEQVR4nGNgAAAAAgABSK+kcQAAAABJRU5ErkJggg==', 'base64') };
  } else if (args[0] === '-s' && args[2] === 'reboot') {
    out = '';
  } else { out = 'mock-adb: commande inconnue'; code = 1; }
  save(s, before);
  return { code, out: out + '\n' };
}

module.exports = { run, fresh };

if (require.main === module) {
  const r = run(process.argv.slice(2));
  process.stdout.write(r.out);
  process.exitCode = r.code;
}
