# Cahier des charges — OS / Launcher Android TV

> **État au 2026-11-13 : reste à faire uniquement.** Tout ce que le code de FREE_TV prend déjà en charge
> (côté PC ou launcher) a été retiré de cette liste. « Pris en charge » = écrit et testé contre le faux ADB
> (`test/mock-adb.js`) ; rien n'a encore tourné sur une vraie TV (voir `TODO.md`).
> La numérotation d'origine est conservée : les numéros manquants correspondent à des sections entièrement couvertes
> (2.2 navigation, 3.1 bibliothèque, 3.2 actions sur les applis, 3.3 gestion des applis système, 4.1 Play Store,
> 5.2 Bluetooth, 6 centre de contrôle rapide (sauf 2 lignes), 9 économiseur et veille, 11.3 et 11.4 suivi des sauvegardes).
>
> **Mise à jour du 2026-11-13 (launcher 1.1)** : les fonctions retirées ce jour côté launcher (recherche, tri, déplacement,
> grille, fonds, thèmes, panneau rapide, HDMI, raccourcis réglages, infos système, économiseur, PIN, APK par USB,
> vie privée, diagnostic, mode sans échec) sont **écrites mais ni compilées ni testées sur une TV** : la section 21
> reste la référence pour les valider. Côté PC : `check` signale le changement de firmware, `check --report` et
> `sync` écrivent un rapport daté.

## 1. Objectif du projet

Développer un environnement Android TV personnalisé, similaire à CleanYourTV, permettant de remplacer l'expérience d'accueil constructeur, de simplifier l'utilisation du téléviseur, de gérer les applications, de nettoyer le système et de conserver les fonctionnalités natives d'Android TV.

Le projet doit être :
- Rapide et léger.
- Entièrement utilisable avec une télécommande.
- Personnalisable.
- Compatible avec plusieurs fabricants de téléviseurs.
- Sécurisé et stable.
- Capable de gérer les applications et les services système.
- Capable de sauvegarder et restaurer les modifications.
- Compatible avec les mécanismes de mise à jour Android d'origine.

### Légende des priorités

- `[MUST]` : Fonction indispensable.
- `[SHOULD]` : Fonction fortement recommandée.
- `[COULD]` : Fonction facultative ou avancée.
- `[SYSTEM]` : Fonction nécessitant ADB, des permissions privilégiées ou une intégration constructeur.

---

# 2. Écran d'accueil (Home / Launcher)

## 2.1 Interface principale

- [ ] [SHOULD] Permettre de personnaliser les couleurs (4 thèmes monochromes livrés ; de vraies couleurs iraient contre la contrainte design : à arbitrer).

---

# 4. Google Play Store

## 4.2 Installation d'applications externes

- [ ] [COULD] Sélectionner un APK depuis un stockage réseau.

---

# 5. Paramètres système

Les raccourcis directs vers chaque réglage (tuile « RÉGLAGES ANDROID ») et l'écran « INFOS SYSTÈME » existent. Restent les réglages qu'une appli n'a pas le droit de modifier :

## 5.1 Réseau

- [ ] [SHOULD] Afficher le nom du Wi-Fi : Android le masque sans l'autorisation de localisation, volontairement non demandée (type de connexion, IP, signal, DNS, MAC et Ethernet sont affichés).

## 5.3 Affichage

- [ ] [SHOULD] Choisir une résolution disponible (les modes sont listés ; le choix reste dans les réglages constructeur, interdit à une appli).
- [ ] [SHOULD] Configurer le taux de rafraîchissement.
- [ ] [SHOULD] Gérer les formats HDR (formats pris en charge affichés ; réglage dans les réglages constructeur).
- [ ] [COULD] Accéder aux paramètres de contraste.
- [ ] [SHOULD] Gérer la mise à l'échelle de l'image.
- [ ] [COULD] Gérer l'overscan.
- [ ] [SHOULD] Gérer l'économie d'énergie de l'écran.

## 5.4 Audio

- [ ] [MUST] Gérer les sorties audio (sorties et formats listés, lien direct vers les réglages son ; une appli ne peut pas forcer la sortie).
- [ ] [SHOULD] Sélectionner les haut-parleurs du téléviseur.
- [ ] [SHOULD] Sélectionner une sortie Bluetooth.
- [ ] [SHOULD] Sélectionner une sortie HDMI ARC/eARC.
- [ ] [SHOULD] Gérer le passthrough audio (état affiché quand la TV l'expose ; modification dans les réglages son).
- [ ] [SHOULD] Gérer les formats audio compatibles (Dolby / DTS / Atmos détectés par sortie ; pas de modification).
- [ ] [COULD] Gérer les modes Surround.
- [ ] [COULD] Gérer Dolby Audio et Dolby Atmos selon les licences et le matériel.

---

# 6. Centre de contrôle rapide

- [ ] [SHOULD] Ajouter un raccourci veille (aujourd'hui : « ÉCRAN NOIR » ; la vraie mise en veille est réservée au système).
- [ ] [COULD] Ajouter un raccourci redémarrage (existe côté PC, pas sur la TV).

---

# 7. Gestion des sources vidéo et entrées HDMI

- [ ] [SHOULD] Gérer HDMI-CEC (état affiché + lien vers les réglages ; le pilotage est réservé aux applis système).
- [ ] [SHOULD] Permettre l'allumage automatique des appareils compatibles.
- [ ] [SHOULD] Permettre l'extinction synchronisée.
- [ ] [SHOULD] Contrôler les appareils HDMI compatibles.
- [ ] [COULD] Gérer les changements automatiques de source.

---

# 8. Télécommande et périphériques

Les touches de navigation, OK, Back, Home, Menu, volume, mute et power sont gérées par Android ou par le launcher : rien à ajouter.

## 8.1 Touches

- [ ] [SHOULD] Microphone (recherche vocale d'appli si la reconnaissance vocale est installée ; la touche est souvent captée par l'assistant).
- [ ] [COULD] Lecture.
- [ ] [COULD] Pause.
- [ ] [COULD] Stop.

## 8.2 Périphériques

- [ ] [COULD] Permettre le remappage des touches lorsque possible (touches de couleur et 1-9 configurables dans le launcher ; rien au niveau système).

---

# 10. Gestion des mises à jour

## 10.1 Mises à jour des applications

Le Play Store et les services Google ne sont jamais désactivés : consultation, installation et réglages de mise à jour passent par le Play Store lui-même.

- [ ] [SHOULD] Gérer les erreurs de mise à jour (rapport de l'échec depuis FREE_TV ; fait pour les APK installés par le launcher, pas pour le Play Store).

## 10.2 Mise à jour du launcher

`freetv update` met à jour le dépôt FREE_TV sur le PC ; le launcher se réinstalle depuis le PC (APPS) ou depuis une clé USB (écran « Installer un APK » : version, empreinte et signataire vérifiés, confirmation, ancienne version conservée en cas d'échec). Restent :

- [ ] [MUST] Vérifier la disponibilité d'une nouvelle version (en ligne : non, par choix de vie privée ; un APK sur clé USB est comparé à la version installée).
- [ ] [SHOULD] Télécharger la mise à jour (aujourd'hui : copie par clé USB ou installation depuis le PC).

## 10.3 Mise à jour du système Android / Firmware

La version Android et le correctif de sécurité s'affichent déjà dans le tableau de bord PC, et les services de mise à jour coupés se réactivent (`freetv updates --allow`).

- [ ] [SHOULD] Afficher les mises à jour disponibles.
- [ ] [SYSTEM] Télécharger le firmware.
- [ ] [SYSTEM] Vérifier l'intégrité du firmware.
- [ ] [SYSTEM] Vérifier la signature du firmware.
- [ ] [SYSTEM] Vérifier la compatibilité matérielle.
- [ ] [SYSTEM] Vérifier l'espace disponible.
- [ ] [SYSTEM] Vérifier les conditions d'alimentation.
- [ ] [SYSTEM] Demander une confirmation avant installation.
- [ ] [SYSTEM] Préparer l'installation.
- [ ] [SYSTEM] Redémarrer pour appliquer la mise à jour.
- [ ] [SYSTEM] Afficher la progression lorsque disponible.
- [ ] [SYSTEM] Vérifier le démarrage après mise à jour.
- [ ] [SYSTEM] Prévoir une récupération après échec.
- [ ] [SYSTEM] Préserver les données utilisateur.

---

# 11. Nettoyage et optimisation du système

## 11.1 Analyse du système

- [ ] [SHOULD] Identifier les services inutilisés.

## 11.2 Nettoyage

- [ ] [SHOULD] Supprimer les raccourcis inutiles.
- [ ] [SHOULD] Proposer un nettoyage par modèle de téléviseur (le nettoyage par marque existe).

---

# 12. Confidentialité et sécurité

- [ ] [SHOULD] Gérer l'identifiant publicitaire (lien direct depuis le launcher ; le réglage reste manuel, non automatisable).
- [ ] [MUST] Vérifier les signatures des mises à jour du projet (`freetv update` fait un `git pull` sans vérification de signature des commits).
- [ ] [MUST] Protéger les sauvegardes (elles restent hors du dépôt Git mais ne sont ni chiffrées ni protégées).

---

# 13. Comptes et profils utilisateurs

- [ ] [COULD] Gérer plusieurs profils si le système le permet.
- [ ] [SHOULD] Gérer les restrictions du Play Store.

---

# 14. Multimédia et diffusion de contenu

Les applications de streaming sont lancées par le launcher et vérifiées depuis le PC (`freetv streaming`) ; la lecture elle-même est celle d'Android et des applications.

## 14.1 Lecture multimédia

- [ ] [SHOULD] Lecture depuis le réseau local.
- [ ] [SHOULD] Prise en charge du 4K lorsque compatible.
- [ ] [SHOULD] Prise en charge du HDR lorsque compatible.
- [ ] [SHOULD] Prise en charge des codecs vidéo compatibles.
- [ ] [SHOULD] Prise en charge des codecs audio compatibles.
- [ ] [SHOULD] Gestion des sous-titres.
- [ ] [SHOULD] Gestion des pistes audio.
- [ ] [SHOULD] Synchronisation audio/vidéo.
- [ ] [SYSTEM] Prise en charge DRM / Widevine selon certification.
- [ ] [SYSTEM] Prise en charge HDCP selon le matériel.

## 14.2 Google Cast et télévision

- [ ] [SHOULD] Prise en charge Google Cast si disponible.
- [ ] [SHOULD] Réception de contenus depuis un téléphone.
- [ ] [SHOULD] Prise en charge des applications TV en direct.
- [ ] [SYSTEM] Gestion des chaînes TV si tuner disponible.
- [ ] [SYSTEM] Recherche des chaînes.
- [ ] [SYSTEM] Gestion du guide électronique des programmes (EPG).
- [ ] [SYSTEM] Gestion de la lecture en direct.
- [ ] [SHOULD] Picture-in-Picture si disponible.
- [ ] [SHOULD] Commandes de lecture depuis la télécommande.

---

# 15. Performances et surveillance

Le PC affiche déjà RAM, stockage, uptime, processus gourmands, modèle, fabricant, version Android et build, avec un diagnostic de lenteur chiffré. Reste :

- [ ] [SHOULD] Détecter les plantages d'applications (ceux du launcher sont journalisés ; ceux des autres applis demandent un accès système).

---

# 16. Personnalisation et expérience utilisateur

- [ ] [COULD] Ajouter des widgets.
- [ ] [MUST] Prendre en charge plusieurs langues (l'interface est en français uniquement).
- [ ] [SHOULD] Fournir des traductions complètes.
- [ ] [SHOULD] Prendre en charge les langues RTL.
- [ ] [SHOULD] Prendre en charge les services d'accessibilité Android (descriptions TalkBack sur les tuiles et lignes, lien vers les réglages ; non testé avec TalkBack).
- [ ] [SHOULD] Adapter la navigation aux personnes ayant des difficultés motrices.

---

# 17. Démarrage, extinction et récupération

- [ ] [MUST] Démarrer correctement après une coupure électrique (à valider sur une vraie TV).
- [ ] [SHOULD] Mettre le téléviseur en veille lorsque possible.

---

# 18. Fonctions propres à un véritable OS Android TV

Cette section concerne un système construit sur AOSP ou une ROM adaptée au matériel. Elle ne peut pas être entièrement implémentée dans un simple launcher APK. Rien n'est couvert par FREE_TV (qui ne touche ni au bootloader, ni au firmware).

## 18.1 Bootloader et démarrage

- [ ] [SYSTEM] Gestion du bootloader.
- [ ] [SYSTEM] Vérification des images de démarrage.
- [ ] [SYSTEM] Secure Boot.
- [ ] [SYSTEM] Gestion des partitions système.
- [ ] [SYSTEM] Gestion du mode recovery.
- [ ] [SYSTEM] Gestion du démarrage sécurisé.

## 18.2 Kernel et matériel

- [ ] [SYSTEM] Gestion du processeur.
- [ ] [SYSTEM] Gestion de la mémoire.
- [ ] [SYSTEM] Gestion du GPU.
- [ ] [SYSTEM] Gestion des pilotes.
- [ ] [SYSTEM] Gestion de la température.
- [ ] [SYSTEM] Gestion de l'alimentation.
- [ ] [SYSTEM] Gestion des périphériques.
- [ ] [SYSTEM] Gestion des interfaces matérielles.

## 18.3 Hardware Abstraction Layer (HAL)

- [ ] [SYSTEM] Audio HAL.
- [ ] [SYSTEM] Graphics HAL.
- [ ] [SYSTEM] Camera HAL si disponible.
- [ ] [SYSTEM] Bluetooth HAL.
- [ ] [SYSTEM] Wi-Fi HAL.
- [ ] [SYSTEM] Power HAL.
- [ ] [SYSTEM] Display HAL.
- [ ] [SYSTEM] TV Input HAL.
- [ ] [SYSTEM] Gestion des périphériques HDMI.

## 18.4 Services Android

- [ ] [SYSTEM] Package Manager.
- [ ] [SYSTEM] Activity Manager.
- [ ] [SYSTEM] Window Manager.
- [ ] [SYSTEM] Permission Manager.
- [ ] [SYSTEM] Notification Manager.
- [ ] [SYSTEM] Storage Manager.
- [ ] [SYSTEM] Power Manager.
- [ ] [SYSTEM] Media Framework.
- [ ] [SYSTEM] Network Manager.
- [ ] [SYSTEM] System UI.
- [ ] [SYSTEM] Settings Provider.
- [ ] [SYSTEM] Input Manager.

## 18.5 Mise à jour et récupération système

- [ ] [SYSTEM] Infrastructure OTA.
- [ ] [SYSTEM] Téléchargement des mises à jour système.
- [ ] [SYSTEM] Vérification cryptographique des mises à jour.
- [ ] [SYSTEM] Compatibilité des images avec le matériel.
- [ ] [SYSTEM] Gestion des partitions A/B ou Virtual A/B si supportées.
- [ ] [SYSTEM] Installation des mises à jour.
- [ ] [SYSTEM] Gestion des échecs de mise à jour.
- [ ] [SYSTEM] Récupération du système.
- [ ] [SYSTEM] Conservation des données utilisateur.
- [ ] [SYSTEM] Vérification du démarrage après mise à jour.

## 18.6 Compatibilité Android

- [ ] [SYSTEM] Respect du Compatibility Definition Document (CDD).
- [ ] [SYSTEM] Exécution des tests CTS.
- [ ] [SYSTEM] Tests de compatibilité multimédia.
- [ ] [SYSTEM] Tests de compatibilité matérielle.
- [ ] [SYSTEM] Tests de sécurité.
- [ ] [SYSTEM] Gestion des exigences Android TV.
- [ ] [SYSTEM] Intégration GMS sous réserve de certification et licence Google.

---

# 19. Architecture logicielle recommandée

Le projet devrait être divisé en modules indépendants.

## 19.1 Modules principaux

Déjà en place (retirés de la liste) : Debloat Engine, Package Analyzer, Backup Manager, Restore Manager, Privacy Manager (partiel : DNS et réglages), Remote Manager côté PC.

| Module | Responsabilité | État |
|---|---|---|
| Home Launcher | Écran d'accueil et navigation | Écrit (1.1), jamais compilé |
| App Manager | Gestion des applications | Écrit : lancer, chercher, trier, déplacer, masquer, verrouiller, détails, désinstaller |
| Play Store Integration | Accès au Google Play Store | Lancement + « Mes applis » ; installation d'APK par USB vérifiée |
| Settings Hub | Accès aux paramètres système | Écrit : raccourci direct par sous-menu (`HubActivity`) |
| Quick Control | Centre de contrôle rapide | Écrit (`QuickActivity`) |
| Update Manager | Mises à jour du launcher | PC (`git pull`) + APK par clé USB vérifié sur la TV |
| OTA Integration | Intégration des mises à jour firmware | Raccourci vers l'updater d'origine ; le reste est hors périmètre |
| System Monitor | Surveillance système | PC (onglet PERF) + TV (`InfoActivity`, journal, rapport) |
| Theme Manager | Personnalisation | Écrit : 4 thèmes, fonds, grille, tailles, animations |
| Recovery Manager | Récupération après erreur | PC (annulation auto, `sync`) + TV (mode sans échec) |

## 19.2 Intégration Android

Le projet doit exploiter les interfaces natives lorsque possible. Déjà utilisées : PackageManager, PackageInstaller, Intent System, Android Settings, ActivityManager, Storage APIs (StatFs, StorageStatsManager), Media APIs (AudioManager, Display), TV Input Framework, DreamService, ADB. Restent :

- Android Accessibility APIs.
- Android TV Leanback APIs.
- Android Input APIs.
- API constructeur pour les fonctions spécifiques au téléviseur.

---

# 20. Compatibilité matérielle et logicielle

Fabricant, modèle, versions Android et firmware, RAM, stockage et services constructeur sont déjà détectés.

- [ ] [MUST] Éviter les opérations dangereuses sur les appareils non testés (aujourd'hui : garde-fous généraux, pas de liste d'appareils validés ; le launcher n'effectue lui-même aucune opération risquée).

---

# 21. Tests et validation

Les 18 tests automatiques (`npm test`) tournent contre un faux ADB. Tout ce qui suit reste à valider sur une vraie TV.

## 21.1 Tests du launcher

- [ ] [MUST] Démarrage de l'accueil.
- [ ] [MUST] Fonctionnement de la touche HOME.
- [ ] [MUST] Navigation complète avec la télécommande.
- [ ] [MUST] Ouverture des applications.
- [ ] [MUST] Retour depuis une application.
- [ ] [MUST] Gestion des applications désinstallées.
- [ ] [MUST] Gestion des applications désactivées.
- [ ] [MUST] Conservation de la disposition après redémarrage.

## 21.2 Tests des applications

- [ ] [MUST] Détection des applications installées.
- [ ] [MUST] Détection des applications système.
- [ ] [MUST] Détection des applications utilisateur.
- [ ] [MUST] Ouverture du Play Store.
- [ ] [MUST] Installation depuis le Play Store.
- [ ] [MUST] Mise à jour depuis le Play Store.
- [ ] [SHOULD] Installation externe d'un APK.
- [ ] [MUST] Actualisation de la bibliothèque.

## 21.3 Tests système

- [ ] [MUST] Fonctionnement du Wi-Fi.
- [ ] [MUST] Fonctionnement Ethernet.
- [ ] [MUST] Fonctionnement du Bluetooth.
- [ ] [MUST] Fonctionnement de l'audio.
- [ ] [MUST] Fonctionnement de la vidéo.
- [ ] [MUST] Fonctionnement des entrées HDMI.
- [ ] [MUST] Fonctionnement de la veille.
- [ ] [MUST] Fonctionnement du réveil.
- [ ] [MUST] Fonctionnement après redémarrage.

## 21.4 Tests de nettoyage

- [ ] [MUST] Analyse des packages.
- [ ] [MUST] Identification des composants critiques.
- [ ] [MUST] Désactivation d'une application autorisée.
- [ ] [MUST] Restauration d'une application désactivée.
- [ ] [MUST] Sauvegarde des états.
- [ ] [MUST] Restauration complète.
- [ ] [MUST] Vérification après mise à jour firmware.
- [ ] [MUST] Absence de modification irréversible non autorisée.

## 21.5 Tests de stabilité

- [ ] [MUST] Démarrage après coupure électrique.
- [ ] [MUST] Absence de boucle de redémarrage.
- [ ] [MUST] Absence d'écran noir permanent.
- [ ] [MUST] Gestion des plantages.
- [ ] [MUST] Gestion du manque de mémoire.
- [ ] [MUST] Fonctionnement sur appareils peu puissants.
- [ ] [MUST] Conservation des données après mise à jour du launcher.
- [ ] [MUST] Possibilité de revenir au launcher d'origine.

---

# 22. Ordre de développement recommandé

Phases 7 à 10 (ADB et analyse des packages, nettoyage, sauvegarde et restauration, détection des changements après mise à jour) : faites côté PC, retirées de la liste.

| Phase | Fonctionnalités | État |
|---|---|---|
| Phase 1 | Launcher, Home, navigation D-pad | Écrit, à compiler et valider |
| Phase 2 | Bibliothèque et gestion des applications | Écrit (1.1) |
| Phase 3 | Play Store et installation d'applications | Écrit : Play Store + APK par clé USB avec vérifications |
| Phase 4 | Paramètres système et centre de contrôle | Écrit, limité aux droits d'une appli normale |
| Phase 5 | Dock, thèmes et personnalisation | Écrit (thèmes, fonds, grille, dispositions) |
| Phase 6 | Gestion des touches de télécommande | Écrit (couleurs, 1-9, CH+/-, recherche, source, info) |
| Phase 11 | Confidentialité et diagnostic | PC + TV (vie privée, journal, rapport) |
| Phase 12 | Économiseur d'écran et veille | Écrit (launcher + économiseur système) |
| Phase 13 | Surveillance des performances | PC + TV |
| Phase 14 | Mise à jour automatique du launcher | Par clé USB, vérifiée ; pas de vérification en ligne |
| Phase 15 | Compatibilité multi-constructeurs | Partiel (Xiaomi, Sony, Philips, TCL, Fire TV, Shield) |
| Phase 16 | Intégration AOSP et OTA si développement d'un véritable OS | Hors périmètre actuel |

---

# 23. Critères de réussite du projet

Le projet pourra être considéré comme fonctionnel lorsque (tous à valider sur une vraie TV, même ceux dont le code existe) :

- [ ] Le téléviseur démarre sur le launcher personnalisé.
- [ ] La touche HOME fonctionne correctement.
- [ ] Toute l'interface est utilisable avec une télécommande.
- [ ] Toutes les applications accessibles sont correctement détectées.
- [ ] Les applications peuvent être lancées.
- [ ] Le Play Store est accessible.
- [ ] Les installations et mises à jour d'applications fonctionnent.
- [ ] Les paramètres système restent accessibles.
- [ ] Le réseau et le Bluetooth fonctionnent.
- [ ] Les entrées HDMI restent opérationnelles.
- [ ] Les fonctions audio et vidéo restent opérationnelles.
- [ ] Les applications système peuvent être analysées.
- [ ] Les applications autorisées peuvent être désactivées.
- [ ] Les applications désactivées peuvent être restaurées.
- [ ] Les sauvegardes fonctionnent.
- [ ] Le launcher peut être mis à jour.
- [ ] Le système d'origine peut être retrouvé.
- [ ] Le téléviseur reste stable après redémarrage.
- [ ] Le projet ne nécessite pas de modification irréversible du firmware pour son fonctionnement de base.

---

# 24. Documentation technique de référence

- [Android Open Source Project (AOSP)](https://source.android.com/)
- [Android TV Documentation](https://developer.android.com/training/tv)
- [Android Compatibility Definition Document](https://source.android.com/docs/compatibility/cdd)
- [Android OTA Updates](https://source.android.com/docs/core/ota)
- [Android PackageManager](https://developer.android.com/reference/android/content/pm/PackageManager)
- [Android Leanback Library](https://developer.android.com/training/tv/start/start)
- [Android TV Input Framework](https://source.android.com/docs/devices/tv)
- [Android Debug Bridge (ADB)](https://developer.android.com/tools/adb)
- [CleanYourTV GitHub](https://github.com/Gathin23/cleanyourtv)

---

**Note technique importante :**

Ce cahier des charges regroupe les fonctionnalités d'un launcher Android TV avancé, d'un outil de maintenance système et d'un véritable OS Android TV.

Les fonctionnalités marquées `[SYSTEM]` ne sont pas nécessairement accessibles depuis une application Android classique. Elles peuvent nécessiter ADB, des privilèges système, une ROM personnalisée, les API du constructeur ou une certification spécifique.

Le projet doit donc distinguer clairement les fonctionnalités disponibles sur un Android TV standard de celles disponibles uniquement avec un accès système privilégié.
