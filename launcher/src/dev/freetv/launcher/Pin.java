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
 * Anti-essais : après {@link #FREE_TRIES} erreurs, attente de 30 s doublée à chaque nouvelle erreur
 * (1 h au plus). Le compteur est enregistré : redémarrer la TV ne remet pas les essais à zéro.
 */
final class Pin {

    private static long okUntil;

    static final int FREE_TRIES = 5;
    private static final long BASE_WAIT = 30000L;
    private static final long MAX_WAIT = 60 * 60000L;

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
        long wait = waitLeft(cfg);
        if (wait > 0) {
            Ui.toast(a, "TROP D'ESSAIS : REESSAIE DANS " + ((wait + 999) / 1000) + " S");
            if (cancel != null) {
                cancel.run();
            }
            return;
        }
        final EditText in = field(a);
        AlertDialog d = new AlertDialog.Builder(a)
            .setTitle("CODE PIN")
            .setView(in)
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface x, int w) {
                    if (waitLeft(cfg) > 0) {
                        Ui.toast(a, "TROP D'ESSAIS");
                        if (cancel != null) {
                            cancel.run();
                        }
                    } else if (matches(cfg, in.getText().toString())) {
                        cfg.prefs().edit().remove("pinFails").remove("pinLockUntil").apply();
                        okUntil = SystemClock.elapsedRealtime() + 5 * 60000L;
                        ok.run();
                    } else {
                        int fails = failed(cfg);
                        Diag.log(a, "PIN FAUX (" + fails + ")");
                        Ui.toast(a, fails >= FREE_TRIES
                            ? "CODE FAUX : ATTENDS " + (delay(fails) / 1000) + " S"
                            : "CODE FAUX (" + (FREE_TRIES - fails) + " ESSAI(S) AVANT ATTENTE)");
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
                                cfg.prefs().edit().remove("pinHash").remove("pinSalt")
                                    .remove("pinFails").remove("pinLockUntil").apply();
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
        byte[] given = hash(salt, pin.trim()).getBytes(Charset.forName("UTF-8"));
        byte[] stored = cfg.prefs().getString("pinHash", "-").getBytes(Charset.forName("UTF-8"));
        return MessageDigest.isEqual(given, stored);
    }

    /** Attente imposée après n erreurs : 0 jusqu'à FREE_TRIES, puis 30 s, 1 min, 2 min… (1 h max). */
    static long delay(int fails) {
        if (fails < FREE_TRIES) {
            return 0;
        }
        int n = Math.min(fails - FREE_TRIES, 10);
        return Math.min(BASE_WAIT << n, MAX_WAIT);
    }

    /** Enregistre une erreur et renvoie le nombre total d'erreurs consécutives. */
    private static int failed(Cfg cfg) {
        int fails = cfg.prefs().getInt("pinFails", 0) + 1;
        long until = SystemClock.elapsedRealtime() + delay(fails);
        cfg.prefs().edit().putInt("pinFails", fails).putLong("pinLockUntil", until).commit();
        return fails;
    }

    /**
     * Temps d'attente restant (ms). L'horloge utilisée repart de zéro au démarrage : si l'échéance
     * enregistrée est plus loin que l'attente due, la TV a redémarré et l'attente complète reprend.
     */
    private static long waitLeft(Cfg cfg) {
        int fails = cfg.prefs().getInt("pinFails", 0);
        long d = delay(fails);
        if (d == 0) {
            return 0;
        }
        long now = SystemClock.elapsedRealtime();
        long until = cfg.prefs().getLong("pinLockUntil", 0);
        if (until - now > d) {
            until = now + d;
            cfg.prefs().edit().putLong("pinLockUntil", until).apply();
        }
        return Math.max(0, until - now);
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
