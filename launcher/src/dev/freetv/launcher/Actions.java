package dev.freetv.launcher;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

/**
 * Actions partagées par l'accueil, le panneau rapide et les touches de couleur.
 * Chaque action a un identifiant court (voir Cfg.ACTION_IDS et Cfg.QUICK_IDS).
 */
final class Actions {

    static final String[] LIVE_TV = {
        "com.google.android.tv", "com.android.tv", "com.google.android.apps.tv.dreamx",
        "com.mediatek.wwtv.tvcenter", "com.sony.dtv.tvx", "com.xiaomi.mitv.tvplayer", "com.tcl.tvplayer",
        "com.philips.tv.livetv", "com.hisense.tv.livetv",
    };

    private Actions() {
    }

    static void run(final Activity a, String id) {
        final Cfg cfg = new Cfg(a);
        switch (id) {
            case "quick":
                a.startActivity(new Intent(a, QuickActivity.class));
                break;
            case "search":
                a.startActivity(new Intent(a, MainActivity.class).putExtra("do", "search")
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                break;
            case "settings":
                a.startActivity(new Intent(a, SettingsActivity.class));
                break;
            case "hub":
                a.startActivity(new Intent(a, HubActivity.class));
                break;
            case "inputs":
                a.startActivity(new Intent(a, InputsActivity.class));
                break;
            case "info":
                a.startActivity(new Intent(a, InfoActivity.class));
                break;
            case "feeds":
                a.startActivity(new Intent(a, FeedsActivity.class));
                break;
            case "privacy":
                a.startActivity(new Intent(a, PrivacyActivity.class));
                break;
            case "files":
                a.startActivity(new Intent(a, FilesActivity.class));
                break;
            case "saver":
                a.startActivity(new Intent(a, SaverActivity.class));
                break;
            case "black":
                a.startActivity(new Intent(a, SaverActivity.class).putExtra("style", 4));
                break;
            case "live":
                live(a);
                break;
            case "store":
                Ui.open(a, Ui.launchOf(a, "com.android.vending"),
                    new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=")));
                break;
            case "net":
                Ui.open(a, Ui.action(Settings.ACTION_WIFI_SETTINGS), Ui.action(Settings.ACTION_WIRELESS_SETTINGS), Ui.action(Settings.ACTION_SETTINGS));
                break;
            case "bt":
                bluetooth(a);
                break;
            case "display":
                Ui.open(a, Ui.action(Settings.ACTION_DISPLAY_SETTINGS), Ui.action(Settings.ACTION_SETTINGS));
                break;
            case "audio":
                Ui.open(a, Ui.action(Settings.ACTION_SOUND_SETTINGS), Ui.action(Settings.ACTION_SETTINGS));
                break;
            case "sysupdate":
                Ui.open(a, Ui.action("android.settings.SYSTEM_UPDATE_SETTINGS"),
                    Ui.action(Settings.ACTION_DEVICE_INFO_SETTINGS), Ui.action(Settings.ACTION_SETTINGS));
                break;
            case "volup":
                volume(a, AudioManager.ADJUST_RAISE);
                break;
            case "voldown":
                volume(a, AudioManager.ADJUST_LOWER);
                break;
            case "mute":
                volume(a, Build.VERSION.SDK_INT >= 23 ? AudioManager.ADJUST_TOGGLE_MUTE : AudioManager.ADJUST_SAME);
                break;
            default:
                break;
        }
    }

    static String name(String id) {
        for (int i = 0; i < Cfg.QUICK_IDS.length; i++) {
            if (Cfg.QUICK_IDS[i].equals(id)) {
                return Cfg.QUICK_NAMES[i];
            }
        }
        return id.toUpperCase();
    }

    /** TV en direct : appli « Live Channels » ou équivalent constructeur, sinon la liste des entrées. */
    static void live(Activity a) {
        for (String p : LIVE_TV) {
            Intent i = Ui.launchOf(a, p);
            if (i != null) {
                Ui.open(a, i);
                return;
            }
        }
        if (a.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LIVE_TV)) {
            Intent i = new Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI);
            if (Ui.resolvable(a, i)) {
                Ui.open(a, i);
                return;
            }
        }
        Ui.toast(a, "PAS D'APPLI TV EN DIRECT : CHOISIS UNE ENTREE");
        a.startActivity(new Intent(a, InputsActivity.class));
    }

    static void volume(Activity a, int dir) {
        AudioManager am = (AudioManager) a.getSystemService(Activity.AUDIO_SERVICE);
        if (am != null) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI);
        }
    }

    /**
     * Bluetooth : bascule directe jusqu'à Android 12 ; à partir d'Android 13, Android interdit aux applis
     * de couper le Bluetooth, on ouvre donc la demande système (activation) ou les réglages (désactivation).
     */
    @SuppressWarnings("deprecation")
    static void bluetooth(Activity a) {
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null) {
            Ui.toast(a, "PAS DE BLUETOOTH");
            return;
        }
        if (!SysInfo.btAllowed(a)) {
            a.requestPermissions(new String[] {"android.permission.BLUETOOTH_CONNECT"}, 7);
            return;
        }
        try {
            if (Build.VERSION.SDK_INT < 33) {
                boolean on = ad.isEnabled();
                if (on ? ad.disable() : ad.enable()) {
                    Ui.toast(a, on ? "BLUETOOTH : ARRET..." : "BLUETOOTH : MARCHE...");
                    return;
                }
            } else if (!ad.isEnabled()) {
                Ui.open(a, new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
                return;
            }
        } catch (SecurityException e) {
            Diag.log(a, "BLUETOOTH : " + e);
        }
        Ui.open(a, Ui.action(Settings.ACTION_BLUETOOTH_SETTINGS), Ui.action(Settings.ACTION_SETTINGS));
    }
}
