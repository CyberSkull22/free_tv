'use strict';
// Barre de progression « terminal de hacker » pour la CLI.
// Animée sur un vrai terminal (TTY) ; ailleurs (pipe, journal), une ligne par paquet sans codes de contrôle.
// Uniquement des caractères présents dans Consolas / Cascadia (blocs ░▒▓█, ASCII) pour la console Windows.

const TTY = Boolean(process.stdout.isTTY) && !process.env.NO_COLOR;
const ESC = (c) => (s) => (TTY ? `\x1b[${c}m${s}\x1b[0m` : s);
const G = ESC('92');          // vert vif
const g = ESC('32');          // vert
const D = ESC('2;32');        // vert sombre
const W = ESC('1;97');        // blanc gras
const R = ESC('91');          // rouge
const Y = ESC('93');          // jaune
const INV = ESC('7;92');      // vert inversé

const GLYPHS = '01アイウエオカキクケコｱｲｳｴｵ#$%&@*+=<>/\\|ABCDEF0123456789';
const GLYPHS_SAFE = '01#$%&@*+=<>/\\|ABCDEF0123456789';
const PULSE = ['░', '▒', '▓', '█', '▓', '▒'];
const BAR_W = 28;

const rnd = (s) => s[Math.floor(Math.random() * s.length)];
const hex = (n) => Array.from({ length: n }, () => rnd('0123456789abcdef')).join('');
const pad = (n, w) => String(n).padStart(w, '0');
const ascii = process.platform === 'win32' && !process.env.WT_SESSION; // ancienne console : pas de katakana
const NOISE = ascii ? GLYPHS_SAFE : GLYPHS;

const STATUS = {
  disabled:        { tag: 'NEUTRALISÉ', col: G,  mark: '[+]' },
  already:         { tag: 'DÉJÀ OFF',   col: D,  mark: '[=]' },
  absent:          { tag: 'ABSENT',     col: D,  mark: '[ ]' },
  protected:       { tag: 'PROTÉGÉ',    col: Y,  mark: '[!]' },
  'needs-confirm': { tag: 'IGNORÉ',     col: Y,  mark: '[?]' },
  failed:          { tag: 'ÉCHEC',      col: R,  mark: '[x]' },
  rolledback:      { tag: 'RESTAURÉ',   col: Y,  mark: '[<]' },
  uncertain:       { tag: 'INCERTAIN',  col: R,  mark: '[~]' },
};

// Révèle le nom du paquet caractère par caractère, le reste en bruit « déchiffrement ».
function decrypt(name, t) {
  const shown = Math.min(name.length, Math.floor(t * 3));
  return W(name.slice(0, shown)) + D(Array.from({ length: name.length - shown }, () => rnd(NOISE)).join(''));
}

function bar(frac, frame) {
  const full = Math.floor(frac * BAR_W);
  const head = full < BAR_W ? PULSE[frame % PULSE.length] : '';
  return G('█'.repeat(full)) + g(head) + D('·'.repeat(Math.max(0, BAR_W - full - head.length)));
}

function create({ title, target, total }) {
  const t0 = Date.now();
  let frame = 0;
  let cur = null;           // { pkg, since, index }
  let doneCount = 0;
  let phase = 'run';
  let timer = null;

  const elapsed = () => ((Date.now() - t0) / 1000).toFixed(1).padStart(5) + 's';
  const clear = () => { if (TTY) process.stdout.write('\r\x1b[2K'); };

  function statusLine() {
    const pct = String(Math.floor((doneCount / total) * 100)).padStart(3) + '%';
    const left = `  ${g(PULSE[frame % PULSE.length])} ${D('[')}${bar(doneCount / total, frame)}${D(']')} ${W(pct)} ${D(pad(doneCount, 2) + '/' + pad(total, 2))}`;
    let right;
    if (phase === 'verify') right = `${Y('>')} ${W('contrôle de la touche Home')} ${D('…')}`;
    else if (cur) right = `${G('>')} ${decrypt(cur.pkg, frame - cur.since)}`;
    else right = D('> attente du lien adb…');
    return `${left}  ${right}  ${D('0x' + hex(4))}`;
  }

  function render() {
    if (!TTY) return;
    frame++;
    const cols = process.stdout.columns || 120;
    const line = statusLine();
    // Tronque sur la largeur visible (sans compter les codes de couleur).
    let vis = 0; let out = '';
    for (let i = 0; i < line.length; i++) {
      if (line[i] === '\x1b') { const j = line.indexOf('m', i); out += line.slice(i, j + 1); i = j; continue; }
      if (vis >= cols - 1) break;
      out += line[i]; vis++;
    }
    process.stdout.write('\r\x1b[2K' + out + '\x1b[0m');
  }

  function header() {
    const lines = [
      '',
      G('  ▓▒░ ') + INV(` FREE_TV // ${title} `) + G(' ░▒▓'),
      D('  ─────────────────────────────────────────────────────────'),
      `  ${D('> cible   ')}${W(target)}`,
      `  ${D('> charge  ')}${W(total + ' paquet(s)')} ${D('· méthode')} ${g('pm disable-user')} ${D('·')} ${g('rollback armé')}`,
      `  ${D('> session ')}${g(hex(8) + '-' + hex(4) + '-' + hex(4))}`,
      '',
    ];
    console.log(lines.join('\n'));
  }

  function log(ev) {
    const st = STATUS[ev.status] || { tag: ev.status.toUpperCase(), col: W, mark: '[?]' };
    const id = D(`[0x${(ev.index + 1).toString(16).padStart(2, '0')}]`);
    const dots = '.'.repeat(Math.max(2, 52 - ev.pkg.length));
    const detail = ev.detail ? D(` — ${ev.detail}`) : '';
    clear();
    console.log(`  ${id} ${st.col(st.mark)} ${g(ev.pkg)} ${D(dots)} ${st.col(st.tag)}${detail}`);
  }

  return {
    start() {
      header();
      if (TTY) { process.stdout.write('\x1b[?25l'); timer = setInterval(render, 70); }
      const restore = () => { if (TTY) process.stdout.write('\x1b[?25h'); };
      process.once('exit', restore);
      process.once('SIGINT', () => { restore(); process.exit(130); });
    },
    update(ev) {
      if (ev.phase === 'start') cur = { pkg: ev.pkg, since: frame, index: ev.index };
      else if (ev.phase === 'result') { doneCount = ev.index + 1; log(ev); cur = null; }
      else if (ev.phase === 'verify') phase = 'verify';
      render();
    },
    finish(results) {
      if (timer) clearInterval(timer);
      phase = 'end'; doneCount = total; cur = null;
      // Les annulations éventuelles (touche Home) arrivent après coup : on les affiche aussi.
      for (const r of results.filter((x) => x.status === 'rolledback')) log({ ...r, index: results.indexOf(r) });
      clear();
      console.log(`  ${G('█')} ${D('[')}${G('█'.repeat(BAR_W))}${D(']')} ${W('100%')} ${D(pad(total, 2) + '/' + pad(total, 2))}  ${D('t+' + elapsed().trim())}`);
      if (TTY) process.stdout.write('\x1b[?25h');
      const n = (k) => results.filter((x) => x.status === k).length;
      const ok = n('disabled');
      const bad = n('failed') + n('uncertain');
      const banner = bad ? R(' ACCÈS PARTIEL ') : ok ? INV(' ACCÈS AUTORISÉ ') : Y(' RIEN DE CHANGÉ ');
      console.log([
        '',
        `  ${G('▓▒░')} ${banner} ${G('░▒▓')}`,
        `  ${D('> neutralisés ')}${G(String(ok))}   ${D('déjà off ')}${g(String(n('already')))}   ${D('protégés ')}${Y(String(n('protected') + n('needs-confirm')))}   ${D('échecs ')}${bad ? R(String(bad)) : g('0')}   ${D('restaurés ')}${Y(String(n('rolledback')))}`,
      ].join('\n'));
    },
  };
}

module.exports = { create };
