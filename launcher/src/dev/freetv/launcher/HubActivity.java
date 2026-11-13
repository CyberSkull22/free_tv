package dev.freetv.launcher;

import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

/**
 * Raccourcis directs vers chaque sous-menu des réglages Android. Chaque ligne essaie plusieurs
 * adresses (les constructeurs ne les exposent pas toutes) ; « INDISPONIBLE » si aucune n'existe.
 */
public class HubActivity extends Panel {

    @Override
    protected String title() {
        return "REGLAGES ANDROID";
    }

    @Override
    protected boolean needsPin() {
        return Pin.isSet(cfg) && cfg.get(Cfg.PROTECT) == 0;
    }

    private static Intent a(String action) {
        return new Intent(action);
    }

    @Override
    protected void build() {
        Intent all = a(Settings.ACTION_SETTINGS);

        section("RESEAU");
        link("WI-FI", a(Settings.ACTION_WIFI_SETTINGS), all);
        link("ETHERNET / RESEAU", a("android.settings.ETHERNET_SETTINGS"), a(Settings.ACTION_WIRELESS_SETTINGS), all);
        link("VPN", a("android.settings.VPN_SETTINGS"), a(Settings.ACTION_WIRELESS_SETTINGS));
        link("BLUETOOTH ET TELECOMMANDES", a(Settings.ACTION_BLUETOOTH_SETTINGS), all);

        section("IMAGE ET SON");
        link("AFFICHAGE", a(Settings.ACTION_DISPLAY_SETTINGS), all);
        link("SON / SORTIES AUDIO", a(Settings.ACTION_SOUND_SETTINGS), all);
        link("ECONOMISEUR D'ECRAN SYSTEME", a(Settings.ACTION_DREAM_SETTINGS), all);
        link("CAST / DIFFUSION", a(Settings.ACTION_CAST_SETTINGS));

        section("SYSTEME");
        link("LANGUE", a(Settings.ACTION_LOCALE_SETTINGS), all);
        link("DATE ET HEURE / FUSEAU", a(Settings.ACTION_DATE_SETTINGS), all);
        link("CLAVIER", a(Settings.ACTION_INPUT_METHOD_SETTINGS), all);
        link("STOCKAGE", a(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), all);
        link("APPLICATIONS", a(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS), a(Settings.ACTION_APPLICATION_SETTINGS), all);
        link("APPLIS PAR DEFAUT / ACCUEIL", a(Settings.ACTION_HOME_SETTINGS), a("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"));
        link("ACCESSIBILITE", a(Settings.ACTION_ACCESSIBILITY_SETTINGS), all);
        link("A PROPOS / INFORMATIONS", a(Settings.ACTION_DEVICE_INFO_SETTINGS), all);
        link("MISE A JOUR SYSTEME", a("android.settings.SYSTEM_UPDATE_SETTINGS"), a(Settings.ACTION_DEVICE_INFO_SETTINGS));
        link("OPTIONS POUR DEVELOPPEURS", a(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        link("REINITIALISATION", a("android.settings.FACTORY_RESET"), a("android.settings.BACKUP_AND_RESET_SETTINGS"), a(Settings.ACTION_PRIVACY_SETTINGS), all);
        note("Reinitialisation usine : efface TOUT (applis, comptes, reglages). Fais d'abord : freetv backup (PC).");

        section("COMPTES");
        link("COMPTES ET SYNCHRONISATION", a(Settings.ACTION_SYNC_SETTINGS), all);
        link("AJOUTER / CHANGER DE COMPTE", a(Settings.ACTION_ADD_ACCOUNT), a(Settings.ACTION_SYNC_SETTINGS));
        link("UTILISATEURS / PROFILS", a("android.settings.USER_SETTINGS"), all);

        section("VIE PRIVEE ET SECURITE");
        link("CONFIDENTIALITE / DIAGNOSTICS", a(Settings.ACTION_PRIVACY_SETTINGS), all);
        link("SECURITE ET RESTRICTIONS", a(Settings.ACTION_SECURITY_SETTINGS), all);
        link("LOCALISATION", a(Settings.ACTION_LOCATION_SOURCE_SETTINGS), all);
        link("MICROPHONE / AUTORISATIONS", a("android.intent.action.MANAGE_PERMISSIONS"), a(Settings.ACTION_PRIVACY_SETTINGS), all);
        link("ACCES AUX DONNEES D'UTILISATION", a(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        link("IDENTIFIANT PUBLICITAIRE (GOOGLE)", a("com.google.android.gms.settings.ADS_PRIVACY"), a(Settings.ACTION_PRIVACY_SETTINGS));
        link("SOURCES INCONNUES", a("android.settings.MANAGE_UNKNOWN_APP_SOURCES"), a(Settings.ACTION_SECURITY_SETTINGS));
        link("CONTROLE PARENTAL (SYSTEME)", a("android.settings.PARENTAL_CONTROLS"), a(Settings.ACTION_SECURITY_SETTINGS));
        action("CONTROLE PARENTAL FREE_TV (PIN)", ">", new Runnable() {
            @Override public void run() {
                startActivity(new Intent(HubActivity.this, SettingsActivity.class).putExtra("jump", "pin"));
            }
        });
        action("ANALYSE VIE PRIVEE FREE_TV", ">", new Runnable() {
            @Override public void run() {
                startActivity(new Intent(HubActivity.this, PrivacyActivity.class));
            }
        });

        section("PLAY STORE");
        link("OUVRIR LE PLAY STORE", Ui.launchOf(this, "com.android.vending"), new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=")));
        link("MISES A JOUR DES APPLIS", new Intent(Intent.ACTION_VIEW, Uri.parse("market://myapps")), Ui.launchOf(this, "com.android.vending"));
        note("Restrictions du Play Store (controle parental, achats) : dans les parametres du Play Store lui-meme.");

        section("TOUS LES REGLAGES");
        link("MENU PARAMETRES COMPLET", all);
    }
}
