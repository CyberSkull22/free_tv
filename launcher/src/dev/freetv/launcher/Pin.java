package dev.freetv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.SystemClock;
import android.text.InputType;
import android.widget.EditText;

import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * Code PIN local (4 à 8 chiffres), stocké haché + salé (SHA-256). Une saisie correcte vaut 5 minutes.
 * Ce n'est pas un coffre-fort : c'est un verrou contre les enfants, pas contre quelqu'un qui a ADB.
 */
final class Pin {

    private static long okUntil;

    private Pin() {
    }

    static boolean isSet(Cfg cfg) {
        return !cfg.prefs().getString("pinHash", "").isEmpty();
    }

    static boolean unlocked() {
        return SystemClock.elapsedRealtime() < okUntil;
    }

    static void lockNow() {
        okUntil = 0;
    }

    /** Lance ok si aucun PIN n'est défini, si le PIN vient d'être saisi, ou après une saisie correcte. */
    static void ask(final Activity a, final Cfg cfg, final Runnable ok, final Runnable cancel) {
        if (!isSet(cfg) || unlocked()) {
            ok.run();
            return;
        }
        final EditText in = field(a);
        AlertDialog d = new AlertDialog.Builder(a)
            .setTitle("CODE PIN")
            .setView(in)
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface x, int w) {
                    if (matches(cfg, in.getText().toString())) {
                        okUntil = SystemClock.elapsedRealtime() + 5 * 60000L;
                        ok.run();
                    } else {
                        Diag.log(a, "PIN FAUX");
                        Ui.toast(a, "CODE FAUX");
                        if (cancel != null) {
                            cancel.run();
                        }
                    }
                }
            })
            .setNegativeButton("ANNULER", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface x, int w) {
                    if (cancel != null) {
                        cancel.run();
                    }
                }
            })
            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                @Override public void onCancel(DialogInterface x) {
                    if (cancel != null) {
                        cancel.run();
                    }
                }
            })
            .create();
        d.show();
    }

    /** Définit, change ou retire (champ vide) le code, après saisie de l'ancien. */
    static void change(final Activity a, final Cfg cfg, final Runnable done) {
        ask(a, cfg, new Runnable() {
            @Override public void run() {
                final EditText in = field(a);
                new AlertDialog.Builder(a)
                    .setTitle("NOUVEAU CODE (4 A 8 CHIFFRES, VIDE = AUCUN)")
                    .setView(in)
                    .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface x, int w) {
                            String pin = in.getText().toString().trim();
                            if (pin.isEmpty()) {
                                cfg.prefs().edit().remove("pinHash").remove("pinSalt").apply();
                                Ui.toast(a, "CODE PIN RETIRE");
                            } else if (!pin.matches("[0-9]{4,8}")) {
                                Ui.toast(a, "4 A 8 CHIFFRES");
                                return;
                            } else {
                                byte[] salt = new byte[16];
                                new SecureRandom().nextBytes(salt);
                                String s = hex(salt);
                                cfg.prefs().edit().putString("pinSalt", s).putString("pinHash", hash(s, pin)).apply();
                                okUntil = SystemClock.elapsedRealtime() + 5 * 60000L;
                                Ui.toast(a, "CODE PIN ENREGISTRE");
                            }
                            cfg.bump();
                            if (done != null) {
                                done.run();
                            }
                        }
                    })
                    .setNegativeButton("ANNULER", null)
                    .show();
            }
        }, null);
    }

    private static EditText field(Activity a) {
        EditText in = new EditText(a);
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        return in;
    }

    private static boolean matches(Cfg cfg, String pin) {
        String salt = cfg.prefs().getString("pinSalt", "");
        return hash(salt, pin.trim()).equals(cfg.prefs().getString("pinHash", "-"));
    }

    static String hash(String salt, String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return hex(md.digest((salt + ":" + pin).getBytes(Charset.forName("UTF-8"))));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) {
            sb.append(String.format("%02x", x & 0xFF));
        }
        return sb.toString();
    }
}
