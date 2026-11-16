# FREE_TV

[![tests](https://github.com/CyberSkull22/free_tv/actions/workflows/test.yml/badge.svg)](https://github.com/CyberSkull22/free_tv/actions/workflows/test.yml)

*English: [README.en.md](README.en.md)*

Toolkit pour reprendre la main sur une Android TV / Google TV : moins de pubs et de traceurs,
une TV plus rapide, un audit de sécurité, et un accès direct à toutes tes applis Android.
Tout passe par ADB en Wi-Fi : pas de root, pas de câble, rien de désinstallé, tout est annulable.

Inspiré de [cleanyourtv](https://github.com/Gathin23/cleanyourtv) (méthode `pm disable-user`,
garde-fous anti-brick, journal de restauration), avec une interface noir et blanc façon terminal.

## Démarrage

```powershell
powershell -ExecutionPolicy Bypass -File setup.ps1   # installe ADB dans vendor\ (une fois)
.\freetv.cmd                                         # ouvre le tableau de bord
```

Sur la TV : Paramètres > Préférences de l'appareil > À propos > 7 appuis sur « Build », puis
Options pour les développeurs > Débogage USB (et Débogage réseau s'il existe). Dans le tableau
de bord : `FIND TV` ou saisis l'IP, `CONNECT`, puis accepte la fenêtre sur la TV.

Pour essayer sans TV : `node test/demo.js` (TV simulée, ouvre le lien `http://127.0.0.1:7879/?t=…` affiché).

## Les onglets

| Onglet | Rôle |
| --- | --- |
| DEVICE | Connexion, appairage Google TV, état RAM / stockage |
| DEBLOAT | Désactive pubs, traceurs, bloatware. Profils LIGHT / BALANCED / MAX, puis réglage ligne par ligne |
| PRIVACY | DNS anti-pub chiffré (AdGuard, Mullvad ou le tien), réglages système, liste des réglages à faire à la télécommande |
| PERF | Diagnostic de lenteur chiffré, animations, vidage des caches, optimisation profonde |
| SECURITY | Audit noté sur 100 (ADB, correctifs, firmware, Play Protect, sources inconnues…), verrouillage d'ADB |
| APPS | Toutes les applis (TV et « téléphone »), lancer / arrêter / désinstaller, installer un APK, launcher FREE_TV |
| REMOTE | Télécommande et clavier depuis le PC, capture de l'écran |
| BACKUP | Sauvegarde complète de la TV, contrôle après une mise à jour système, mises à jour autorisées |
| UNDO | Journal de chaque changement, restauration en un clic |

Navigation au clavier : `1`…`9` pour les onglets, `[` `]` précédent / suivant, `/` pour filtrer les listes
(DEBLOAT, APPS), `R` pour recharger, `?` pour l'aide. L'adresse suit l'onglet (`#debloat`, `#apps`…) :
précédent / suivant du navigateur et favoris fonctionnent.

Personnalisation (bouton `[≡] PERSO` ou touche `,`, `T` change de thème) : les 4 thèmes monochromes du
launcher + auto, échelle, densité, police, ombres / trame / curseur, textes d'aide ; ordre des onglets,
onglets masqués, onglet de démarrage ; actions épinglées dans l'en-tête (vider les caches, libérer la RAM,
sauvegarder, test streaming, HOME, lecture, muet, reboot, verrouiller) ; hauteur du journal ; nom affiché
pour chaque TV (onglet DEVICE). Tout reste dans le navigateur, exportable / importable en JSON.

## Ligne de commande

La même chose existe en ligne de commande : `.\freetv.cmd help` liste les commandes par groupe,
`.\freetv.cmd help <commande>` (ou `<commande> --help`) détaille ses options.

| Option | Effet |
| --- | --- |
| `--serial`, `-s <série>` | TV à piloter si plusieurs sont connectées (ou `FREETV_SERIAL`) |
| `--yes`, `-y` | pas de confirmation (scripts, tâches planifiées) |
| `--no-color` | sortie sans couleurs (ou `NO_COLOR=1`) |
| `--help`, `-h` / `--version`, `-v` | aide / version |

Les options s'écrivent `--out fichier.json` ou `--out=fichier.json`, les drapeaux courts se groupent (`-sy`).
Une commande ou une option mal tapée propose la bonne (`deblot` → `debloat`). Codes de sortie : `0` OK,
`1` échec ou différences (`check`), `2` erreur d'utilisation. Hors terminal, les commandes qui demandent
une confirmation (`debloat`, `sync`, `restore --all`, `lock`) exigent `--yes`.

## Sauvegarde et mises à jour

Comme `recovery.py` de cleanyourtv, FREE_TV écrit l'état de la TV **avant** son premier changement
(un échec de sauvegarde stoppe l'opération). Les fichiers sont dans `backups/snapshots/` :

| Fichier | Contenu |
| --- | --- |
| `original-<tv>.json` | État avant le tout premier changement. Jamais écrasé. |
| `cleaned-<tv>.json` | État voulu après ton dernier debloat. Sert de référence après une mise à jour. |
| `snapshot-<date>.json` | Tes sauvegardes manuelles : `freetv backup avant-mise-a-jour` |

Chaque fichier contient l'état de tous les paquets (actif / désactivé), l'accueil par défaut, les
réglages touchés par FREE_TV (animations, DNS privé, scans…) et la liste de tes applis installées.
Copie-les hors du dossier du projet pour les garder (`freetv backup --out F:\\ma-tv.json`).

```powershell
.\freetv.cmd backup avant-mise-a-jour   # sauvegarde complète
.\freetv.cmd check                      # compare la TV à la référence (code 1 s'il y a des différences)
.\freetv.cmd check --report             # idem + rapport daté dans backups/reports/
.\freetv.cmd sync                       # remet la TV dans cet état (mêmes garde-fous que debloat)
.\freetv.cmd sync --original            # retour à l'état d'avant FREE_TV
.\freetv.cmd updates                    # les mises à jour sont-elles possibles ?
.\freetv.cmd updates --allow            # réactive les services de mise à jour coupés
.\freetv.cmd update                     # met à jour FREE_TV lui-même (git pull --ff-only)
```

**Mises à jour de la TV.** Le Play Store, les services Google et `configupdater` ne sont jamais
désactivés : les applis (Netflix, Deezer…) se mettent à jour normalement. Les services de mise à
jour du firmware (Xiaomi, Fire OS) ne sont dans aucun profil et demandent une confirmation explicite.
Après une mise à jour système, les paquets nettoyés peuvent être remis en route et le launcher
remplacé : `freetv check` le montre (et signale le changement de firmware depuis la sauvegarde),
`freetv sync` réapplique ton nettoyage et écrit un rapport avant / après dans `backups/reports/`. Pour installer un firmware
alors que l'updater est coupé : `updates --allow`, mise à jour, redémarrage, puis `sync`.

**Copies hors du PC : le coffre.** Un dépôt GitHub privé ne protège pas contre un compte volé, et
sauvegardes, `launcher\keystore\` et clé de signature y valent chacune un accès ou une signature. Chiffre
avant de pousser, jamais après :

```powershell
.\freetv.cmd vault seal backups launcher\keystore --out secrets.fvault   # phrase de passe : 12 caractères minimum
.\freetv.cmd vault open secrets.fvault --to restauration                   # rien n'est écrasé sans --overwrite
```

AES-256-GCM, clé dérivée par scrypt, noms de fichiers chiffrés aussi, extraction refusée hors du dossier
cible. Une mauvaise phrase de passe et un fichier modifié donnent le même refus. **Il n'y a aucune récupération
possible** si tu perds la phrase : garde-la dans un gestionnaire de mots de passe, pas dans le même dépôt.
Pousser un `.fvault` n'efface pas l'historique Git : une copie en clair déjà poussée reste lisible dans les
anciens commits. Les fichiers locaux de `backups\` restent en clair sur le disque (active BitLocker).

**Mises à jour de FREE_TV.** `freetv update` récupère le code et les nouvelles listes de paquets
(avance rapide seulement, refusé s'il y a des modifications locales). Le dernier commit distant doit
être signé par une clé listée dans `allowed_signers` (ou du trousseau GPG local) : un dépôt piraté ne
peut pas pousser de code chez toi. `--allow-unsigned` passe outre, à tes risques. `setup.ps1 -Update`
remplace ADB par la dernière version, après vérification de la signature Google.

## Listes communautaires (CleanYourTV)

`data/packages.json` reste la base vérifiée : elle seule alimente les profils LIGHT / BALANCED / MAX.
À côté, `data/community.json` reprend les **472 listes par modèle de
[CleanYourTV](https://github.com/Gathin23/cleanyourtv)** (127 marques, 1 790 paquets, licence MIT,
voir `data/community-LICENSE.txt`) :

- DEBLOAT > **Listes communautaires** montre les paquets de ta TV absents de la base mais désactivés
  par d'autres sur leur modèle, triés par nombre de modèles de **ta** marque. Jamais cochés d'office,
  mêmes garde-fous que le reste (composants vitaux, HDMI, dernier launcher, streaming).
- Les paquets de la base affichent aussi « vu sur N modèle(s) dont M de ta marque ».
- `freetv why <paquet>` dit ce qu'en pense la base FREE_TV et quels modèles le désactivent
  (`--brand sony` pour mettre une marque en avant, `--all` pour la liste complète). Marche sans TV.

Pour rafraîchir les listes : `npm run lists` (télécharge depuis GitHub), ou
`node tools/import-cleanyourtv.js <clone de cleanyourtv>`. Ce qui marche sur une autre TV
peut casser la tienne : ces listes disent ce que d'autres ont fait, pas ce qui est sûr.

## Netflix, Deezer, Spotify, Prime, Disney+…

- Aucun profil ne désactive une appli de streaming. Les désactiver à la main demande une
  confirmation nommée, et l'activation Netflix (`com.netflix.partner.activation`) est verrouillée.
- `freetv streaming` (ou APPS > Streaming) montre pour chaque appli : installée, active, lançable,
  et si ses serveurs répondent avec ton DNS. `--fix` réactive ce qui aurait été coupé.
- **DNS anti-pub** : FREE_TV teste les serveurs de streaming avant et après le changement et
  **annule tout seul** si le filtre en bloque un qui répondait avant. `--force` pour passer outre.
- Le launcher FREE_TV lance ces applis comme n'importe quelle autre (écran TV ou Android).

Limite : tout ceci est vérifié contre une TV simulée, pas contre une vraie. Un ping qui répond
prouve que le nom se résout, pas que Netflix accepte de lire (comptes, DRM, région).

## Le launcher FREE_TV

Accueil monochrome pour la TV (`launcher/`) avec **les 20 designs de `design-lab/home.html` au choix**
(Paramètres > APPARENCE > DESIGN DE L'ACCUEIL) : TUI ncurses, Flipper 1-bit, Gazette, Swiss poster,
Brutalist web (par défaut), Blueprint, Ticket de caisse, Norton Commander, CRT phosphore, Oscilloscope,
Bureau 1-bit 1984, Menu RPG, HUD sci-fi, Tableur, Un seul prompt, Kanban, Affiche Bauhaus,
Dossier classifié, Tableau des départs, Radar-horloge, plus l'accueil CLASSIQUE à tuiles et icônes.
Chaque design montre l'heure, la date, 8 favoris (complétés par les applis récentes), les infos et la
bourse ; flèches pour choisir, OK pour lancer, flèche Bas depuis la dernière ligne pour la liste complète
des applis. Les designs sont dessinés en code (un fichier par design, `Design01.java` à `Design20.java`,
outils communs dans `Design.java`, toile 960 × 540 mise à l'échelle), avec les
polices système d'Android : pas de polices téléchargées, donc un rendu proche mais pas identique à la maquette.
Le thème CLAIR inverse les designs sombres, SOMBRE inverse les designs clairs, OLED atténue le blanc.
Quelques fichiers Java, aucune dépendance.

Version 1.2 (2026-11-13 : compilée, **pas encore vérifiée à l'écran sur la TV**) :

| Écran | Contenu |
| --- | --- |
| Accueil | recherche (touche RECHERCHE, lettres, voix), tri (nom, installation, mise à jour, catégorie, perso), filtre TV / Android, sections RÉCENTES et NOUVELLES, déplacement des applis (MENU > Déplacer), CH+/CH- pour changer de section, touches 1-9 = favoris, touches de couleur configurables |
| Apparence | 4 thèmes noir et blanc (sombre, clair, contraste élevé, OLED), taille du texte et des tuiles, colonnes, lignes de favoris, 3 dispositions, fonds (grille, trame, points, diagonales, image USB), fond animé, transparence, sons de navigation |
| Panneau rapide | touche ROUGE : volume / muet, réseau, Bluetooth, HDMI, TV en direct, Play Store, économiseur, écran noir… + état (réseau, stockage, mémoire, température) ; raccourcis au choix |
| Entrées / HDMI | sources du TV Input Framework, état, renommage, dernière source au démarrage, état HDMI-CEC |
| Réglages Android | raccourci direct vers chaque sous-menu (Wi-Fi, Ethernet, VPN, Bluetooth, affichage, son, langue, date, clavier, comptes, stockage, applis, accessibilité, confidentialité, sécurité, développeurs, mise à jour système, réinitialisation…) |
| Infos système | appareil, firmware, processeur, GPU, température, RAM, stockage, sortie vidéo, HDR, son et formats (Dolby, DTS), réseau détaillé (DNS, signal, Ethernet), Bluetooth (bascule, appareils), veille de l'écran, luminosité, journal, rapport exportable |
| Vie privée | qui a le micro, la localisation, l'usage, le démarrage auto, les sources inconnues… lien direct vers chaque fiche |
| Fichiers USB | parcourir clés et disques, ouvrir vidéos / musique / photos dans le lecteur de la TV, installer un APK |
| Installer un APK | SHA-256 du fichier, comparaison avec l'empreinte publiée, certificat du signataire, même signataire que l'appli installée, version, autorisations ; sert aussi à mettre à jour le launcher depuis une clé USB |
| Économiseur | après 5 à 60 min d'inactivité : horloge mobile (anti-marquage OLED), horloge + date, photo, animé, écran noir ; aussi proposé comme économiseur système |
| Contrôle parental | code PIN (haché), applis verrouillées, paramètres protégés, mode enfant |
| Récupération | journal local, mode sans échec après 3 plantages en 5 min (réseau, fond et démarrage auto coupés), lien vers l'accueil d'origine |

Limites : Android interdit à une appli normale de choisir la résolution, la sortie audio ou de piloter
le HDMI-CEC ; ces lignes ouvrent les réglages du constructeur. Le nom du Wi-Fi reste masqué (il faudrait
la localisation, non demandée). Interface en français uniquement.

**Réseau.** Le réglage `INTERNET` est sur **NON par défaut** : tant qu'il l'est, le launcher
n'ouvre aucune connexion. Sur OUI, trois sortes de requêtes seulement partent (`Feeds.java`), sans
identifiant ni liste d'applis : le flux RSS (ProPublica, ou ton flux https), les cours
(endpoint public non officiel de Yahoo Finance, il peut changer ; s'il échoue, secours CoinGecko
pour BTC / ETH et Frankfurter, taux de la BCE, pour EUR/USD) et la météo (Open-Meteo).
Android ne permet pas de retirer une permission à l'exécution : l'APK déclare `INTERNET`. Pour un
launcher strictement hors ligne, supprime cette ligne du manifeste et `Feeds.java`, puis recompile.

```powershell
powershell -ExecutionPolicy Bypass -File setup.ps1 -Launcher   # SDK Android minimal (~250 Mo)
powershell -ExecutionPolicy Bypass -File launcher\build.ps1    # produit launcher\build\freetv-launcher.apk
```

`build.ps1` lit la version dans `Version.java` et affiche l'empreinte SHA-256 de l'APK (à comparer
dans l'écran « Installer un APK » de la TV lors d'une mise à jour par clé USB).

Puis onglet APPS > « Installer le launcher ». Si la touche Home ouvre encore l'accueil d'origine,
désactive celui-ci dans DEBLOAT (catégorie `launcher`) : c'est autorisé dès qu'un second launcher
est installé.

## Ce qui te protège

- **Jamais désactivés** : système, Paramètres, Play Store et services Google, clavier actif,
  pilotes HDMI / tuner (`TV_INPUT_HARDWARE`), couches MediaTek / Amlogic / Realtek, assistant
  de configuration Google TV. La liste est dans `src/debloat.js` (`CORE_RE`).
- **Launcher** : l'accueil ne peut pas être coupé s'il est le seul ; après coup, si la touche
  Home ne mène plus nulle part, le changement est annulé automatiquement.
- **DNS** : après activation, une résolution est testée depuis la TV ; en cas d'échec le réglage
  précédent est remis.
- **Journal** : chaque action écrit l'état d'avant dans `backups/`, et une sauvegarde complète de
  l'état d'origine est écrite avant le premier changement, quel qu'il soit (debloat, réglages, DNS,
  verrouillage ADB, installation / désinstallation d'appli, `streaming --fix`, `updates --allow`, `sync`).
  Si elle échoue, rien n'est envoyé à la TV.
- **Appareil jamais essayé** : `debloat` exige `--force` (CLI) ou une confirmation (tableau de bord) sur un
  modèle absent de `data/devices.json`, c'est-à-dire tout sauf ce qui a vraiment tourné. `--yes` ne remplace pas
  `--force`. Pour ajouter un appareil : un essai complet (debloat, redémarrage, Home, HDMI, UNDO), puis une ligne dans ce fichier.
- **Coupure en cours d'opération** : si la TV lâche en plein lot, le debloat relit l'état réel ; ce qu'il ne peut
  pas vérifier est marqué « incertain » et mis au journal par précaution (réactiver un paquet actif est sans effet).
  Une TV muette n'écrit jamais de sauvegarde « d'origine » vide.
- **Garde-fous souples** : applis de streaming et services de mise à jour ne se désactivent qu'avec
  une confirmation explicite, jamais via un profil.
- **Tableau de bord** : écoute uniquement sur 127.0.0.1, en-tête Host vérifié. Le jeton aléatoire
  n'existe que dans le lien ouvert au lancement, échangé contre un cookie `HttpOnly` / `SameSite=Strict` :
  il n'apparaît jamais dans la page. Les commandes partent en tableau d'arguments, les noms de paquets sont validés.
- **ADB** : `setup.ps1` n'accepte `adb.exe` que s'il est signé par Google LLC (nom exact vérifié).
  FREE_TV n'utilise que cet adb (ou `FREETV_ADB`), jamais un `adb` trouvé dans le `PATH` sans
  `FREETV_ADB_FROM_PATH=1`. Pense à `Verrouiller ADB` (onglet SECURITY) en fin de session, et protège
  `%USERPROFILE%\.android\adbkey` : ce fichier vaut autorisation sur ta TV.
- **PIN du launcher** : 5 essais, puis attente de 30 s doublée à chaque erreur (1 h max), même après redémarrage.
- **CI** : actions GitHub épinglées par commit, jeton en lecture seule.

En dernier recours, Paramètres > Applis sur la TV permet de réactiver un paquet à la
télécommande, et une réinitialisation d'usine remet tout à zéro.

**Réinitialisation d'usine (procédure).** Elle efface applis, comptes et réglages ; les sauvegardes
FREE_TV restent sur le PC. 1) `freetv backup avant-reset` et copie le fichier hors du projet.
2) Sur la TV : Paramètres > Préférences de l'appareil > À propos (ou Système) > Réinitialiser
(raccourci : launcher > RÉGLAGES ANDROID > RÉINITIALISATION). Si la TV ne démarre plus : mode
recovery du constructeur (souvent bouton d'alimentation maintenu au branchement), puis « Wipe data /
factory reset ». 3) Après l'assistant Google : réactiver le débogage, `freetv sync` pour retrouver
le nettoyage, réinstaller le launcher.

## Limites connues

- Le DNS ne retire pas les pubs intégrées aux vidéos YouTube.
- Identifiant publicitaire et diagnostics Google se règlent à la télécommande (voir PRIVACY).
- Les listes de paquets (`data/packages.json`) couvrent le socle Google et Xiaomi, Sony,
  Philips, TCL, Fire TV, Shield. Pour les autres marques, les listes communautaires (CleanYourTV,
  127 marques) et la section « À vérifier » de DEBLOAT donnent des pistes, sans jamais rien cocher d'office.
- Un seul appareil est validé sur du vrai matériel : TCL UnionTV, Android 9 (`data/devices.json`). Les autres
  passent par `--force`.
- Samsung (Tizen), LG (webOS), Roku et Hisense VIDAA ne sont pas des Android TV : pas d'ADB.

## Tests

```powershell
npm run check   # syntaxe de tous les fichiers JavaScript
npm test        # tests du toolkit, des données et du tableau de bord (quelques secondes)
npm run test:launcher   # tests Java du launcher sur la JVM (JDK + setup.ps1 -Launcher)
```

Les tests tournent contre un faux ADB (`test/mock-adb.js`) : aucune TV requise.
`test/data.test.js` empêche qu'une erreur dans `data/*.json` propose un composant vital ;
`test/ui.test.js` vérifie que le tableau de bord se compile et n'appelle que des routes qui existent.
Les tests du launcher (`launcher/test`) couvrent le code Java pur : texte des bandeaux, filtrage des
liens d'articles, adresses des sources de cours. La CI les lance, puis compile le launcher (`javac` + `d8`, sans signature).

## Avertissement

FREE_TV modifie ta TV via ADB. Tout est conçu pour être annulable, mais tu l'utilises à tes
risques : fais une sauvegarde (`freetv backup`) avant de toucher à quoi que ce soit.

## Contribuer

Les retours sur de vraies TV (paquets mal classés, marques non couvertes) sont le plus utile.
`npm test` lance les tests, `npm run demo` le tableau de bord sur une TV simulée, sans aucune dépendance.
Voir [CONTRIBUTING.md](CONTRIBUTING.md), et [SECURITY.md](SECURITY.md) pour signaler une faille.

## Licence

[MIT](LICENSE)
