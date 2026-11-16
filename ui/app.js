// Script du tableau de bord (servi par src/server.js à /app.js, même session que la page).
// Séparé de index.html pour que la CSP puisse interdire tout script en ligne.
const $ = (s, r = document) => r.querySelector(s);
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const gb = (kb) => (kb / 1048576).toFixed(1);
const meter = (pct, n = 24) => { const f = Math.max(0, Math.min(n, Math.round((pct / 100) * n))); return '█'.repeat(f) + '░'.repeat(n - f); };
let S = { adb: false, devices: [], serial: null, lastHost: '' };
let view = 'device', pending = 0;

function log(msg, err) {
  const d = document.createElement('div');
  const t = new Date().toTimeString().slice(0, 8);
  d.innerHTML = `<span class="t">${t}</span> ${err ? '<span class="e"> ERR </span> ' : '> '}${esc(msg)}`;
  $('#log').append(d); $('#log').scrollTop = 1e9;
}
function busy(n) { pending += n; $('#busy').innerHTML = pending > 0 ? 'WORKING <span class="blink">█</span>' : ''; }

async function api(path, body) {
  busy(1);
  try {
    const r = await fetch(path, {
      method: body ? 'POST' : 'GET',
      headers: { 'X-FreeTV': '1', ...(body ? { 'Content-Type': 'application/json' } : {}) },
      body: body ? JSON.stringify(body) : undefined,
    });
    const j = await r.json();
    if (!j.ok) throw new Error(j.error || 'Erreur');
    return j.data;
  } finally { busy(-1); }
}
async function run(label, fn) {
  try { const r = await fn(); if (label) log(label); return r; }
  catch (e) { log(e.message, true); return null; }
}

const TABS = [
  ['device', 'Device'], ['debloat', 'Debloat'], ['privacy', 'Privacy'], ['perf', 'Perf'],
  ['security', 'Security'], ['apps', 'Apps'], ['remote', 'Remote'], ['backup', 'Backup'], ['backups', 'Undo'],
];

// ---- Personnalisation : gardée dans ce navigateur (localStorage), jamais envoyée à la TV ni au serveur.
const PREF_KEY = 'freetv.prefs.v1';
const THEMES = [['dark', 'Sombre'], ['light', 'Clair'], ['contrast', 'Contraste élevé'], ['oled', 'OLED (gris)'], ['auto', 'Auto (système)']];
const FONTS = {
  auto: ['Auto', ''],
  cascadia: ['Cascadia', '"Cascadia Mono", "Cascadia Code", '],
  jetbrains: ['JetBrains', '"JetBrains Mono", '],
  consolas: ['Consolas', 'Consolas, '],
  courier: ['Courier', '"Courier New", Courier, '],
};
// Actions épinglées dans l'en-tête : une commande en un clic, sans changer d'onglet.
const PINS = {
  trim: { label: 'Vider caches', run: async () => (await api('/api/action', { id: 'trim' })) },
  killbg: { label: 'Libérer RAM', run: async () => (await api('/api/action', { id: 'killbg' })) },
  snapshot: { label: 'Sauvegarder', run: async () => ({ ok: true, message: `Sauvegarde complète : ${(await api('/api/snapshots/create', { label: 'epingle' })).file}` }) },
  hosts: { label: 'Test streaming', run: async () => { const r = await api('/api/streaming/hosts', {}); const bad = r.hosts.filter((h) => h.state === 'blocked').length; return { ok: !bad, message: bad ? `${bad} serveur(s) de streaming bloqué(s) : voir APPS.` : 'Serveurs de streaming joignables.' }; } },
  home: { label: 'HOME', run: async () => { await api('/api/remote/key', { key: 'home' }); return { ok: true, message: 'Touche HOME envoyée.' }; } },
  play: { label: '►❚❚', run: async () => { await api('/api/remote/key', { key: 'play' }); return { ok: true, message: 'Lecture / pause envoyée.' }; } },
  mute: { label: 'MUTE', run: async () => { await api('/api/remote/key', { key: 'mute' }); return { ok: true, message: 'Muet envoyé.' }; } },
  reboot: { label: 'Reboot', ask: 'Redémarrer la TV maintenant ?', run: async () => (await api('/api/action', { id: 'reboot' })) },
  lock: { label: 'Verrouiller', ask: 'Couper le débogage ADB ?\n\nFREE_TV sera déconnecté. Tes réglages restent en place.', run: async () => (await api('/api/security/lock', {})), after: 'device' },
};
const PDEF = {
  theme: 'dark', zoom: 1, density: 1, font: 'auto', shadows: true, dither: true, blink: true, lead: true,
  tabs: TABS.map((t) => t[0]), hidden: [], start: 'last', last: 'device',
  log: 'normal', stamps: true, pins: [], names: {},
};
const PCHOICES = { theme: THEMES.map((t) => t[0]), zoom: [0.9, 1, 1.15, 1.3], density: [0.65, 1, 1.4], font: Object.keys(FONTS), log: ['min', 'normal', 'big'] };
function cleanPrefs(raw) {
  const p = { ...PDEF, ...(raw && typeof raw === 'object' ? raw : {}) };
  for (const [k, list] of Object.entries(PCHOICES)) if (!list.includes(p[k])) p[k] = PDEF[k];
  for (const k of ['shadows', 'dither', 'blink', 'lead', 'stamps']) p[k] = p[k] !== false;
  const ids = TABS.map((t) => t[0]);
  p.tabs = [...new Set((Array.isArray(p.tabs) ? p.tabs : []).filter((x) => ids.includes(x))), ...ids].filter((x, i, a) => a.indexOf(x) === i);
  p.hidden = (Array.isArray(p.hidden) ? p.hidden : []).filter((x) => ids.includes(x) && x !== 'device');
  if (p.start !== 'last' && !ids.includes(p.start)) p.start = 'last';
  if (!ids.includes(p.last)) p.last = 'device';
  p.pins = (Array.isArray(p.pins) ? p.pins : []).filter((x) => PINS[x]);
  const names = {};
  if (p.names && typeof p.names === 'object') for (const [k, v] of Object.entries(p.names)) if (typeof v === 'string' && v.trim()) names[String(k).slice(0, 80)] = v.trim().slice(0, 40);
  p.names = names;
  return p;
}
let P = (() => { try { return cleanPrefs(JSON.parse(localStorage.getItem(PREF_KEY) || '{}')); } catch { return cleanPrefs({}); } })();
const savePrefs = () => { try { localStorage.setItem(PREF_KEY, JSON.stringify(P)); } catch { /* navigation privée : réglages pour cette session seulement */ } };
function applyPrefs() {
  const r = document.documentElement;
  r.dataset.theme = P.theme;
  r.dataset.log = P.log;
  r.style.zoom = P.zoom === 1 ? '' : String(P.zoom);
  r.style.setProperty('--d', String(P.density));
  r.style.setProperty('--logh', P.log === 'big' ? '280px' : '132px');
  r.style.setProperty('--mono', `${FONTS[P.font][1]}ui-monospace, "Cascadia Mono", "JetBrains Mono", Consolas, "DejaVu Sans Mono", monospace`);
  r.classList.toggle('noshadow', !P.shadows);
  r.classList.toggle('nodither', !P.dither);
  r.classList.toggle('noblink', !P.blink);
  r.classList.toggle('nolead', !P.lead);
  r.classList.toggle('nostamps', !P.stamps);
  drawNav(); drawPins(); paintStatus();
}
function setPref(k, v) { P = cleanPrefs({ ...P, [k]: v }); savePrefs(); applyPrefs(); if (!$('#prefs').hidden) drawPrefs(); }
const visTabs = () => P.tabs.filter((id) => !P.hidden.includes(id)).map((id) => TABS.find((t) => t[0] === id));
const tvName = (d) => (d && P.names[d.serial]) || (d && d.model) || 'TV';

function drawPins() {
  $('#pins').innerHTML = P.pins.map((id) => `<button class="hb" data-pin="${id}" title="Action épinglée${PINS[id].ask ? ' (demande confirmation)' : ''}">${esc(PINS[id].label)}</button>`).join('');
}
$('#pins').addEventListener('click', async (e) => {
  const b = e.target.closest('[data-pin]'); if (!b) return;
  const a = PINS[b.dataset.pin];
  if (!S.serial) return log('Aucune TV connectée : ouvre l\'onglet DEVICE.', true);
  if (a.ask && !confirm(a.ask)) return;
  b.disabled = true;
  const r = await run('', a.run);
  b.disabled = false;
  if (r) log(r.message || `${a.label} : fait.`, r.ok === false);
  if (a.after || b.dataset.pin === 'reboot') { await refreshState(); nav(a.after || 'device'); }
});

function drawNav() {
  const v = visTabs();
  $('#nav').innerHTML = v.map(([id, name], i) =>
    `${i > 0 && (id === 'debloat' || id === 'apps') ? '<div class="sep dither" aria-hidden="true"></div>' : ''}<button data-v="${id}" class="${id === view ? 'cur' : ''}"${id === view ? ' aria-current="page"' : ''} title="${name}${i < 9 ? ` (touche ${i + 1})` : ''}">${name}${i < 9 ? `<kbd aria-hidden="true">${i + 1}</kbd>` : ''}</button>`).join('')
    + (P.hidden.includes(view) ? `<button data-v="${view}" class="cur" aria-current="page" title="Onglet masqué, ouvert par l'adresse">${esc(tabTitle(view))}</button>` : '');
}

// Panneau PERSO : chaque changement s'applique tout de suite.
const optRow = (k, label, choices) => `<div class="prow"><span>${label}</span><div class="row">${choices.map(([val, txt]) =>
  `<button class="b s ${P[k] === val ? 'on' : ''}" data-pk="${k}" data-pv='${esc(JSON.stringify(val))}' aria-pressed="${P[k] === val}">${esc(txt)}</button>`).join('')}</div></div>`;
const onOff = (k, label, on = 'Oui', off = 'Non') => optRow(k, label, [[true, on], [false, off]]);
function drawPrefs() {
  const tabRows = P.tabs.map((id, i) => {
    const hid = P.hidden.includes(id);
    return `<tr class="${hid ? 'off' : ''}"><td class="ck" data-tvis="${id}" title="${id === 'device' ? 'Toujours visible' : 'Afficher / masquer'}" role="checkbox" aria-checked="${!hid}" tabindex="0">${id === 'device' ? '[#]' : hid ? '[ ]' : '[x]'}</td>
      <td><b>${esc(tabTitle(id))}</b>${hid ? ' <span class="dim small">masqué</span>' : ''}</td>
      <td style="text-align:right;white-space:nowrap"><button class="b s" data-tmv="${id}:-1" ${i === 0 ? 'disabled' : ''} aria-label="Monter ${esc(tabTitle(id))}">▲</button> <button class="b s" data-tmv="${id}:1" ${i === P.tabs.length - 1 ? 'disabled' : ''} aria-label="Descendre ${esc(tabTitle(id))}">▼</button></td></tr>`;
  }).join('');
  $('#prefbox').innerHTML = `<div class="row"><h1 id="prefs-t" class="grow">Personnaliser</h1><button class="b s" data-pclose>Fermer [Échap]</button></div>
    <p class="dim small" style="margin:4px 0 0">Enregistré dans ce navigateur uniquement. Rien n'est envoyé à la TV.</p>
    <h2>Apparence</h2>
    ${optRow('theme', 'Thème', THEMES)}
    ${optRow('zoom', 'Échelle', [[0.9, '90 %'], [1, '100 %'], [1.15, '115 %'], [1.3, '130 %']])}
    ${optRow('density', 'Densité', [[0.65, 'Compacte'], [1, 'Normale'], [1.4, 'Aérée']])}
    ${optRow('font', 'Police', Object.entries(FONTS).map(([k, v]) => [k, v[0]]))}
    ${onOff('shadows', 'Ombres')}${onOff('dither', 'Trame')}${onOff('blink', 'Curseur clignotant')}${onOff('lead', 'Textes d\'aide', 'Afficher', 'Masquer')}
    <h2>Onglets</h2>
    <table class="tabl">${tabRows}</table>
    ${optRow('start', 'Au démarrage', [['last', 'Dernier ouvert'], ...visTabs().map(([id, n]) => [id, n])])}
    <h2>Actions épinglées</h2>
    <p class="dim small" style="margin:0 0 6px">Boutons dans l'en-tête, utilisables depuis n'importe quel onglet. Reboot et Verrouiller demandent toujours confirmation.</p>
    <div class="row">${Object.entries(PINS).map(([id, a]) => `<button class="b s ${P.pins.includes(id) ? 'on' : ''}" data-ppin="${id}" aria-pressed="${P.pins.includes(id)}">${P.pins.includes(id) ? '[x]' : '[ ]'} ${esc(a.label)}</button>`).join('')}</div>
    <h2>Journal</h2>
    ${optRow('log', 'Hauteur', [['min', 'Barre seule'], ['normal', 'Normale'], ['big', 'Grande']])}
    ${onOff('stamps', 'Horodatage')}
    ${Object.keys(P.names).length ? `<h2>Noms des TV</h2><table>${Object.entries(P.names).map(([s, n]) => `<tr><td><b>${esc(n)}</b></td><td class="dim small">${esc(s)}</td><td style="text-align:right"><button class="b s" data-unname="${esc(s)}">Oublier</button></td></tr>`).join('')}</table>` : ''}
    <h2>Profil</h2>
    <div class="row"><button class="b s" data-pexp>Exporter (.json)</button><button class="b s" data-pimp>Importer</button><button class="b s" data-preset>Tout réinitialiser</button>
      <input type="file" id="pfile" accept=".json,application/json" hidden></div>`;
}
const prefs = $('#prefs');
let prefsReturn = null;
const showPrefs = (on) => {
  if (on) { prefsReturn = document.activeElement; drawPrefs(); prefs.hidden = false; $('[data-pclose]').focus(); }
  else { prefs.hidden = true; if (prefsReturn) prefsReturn.focus(); }
};
$('#prefbtn').onclick = () => showPrefs(true);
prefs.addEventListener('click', (e) => {
  if (e.target === prefs) return showPrefs(false);
  const b = e.target.closest('button, [data-tvis]'); if (!b) return;
  const d = b.dataset;
  // Garde le focus clavier sur le même contrôle après le redessin.
  const refocus = (sel) => { const n = $(sel, prefs); if (n) n.focus(); return !!n; };
  if ('pclose' in d) return showPrefs(false);
  if (d.pk) { setPref(d.pk, JSON.parse(d.pv)); return refocus(`[data-pk="${d.pk}"].on`); }
  if (d.tvis && d.tvis !== 'device') { const h = new Set(P.hidden); h.has(d.tvis) ? h.delete(d.tvis) : h.add(d.tvis); setPref('hidden', [...h]); return refocus(`[data-tvis="${d.tvis}"]`); }
  if (d.tmv) {
    const [id, dir] = d.tmv.split(':'); const t = [...P.tabs]; const i = t.indexOf(id), j = i + Number(dir);
    if (j < 0 || j >= t.length) return;
    [t[i], t[j]] = [t[j], t[i]]; setPref('tabs', t);
    return refocus(`[data-tmv="${d.tmv}"]:not(:disabled)`) || refocus(`[data-tmv^="${id}:"]:not(:disabled)`);
  }
  if (d.ppin) { const s = new Set(P.pins); s.has(d.ppin) ? s.delete(d.ppin) : s.add(d.ppin); setPref('pins', Object.keys(PINS).filter((x) => s.has(x))); return refocus(`[data-ppin="${d.ppin}"]`); }
  if (d.unname) { const n = { ...P.names }; delete n[d.unname]; return setPref('names', n); }
  if ('pexp' in d) {
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([JSON.stringify(P, null, 2)], { type: 'application/json' }));
    a.download = 'freetv-perso.json'; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 1000);
    return log('Personnalisation exportée : freetv-perso.json');
  }
  if ('pimp' in d) return $('#pfile').click();
  if ('preset' in d) { if (!confirm('Revenir à l\'apparence, aux onglets et aux épingles par défaut ?\n\nLes noms donnés aux TV sont gardés.')) return; P = cleanPrefs({ names: P.names, last: P.last }); savePrefs(); applyPrefs(); drawPrefs(); return log('Personnalisation réinitialisée.'); }
});
prefs.addEventListener('keydown', (e) => { if ((e.key === 'Enter' || e.key === ' ') && e.target.dataset.tvis) { e.preventDefault(); e.target.click(); } });
prefs.addEventListener('change', async (e) => {
  if (e.target.id !== 'pfile' || !e.target.files[0]) return;
  try {
    const f = e.target.files[0];
    if (f.size > 65536) throw new Error('fichier trop gros');
    P = cleanPrefs(JSON.parse(await f.text())); savePrefs(); applyPrefs(); drawPrefs();
    log(`Personnalisation importée : ${f.name}`);
  } catch (err) { log(`Import impossible : ${err.message}`, true); }
});
$('#nav').addEventListener('click', (e) => { const b = e.target.closest('button[data-v]'); if (b) nav(b.dataset.v); });
$('#status').onclick = () => nav('device');
$('#logclear').onclick = () => { $('#log').innerHTML = ''; };

// Routage par l'adresse (#debloat…) : précédent / suivant du navigateur, favoris, rechargement.
const tabTitle = (v) => (TABS.find((t) => t[0] === v) || [v, v])[1];
const fromHash = () => {
  const h = decodeURIComponent(location.hash.slice(1));
  if (TABS.some((t) => t[0] === h)) return h;
  // Le nom affiché marche aussi : #undo mène à l'onglet UNDO (identifiant interne « backups »).
  const byName = TABS.find((t) => t[1].toLowerCase() === h.toLowerCase());
  if (byName) return byName[0];
  return P.start === 'last' ? P.last : P.start;
};
function nav(v) { if (location.hash.slice(1) === v) go(v); else location.hash = v; }
window.addEventListener('hashchange', () => go(fromHash()));

// Filtre texte d'une liste : chaque élément [data-q] est masqué s'il ne contient pas tous les mots tapés.
function filterBox(root, placeholder) {
  const box = document.createElement('div');
  box.className = 'filter';
  box.innerHTML = `<input type="text" data-filter placeholder="${esc(placeholder)}" aria-label="Filtrer"><span class="dim small" data-count></span>`;
  const input = box.querySelector('input'), count = box.querySelector('[data-count]');
  const apply = () => {
    const words = input.value.toLowerCase().split(/\s+/).filter(Boolean);
    let shown = 0, total = 0;
    root.querySelectorAll('[data-q]').forEach((el) => {
      total++;
      const ok = words.every((w) => el.dataset.q.includes(w));
      el.classList.toggle('hide', !ok); if (ok) shown++;
    });
    count.textContent = words.length ? `${shown} / ${total}` : '';
  };
  input.addEventListener('input', apply);
  input.addEventListener('keydown', (e) => { if (e.key === 'Escape') { input.value = ''; apply(); input.blur(); } });
  return box;
}

async function refreshState() {
  const s = await run('', () => api('/api/state'));
  if (s) S = s;
  paintStatus();
}
function paintStatus() {
  const el = $('#status');
  const d = S.devices.find((x) => x.serial === S.serial);
  el.className = d ? 'on' : '';
  el.textContent = !S.adb ? 'ADB MISSING' : d ? `● ${tvName(d)} @ ${d.serial}` : 'NO DEVICE';
}

let seq = 0;
async function go(v) {
  const mine = ++seq;
  view = v; drawNav();
  if (P.last !== v) { P.last = v; savePrefs(); }
  document.title = `FREE_TV · ${tabTitle(v).toUpperCase()}`;
  // Chaque affichage a son propre conteneur : un onglet encore en chargement quand on en change
  // écrit dans un conteneur détaché au lieu d'écraser le nouvel onglet.
  const m = document.createElement('section');
  $('#main').replaceChildren(m);
  if (v !== 'device' && !S.serial) {
    m.innerHTML = `<h1>${esc(v)}</h1><div class="box inv">AUCUNE TV CONNECTÉE — <a href="#device" style="color:inherit">ouvre l'onglet DEVICE</a> (touche 1).</div>`;
    return;
  }
  m.innerHTML = `<h1>${esc(v)}</h1><p class="dim">LOADING <span class="blink">█</span></p>`;
  try { await VIEWS[v](m); } catch (e) { if (mine === seq) { m.innerHTML = `<h1>${esc(v)}</h1><div class="box inv">${esc(e.message)}</div>`; log(e.message, true); } }
}

const riskTag = (r) => `<span class="tag ${r === 'safe' ? '' : 'fill'}">${esc(r)}</span>`;

function tweakBlock(list) {
  if (!list.length) return '';
  return `<table><tr><th></th><th>Réglage</th><th>Risque</th><th>Valeur</th></tr>${list.map((t) => `
    <tr class="${t.active || !t.supported ? 'off' : 'pick'}" data-tw="${esc(t.id)}">
      <td class="ck">${t.active ? '[■]' : t.supported ? '[ ]' : '[-]'}</td>
      <td><b>${esc(t.label)}</b>${t.note ? `<div class="dim small">${esc(t.note)}</div>` : ''}${t.supported ? '' : '<div class="dim small">Non supporté par cette version d\'Android.</div>'}</td>
      <td>${riskTag(t.risk)}</td><td class="dim small">${t.active ? 'ACTIF' : esc(t.current)}</td></tr>`).join('')}</table>
  <div class="row" style="margin-top:12px"><button class="b" data-apply-tw>Appliquer la sélection</button><span class="dim small">Clique une ligne pour la cocher. Tout est annulable dans UNDO.</span></div>`;
}
function wireTweaks(root, after) {
  const sel = new Set();
  root.querySelectorAll('tr.pick[data-tw]').forEach((tr) => tr.addEventListener('click', () => {
    const id = tr.dataset.tw; sel.has(id) ? sel.delete(id) : sel.add(id);
    tr.querySelector('.ck').textContent = sel.has(id) ? '[x]' : '[ ]';
  }));
  root.querySelectorAll('[data-apply-tw]').forEach((b) => b.addEventListener('click', async () => {
    if (!sel.size) return log('Aucun réglage sélectionné.', true);
    const r = await run('', () => api('/api/tweaks/apply', { ids: [...sel] }));
    if (r) { r.results.forEach((x) => log(`${x.ok ? 'OK ' : 'ÉCHEC '} ${x.label}`, !x.ok)); after(); }
  }));
}

const VIEWS = {
  async device(m) {
    await refreshState();
    let info = null;
    if (S.serial) info = await run('', () => api('/api/device'));
    m.innerHTML = `<h1>Device</h1><p class="lead">Connexion à la TV par ADB réseau. Rien n'est installé sur la TV pour le pilotage : tout passe par le canal de débogage officiel d'Android.</p>
    ${S.adb ? '' : `<div class="box inv"><b>ADB MANQUANT.</b> Ouvre PowerShell dans le dossier du projet et lance :<br>powershell -ExecutionPolicy Bypass -File setup.ps1</div>`}
    <div class="box"><div class="row">
      <input type="text" id="host" class="grow" placeholder="IP de la TV (ex. 192.168.1.42)" value="${esc(S.lastHost)}">
      <input type="text" id="port" value="5555" style="width:84px" aria-label="Port">
      <button class="b" id="connect">Connect</button><button class="b" id="find">Find TV</button></div>
      <div id="found" class="small dim" style="margin-top:10px"></div>
      <details style="margin-top:10px"><summary class="small">GOOGLE TV / CHROMECAST : APPAIRAGE « DÉBOGAGE SANS FIL »</summary>
        <p class="small dim">Options pour les développeurs &gt; Débogage sans fil &gt; « Associer l'appareil avec un code ». Recopie l'IP, le port d'appairage et le code affichés, puis connecte-toi avec le port indiqué sur l'écran principal du débogage sans fil.</p>
        <div class="row"><input type="text" id="pport" placeholder="port d'appairage" style="width:170px"><input type="text" id="pcode" placeholder="code à 6 chiffres" style="width:170px"><button class="b" id="pair">Pair</button></div></details>
    </div>
    ${S.devices.length ? `<h2>Appareils</h2><table><tr><th>Série</th><th>Modèle</th><th>État</th><th></th></tr>${S.devices.map((d) => `
      <tr><td>${esc(d.serial)}</td><td>${esc(d.model)}</td><td>${d.state === 'device' ? 'PRÊT' : d.state === 'unauthorized' ? '<span class="tag fill">ACCEPTE SUR LA TV</span>' : esc(d.state)}</td>
      <td>${d.serial === S.serial ? '<span class="tag fill">ACTIF</span>' : d.state === 'device' ? `<button class="b s" data-sel="${esc(d.serial)}">Select</button>` : ''}</td></tr>`).join('')}</table>` : ''}
    ${info ? `<h2>${esc(info.brand)} ${esc(info.model)}</h2><div class="box"><dl class="kv">
      <dt>Android</dt><dd>${esc(info.android)} · SDK ${info.sdk} · correctif ${esc(info.patch || '?')}</dd>
      <dt>Profil</dt><dd>${esc(info.brandKey)}${info.isTv ? '' : ' — <span class="tag fill">NE SE DÉCLARE PAS COMME UNE TV</span>'}</dd>
      <dt>RAM libre</dt><dd><span class="meter">${meter(info.mem.totalKb ? info.mem.availKb / info.mem.totalKb * 100 : 0)}</span> ${gb(info.mem.availKb)} / ${gb(info.mem.totalKb)} Go</dd>
      <dt>Stockage libre</dt><dd>${info.storage ? `<span class="meter">${meter(info.storage.freeKb / info.storage.totalKb * 100)}</span> ${gb(info.storage.freeKb)} / ${gb(info.storage.totalKb)} Go` : '?'}</dd>
      <dt>Uptime</dt><dd>${Math.floor(info.uptimeSec / 86400)} j ${Math.floor(info.uptimeSec % 86400 / 3600)} h</dd>
      <dt>Build</dt><dd class="small dim">${esc(info.fingerprint)}</dd>
      <dt>Nom affiché</dt><dd><div class="row" style="gap:6px"><input type="text" id="alias" maxlength="40" placeholder="${esc(info.model)}" value="${esc(P.names[S.serial] || '')}" aria-label="Nom affiché pour cette TV" style="width:220px"><button class="b s" id="aliasgo">OK</button><span class="dim small">ex. SALON, CHAMBRE — montré dans l'en-tête</span></div></dd></dl>
      <div class="row" style="margin-top:12px"><button class="b" id="disc">Disconnect</button></div></div>
      <div id="drift"></div>
      <h2>Ordre conseillé</h2><ol><li><b>PERF</b> — lis le diagnostic : il dit pourquoi la TV rame.</li><li><b>DEBLOAT</b> — profil BALANCED.</li><li><b>PRIVACY</b> — DNS anti-pub + réglages.</li><li><b>APPS</b> — installe le launcher FREE_TV.</li><li><b>SECURITY</b> — audit, puis VERROUILLER en partant.</li></ol>` : `
    <h2>Activer le débogage sur la TV</h2><ol>
      <li>Paramètres &gt; Préférences de l'appareil (ou Système) &gt; À propos.</li>
      <li>Appuie 7 fois sur « Build » (ou « Version du système d'exploitation Android TV »).</li>
      <li>Reviens en arrière &gt; Options pour les développeurs &gt; active « Débogage USB » et, s'il existe, « Débogage réseau / ADB ».</li>
      <li>Note l'IP de la TV : Paramètres &gt; Réseau &gt; ton réseau.</li>
      <li>Clique CONNECT ici, puis accepte la fenêtre « Autoriser le débogage » sur la TV.</li></ol>`}`;
    const doConnect = async (host, port) => {
      const r = await run('', () => api('/api/connect', { host, port: Number(port) || 5555 }));
      if (r) { log(r.ok ? `Connecté à ${r.target}` : `${r.message} [${r.state}]`, !r.ok); if (r.state === 'unauthorized') log('Accepte « Autoriser le débogage » sur l\'écran de la TV, puis reclique CONNECT.'); }
      go('device');
    };
    $('#connect').onclick = () => doConnect($('#host').value.trim(), $('#port').value.trim());
    $('#host').onkeydown = (e) => { if (e.key === 'Enter') $('#connect').click(); };
    $('#find').onclick = async () => {
      $('#found').textContent = 'Scan du réseau local…';
      const r = await run('', () => api('/api/find', {}));
      if (!r) return;
      $('#found').innerHTML = r.hosts.length ? 'Port ADB ouvert sur : ' + r.hosts.map((h) => `<button class="b s" data-h="${esc(h)}">${esc(h)}</button>`).join(' ') : 'Rien trouvé : active le débogage réseau sur la TV (voir ci-dessous).';
      $('#found').querySelectorAll('[data-h]').forEach((b) => b.onclick = () => { $('#host').value = b.dataset.h; });
    };
    $('#pair').onclick = async () => {
      const r = await run('', () => api('/api/pair', { host: $('#host').value.trim(), port: Number($('#pport').value), code: $('#pcode').value.trim() }));
      if (r) log(r.message, !r.ok);
    };
    m.querySelectorAll('[data-sel]').forEach((b) => b.onclick = async () => { await run('', () => api('/api/select', { serial: b.dataset.sel })); go('device'); });
    if ($('#disc')) $('#disc').onclick = async () => { await run('Déconnecté.', () => api('/api/disconnect', {})); go('device'); };
    // Dérive : certaines TV (TCL…) réactivent des applis au redémarrage. Chargé après coup pour ne pas ralentir l'onglet.
    if ($('#drift')) {
      const box = $('#drift');
      api('/api/drift').then((d) => {
        if (!box.isConnected || d.clean || !d.file) return;
        box.innerHTML = `<div class="box inv"><b>LA TV A CHANGÉ DEPUIS TA SAUVEGARDE</b> <span class="small">${esc(d.file)}</span>
          ${d.firmware ? '<p class="small">Mise à jour système détectée : vérifie les lignes « réactiver ».</p>' : ''}
          <pre style="color:inherit;margin:8px 0">${esc(d.lines.join('\n'))}</pre>
          <button class="b s" id="driftsync">Sync — remettre comme la sauvegarde</button></div>`;
        $('#driftsync').onclick = async () => {
          const r = await run('', () => api('/api/snapshots/sync', { file: d.file }));
          if (r) { r.log.forEach((l) => log(`${l.ok ? 'OK ' : 'ÉCHEC '} ${l.what} ${l.detail || ''}`, !l.ok)); log(r.after.clean ? 'La TV correspond de nouveau à la sauvegarde.' : 'Des différences restent : voir BACKUP.', !r.after.clean); }
          go('device');
        };
      }).catch(() => { /* pas de sauvegarde ou TV occupée : rien à afficher */ });
    }
    if ($('#aliasgo')) {
      const saveAlias = () => {
        const n = { ...P.names }, v = $('#alias').value.trim();
        if (v) n[S.serial] = v; else delete n[S.serial];
        setPref('names', n); log(v ? `Cette TV s'appelle maintenant ${v}.` : 'Nom personnalisé retiré.');
      };
      $('#aliasgo').onclick = saveAlias;
      $('#alias').onkeydown = (e) => { if (e.key === 'Enter') saveAlias(); };
    }
  },

  async debloat(m) {
    const d = await api('/api/debloat');
    const sel = new Set();
    const rows = (list) => list.map((c) => `
      <tr class="${c.state === 'disabled' || c.protected ? 'off' : 'pick'}" data-p="${esc(c.pkg)}" data-q="${esc(`${c.label} ${c.pkg} ${c.cat} ${c.risk}`.toLowerCase())}">
        <td class="ck">${c.state === 'disabled' ? '[■]' : c.protected ? '[#]' : '[ ]'}</td>
        <td><b>${esc(c.label)}</b><div class="dim small">${esc(c.pkg)}${c.note ? ' — ' + esc(c.note) : ''}${c.seen && c.cat !== 'community' ? ` — vu sur ${c.seen.total} modèle(s)${c.seen.brand ? ` dont ${c.seen.brand} ${esc(d.brandId)}` : ''}` : ''}${c.protected ? ` — PROTÉGÉ : ${esc(c.protected)}` : ''}${c.confirm && !c.protected ? ` — CONFIRMATION REQUISE : ${esc(c.confirm)}` : ''}</div></td>
        <td><span class="tag">${esc(c.cat)}</span></td><td>${riskTag(c.risk)}</td>
        <td>${c.state === 'disabled' ? `<button class="b s" data-en="${esc(c.pkg)}">Réactiver</button>` : ''}</td></tr>`).join('');
    m.innerHTML = `<h1>Debloat</h1><p class="lead">Désactive pubs, traceurs et applis imposées. Rien n'est désinstallé : chaque paquet est seulement désactivé et se réactive en un clic. Les composants vitaux (démarrage, HDMI, Wi-Fi, Play Store, accueil) sont verrouillés.</p>
    <div class="box"><dl class="kv"><dt>Marque</dt><dd>${esc(d.brandKey)}</dd><dt>Accueil actif</dt><dd>${esc(d.home || '?')}</dd><dt>Launchers</dt><dd>${esc(d.launchers.join(', ') || '?')}</dd></dl></div>
    <h2>Profils</h2><div class="row">${Object.entries(d.profiles).map(([id, p]) => `<button class="b" data-prof="${id}" title="${esc(p.desc)}">${esc(p.label)} · ${p.pkgs.length}</button>`).join('')}<button class="b" data-prof="none">Clear</button></div>
    <p class="dim small" id="profdesc" style="margin:10px 0 0">Choisis un profil, ajuste ligne par ligne, puis applique.</p>
    <div id="dbf"></div>
    <h2>Paquets reconnus (${d.candidates.length})</h2>
    ${d.candidates.length ? `<table><tr><th></th><th>Paquet</th><th>Type</th><th>Risque</th><th></th></tr>${rows(d.candidates)}</table>` : '<p class="dim">Aucun paquet de la base n\'est installé sur cette TV.</p>'}
    ${d.community.length ? `<h2>Listes communautaires (${d.community.length})</h2><p class="dim small">Paquets absents de la base FREE_TV mais désactivés par d'autres utilisateurs sur leur modèle (${esc(d.communitySource.name)}, ${d.communitySource.models} modèles). Triés par nombre de modèles de ta marque. Jamais présélectionnés : ce qui marche sur une autre TV peut casser la tienne. Détail : <code>freetv why &lt;paquet&gt;</code>.</p><table>${rows(d.community)}</table>` : ''}
    ${d.suspects.length ? `<h2>À vérifier (${d.suspects.length})</h2><p class="dim small">Paquets système absents de la base mais au nom évocateur. Jamais présélectionnés : cherche le nom avant de cocher.</p><table>${rows(d.suspects)}</table>` : ''}
    <div class="row" style="margin-top:18px"><button class="b" id="apply">Désactiver la sélection (0)</button><span class="dim small">[ ] actif · [x] sélectionné · [■] déjà désactivé · [#] verrouillé</span></div>`;
    $('#dbf').replaceWith(filterBox(m, 'filtrer : nom, paquet, type (ads, tracking…), risque — touche /'));
    const paint = () => {
      m.querySelectorAll('tr.pick').forEach((tr) => { tr.querySelector('.ck').textContent = sel.has(tr.dataset.p) ? '[x]' : '[ ]'; });
      $('#apply').textContent = `Désactiver la sélection (${sel.size})`;
    };
    m.querySelectorAll('tr.pick').forEach((tr) => tr.addEventListener('click', () => { const p = tr.dataset.p; sel.has(p) ? sel.delete(p) : sel.add(p); paint(); }));
    m.querySelectorAll('[data-prof]').forEach((b) => b.onclick = () => {
      sel.clear(); const p = d.profiles[b.dataset.prof];
      if (p) { p.pkgs.forEach((x) => sel.add(x)); $('#profdesc').textContent = p.desc; }
      paint();
    });
    m.querySelectorAll('[data-en]').forEach((b) => b.onclick = async (e) => {
      e.stopPropagation();
      const r = await run('', () => api('/api/debloat/enable', { pkgs: [b.dataset.en] }));
      if (r) { r.results.forEach((x) => log(`${x.pkg} : ${x.status}`, x.status !== 'enabled')); go('debloat'); }
    });
    $('#apply').onclick = async () => {
      if (!sel.size) return log('Aucun paquet sélectionné.', true);
      if (!confirm(`Désactiver ${sel.size} paquet(s) ?\n\nRéversible depuis l'onglet UNDO.`)) return;
      // Applis de streaming et services de mise à jour : seconde confirmation, nommée une par une.
      const risky = d.candidates.filter((c) => sel.has(c.pkg) && c.confirm);
      let confirmed = [];
      if (risky.length) {
        if (!confirm(`ATTENTION — ces paquets demandent une confirmation :\n\n${risky.map((c) => `• ${c.label} : ${c.confirm}`).join('\n')}\n\nLes désactiver quand même ?`)) return;
        confirmed = risky.map((c) => c.pkg);
      }
      // Appareil jamais essayé sur du vrai matériel : confirmation nommée avant de continuer.
      let untested = false;
      if (d.validated && !d.validated.ok) {
        if (!confirm(`APPAREIL NON VALIDÉ — ${d.validated.name}\n\nFREE_TV n'a jamais été essayé sur ce modèle (seul le faux ADB des tests). Les garde-fous restent actifs et tout est annulable, mais fais d'abord une sauvegarde (onglet BACKUP) et garde la télécommande à portée.\n\nContinuer quand même ?`)) return;
        untested = true;
      }
      const r = await run('', () => api('/api/debloat/apply', { pkgs: [...sel], confirm: confirmed, acceptUntested: untested }));
      if (!r) return;
      if (r.warning) log(r.warning, true);
      r.results.forEach((x) => log(`${x.pkg} : ${x.status}${x.detail ? ' — ' + x.detail : ''}`, !['disabled', 'already'].includes(x.status)));
      log(`${r.results.filter((x) => x.status === 'disabled').length} paquet(s) désactivé(s).${r.journal ? ' Journal : ' + r.journal : ''}`);
      go('debloat');
    };
  },

  async privacy(m) {
    const d = await api('/api/tweaks');
    const on = d.dns.mode === 'hostname' && d.dns.host;
    m.innerHTML = `<h1>Privacy</h1><p class="lead">Bloque pubs et traceurs au niveau du système, pour toutes les applis de la TV, sans rien installer.</p>
    <h2>DNS anti-pub</h2><div class="box ${on ? 'inv' : ''}"><b>${on ? `ACTIF : ${esc(d.dns.host)}` : 'INACTIF'}</b>
      <div class="small">${on ? 'Les domaines de pub et de pistage ne sont plus résolus, et tes requêtes DNS sont chiffrées (DNS-over-TLS).' : `Mode actuel : ${esc(d.dns.mode)}. Les requêtes DNS passent en clair chez ton fournisseur d'accès, sans filtrage.`}</div></div>
    ${d.sdk < 28 ? '<p class="dim">Le DNS privé demande Android 9 ou plus. Sur cette TV, configure un DNS filtrant sur ta box/routeur.</p>' : `
    <div class="row">${Object.entries(d.dns.providers).map(([id, p]) => `<button class="b" data-dns="${id}" title="${esc(p.desc)}">${esc(p.label)}</button>`).join('')}<button class="b" data-dns="off">Off</button></div>
    <div class="row" style="margin-top:12px"><input type="text" id="dnsc" class="grow" placeholder="autre résolveur DoT (ex. xxxxxx.dns.nextdns.io)"><button class="b" id="dnsgo">Utiliser</button></div>
    <p class="dim small">Après application, FREE_TV teste une résolution depuis la TV et annule tout seul si elle n'a plus d'internet.</p>`}
    <h2>Réglages système</h2>${tweakBlock(d.tweaks.filter((t) => t.group === 'privacy'))}
    <h2>À faire à la télécommande</h2><p class="dim small">Ces réglages appartiennent à ton compte Google : aucune commande ne peut les changer à ta place.</p><ul>${d.manual.map((x) => `<li>${esc(x)}</li>`).join('')}</ul>`;
    const set = async (choice) => { const r = await run('', () => api('/api/dns', { choice })); if (r) { log(r.message, !r.ok); go('privacy'); } };
    m.querySelectorAll('[data-dns]').forEach((b) => b.onclick = () => set(b.dataset.dns));
    if ($('#dnsgo')) $('#dnsgo').onclick = () => set($('#dnsc').value.trim());
    wireTweaks(m, () => go('privacy'));
  },

  async perf(m) {
    const [d, t] = await Promise.all([api('/api/perf'), api('/api/tweaks')]);
    const lv = { bad: '[FAIL]', warn: '[WARN]', ok: '[ OK ]' };
    m.innerHTML = `<h1>Perf</h1><p class="lead">Pourquoi la TV rame, et de quoi la soulager.</p>
    <div class="box"><dl class="kv">
      <dt>RAM libre</dt><dd><span class="meter">${meter(d.mem.freePct || 0)}</span> ${d.mem.freePct ?? '?'}% · ${gb(d.mem.availKb)} / ${gb(d.mem.totalKb)} Go</dd>
      <dt>Stockage libre</dt><dd>${d.storage ? `<span class="meter">${meter(d.storage.freePct || 0)}</span> ${d.storage.freePct}% · ${gb(d.storage.freeKb)} / ${gb(d.storage.totalKb)} Go` : '?'}</dd>
      <dt>Uptime</dt><dd>${Math.floor(d.uptimeSec / 86400)} j ${Math.floor(d.uptimeSec % 86400 / 3600)} h</dd>
      <dt>Paquets</dt><dd>${d.counts.enabledSystem} système actifs · ${d.counts.third} installés par toi · ${d.counts.disabled} désactivés</dd></dl></div>
    <h2>Diagnostic</h2>${d.advice.map((a) => `<div class="check"><span class="st ${a.level}">${lv[a.level]}</span><span>${esc(a.text)}</span></div>`).join('')}
    <h2>Réglages</h2>${tweakBlock(t.tweaks.filter((x) => x.group === 'perf'))}
    <h2>Maintenance</h2><div class="row">
      <button class="b" data-act="trim" title="Libère du stockage. Aucune donnée ni connexion perdue.">Vider les caches</button>
      <button class="b" data-act="killbg" title="Libère la RAM immédiatement.">Tuer l'arrière-plan</button>
      <button class="b" data-act="dexopt" title="Recompile les applis pour cet appareil. 5 à 15 minutes.">Optimisation profonde</button>
      <button class="b" data-act="reboot">Reboot</button></div>
    ${d.top ? `<h2>Processus gourmands</h2><div class="box"><pre>${esc(d.top)}</pre></div>` : ''}`;
    m.querySelectorAll('[data-act]').forEach((b) => b.onclick = async () => {
      const id = b.dataset.act;
      if (id === 'reboot' && !confirm('Redémarrer la TV maintenant ?')) return;
      if (id === 'dexopt' && !confirm('L\'optimisation profonde dure 5 à 15 minutes pendant lesquelles la TV est lente. Lancer ?')) return;
      b.disabled = true; log(`${b.textContent.trim()}…`);
      const r = await run('', () => api('/api/action', { id }));
      if (r) log(r.message, !r.ok);
      if (id === 'reboot') { await refreshState(); nav('device'); } else go('perf');
    });
    wireTweaks(m, () => go('perf'));
  },

  async security(m) {
    const [a, t] = await Promise.all([api('/api/security'), api('/api/tweaks')]);
    const lv = { bad: '[FAIL]', warn: '[WARN]', ok: '[ OK ]', info: '[INFO]' };
    m.innerHTML = `<h1>Security</h1><p class="lead">Audit en lecture seule de la TV. Rien n'est modifié tant que tu ne cliques pas.</p>
    <div class="box row"><div><div class="score">${a.score}<span style="font-size:20px">/100</span></div></div>
      <div class="grow"><span class="meter">${meter(a.score, 30)}</span><div class="dim small">${a.bad} point(s) critique(s) · ${a.warn} avertissement(s)</div></div></div>
    <h2>Contrôles</h2>${a.checks.map((c) => `<div class="check"><span class="st ${c.status}">${lv[c.status]}</span><span><b>${esc(c.label)}</b><br>${esc(c.detail)}${c.fix ? `<div class="dim small">→ ${esc(c.fix)}</div>` : ''}</span></div>`).join('')}
    <h2>Durcissement</h2>${tweakBlock(t.tweaks.filter((x) => x.group === 'security'))}
    <h2>Fin de session</h2><div class="box"><b>VERROUILLER LA TV</b><p class="small dim" style="margin:6px 0 12px">Coupe le débogage ADB : plus aucun appareil du réseau ne peut piloter la TV. À faire quand tu as fini. Pour revenir, réactive le débogage dans les options pour les développeurs.</p>
      <button class="b" id="lock">Verrouiller ADB</button></div>`;
    $('#lock').onclick = async () => {
      if (!confirm('Couper le débogage ADB ?\n\nFREE_TV sera déconnecté. Tes réglages restent en place.')) return;
      const r = await run('', () => api('/api/security/lock', {}));
      if (r) { log(r.message); await refreshState(); nav('device'); }
    };
    wireTweaks(m, () => go('security'));
  },

  async apps(m) {
    const [d, sv] = await Promise.all([api('/api/apps'), api('/api/streaming')]);
    const L = d.launcher;
    const SST = { ok: '[ OK ]', off: '[OFF ]', warn: '[WARN]', absent: '[ -- ]' };
    const needFix = sv.apps.some((a) => a.state === 'off' || a.state === 'warn');
    const tile = (a) => `<div class="app" data-q="${esc(`${a.label} ${a.pkg}`.toLowerCase())}"><div class="n">${esc(a.label)}</div><div class="p" title="${esc(a.pkg)}">${esc(a.pkg)}</div>
      <div class="row" style="gap:6px"><button class="b s" data-run="${esc(a.pkg)}">Run</button><button class="b s" data-stop="${esc(a.pkg)}">Stop</button>${a.system ? '' : `<button class="b s" data-del="${esc(a.pkg)}">Del</button>`}</div></div>`;
    const tv = d.apps.filter((a) => a.kind === 'tv'), ph = d.apps.filter((a) => a.kind === 'android');
    m.innerHTML = `<h1>Apps</h1><p class="lead">Toutes tes applis, y compris les applis Android « téléphone » que l'accueil d'origine cache.</p>
    <h2>Launcher FREE_TV</h2><div class="box ${L.isHome ? 'inv' : ''}">
      <b>${L.isHome ? 'ACTIF SUR LA TOUCHE HOME' : L.installed ? 'INSTALLÉ' : L.built ? 'PRÊT À INSTALLER' : 'PAS ENCORE COMPILÉ'}</b>
      <p class="small" style="margin:6px 0 12px">Accueil noir et blanc, sans pub, sans accès internet, qui affiche toutes les applis (TV et Android), avec favoris et masquage.${L.built ? '' : ' Compile-le d\'abord : powershell -ExecutionPolicy Bypass -File launcher\\build.ps1'}</p>
      <button class="b" id="linst" ${L.built ? '' : 'disabled'}>${L.installed ? 'Mettre à jour' : 'Installer'} le launcher</button></div>
    <h2>Streaming : Netflix, Deezer, Spotify…</h2>
    <p class="dim small">FREE_TV ne coupe jamais ces applis ni leurs composants (activation Netflix, Play Store, DRM) sans confirmation. Ici : sont-elles installées, actives, et leurs serveurs répondent-ils avec ton DNS ?</p>
    <table><tr><th></th><th>Appli</th><th>État</th></tr>${sv.apps.map((a) => `<tr class="${a.state === 'absent' ? 'off' : ''}"><td class="st ${a.state === 'off' || a.state === 'warn' ? 'warn' : ''}">${SST[a.state]}</td><td><b>${esc(a.label)}</b></td><td class="small">${esc(a.detail)}<div class="dim">${esc(a.packages.map((p) => p.pkg).join(', '))}</div></td></tr>`).join('')}</table>
    <div class="row" style="margin-top:12px"><button class="b" id="shosts">Tester la connexion (DNS)</button>${needFix ? '<button class="b" id="sfix">Réactiver ce qui est coupé</button>' : ''}<span class="dim small">${sv.hosts.length} serveurs testés par ping depuis la TV.</span></div>
    <div id="hostres" class="small" style="margin-top:10px"></div>
    <h2>Installer un APK</h2><div class="row"><input type="text" id="apk" class="grow" placeholder="Chemin du fichier .apk sur ce PC (ex. C:\\Users\\moi\\Downloads\\app.apk)"><button class="b" id="apkgo">Install</button></div>
    <p class="dim small">N'installe que des APK dont tu connais la source : un APK a les mêmes droits qu'une appli du Play Store.</p>
    <h2>Toutes les applis</h2><div id="apf"></div>
    <h2>Applis TV (${tv.length})</h2><div class="apps">${tv.map(tile).join('')}</div>
    <h2>Applis Android (${ph.length})</h2>${ph.length ? `<div class="apps">${ph.map(tile).join('')}</div>` : '<p class="dim">Aucune appli « téléphone » installée.</p>'}`;
    $('#apf').replaceWith(filterBox(m, 'filtrer par nom ou paquet — touche /'));
    const act = (attr, path, label, ask) => m.querySelectorAll(`[data-${attr}]`).forEach((b) => b.onclick = async () => {
      const pkg = b.dataset[attr];
      if (ask && !confirm(`${ask}\n\n${pkg}`)) return;
      const r = await run('', () => api(path, { pkg }));
      if (r) { log(`${label} ${pkg}${r.message ? ' — ' + r.message : ''}`, !r.ok); if (ask) go('apps'); }
    });
    act('run', '/api/apps/launch', 'Lancé :'); act('stop', '/api/apps/stop', 'Arrêté :');
    act('del', '/api/apps/uninstall', 'Désinstallation :', 'Désinstaller définitivement cette appli et ses données ?');
    $('#apkgo').onclick = async () => {
      log('Installation en cours…');
      const r = await run('', () => api('/api/apps/install', { file: $('#apk').value.trim() }));
      if (r) { log(r.message, !r.ok); go('apps'); }
    };
    $('#shosts').onclick = async () => {
      $('#hostres').textContent = 'Test en cours…';
      const r = await run('', () => api('/api/streaming/hosts', {}));
      if (!r) return;
      const bad = r.hosts.filter((h) => h.state === 'blocked');
      $('#hostres').innerHTML = r.hosts.map((h) => `<div>${h.state === 'ok' ? '[ OK ]' : h.state === 'blocked' ? '<span class="st warn">[FAIL]</span>' : '[INFO]'} ${esc(h.host)}${h.state === 'unknown' ? ' <span class="dim">pas de réponse au ping (pas forcément bloqué)</span>' : ''}</div>`).join('')
        + (bad.length ? `<div class="box inv" style="margin-top:10px">${bad.length} serveur(s) ne se résolvent pas : le DNS filtre peut casser une appli. Repasse le DNS sur OFF dans PRIVACY ou choisis un autre résolveur.</div>` : '');
      log(bad.length ? `${bad.length} serveur(s) de streaming bloqué(s).` : 'Serveurs de streaming joignables.', bad.length > 0);
    };
    if ($('#sfix')) $('#sfix').onclick = async () => {
      const r = await run('', () => api('/api/streaming/fix', {}));
      if (r) { r.results.forEach((x) => log(`${x.pkg} : ${x.status}`, x.status !== 'enabled')); go('apps'); }
    };
    $('#linst').onclick = async () => {
      log('Installation du launcher…');
      const r = await run('', () => api('/api/launcher/install', {}));
      if (r) { log(r.message, !r.ok); go('apps'); }
    };
  },

  async remote(m) {
    const k = (id, txt, title) => `<button class="b" data-k="${id}" title="${esc(title || id)}">${txt}</button>`;
    m.innerHTML = `<h1>Remote</h1><p class="lead">Télécommande et clavier depuis le PC. Flèches du clavier = navigation, Entrée = OK, Retour arrière = Back, Échap = Home.</p>
    <div class="remote"><div>
      <div class="pad"><span></span>${k('up', '▲')}<span></span>${k('left', '◄')}${k('ok', 'OK')}${k('right', '►')}<span></span>${k('down', '▼')}<span></span></div>
      <div class="keys">${k('back', 'BACK')}${k('home', 'HOME')}${k('menu', 'MENU')}${k('rew', '◄◄')}${k('play', '►❚❚')}${k('ff', '►►')}${k('voldown', 'VOL-')}${k('mute', 'MUTE')}${k('volup', 'VOL+')}${k('settings', 'SET')}${k('search', 'FIND')}${k('power', 'PWR')}</div>
      <h2>Clavier</h2><div class="row"><input type="text" id="txt" class="grow" placeholder="texte à taper sur la TV" maxlength="200"><button class="b" id="send">Send</button></div>
      <p class="dim small">ASCII uniquement : Android ne sait pas injecter les accents par ce canal.</p></div>
    <div><img id="shot" alt="Capture de l'écran de la TV"><div class="row" style="margin-top:10px"><button class="b" id="snap">Capture</button><button class="b" id="auto">Auto : off</button><span class="dim small">Les applis vidéo protégées s'affichent en noir.</span></div></div></div>`;
    const snap = async () => {
      try {
        busy(1);
        const r = await fetch('/api/screenshot', { headers: { 'X-FreeTV': '1' } });
        if (!r.ok) throw new Error((await r.json()).error);
        const img = $('#shot'); if (!img) return;
        if (img.src) URL.revokeObjectURL(img.src);
        img.src = URL.createObjectURL(await r.blob());
      } catch (e) { log(e.message, true); stopAuto(); } finally { busy(-1); }
    };
    let timer = null;
    const stopAuto = () => { clearTimeout(timer); timer = null; if ($('#auto')) { $('#auto').textContent = 'Auto : off'; $('#auto').classList.remove('on'); } };
    const loop = async () => { if (view !== 'remote' || !timer) return stopAuto(); await snap(); if (timer) timer = setTimeout(loop, 1500); };
    const press = async (key) => { await run('', () => api('/api/remote/key', { key })); if (!timer) setTimeout(snap, 600); };
    m.querySelectorAll('[data-k]').forEach((b) => b.onclick = () => press(b.dataset.k));
    $('#snap').onclick = snap;
    $('#auto').onclick = () => { if (timer) return stopAuto(); timer = 1; $('#auto').textContent = 'Auto : on'; $('#auto').classList.add('on'); loop(); };
    const send = async () => { const v = $('#txt').value; if (!v) return; const r = await run('', () => api('/api/remote/text', { text: v })); if (r) { $('#txt').value = ''; setTimeout(snap, 600); } };
    $('#send').onclick = send; $('#txt').onkeydown = (e) => { if (e.key === 'Enter') { e.preventDefault(); send(); } };
    remotePress = press;
    snap();
  },

  async backup(m) {
    const [u, s] = await Promise.all([api('/api/updates'), api('/api/snapshots')]);
    const KIND = { original: 'ORIGINE', cleaned: 'NETTOYÉE', snapshot: 'MANUELLE' };
    const lv = { bad: '[FAIL]', warn: '[WARN]', ok: '[ OK ]', info: '[INFO]' };
    const dr = u.drift;
    m.innerHTML = `<h1>Backup</h1><p class="lead">Sauvegarde complète de la TV (état de chaque paquet, accueil, réglages) et contrôle après une mise à jour. Les fichiers sont dans backups/snapshots/ sur ce PC ; copie-les ailleurs si tu veux les garder.</p>
    <h2>Mises à jour</h2>
    <table><tr><th></th><th>Service</th><th>Paquet</th></tr>${u.items.map((i) => `<tr class="${i.state === 'enabled' ? '' : 'off'}"><td class="st ${i.state === 'enabled' ? '' : 'bad'}">${i.state === 'enabled' ? '[ OK ]' : '[OFF ]'}</td><td><b>${esc(i.label)}</b></td><td class="dim small">${esc(i.pkg)}</td></tr>`).join('')}</table>
    ${u.advice.map((a) => `<div class="check"><span class="st ${a.level}">${lv[a.level]}</span><span>${esc(a.text)}</span></div>`).join('')}
    ${dr ? `<div class="box ${dr.clean ? '' : 'inv'}" style="margin-top:14px"><b>${dr.clean ? 'AUCUNE DÉRIVE' : 'DÉRIVE DÉTECTÉE'}</b> <span class="small">par rapport à ${esc(dr.file)}</span>
      ${dr.clean ? '' : `<div class="small" style="margin:6px 0 10px">${dr.toDisable.length} paquet(s) remis en route, ${dr.toEnable.length} coupé(s) en trop, ${dr.settings} réglage(s)${dr.home.changed ? ', accueil changé' : ''}. Typique après une mise à jour du système.</div><button class="b" data-sy="${esc(dr.file)}">Réappliquer mon nettoyage</button>`}</div>` : '<p class="dim small">Pas encore de référence : elle est créée au premier debloat, ou avec « Sauvegarder maintenant ».</p>'}
    ${u.blocked.length ? '<div class="row" style="margin-top:12px"><button class="b" id="upallow">Autoriser les mises à jour</button><span class="dim small">Réactive les services coupés. Après la mise à jour, clique « Réappliquer mon nettoyage ».</span></div>' : ''}
    <h2>Sauvegardes complètes (${s.snapshots.length})</h2>
    <div class="row"><input type="text" id="snapname" class="grow" placeholder="nom (facultatif), ex. avant-mise-a-jour" maxlength="60"><button class="b" id="snapgo">Sauvegarder maintenant</button></div>
    ${s.snapshots.length ? `<table style="margin-top:12px"><tr><th>Date</th><th>Type</th><th>Contenu</th><th></th></tr>${s.snapshots.map((b) => `<tr><td>${esc(new Date(b.created).toLocaleString('fr-FR'))}</td>
      <td><span class="tag ${b.kind === 'snapshot' ? '' : 'fill'}">${KIND[b.kind]}</span>${b.label ? `<div class="dim small">${esc(b.label)}</div>` : ''}</td>
      <td class="small">${esc(b.model || '?')} · ${b.total} paquets dont ${b.disabled} désactivé(s) · ${b.third} appli(s) installée(s)<div class="dim">${esc(b.file)}</div></td>
      <td><div class="row" style="gap:6px"><button class="b s" data-ck="${esc(b.file)}">Comparer</button><button class="b s" data-sy="${esc(b.file)}">Remettre</button></div></td></tr>`).join('')}</table>` : '<div class="box" style="margin-top:12px">Aucune sauvegarde complète pour l\'instant.</div>'}
    <div id="diff" style="margin-top:14px"></div>
    <p class="dim small" style="margin-top:16px">ORIGINE = l'état de la TV avant le tout premier changement de FREE_TV (jamais écrasé). NETTOYÉE = l'état après ton dernier debloat. « Remettre » réactive ce qui était actif, remet l'accueil et les réglages, puis désactive ce qui l'était, avec les mêmes garde-fous que DEBLOAT. Les paquets absents de la sauvegarde ne sont pas touchés.</p>`;
    const showDiff = (file, d) => {
      const rows = [
        ...(d.device.mismatch ? [`!! sauvegarde d'un autre modèle : ${d.device.want} (cette TV : ${d.device.have})`] : []),
        ...d.toEnable.map((p) => `réactiver   ${p}`), ...d.toDisable.map((p) => `désactiver  ${p}`),
        ...d.settings.map((x) => `réglage     ${x.ns}/${x.key} : ${x.have === null ? '(absent)' : x.have} -> ${x.want === null ? '(absent)' : x.want}`),
        ...(d.home.changed ? [`accueil     ${d.home.have || '?'} -> ${d.home.want}`] : []),
        ...(d.addedSuspects.length ? [`nouveaux paquets au nom évocateur : ${d.addedSuspects.join(', ')}`] : d.added.length ? [`${d.added.length} paquet(s) apparu(s) depuis la sauvegarde (non touchés)`] : []),
      ];
      $('#diff').innerHTML = `<div class="box ${d.clean ? '' : 'inv'}"><b>${d.clean ? 'LA TV CORRESPOND À CETTE SAUVEGARDE' : `${rows.length} DIFFÉRENCE(S)`}</b> <span class="small">${esc(file)}</span>${rows.length ? `<pre style="color:inherit;margin-top:8px">${esc(rows.join('\n'))}</pre>` : ''}</div>`;
    };
    $('#snapgo').onclick = async () => {
      const r = await run('', () => api('/api/snapshots/create', { label: $('#snapname').value.trim() }));
      if (r) { log(`Sauvegarde complète : ${r.file}`); go('backup'); }
    };
    m.querySelectorAll('[data-ck]').forEach((b) => b.onclick = async () => {
      const d = await run('', () => api('/api/snapshots/check', { file: b.dataset.ck }));
      if (d) showDiff(b.dataset.ck, d);
    });
    m.querySelectorAll('[data-sy]').forEach((b) => b.onclick = async () => {
      const file = b.dataset.sy;
      const d = await run('', () => api('/api/snapshots/check', { file }));
      if (!d) return;
      showDiff(file, d);
      if (d.clean) return log('Rien à faire : la TV correspond déjà à cette sauvegarde.');
      let force = false;
      if (d.device.mismatch) {
        if (!confirm(`Cette sauvegarde vient d'un autre modèle (${d.device.want}, cette TV : ${d.device.have}).\n\nContinuer quand même ?`)) return;
        force = true;
      }
      if (!confirm(`Remettre la TV dans l'état de cette sauvegarde ?\n\n${d.toEnable.length} paquet(s) à réactiver, ${d.toDisable.length} à désactiver, ${d.settings.length} réglage(s)${d.home.changed ? ', accueil' : ''}.`)) return;
      const r = await run('', () => api('/api/snapshots/sync', { file, force }));
      if (!r) return;
      r.log.forEach((l) => log(`${l.ok ? 'OK ' : 'ÉCHEC '} ${l.what}${l.detail ? ' — ' + l.detail : ''}`, !l.ok));
      log(r.after.clean ? 'La TV correspond maintenant à la sauvegarde.' : 'Il reste des différences (paquets protégés ?).', !r.after.clean);
      go('backup');
    });
    if ($('#upallow')) $('#upallow').onclick = async () => {
      if (!confirm('Réactiver les services de mise à jour coupés ?')) return;
      const r = await run('', () => api('/api/updates/allow', {}));
      if (r) { r.results.forEach((x) => log(`${x.pkg} : ${x.status}`, x.status !== 'enabled')); log(r.message); go('backup'); }
    };
  },

  async backups(m) {
    const d = await api('/api/backups');
    m.innerHTML = `<h1>Undo</h1><p class="lead">Chaque modification est journalisée avec l'état d'avant. Restaurer réactive les paquets et remet les réglages à leur valeur d'origine.</p>
    ${d.backups.length ? `<table><tr><th>Date</th><th>Action</th><th>Contenu</th><th></th></tr>${d.backups.map((b) => `
      <tr class="${b.restoredAt ? 'off' : ''}"><td>${esc(new Date(b.date).toLocaleString('fr-FR'))}</td><td><span class="tag">${esc(b.action)}</span></td>
      <td class="small">${b.packages.length ? `${b.packages.length} paquet(s) : ${esc(b.packages.join(', '))}` : ''}${b.settings.length ? `${b.settings.length} réglage(s) : ${esc(b.settings.join(', '))}` : ''}<div class="dim">${esc(b.serial)}</div></td>
      <td>${b.restoredAt ? '<span class="dim small">ANNULÉ</span>' : `<button class="b s" data-rs="${esc(b.file)}">Restaurer</button>`}</td></tr>`).join('')}</table>` : '<div class="box">Aucun changement enregistré pour l\'instant.</div>'}
    <p class="dim small" style="margin-top:16px">Dernier recours si la TV ne répond plus du tout : Paramètres &gt; Applis permet de réactiver un paquet à la télécommande, et une réinitialisation d'usine remet tout à zéro.</p>`;
    m.querySelectorAll('[data-rs]').forEach((b) => b.onclick = async () => {
      if (!confirm('Annuler ce changement sur la TV ?')) return;
      const r = await run('', () => api('/api/backups/restore', { file: b.dataset.rs }));
      if (r) { r.log.forEach((l) => log(`${l.ok ? 'OK ' : 'ÉCHEC '} ${l.what}`, !l.ok)); go('backups'); }
    });
  },
};

let remotePress = null;
const keys = $('#keys');
let keysReturn = null;
const showKeys = (on) => {
  if (on) { keysReturn = document.activeElement; keys.hidden = false; $('#keysclose').focus(); }
  else { keys.hidden = true; if (keysReturn) keysReturn.focus(); }
};
$('#keyhelp').onclick = () => showKeys(true);
$('#keysclose').onclick = () => showKeys(false);
keys.addEventListener('click', (e) => { if (e.target === keys) showKeys(false); });
document.addEventListener('keydown', (e) => {
  if (!keys.hidden) { if (e.key === 'Escape' || e.key === '?') { e.preventDefault(); showKeys(false); } return; }
  if (!prefs.hidden) { if (e.key === 'Escape') { e.preventDefault(); showPrefs(false); } return; }
  const typing = /^(INPUT|TEXTAREA)$/.test(e.target.tagName);
  if (typing || e.ctrlKey || e.metaKey || e.altKey) return;
  const vt = visTabs();
  if (/^[1-9]$/.test(e.key)) { const t = vt[Number(e.key) - 1]; if (t) nav(t[0]); return; }
  if (e.key === '[' || e.key === ']') {
    const i = vt.findIndex((t) => t[0] === view);
    nav(vt[(Math.max(i, 0) + (e.key === ']' ? 1 : vt.length - 1)) % vt.length][0]); return;
  }
  if (e.key === '?') { e.preventDefault(); showKeys(true); return; }
  if (e.key === ',') { e.preventDefault(); showPrefs(true); return; }
  if ((e.key === 't' || e.key === 'T') && view !== 'remote') {
    const i = THEMES.findIndex((t) => t[0] === P.theme), n = THEMES[(i + 1) % THEMES.length];
    setPref('theme', n[0]); log(`Thème : ${n[1]}`); return;
  }
  if (e.key === '/') { const f = $('[data-filter]'); if (f) { e.preventDefault(); f.focus(); } return; }
  if ((e.key === 'r' || e.key === 'R') && view !== 'remote') { go(view); return; }
  if (view === 'remote' && remotePress) {
    const map = { ArrowUp: 'up', ArrowDown: 'down', ArrowLeft: 'left', ArrowRight: 'right', Enter: 'ok', Backspace: 'back', Escape: 'home' };
    if (map[e.key] && e.target.tagName !== 'BUTTON') { e.preventDefault(); remotePress(map[e.key]); }
  }
});

(async () => {
  applyPrefs(); log('FREE_TV prêt. Touche , pour personnaliser.');
  await refreshState();
  if (!S.adb) log('ADB introuvable : lance setup.ps1.', true);
  go(fromHash());
  setInterval(refreshState, 8000);
})();
