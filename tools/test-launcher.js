#!/usr/bin/env node
'use strict';
// Tests Java du launcher (launcher/test) sur la JVM du PC : javac contre android.jar, puis java.
//   npm run test:launcher
// android.jar : ANDROID_HOME (CI) ou vendor\android-sdk (setup.ps1 -Launcher). JDK 8 ou plus.
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const root = path.join(__dirname, '..');

function androidJar() {
  for (const sdk of [process.env.ANDROID_HOME, process.env.ANDROID_SDK_ROOT, path.join(root, 'vendor', 'android-sdk')]) {
    const dir = sdk && path.join(sdk, 'platforms');
    if (!dir || !fs.existsSync(dir)) continue;
    const plats = fs.readdirSync(dir).filter((d) => /^android-\d+$/.test(d))
      .sort((a, b) => Number(b.split('-')[1]) - Number(a.split('-')[1]));
    for (const p of plats) {
      const jar = path.join(dir, p, 'android.jar');
      if (fs.existsSync(jar)) return jar;
    }
  }
  return null;
}

function javaFiles(dir) {
  const out = [];
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, e.name);
    if (e.isDirectory()) out.push(...javaFiles(full));
    else if (e.name.endsWith('.java')) out.push(full);
  }
  return out;
}

const jar = androidJar();
if (!jar) {
  console.error('android.jar introuvable : lance setup.ps1 -Launcher ou définis ANDROID_HOME.');
  process.exit(1);
}
const out = fs.mkdtempSync(path.join(os.tmpdir(), 'freetv-launcher-test-'));
try {
  const sources = [...javaFiles(path.join(root, 'launcher', 'src')), ...javaFiles(path.join(root, 'launcher', 'test'))];
  // Liste des fichiers dans un @fichier : la ligne de commande Windows est limitée à 8191 caractères.
  const list = path.join(out, 'sources.txt');
  fs.writeFileSync(list, sources.map((s) => `"${s.replace(/\\/g, '/')}"`).join('\n'));
  const javac = spawnSync('javac', ['-source', '8', '-target', '8', '-Xlint:-options', '-encoding', 'UTF-8',
    '-cp', jar, '-d', out, `@${list}`], { stdio: 'inherit' });
  if (javac.error || javac.status !== 0) {
    console.error(javac.error ? `javac introuvable : ${javac.error.message}` : 'javac a échoué.');
    process.exit(1);
  }
  const run = spawnSync('java', ['-Dfile.encoding=UTF-8', '-cp', [out, jar].join(path.delimiter), 'dev.freetv.launcher.LauncherTest'], { stdio: 'inherit' });
  process.exitCode = run.status === null ? 1 : run.status;
} finally {
  fs.rmSync(out, { recursive: true, force: true });
}
