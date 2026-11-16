# Contribuer à FREE_TV

Merci de ton aide. Le plus utile aujourd'hui : **des retours sur de vraies TV** (marque, modèle, paquets
mal classés). Tout le code est testé contre une TV simulée, aucune vraie TV n'a encore été validée.

## En 2 minutes

```bash
git clone https://github.com/CyberSkull22/free_tv.git
cd free_tv
npm test          # tests (aucune dépendance, Node ≥ 18)
npm run demo      # tableau de bord sur une TV simulée : http://127.0.0.1:7879
node src/cli.js help
```

Aucun `npm install` : le projet n'a **aucune dépendance**, et doit le rester (sécurité, audit facile).
Pour piloter une vraie TV, il faut ADB : `setup.ps1` sous Windows, ou `FREETV_ADB=<chemin vers adb>`, ou `FREETV_ADB_FROM_PATH=1` pour prendre celui du `PATH` (désactivé par défaut : un faux `adb` placé dans le `PATH` serait lancé sans contrôle).

## Où est quoi

| Chemin | Rôle |
| --- | --- |
| `src/cli.js` | Ligne de commande. Chaque commande est déclarée dans `COMMANDS` (arguments, options, aide) |
| `src/server.js` + `ui/index.html` + `ui/app.js` | Tableau de bord local (127.0.0.1, jeton obligatoire). Un onglet = une entrée de `VIEWS` dans `ui/app.js` ; aucun script en ligne dans la page (CSP) |
| `src/adb.js` | Seul module qui lance `adb` |
| `src/debloat.js` | Scan, profils, garde-fous (`CORE_RE` : ce qui n'est jamais désactivé) |
| `src/tweaks.js`, `security.js`, `perf.js`, `apps.js`, `streaming.js`, `updates.js` | Un module par onglet |
| `src/journal.js`, `src/snapshot.js`, `src/vault.js` | Journal d'annulation, sauvegardes complètes, coffre chiffré pour les copies hors du PC |
| `data/devices.json` | Appareils essayés pour de vrai (sinon `debloat` exige `--force`) : une ligne seulement après un essai complet |
| `data/packages.json` | **La base des paquets** : c'est là qu'on contribue le plus souvent |
| `test/mock-adb.js` | Faux `adb` (TV Xiaomi simulée) utilisé par les tests et la démo |
| `launcher/` | Launcher Android en Java pur, sans Gradle (`launcher/build.ps1`) |

## Ajouter ou corriger un paquet

Une ligne dans `data/packages.json` :

```json
["com.exemple.pub", "Libellé lisible", "ads", "safe", ["xiaomi"], "Note affichée à l'utilisateur"]
```

- **catégorie** : `ads`, `telemetry`, `bloat`, `assistant`, `screensaver`, `apps`, `launcher`, `updater`
- **risque** : `safe` (aucun effet visible), `caution` (une fonction disparaît : dis laquelle dans la note), `expert`
- **marques** : `"*"` (toutes) ou une liste de clés : `["xiaomi", "tcl"]` (clés dans `BRANDS` de `src/device.js`)
- Indique dans la PR **sur quelle TV** tu as vérifié l'effet (modèle + version d'Android).
- Ne mets jamais en `safe` un paquet dont tu n'as pas vu l'effet. Dans le doute : `caution`.

Le test `packages.json : format valide` vérifie chaque ligne.

## Règles du code

- JavaScript CommonJS, Node ≥ 18, **zéro dépendance**. Module standard : `node:fs`, `node:test`…
- Toute action qui modifie la TV passe par le journal (`journal.js`) et la sauvegarde d'origine (`snapshot.js`).
- Une nouvelle fonction = un test dans le fichier `test/<domaine>.test.js` correspondant (`device`, `debloat`, `tweaks`, `snapshot`, `server`, `data`, `ui` ; environnement commun dans `test/helpers.js`), et si besoin la réponse correspondante dans `test/mock-adb.js`.
- Launcher : le code Java pur (sans appel Android) se teste dans `launcher/test/.../LauncherTest.java` (`npm run test:launcher`) ; le reste se vérifie sur la TV.
- Une nouvelle commande CLI = une entrée dans `COMMANDS` de `src/cli.js` (l'aide est générée à partir de là).
- Textes en français, tutoiement. Interface strictement noir et blanc, monospace, sans coins arrondis ni dégradés.
- Fins de ligne : LF (sauf `.ps1` / `.cmd`, en CRLF). `.editorconfig` et `.gitattributes` s'en chargent.

## Proposer une modification

1. Une branche par sujet : `git checkout -b paquets-hisense`.
2. `npm test` doit passer (la CI le relance sous Linux et Windows, Node 18 et 22).
3. Un commit = un changement compréhensible, message en français à l'impératif : « Ajouter les paquets Hisense ».
4. Ouvre la PR en remplissant le modèle (surtout : testé sur quelle TV ?).

## Signaler un problème

Utilise les modèles d'issue (bug, paquet mal classé). Joins la sortie de `freetv status` et, si une commande
a échoué, sa sortie complète. **Ne publie pas** le contenu de `backups/` : il décrit ta TV et tes applis.

Faille de sécurité : voir [SECURITY.md](SECURITY.md), pas d'issue publique.
