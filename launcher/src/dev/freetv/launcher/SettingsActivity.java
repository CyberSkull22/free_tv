package dev.freetv.launcher;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.provider.Settings;
import android.text.InputType;
import android.widget.EditText;

import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Paramètres du launcher, à la télécommande : OK ou droite = valeur suivante, gauche = précédente.
 * Même style que l'accueil (cadres épais, noir et blanc). Protégés par le code PIN s'il existe.
 */
public class SettingsActivity extends Panel {

    private static final int REQ_WALL = 21;

    @Override
    protected String title() {
        return "PARAMETRES";
    }

    @Override
    protected boolean needsPin() {
        return Pin.isSet(cfg) && cfg.get(Cfg.PROTECT) == 0;
    }

    @Override
    protected void build() {
        section("APPARENCE");
        opt(Cfg.DESIGN);
        note("20 designs pour l'ecran d'accueil (ceux de la maquette), ou l'accueil CLASSIQUE a tuiles et icones. "
            + "Fleches = choisir un favori, OK = lancer, BAS depuis la derniere ligne = toutes les applis.");
        opt(Cfg.THEME);
        opt(Cfg.FONT);
        opt(Cfg.ANIM);
        opt(Cfg.SOUNDS);
        note("Contrainte de design : noir et blanc uniquement. CONTRASTE ELEVE = bordures pleines ; OLED = blanc attenue.");

        section("FOND D'ECRAN");
        opt(Cfg.WALL);
        action("IMPORTER UNE IMAGE (CLE USB)", Backdrop.file(this).exists() ? "IMAGE PRESENTE" : "AUCUNE", new Runnable() {
            @Override public void run() {
                startActivityForResult(new Intent(SettingsActivity.this, FilesActivity.class).putExtra(FilesActivity.MODE, "image"), REQ_WALL);
            }
        });
        opt(Cfg.WALLANIM);
        opt(Cfg.ALPHA);
        note("L'image est convertie en niveaux de gris et assombrie. Elle sert aussi a l'economiseur PHOTO.");

        section("DISPOSITION DE L'ACCUEIL");
        opt(Cfg.LAYOUT);
        opt(Cfg.FAVCOLS);
        opt(Cfg.FAVROWS);
        opt(Cfg.COLS);
        opt(Cfg.TILE);
        opt(Cfg.SORT);
        opt(Cfg.SHOW);
        opt(Cfg.RECENT);
        opt(Cfg.DESC);
        note("Deplacer une appli : appui long (ou MENU) > DEPLACER, puis fleches, OK pour finir.");
        note("Changer de section : CH+/CH- ou PAGE HAUT/BAS. Rechercher : touche RECHERCHE ou taper des lettres.");

        section("PANNEAU RAPIDE");
        action("RACCOURCIS AFFICHES", cfg.quick().size() + " / " + Cfg.QUICK_IDS.length, new Runnable() {
            @Override public void run() {
                askQuick();
            }
        });

        section("ECONOMISEUR ET DEMARRAGE");
        opt(Cfg.SAVER);
        opt(Cfg.SAVERSTYLE);
        action("ESSAYER L'ECONOMISEUR", ">", new Runnable() {
            @Override public void run() {
                startActivity(new Intent(SettingsActivity.this, SaverActivity.class));
            }
        });
        link("ECONOMISEUR SYSTEME (CHOISIR FREE_TV)", new Intent(Settings.ACTION_DREAM_SETTINGS));
        opt(Cfg.STARTUP);
        note("Economiseur systeme : il s'active aussi pendant les autres applis. Delai de veille : INFOS SYSTEME > AFFICHAGE.");

        section("TELECOMMANDE");
        opt(Cfg.KRED);
        opt(Cfg.KGREEN);
        opt(Cfg.KYELLOW);
        opt(Cfg.KBLUE);
        opt(Cfg.NUMKEYS);
        note("Touche SOURCE / INPUT : entrees HDMI. Touche INFO : infos systeme. Touches media : changer de section.");

        section("CONTROLE PARENTAL");
        action(Pin.isSet(cfg) ? "CHANGER / RETIRER LE CODE PIN" : "DEFINIR UN CODE PIN", Pin.isSet(cfg) ? "ACTIF" : "AUCUN", new Runnable() {
            @Override public void run() {
                Pin.change(SettingsActivity.this, cfg, new Runnable() {
                    @Override public void run() {
                        render();
                    }
                });
            }
        });
        opt(Cfg.PROTECT);
        opt(Cfg.CHILD);
        info("APPLIS VERROUILLEES", String.valueOf(cfg.set("locked").size()));
        note("Verrouiller une appli : appui long sur l'appli > VERROUILLER. MODE ENFANT : les applis verrouillees disparaissent.");
        note("Le PIN protege aussi : parametres FREE_TV, reglages Android, vie privee, installation d'APK, applis masquees.");

        section("HEURE & DATE");
        opt(Cfg.CLOCK);
        opt(Cfg.SECS);
        opt(Cfg.DATEF);
        opt(Cfg.WEATHER);
        opt(Cfg.CITY);
        note("Meteo : Open-Meteo (gratuit, open source, sans cle). Demande INTERNET = OUI.");

        section("BANDEAU D'INFOS");
        opt(Cfg.NEWS);
        opt(Cfg.SRC);
        if (cfg.get(Cfg.SRC) == 1) {
            String u = cfg.newsUrl();
            action("ADRESSE DU FLUX RSS", u.isEmpty() ? "A SAISIR" : u, new Runnable() {
                @Override public void run() {
                    askUrl();
                }
            });
        }
        opt(Cfg.NCOUNT);
        opt(Cfg.SPEED);
        opt(Cfg.NFREQ);
        note("ProPublica par defaut (titres seulement). Un flux perso doit etre en https.");

        section("MINI-BANDEAU BOURSE");
        opt(Cfg.BOURSE);
        action("WATCHLIST", cfg.watchIdx().size() + " SYMBOLE(S)", new Runnable() {
            @Override public void run() {
                askWatch();
            }
        });
        opt(Cfg.BFREQ);
        note("6 symboles au maximum. Cours : Yahoo Finance (endpoint public non officiel, peut changer) ; secours : CoinGecko (BTC, ETH), BCE via Frankfurter (EUR/USD).");

        section("RESEAU & VIE PRIVEE");
        opt(Cfg.NET);
        action("ACTUALISER MAINTENANT", "", new Runnable() {
            @Override public void run() {
                cfg.forceRefresh();
                Ui.toast(SettingsActivity.this, "ACTUALISATION A L'ACCUEIL");
            }
        });
        note("NON (defaut) : le launcher n'ouvre AUCUNE connexion. OUI : seules ces 3 requetes partent (flux, cours, meteo), sans identifiant ni liste d'applis.");

        section("LAUNCHER");
        info("VERSION", Version.NAME + " (" + Version.CODE + ")");
        action("METTRE A JOUR DEPUIS UNE CLE USB", ">", new Runnable() {
            @Override public void run() {
                startActivity(new Intent(SettingsActivity.this, FilesActivity.class).putExtra(FilesActivity.MODE, "apk"));
            }
        });
        note("Copie freetv-launcher.apk (launcher\\build\\) sur une cle USB. Signature verifiee : seule ta cle peut mettre a jour.");
        link("REVENIR A L'ACCUEIL D'ORIGINE", new Intent(Settings.ACTION_HOME_SETTINGS), new Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS));
        action("REINITIALISER LES PARAMETRES", "", new Runnable() {
            @Override public void run() {
                cfg.resetAll();
                render();
            }
        });
        note("Les favoris, l'ordre, les applis masquees ou verrouillees et le code PIN sont conserves.");
    }

    // ------------------------------------------------------------------ boîtes de dialogue

    private void askQuick() {
        final List<String> cur = cfg.quick();
        final boolean[] on = new boolean[Cfg.QUICK_IDS.length];
        for (int i = 0; i < on.length; i++) {
            on[i] = cur.contains(Cfg.QUICK_IDS[i]);
        }
        new AlertDialog.Builder(this)
            .setTitle("RACCOURCIS DU PANNEAU RAPIDE")
            .setMultiChoiceItems(Cfg.QUICK_NAMES, on, new DialogInterface.OnMultiChoiceClickListener() {
                @Override public void onClick(DialogInterface d, int which, boolean checked) {
                    on[which] = checked;
                }
            })
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    // garde l'ordre existant, ajoute les nouveaux à la fin
                    List<String> l = new ArrayList<String>();
                    for (String id : cur) {
                        int i = indexOf(id);
                        if (i >= 0 && on[i]) {
                            l.add(id);
                        }
                    }
                    for (int i = 0; i < on.length; i++) {
                        if (on[i] && !l.contains(Cfg.QUICK_IDS[i])) {
                            l.add(Cfg.QUICK_IDS[i]);
                        }
                    }
                    cfg.setQuick(l);
                    render();
                }
            })
            .setNegativeButton("ANNULER", null)
            .show();
    }

    private static int indexOf(String id) {
        for (int i = 0; i < Cfg.QUICK_IDS.length; i++) {
            if (Cfg.QUICK_IDS[i].equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private void askWatch() {
        final boolean[] on = new boolean[Feeds.SYMS.length];
        final Set<String> cur = cfg.watch();
        for (int i = 0; i < on.length; i++) {
            on[i] = cur.contains(Feeds.SYMS[i]);
        }
        new AlertDialog.Builder(this)
            .setTitle("WATCHLIST (6 max)")
            .setMultiChoiceItems(Feeds.SYMS, on, new DialogInterface.OnMultiChoiceClickListener() {
                @Override public void onClick(DialogInterface d, int which, boolean checked) {
                    on[which] = checked;
                }
            })
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    Set<String> s = new HashSet<String>();
                    for (int i = 0; i < on.length; i++) {
                        if (on[i]) {
                            s.add(Feeds.SYMS[i]);
                        }
                    }
                    cfg.setWatch(s);
                    render();
                }
            })
            .setNegativeButton("ANNULER", null)
            .show();
    }

    private void askUrl() {
        final EditText in = new EditText(this);
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        in.setText(cfg.newsUrl());
        in.setHint("https://exemple.org/flux.rss");
        new AlertDialog.Builder(this)
            .setTitle("ADRESSE DU FLUX RSS (https)")
            .setView(in)
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    cfg.setNewsUrl(in.getText().toString());
                    render();
                }
            })
            .setNegativeButton("ANNULER", null)
            .show();
    }

    // ------------------------------------------------------------------ import du fond d'écran

    @Override
    protected void onActivityResult(int req, int res, final Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_WALL || res != RESULT_OK || data == null) {
            return;
        }
        Ui.toast(this, "IMPORT DE L'IMAGE...");
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok;
                try {
                    String path = data.getStringExtra(FilesActivity.PATH);
                    InputStream in = path != null ? new FileInputStream(path) : getContentResolver().openInputStream(data.getData());
                    ok = in != null && Backdrop.importImage(SettingsActivity.this, in);
                } catch (Exception e) {
                    ok = false;
                }
                final boolean done = ok;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (done) {
                            cfg.set(Cfg.WALL, 5);
                            Ui.toast(SettingsActivity.this, "FOND D'ECRAN : IMAGE");
                        } else {
                            Ui.toast(SettingsActivity.this, "IMAGE ILLISIBLE");
                        }
                        render();
                    }
                });
            }
        }, "freetv-wall").start();
    }
}
