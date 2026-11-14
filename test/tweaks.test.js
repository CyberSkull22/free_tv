'use strict';
// Réglages, DNS et streaming.
const { test, assert, debloat, tweaks, apps, journal, streaming, S, mock } = require('./helpers');

test('réglages : application, état, annulation', async () => {
  const r = await tweaks.apply(S, ['anim_fast', 'wifi_scan', 'freezer'], 29);
  assert.equal(r.results.length, 2, 'freezer ignoré sous Android 11');
  assert.equal(mock().settings['global/window_animation_scale'], '0.5');
  assert.equal(mock().settings['global/wifi_scan_always_enabled'], '0');
  const st = await tweaks.status(S, 29);
  assert.equal(st.find((t) => t.id === 'anim_fast').active, true);
  assert.equal(st.find((t) => t.id === 'freezer').supported, false);
  await journal.restore(S, r.journal);
  assert.equal(mock().settings['global/window_animation_scale'], '1.0');
  assert.equal(mock().settings['global/wifi_scan_always_enabled'], undefined, 'réglage absent à l\'origine : supprimé');
});

test('DNS : activation vérifiée, annulation automatique si plus de résolution', async () => {
  const ok = await tweaks.setDns(S, 'adguard', 29);
  assert.equal(ok.ok, true);
  assert.equal(ok.verified, true);
  assert.equal(mock().settings['global/private_dns_mode'], 'hostname');
  assert.equal(mock().settings['global/private_dns_specifier'], 'dns.adguard-dns.com');
  const ko = await tweaks.setDns(S, 'broken.example.net', 29);
  assert.equal(ko.ok, false);
  assert.equal(mock().settings['global/private_dns_specifier'], 'dns.adguard-dns.com', 'retour au résolveur précédent');
  await assert.rejects(() => tweaks.setDns(S, 'evil host; reboot', 29), /invalide/);
  await assert.rejects(() => tweaks.setDns(S, '8.8.8.8', 29), /invalide/);
  await assert.rejects(() => tweaks.setDns(S, 'adguard', 27), /Android 9/);
  const off = await tweaks.setDns(S, 'off', 29);
  assert.equal(off.ok, true);
  assert.equal(mock().settings['global/private_dns_mode'], 'opportunistic');
});

test('streaming : Netflix et Deezer protégés, détectés, réparables', async () => {
  // Ce qui fait marcher Netflix n'est jamais coupé ; l'appli elle-même demande une confirmation explicite.
  const r = await debloat.apply(S, ['com.netflix.partner.activation', 'com.netflix.ninja', 'deezer.android.tv']);
  assert.deepEqual(r.results.map((x) => x.status), ['protected', 'needs-confirm', 'needs-confirm']);
  assert.deepEqual(mock().disabled, []);
  const sc = await debloat.scan(S);
  assert.ok(sc.candidates.find((c) => c.pkg === 'com.netflix.ninja').confirm);
  assert.ok(!sc.profiles.max.pkgs.includes('com.netflix.ninja'), 'aucun profil ne coupe Netflix');

  let st = Object.fromEntries((await streaming.status(S)).map((a) => [a.id, a]));
  assert.equal(st.netflix.state, 'ok');
  assert.equal(st.deezer.state, 'ok');
  assert.equal(st.spotify.state, 'absent');
  // Coupé volontairement (confirmé), puis réparé.
  await debloat.apply(S, ['com.netflix.ninja'], { confirm: ['com.netflix.ninja'] });
  st = Object.fromEntries((await streaming.status(S)).map((a) => [a.id, a]));
  assert.equal(st.netflix.state, 'off');
  assert.deepEqual((await streaming.fix(S)).results.map((x) => x.status), ['enabled']);
  assert.equal((await streaming.status(S)).find((a) => a.id === 'netflix').state, 'ok');
  // Applis nommées correctement dans la liste.
  assert.equal((await apps.list(S)).find((a) => a.pkg === 'deezer.android.tv').label, 'Deezer');
  assert.equal((await apps.launch(S, 'deezer.android.tv')).ok, true);
  // Serveurs joignables avec le DNS par défaut.
  const hosts = await streaming.checkHosts(S);
  assert.ok(hosts.some((h) => h.host === 'api.deezer.com'));
  assert.ok(hosts.every((h) => h.state === 'ok'));
  assert.equal(streaming.classify('ping: unknown host api.deezer.com'), 'blocked');
  assert.equal(streaming.classify('PING x (0.0.0.0) 56(84) bytes'), 'blocked');
  assert.equal(streaming.classify('no answer'), 'unknown');
});

test('DNS anti-pub : annulé s\'il bloque Deezer, sauf --force', async () => {
  process.env.FREETV_MOCK_BLOCKED = 'api.deezer.com';
  try {
    const ko = await tweaks.setDns(S, 'filter.example.net', 29);
    assert.equal(ko.ok, false);
    assert.deepEqual(ko.blocked, ['api.deezer.com']);
    assert.match(ko.message, /Deezer/);
    assert.notEqual(mock().settings['global/private_dns_specifier'], 'filter.example.net', 'réglage précédent remis');
    const forced = await tweaks.setDns(S, 'filter.example.net', 29, { allowBlocked: true });
    assert.equal(forced.ok, true);
    assert.equal(mock().settings['global/private_dns_specifier'], 'filter.example.net');
  } finally { delete process.env.FREETV_MOCK_BLOCKED; }
});
