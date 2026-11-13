package dev.freetv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.EditText;

import java.util.ArrayList;
import java.util.List;

/**
 * Entrées vidéo (HDMI, AV, composante, tuner) via le TV Input Framework d'Android.
 * Sélection = ouverture de l'entrée par l'appli TV du système ; noms personnalisés stockés localement.
 * La touche HOME ramène toujours à l'accueil Android.
 */
public class InputsActivity extends Panel {

    @Override
    protected String title() {
        return "ENTREES / HDMI";
    }

    static List<TvInputInfo> inputs(Context c) {
        List<TvInputInfo> out = new ArrayList<TvInputInfo>();
        try {
            TvInputManager tim = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
            if (tim == null) {
                return out;
            }
            for (TvInputInfo i : tim.getTvInputList()) {
                if (Build.VERSION.SDK_INT >= 24 && i.isHidden(c)) {
                    continue;
                }
                out.add(i);
            }
        } catch (RuntimeException ignored) {
            // pas de TIF
        }
        return out;
    }

    static String type(TvInputInfo i) {
        switch (i.getType()) {
            case TvInputInfo.TYPE_HDMI: return "HDMI";
            case TvInputInfo.TYPE_TUNER: return "TUNER";
            case TvInputInfo.TYPE_COMPOSITE: return "AV";
            case TvInputInfo.TYPE_COMPONENT: return "COMPOSANTE";
            case TvInputInfo.TYPE_SCART: return "PERITEL";
            case TvInputInfo.TYPE_VGA: return "VGA";
            case TvInputInfo.TYPE_DVI: return "DVI";
            case TvInputInfo.TYPE_SVIDEO: return "S-VIDEO";
            case TvInputInfo.TYPE_DISPLAY_PORT: return "DISPLAYPORT";
            default: return "AUTRE";
        }
    }

    static String name(Context c, Cfg cfg, TvInputInfo i) {
        String custom = cfg.prefs().getString("in_" + i.getId(), "");
        if (!custom.isEmpty()) {
            return custom;
        }
        CharSequence s = Build.VERSION.SDK_INT >= 24 ? i.loadCustomLabel(c) : null;
        if (s == null || s.length() == 0) {
            s = i.loadLabel(c);
        }
        return s == null ? i.getId() : s.toString().toUpperCase();
    }

    private String state(TvInputInfo i) {
        if (Build.VERSION.SDK_INT < 24) {
            return "";
        }
        try {
            TvInputManager tim = (TvInputManager) getSystemService(Context.TV_INPUT_SERVICE);
            int s = tim.getInputState(i.getId());
            return s == TvInputManager.INPUT_STATE_CONNECTED ? "ACTIF"
                : s == TvInputManager.INPUT_STATE_CONNECTED_STANDBY ? "EN VEILLE" : "RIEN DE BRANCHE";
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** Ouvre une entrée par son identifiant ; mémorise la dernière source. */
    static boolean tune(Activity a, String id) {
        for (TvInputInfo i : inputs(a)) {
            if (i.getId().equals(id)) {
                Uri u = i.isPassthroughInput() ? TvContract.buildChannelUriForPassthroughInput(id) : TvContract.buildChannelsUriForInput(id);
                new Cfg(a).prefs().edit().putString("lastInput", id).apply();
                Diag.log(a, "SOURCE " + id);
                return Ui.open(a, new Intent(Intent.ACTION_VIEW, u));
            }
        }
        return false;
    }

    @Override
    protected void build() {
        List<TvInputInfo> list = inputs(this);
        String last = cfg.prefs().getString("lastInput", "");
        section("SOURCES");
        if (list.isEmpty()) {
            note("Aucune entree exposee par la TV (pas de TV Input Framework, ou boitier sans HDMI d'entree).");
        }
        for (final TvInputInfo i : list) {
            String st = state(i);
            String label = name(this, cfg, i) + "  [" + type(i) + "]" + (i.getId().equals(last) ? "  *" : "");
            action(label, st.isEmpty() ? ">" : st, new Runnable() {
                @Override public void run() {
                    tune(InputsActivity.this, i.getId());
                }
            });
        }
        note("* = derniere source utilisee. Touche HOME : retour a l'accueil Android.");

        section("TV EN DIRECT");
        action("OUVRIR LA TV EN DIRECT", ">", new Runnable() {
            @Override public void run() {
                Actions.live(InputsActivity.this);
            }
        });
        opt(Cfg.STARTUP);

        if (!list.isEmpty()) {
            section("RENOMMER");
            for (final TvInputInfo i : list) {
                action("RENOMMER " + name(this, cfg, i), ">", new Runnable() {
                    @Override public void run() {
                        rename(i);
                    }
                });
            }
        }

        section("HDMI-CEC");
        info("HDMI-CEC", flag("hdmi_control_enabled"));
        info("ALLUMAGE AUTOMATIQUE DE LA TV", flag("hdmi_control_auto_wakeup_enabled"));
        info("EXTINCTION SYNCHRONISEE", flag("hdmi_control_auto_device_off_enabled"));
        link("REGLAGES HDMI-CEC", new Intent("android.settings.HDMI_CEC_SETTINGS"),
            new Intent("com.android.tv.settings.HDMI_CEC_SETTINGS"), new Intent(Settings.ACTION_SETTINGS));
        note("Le pilotage des appareils CEC (allumer la barre de son, le lecteur...) est reserve aux applis systeme.");
    }

    private String flag(String key) {
        String v = SysInfo.global(this, key);
        return v == null ? "INCONNU" : "1".equals(v) ? "OUI" : "0".equals(v) ? "NON" : v;
    }

    private void rename(final TvInputInfo i) {
        final EditText in = new EditText(this);
        in.setSingleLine(true);
        in.setText(cfg.prefs().getString("in_" + i.getId(), ""));
        new AlertDialog.Builder(this)
            .setTitle("NOM DE L'ENTREE (VIDE = NOM D'ORIGINE)")
            .setView(in)
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    cfg.prefs().edit().putString("in_" + i.getId(), in.getText().toString().trim().toUpperCase()).apply();
                    render();
                }
            })
            .setNegativeButton("ANNULER", null)
            .show();
    }
}
