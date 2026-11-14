package dev.freetv.launcher;

/** Version du launcher. build.ps1 lit NAME et CODE ici : c'est la seule source. */
final class Version {

    static final String NAME = "1.4";
    static final int CODE = 5;

    static final String CHANGES =
        "1.4\n"
        + "- INFOS ET BOURSE : les titres et les cours en liste ; OK ouvre l'article ou la page de marche\n"
        + "- Bandeaux infos / bourse selectionnables a la telecommande (OK = INFOS ET BOURSE)\n"
        + "- Cours de secours si Yahoo ne repond plus : CoinGecko (BTC, ETH), BCE (EUR/USD)\n"
        + "- Touche HOME sur l'accueil : retour en haut, sur le premier favori\n"
        + "\n1.3\n"
        + "- Accueil au repos apres 1 minute sans touche : fond anime, curseurs et bandeaux s'arretent\n"
        + "  (plus de processeur utilise pour rien), reprise a la premiere touche\n"
        + "- Bandeaux arretes quand une appli est ouverte\n"
        + "- \"INTERNET OFF\" devient \"INFOS OFF\" : la TV a bien le reseau, seul le launcher ne telecharge rien\n"
        + "\n1.2\n"
        + "- 20 designs d'accueil au choix (PARAMETRES > APPARENCE > DESIGN DE L'ACCUEIL), ceux de la maquette :\n"
        + "  TUI, Flipper, Gazette, Swiss, Brutalist, Blueprint, Ticket, Norton, CRT, Oscilloscope, Bureau 1984,\n"
        + "  RPG, HUD, Tableur, Prompt, Kanban, Bauhaus, Dossier, Departs, Radar ; l'accueil classique reste disponible\n"
        + "- Sous l'ecran du design : la liste complete des applis (fleche BAS)\n"
        + "\n1.1\n"
        + "- Recherche d'applis (touche RECHERCHE, lettres du clavier, voix si disponible)\n"
        + "- Tri : nom, installation, mise a jour, categorie, ordre personnalise ; filtre TV / Android\n"
        + "- Deplacer les applis et les favoris a la telecommande (menu > Deplacer)\n"
        + "- Grille : colonnes, lignes et taille des favoris, taille des tuiles et du texte\n"
        + "- Fonds d'ecran monochromes (grille, trame, points, diagonales, image USB), fond anime, transparence\n"
        + "- Themes : sombre, clair, contraste eleve, OLED ; animations reglables ; sons de navigation\n"
        + "- Recentes et nouvelles applis ; details d'une appli (version, taille, dates, autorisations, signature)\n"
        + "- Panneau rapide (touche ROUGE) : reseau, Bluetooth, HDMI, son, affichage, economiseur...\n"
        + "- Entrees HDMI / TV en direct, noms personnalises, derniere source au demarrage\n"
        + "- Raccourcis directs vers chaque reglage Android ; infos systeme detaillees\n"
        + "- Economiseur d'ecran (horloge mobile anti-marquage, photo, anime, noir) + economiseur systeme\n"
        + "- Code PIN : applis verrouillees, parametres proteges, mode enfant\n"
        + "- Installation d'APK depuis une cle USB avec empreinte et signature ; mise a jour du launcher\n"
        + "- Analyse vie privee (micro, localisation, demarrage, sources inconnues...)\n"
        + "- Journal de diagnostic, rapport exportable, mode sans echec apres 3 plantages\n"
        + "\n1.0\n"
        + "- Accueil brutaliste, favoris, bandeaux infos / bourse, parametres a la telecommande\n";

    private Version() {
    }
}
