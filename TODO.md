# TODO — FREE_TV (côté PC)

État au 2026-11-13 : code complet, 22 tests sur 22 passent, mais **tout est validé contre une TV simulée**
(`test/mock-adb.js`). Rien n'a encore tourné sur une vraie TV. Cases à cocher : `[x]` fait, `[ ]` à faire.

## 1. Préparer le PC

- [x] Node.js installé (v24, il en faut ≥ 18)
- [x] Git installé, dépôt local en place
- [x] Java installé (OpenJDK 21) — utile pour compiler le launcher
- [x] **Installer ADB** : `powershell -ExecutionPolicy Bypass -File setup.ps1` (fait : `vendor\platform-tools`, v37.0.1)
- [x] Vérifier qu'`adb version` répond depuis `vendor\` et que la signature Google est acceptée (signature Google LLC valide)
- [ ] Mettre le PC et la TV sur le même réseau Wi-Fi / Ethernet, noter l'IP de la TV (idéalement réservation DHCP)
- [ ] Pare-feu Windows : autoriser `adb.exe` en réseau privé si `FIND TV` ne trouve rien

## 2. Préparer la TV

- [ ] Paramètres > Préférences de l'appareil > À propos > 7 appuis sur « Build »
- [ ] Options pour les développeurs : activer Débogage USB (et Débogage réseau s'il existe)
- [ ] Noter la marque / le modèle (Xiaomi, Sony, Philips, TCL, Fire TV, Shield… ou autre : voir § 5)
- [ ] Vérifier que la TV est bien Android TV / Google TV (Samsung Tizen, LG webOS, Roku, VIDAA = pas d'ADB)

## 3. Premier essai sur une vraie TV (priorité)

- [ ] `.\freetv.cmd` puis `FIND TV` / saisir l'IP / `CONNECT`, accepter la fenêtre sur la TV
- [ ] Onglet DEVICE : l'état RAM / stockage est correct
- [ ] **`.\freetv.cmd backup avant-premier-test`** et copier le fichier hors du dossier du projet (clé USB, autre disque)
- [ ] Onglet SECURITY : lancer l'audit, noter la note de départ
- [ ] Onglet PERF : diagnostic de lenteur, noter les chiffres avant
- [ ] DEBLOAT profil **LIGHT** d'abord, redémarrer la TV, vérifier que tout marche (touche Home, HDMI, réglages)
- [ ] Passer à BALANCED seulement si LIGHT est propre, MAX en dernier
- [ ] Tester `UNDO` : restaurer un changement et vérifier le retour à l'état précédent
- [ ] `.\freetv.cmd check` après redémarrage : aucune dérive inattendue
- [ ] Noter tout paquet mal classé (désactivé à tort, ou pub qui reste) pour corriger `data/packages.json`

## 4. Streaming et DNS (à confirmer en vrai)

- [ ] `.\freetv.cmd streaming` : Netflix, Deezer, Spotify, Prime, Disney+, YouTube s'ouvrent et lisent
- [ ] Activer le DNS anti-pub (AdGuard / Mullvad) et revérifier la lecture dans chaque appli
- [ ] Confirmer que l'annulation automatique du DNS se déclenche bien si une appli est bloquée
- [ ] Tester la DRM / la région (Netflix en HD, Disney+) : le ping ne le prouve pas, seul un vrai test le dit
- [ ] Régler à la télécommande ce que l'ADB ne peut pas : identifiant publicitaire, diagnostics Google (liste dans PRIVACY)

## 5. Couverture des marques

- [x] Importer les 472 listes par modèle de CleanYourTV (`data/community.json`, `tools/import-cleanyourtv.js`, `freetv why`) : 2026-11-14
- [ ] Sur la vraie TV : relire DEBLOAT > Listes communautaires et promouvoir dans `data/packages.json` ce qui est sûr
- [ ] `npm run lists` de temps en temps pour suivre CleanYourTV

- [ ] Ajouter dans `data/packages.json` les paquets d'autres marques rencontrées (Hisense Android, Nokia, Toshiba, Chromecast with Google TV, etc.)
- [ ] Vérifier la section « À vérifier » de DEBLOAT sur la vraie TV et reclasser ce qui est utile
- [ ] Ajouter un test pour chaque nouveau groupe de paquets

## 6. Launcher FREE_TV (TV)

- [ ] `powershell -ExecutionPolicy Bypass -File setup.ps1 -Launcher` (SDK Android minimal, ~250 Mo, absent pour l'instant)
- [ ] `powershell -ExecutionPolicy Bypass -File launcher\build.ps1` → `launcher\build\freetv-launcher.apk`
- [ ] Sauvegarder `launcher\keystore\` (clé de signature) hors du projet : sans elle, impossible de mettre à jour l'APK
- [ ] APPS > « Installer le launcher », tester navigation à la télécommande, favoris, applis masquées
- [ ] Désactiver l'accueil d'origine (DEBLOAT, catégorie `launcher`) et vérifier que la touche Home mène au launcher FREE_TV
- [ ] Vérifier l'annulation automatique si Home ne mène plus nulle part
- [ ] Vérifier sur plusieurs tailles d'écran / résolutions (1080p, 4K)
- [ ] **Launcher 1.1 (écrit le 2026-11-13, jamais compilé)** : compiler, corriger, puis valider écran par écran :
  recherche, tri / déplacement, panneau rapide (touche ROUGE), ENTREES / HDMI, REGLAGES ANDROID (quelles lignes
  sont « INDISPONIBLE » sur cette marque ?), INFOS SYSTEME, VIE PRIVEE, FICHIERS USB, installation d'un APK par clé USB,
  économiseur (launcher et système), code PIN / mode enfant, mode sans échec (provoquer 3 plantages)
- [ ] Mise à jour du launcher par clé USB : copier `freetv-launcher.apk`, comparer le SHA-256 affiché par `build.ps1`
- [ ] Récupérer un rapport de diagnostic (INFOS SYSTEME > EXPORTER) avec `adb pull`

## 7. Design (monochrome « hacker », style Flipper Zero / BlackArch)

- [x] Design retenu pour l'accueil TV : n°05 « Brutalist web » (`design-lab/home.html`)
- [x] Les 20 designs de `design-lab/home.html` au choix dans le launcher 1.2 (`Home.java`, réglage DESIGN DE L'ACCUEIL) : compilé le 2026-11-13
- [ ] Vérifier les 20 designs à l'écran sur la TV (capture `adb exec-out screencap -p` de chacun) et corriger les écarts avec la maquette
- [x] Reporté dans le launcher : `MainActivity` / `SettingsActivity` / `Feeds` / `Cfg` / `Ticker` (écrit le 2026-11-13, **jamais compilé** : pas de SDK Android ici)
- [ ] Compiler (`setup.ps1 -Launcher` puis `launcher\build.ps1`) et corriger les éventuelles erreurs
- [ ] Tester sur la TV : bandeaux (INTERNET = OUI), paramètres à la télécommande, favoris (appui long), thème clair, 12 h
- [ ] Vérifier le flux ProPublica et l'endpoint Yahoo Finance depuis la TV ; remplacer Yahoo s'il casse (Stooq bloque les clients non-navigateur : testé, inutilisable)
- [ ] Reporter le style retenu dans `ui/index.html` (tableau de bord PC)
- [ ] Décider du sort de `design-lab/` : l'ajouter à git (il est « untracked ») ou le laisser hors dépôt
- [ ] Contrainte : strictement noir et blanc, monospace, bordures franches, ni dégradés ni coins arrondis, rien de style Apple

## 8. Git et GitHub

- [x] Deux commits locaux sur `main`
- [ ] **Pousser `main` vers `origin`** (`https://github.com/CyberSkull22/free_tv.git`) : rien n'y est encore, `freetv update` ne peut donc rien récupérer
- [ ] Décider quoi faire de `design-lab/` avant le commit (voir § 7)
- [x] Vérifier que `backups/`, `vendor/`, `launcher/keystore/` restent bien hors dépôt (`.gitignore` OK)
- [ ] Tester `.\freetv.cmd update` une fois le dépôt poussé
- [ ] Ajouter une CI simple (`npm test` sur GitHub Actions)

## 9. Sauvegardes et sécurité

- [ ] Copier `backups\snapshots\original-<tv>.json` à un endroit sûr dès qu'il existe (jamais régénérable)
- [ ] Prendre un `freetv backup` avant chaque mise à jour système de la TV
- [ ] Après chaque mise à jour système : `freetv check`, puis `freetv sync` si ça a dérivé
- [ ] Fin de session : `Verrouiller ADB` (onglet SECURITY)
- [ ] `setup.ps1 -Update` de temps en temps pour récupérer la dernière version d'ADB

## 10. Améliorations possibles (plus tard)

- [ ] Tests d'intégration contre un vrai ADB (émulateur Android TV) en plus du faux ADB
- [ ] Appairage Google TV (Wi-Fi) : confirmer le flux complet sur un vrai appareil
- [ ] Couvrir d'autres cas dans `test/freetv.test.js` : paquets de marque inconnue, TV qui se déconnecte en cours d'opération
- [ ] Faire du dossier un lanceur plus simple (raccourci bureau pour `freetv.cmd`)
- [ ] Compléter la section « Limites connues » du README avec ce qu'on apprend sur la vraie TV

---

Ordre conseillé : **1 → 2 → 3** (PC et TV prêts, premier essai prudent), puis **8** (pousser le code),
puis **4**, **6** et **7** dans l'ordre qui t'amuse.
