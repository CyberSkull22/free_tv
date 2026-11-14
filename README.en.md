# FREE_TV

[![tests](https://github.com/CyberSkull22/free_tv/actions/workflows/test.yml/badge.svg)](https://github.com/CyberSkull22/free_tv/actions/workflows/test.yml)

*Français : [README.md](README.md) (the full documentation; the interface is in French).*

A toolkit to take back control of an Android TV / Google TV: fewer ads and trackers, a faster TV,
a security audit, and direct access to all your Android apps. Everything goes through ADB over Wi-Fi:
no root, no cable, nothing uninstalled, everything can be undone.

Inspired by [cleanyourtv](https://github.com/Gathin23/cleanyourtv) (`pm disable-user` approach,
anti-brick safeguards, restore journal), with a black-and-white terminal-style interface.

## Getting started (Windows)

```powershell
powershell -ExecutionPolicy Bypass -File setup.ps1   # installs ADB into vendor\ (once)
.\freetv.cmd                                         # opens the dashboard
```

On the TV: Settings > Device Preferences > About > press "Build" 7 times, then
Developer options > USB debugging (and Network debugging if present). In the dashboard:
`FIND TV` or type the IP, `CONNECT`, then accept the prompt on the TV.

Try it without a TV: `npm run demo` (simulated TV, open the `http://127.0.0.1:7879/?t=…` link it prints).

## What it does

| Tab | Purpose |
| --- | --- |
| DEVICE | Connection, Google TV pairing, RAM / storage |
| DEBLOAT | Disables ads, trackers, bloatware. LIGHT / BALANCED / MAX profiles, then line-by-line tuning |
| PRIVACY | Encrypted ad-blocking DNS (AdGuard, Mullvad or your own), system settings |
| PERF | Slowness diagnosis, animations, cache cleanup, background apps |
| SECURITY | Audit scored out of 100 (ADB, patches, firmware, Play Protect…), ADB lockdown |
| APPS | All apps (TV and "phone"), launch / stop / uninstall, APK install, FREE_TV launcher |
| REMOTE | Remote control and keyboard from the PC, screenshots |
| BACKUP | Full TV backup, drift check after a system update |
| UNDO | Journal of every change, one-click restore |

Everything is also available from the command line: `.\freetv.cmd help`.

## Safety

- **Never disabled**: system, Settings, Play Store and Google services, active keyboard, HDMI / tuner
  drivers, SoC vendor layers, Google TV setup. See `CORE_RE` in `src/debloat.js`.
- A **full backup** of the original state is written before the very first change; if it fails, nothing is sent.
- The home screen cannot be disabled while it is the only one, and is restored automatically if Home stops working.
- The DNS change is tested from the TV and reverted if streaming servers stop resolving.
- The dashboard listens on 127.0.0.1 only, checks the Host header, and uses a random per-session token.
- `freetv update` only accepts signed commits (`allowed_signers`).

## The FREE_TV launcher

A monochrome home screen for the TV (`launcher/`), with 20 selectable designs (one file each,
`Design01.java` … `Design20.java`), no dependencies, no network unless you turn `INTERNET` on.
Build it yourself — the signing key stays on your machine:

```powershell
powershell -ExecutionPolicy Bypass -File setup.ps1 -Launcher
powershell -ExecutionPolicy Bypass -File launcher\build.ps1
```

## Development

```powershell
npm run check   # syntax of every JavaScript file
npm test        # toolkit, data and dashboard tests (against a fake ADB, no TV needed)
```

Node.js ≥ 18, no npm dependencies. Real-TV feedback (misclassified packages, unsupported brands) is
the most useful contribution: see [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md).

## Disclaimer

FREE_TV modifies your TV through ADB. Everything is designed to be reversible, but use it at your own
risk: run `freetv backup` before changing anything.

## License

[MIT](LICENSE)
