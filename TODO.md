# TODO — FREE_TV (côté PC)

État au 2026-11-14 : premier essai sur une vraie TV fait (**TCL UnionTV, Android 9**, correctif 2020-11),
d'après le journal `backups/`. Les cases ci-dessous ne sont cochées que si une trace le prouve ; ce qui
ne laisse pas de trace (audit, diagnostic, lecture des applis) reste à cocher à la main.
Cases à cocher : `[x]` fait, `[ ]` à faire.

## 1. Préparer le PC

- [x] Node.js installé (v24, il en faut ≥ 18)
- [x] Git installé, dépôt local en place
- [x] Java installé (OpenJDK 21) — utile pour compiler le launcher
- [x] **Installer ADB** : `powershell -ExecutionPolicy Bypass -File setup.ps1` (fait : `vendor\platform-tools`, v37.0.1)
- [x] Vérifier qu'`adb version` répond depuis `vendor\` et que la signature Google est acceptée (signature Google LLC valide)
- [x] Mettre le PC et la TV sur le même réseau (connectée en 10.229.123.166 puis 192.168.1.98)
- [ ] Réserver l'IP de la TV dans la box (DHCP) : elle a déjà changé une fois
- [ ] Pare-feu Windows : autoriser `adb.exe` en réseau privé si `FIND TV` ne trouve rien

## 2. Préparer la TV

- [x] Paramètres > Préférences de l'appareil > À propos > 7 appuis sur « Build »
- [x] Options pour les développeurs : activer Débogage USB (et Débogage réseau s'il existe)
- [x] Noter la marque / le modèle : **TCL UnionTV**, Android TV 9
- [x] Vérifier que la TV est bien Android TV / Google TV

## 3. Premier essai sur une vraie TV (priorité)

- [x] `.\freetv.cmd` puis `FIND TV` / saisir l'IP / `CONNECT`, accepter la fenêtre sur la TV
- [x] Onglet DEVICE : l'état RAM / stockage est correct
- [x] Sauvegarde avant le premier changement (`snapshot-2026-11-13T18-51…` et `original-sn_…json`)
- [x] Copier `backups\snapshots\original-sn_10253743543637534B90.json` hors du PC : dépôt privé séparé `CyberSkull22/free_tv-secrets` (2026-11-14, copie vérifiée)
- [x] Onglet SECURITY : lancer l'audit, noter la note de départ (73/100, correctif de 2020)
- [x] Onglet PERF : diagnostic de lenteur, noter les chiffres avant
- [x] DEBLOAT fait le 2026-11-13 : 17 paquets, niveau MAX (pubs, traceurs, bloatware, Assistant)
- [ ] Vérifier à la main que tout marche après redémarrage (touche Home, HDMI, réglages)
- [ ] Vérifier que `freetv debloat` ne demande **pas** `--force` sur la TCL (validée dans `data/devices.json` : marque `tcl` + Android 9) et qu'il le demande bien sur toute autre TV ; ajouter une ligne dans `data/devices.json` pour chaque nouvelle TV après un essai complet
- [x] Tester `UNDO` : `com.tcl.usercenter` désactivé puis restauré le 2026-11-14
- [x] `check` / `sync` : la TV correspond à la sauvegarde (rapports dans `backups/reports/`)
- [x] Les sauvegardes suivent la TV par numéro de série, plus par IP (`original-sn_…json`)
- [ ] Noter tout paquet mal classé (désactivé à tort, ou pub qui reste) pour corriger `data/packages.json`

## 4. Streaming et DNS (à confirmer en vrai)

- [ ] `.\freetv.cmd streaming` : Netflix, Deezer, Spotify, Prime, Disney+, YouTube s'ouvrent et lisent
- [x] Activer le DNS anti-pub (AdGuard testé : serveurs de streaming joignables) et revérifier la lecture dans chaque appli
  (essai du 2026-11-14 : DNS activé, streaming OK, puis annulé à la main par `restore` pour tester UNDO ; pas l'annulation automatique)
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

- [x] `powershell -ExecutionPolicy Bypass -File setup.ps1 -Launcher` (SDK Android dans `vendor\android-sdk`)
- [x] `powershell -ExecutionPolicy Bypass -File launcher\build.ps1` → `launcher\build\freetv-launcher.apk`
- [x] `JAVA_HOME` doit pointer vers `C:\Program Files\OpenJDK` (pas `…\bin`), sinon `d8` échoue dans `build.ps1`
- [x] Sauvegarder `launcher\keystore\` hors du PC : dans `free_tv-secrets` (2026-11-14, copie vérifiée)
- [x] Launcher 1.3 installé (même clé que la 1.1, réglages gardés), répond à Home
- [x] Launcher 1.4 installé le 2026-11-14 : accueil dessiné, liste des applis (tuiles), INFOS ET BOURSE vérifiés par capture ; Home sur l'accueil ramène en haut (corrigé : la sélection restait au fond de la liste)
- [ ] Tester navigation à la télécommande, favoris, applis masquées
- [x] Accueil d'origine (`com.google.android.tvlauncher`) désactivé, la touche Home mène au launcher FREE_TV
- [ ] Vérifier l'annulation automatique si Home ne mène plus nulle part
- [ ] Vérifier sur plusieurs tailles d'écran / résolutions (1080p, 4K)
- [ ] **Launcher 1.1 / 1.2 (compilé, pas encore validé à l'écran)** : valider écran par écran :
  recherche, tri / déplacement, panneau rapide (touche ROUGE), ENTREES / HDMI, REGLAGES ANDROID (quelles lignes
  sont « INDISPONIBLE » sur cette marque ?), INFOS SYSTEME, VIE PRIVEE, FICHIERS USB, installation d'un APK par clé USB,
  économiseur (launcher et système), code PIN / mode enfant, mode sans échec (provoquer 3 plantages)
- [ ] Mise à jour du launcher par clé USB : copier `freetv-launcher.apk`, comparer le SHA-256 affiché par `build.ps1`
- [ ] Récupérer un rapport de diagnostic (INFOS SYSTEME > EXPORTER) avec `adb pull`

## 7. Design (monochrome « hacker », style Flipper Zero / BlackArch)

- [x] Design retenu pour l'accueil TV : n°05 « Brutalist web » (`design-lab/home.html`)
- [x] Les 20 designs de `design-lab/home.html` au choix dans le launcher 1.2 (réglage DESIGN DE L'ACCUEIL) : compilé le 2026-11-13
- [x] Un fichier par design (`Design01.java` … `Design20.java`, outils communs dans `Design.java`) : 2026-11-14
- [ ] Vérifier les 20 designs à l'écran sur la TV (capture `adb exec-out screencap -p` de chacun) et corriger les écarts avec la maquette
- [x] Reporté dans le launcher : `MainActivity` / `SettingsActivity` / `Feeds` / `Cfg` / `Ticker`
- [x] Compilé (`javac` + `d8` OK le 2026-11-14) ; la CI le recompile à chaque push
- [ ] Tester sur la TV : bandeaux (INTERNET = OUI), paramètres à la télécommande, favoris (appui long), thème clair, 12 h
- [ ] Vérifier le flux ProPublica et l'endpoint Yahoo Finance depuis la TV (Stooq bloque les clients non-navigateur : testé, inutilisable)
- [x] Secours si Yahoo casse : CoinGecko (BTC, ETH) et Frankfurter / BCE (EUR/USD), testés depuis le PC le 2026-11-14 ; actions et indices : pas de source libre fiable
- [ ] Vérifier le secours sur la TV (couper Yahoo, par ex. avec le DNS anti-pub, et regarder le bandeau bourse)
- [ ] Reporter le style retenu dans `ui/index.html` (tableau de bord PC)
- [x] `design-lab/` est dans le dépôt (maquettes de référence des 20 designs)
- [ ] Contrainte : strictement noir et blanc, monospace, bordures franches, ni dégradés ni coins arrondis, rien de style Apple

## 8. Git et GitHub

- [x] Deux commits locaux sur `main`
- [x] `main` est sur `origin` (`https://github.com/CyberSkull22/free_tv.git`), vérifié le 2026-11-16 (même commit que le local)
- [x] `design-lab/` ajouté au dépôt
- [x] Vérifier que `backups/`, `vendor/`, `launcher/keystore/` restent bien hors dépôt (`.gitignore` OK)
- [ ] Tester `.\freetv.cmd update` (le dépôt est poussé) : il refuse tout commit non signé par `allowed_signers`. Les commits faits depuis le cloud (sessions Claude Code) ne sont **pas** signés : les re-signer sur le PC avant de les fusionner dans `main` (`git rebase --exec "git commit --amend --no-edit -S" origin/main`), sinon `update` les refusera
- [x] CI : `npm run check` + `npm test` (Windows / Linux, Node 18 et 22) et compilation du launcher (`javac` + `d8`)
- [x] Workflow de release : étiquette `vX.Y.Z` → zip du toolkit + SHA-256 (pas d'APK : chacun signe le sien)
- [x] Signature des commits : clé SSH `~/.ssh/freetv_signing`, dans `allowed_signers`, Git signe tout automatiquement (2026-11-14)
- [x] Sauvegarder `C:\Users\Eleve\.ssh\freetv_signing` hors du PC : dans `free_tv-secrets` (2026-11-14, copie vérifiée)
- [ ] **Chiffrer `free_tv-secrets`** (action manuelle) : ce dépôt est sur le même compte GitHub que le code, donc un compte volé donne la clé de signature (que `freetv update` accepte) et le keystore du launcher.
  1. `.\freetv.cmd vault seal backups launcher\keystore %USERPROFILE%\.ssh\freetv_signing --out secrets.fvault` (phrase de passe dans un gestionnaire de mots de passe, pas dans le dépôt)
  2. `.\freetv.cmd vault open secrets.fvault --to test-restauration` : vérifier que tout se relit
  3. dans `free_tv-secrets`, ne garder que `secrets.fvault` ; **l'historique Git garde les anciens fichiers en clair** : supprimer le dépôt et le recréer avec le seul `.fvault`
  4. considérer la clé de signature comme exposée tant qu'elle a été en clair sur GitHub : en générer une nouvelle, la mettre dans `allowed_signers`, retirer l'ancienne (le keystore du launcher, lui, ne peut pas changer sans désinstaller le launcher : à arbitrer)
- [ ] Ne jamais rendre `free_tv-secrets` public ; idéalement une 2e copie hors ligne (clé USB) au cas où le compte GitHub serait perdu
- [ ] Ajouter une phrase de passe à la clé : `ssh-keygen -p -f ~/.ssh/freetv_signing` (2 minutes : à faire avant tout le reste de cette section)
- [ ] Badge « Verified » : GitHub > Settings > SSH and GPG keys > New SSH key, type **Signing Key**, coller `freetv_signing.pub`

## 9. Sauvegardes et sécurité

- [x] Copier `backups\snapshots\original-<tv>.json` à un endroit sûr dès qu'il existe : dans `free_tv-secrets`
- [ ] Après chaque nouvelle sauvegarde de la TV : refaire `freetv vault seal backups … --out secrets.fvault` et pousser le `.fvault` (jamais le dossier en clair)
- [ ] Prendre un `freetv backup` avant chaque mise à jour système de la TV
- [ ] Après chaque mise à jour système : `freetv check`, puis `freetv sync` si ça a dérivé
- [ ] Fin de session : `Verrouiller ADB` (onglet SECURITY)
- [ ] `setup.ps1 -Update` de temps en temps pour récupérer la dernière version d'ADB

## 10. Améliorations possibles (plus tard)

- [ ] Tests d'intégration contre un vrai ADB (émulateur Android TV) en plus du faux ADB
- [x] Tests 20x plus rapides (faux ADB chargé en mémoire) et debloat / UNDO / sync par lots de commandes adb : 2026-11-14
- [x] Debloat / enable / UNDO groupés vérifiés sur la TCL le 2026-11-14 (com.tcl.usercenter), TV conforme à la sauvegarde ensuite
- [x] Tableau de bord : script dans `ui/app.js`, CSP sans script en ligne : 2026-11-14
- [x] Tests Java du launcher (`npm run test:launcher`, aussi en CI) ; `MainActivity` découpé (`App`, `AppList`, `Tiles`, `FeedText`) : 2026-11-14
- [ ] Continuer le découpage de `MainActivity` (menu d'appli, déplacement, recherche) après validation à l'écran
- [ ] Appairage Google TV (Wi-Fi) : confirmer le flux complet sur un vrai appareil
- [x] Garde-fous sur les données (`test/data.test.js`) et cohérence du tableau de bord (`test/ui.test.js`)
- [x] README en anglais (`README.en.md`)
- [x] Tests découpés par domaine (`test/device`, `debloat`, `tweaks`, `snapshot`, `server` + `helpers.js` commun)
- [x] Notes des paquets « caution » / « expert » : les 29 en ont une, et `test/data.test.js` l'exige (vérifié le 2026-11-16 ; la ligne d'origine était périmée)
- [x] Tests : appareil de marque inconnue (`--force` / `acceptUntested`), TV injoignable, TV qui lâche en plein lot, TV muette sans sauvegarde d'origine vide (`test/safety.test.js`, 2026-11-16)
- [ ] Faire du dossier un lanceur plus simple (raccourci bureau pour `freetv.cmd`)
- [ ] Compléter la section « Limites connues » du README avec ce qu'on apprend sur la vraie TV

---

Ordre conseillé : **1 → 2 → 3** (PC et TV prêts, premier essai prudent), puis **8** (pousser le code),
puis **4**, **6** et **7** dans l'ordre qui t'amuse.
