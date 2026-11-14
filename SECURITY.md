# Sécurité

FREE_TV pilote une TV par ADB : une faille peut donner la main sur la TV à quelqu'un du réseau local.

## Signaler une faille

N'ouvre pas d'issue publique. Utilise **Security > Report a vulnerability** sur la page GitHub du dépôt
(signalement privé). Décris l'impact, la version (`freetv version`) et comment reproduire.

## Ce qui est dans le périmètre

- Le tableau de bord (`src/server.js`) : il n'écoute que sur 127.0.0.1, exige un jeton et vérifie l'en-tête `Host`.
  Tout contournement (accès depuis une autre machine, une autre page web, sans jeton) est une faille.
- L'exécution de commandes : un nom de paquet, un chemin ou un texte qui finirait interprété par le shell de la TV ou du PC.
- Le launcher (`launcher/`) : fuite de données, réseau utilisé alors que `INTERNET` est sur NON, contournement du PIN.

## Bon à savoir

- Laisser le débogage ADB activé expose la TV au réseau local : `freetv lock` (ou SECURITY > Verrouiller) en fin de session.
- `setup.ps1` vérifie la signature Google d'`adb.exe` avant de l'utiliser.
