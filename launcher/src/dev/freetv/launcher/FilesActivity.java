package dev.freetv.launcher;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Petit gestionnaire de fichiers (clés USB, disques, stockage interne).
 * Modes : parcourir (ouvre vidéos / musique / photos dans le lecteur de la TV, APK dans l'installateur),
 * « apk » (choisir un APK) et « image » (choisir un fond d'écran : renvoie le chemin).
 * Le sélecteur Android (s'il existe sur la TV) est proposé en premier : il marche sans autorisation.
 */
public class FilesActivity extends Panel {

    static final String MODE = "mode";
    static final String PATH = "path";
    private static final int REQ_PICK = 11;
    private static final String[] IMG = {"jpg", "jpeg", "png", "webp", "bmp", "gif"};
    private static final String[] MEDIA = {"mp4", "mkv", "avi", "mov", "webm", "ts", "m2ts", "mp3", "flac", "ogg", "wav", "m4a", "aac", "opus"};

    private File dir;
    private String mode;

    @Override
    protected String title() {
        return "apk".equals(mode()) ? "CHOISIR UN APK" : "image".equals(mode()) ? "CHOISIR UNE IMAGE" : "FICHIERS";
    }

    private String mode() {
        if (mode == null) {
            String m = getIntent().getStringExtra(MODE);
            mode = m == null ? "browse" : m;
        }
        return mode;
    }

    @Override
    protected void onStart() {
        super.onStart();
        askReadPermission();
    }

    private void askReadPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            String[] p = {"android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_AUDIO"};
            if (checkSelfPermission(p[0]) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(p, 3);
            }
        } else if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission("android.permission.READ_EXTERNAL_STORAGE") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {"android.permission.READ_EXTERNAL_STORAGE"}, 3);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        render();
    }

    @Override
    public void onBackPressed() {
        if (dir != null) {
            File up = dir.getParentFile();
            dir = up == null || isRootParent(up) ? null : up;
            render();
        } else {
            super.onBackPressed();
        }
    }

    private static boolean isRootParent(File f) {
        String p = f.getPath();
        return p.equals("/storage") || p.equals("/storage/emulated") || p.equals("/") || p.equals("/mnt") || p.equals("/mnt/media_rw");
    }

    @Override
    protected void build() {
        final Intent picker = pickerIntent();
        if (Ui.resolvable(this, picker)) {
            action("SELECTEUR ANDROID", ">", new Runnable() {
                @Override public void run() {
                    try {
                        startActivityForResult(picker, REQ_PICK);
                    } catch (RuntimeException e) {
                        Ui.toast(FilesActivity.this, "INDISPONIBLE");
                    }
                }
            });
        }
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            link("AUTORISER L'ACCES A TOUS LES FICHIERS",
                new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())),
                new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            note("Android 11+ : sans cette autorisation, seuls photos, videos et musique sont visibles (pas les APK).");
        }

        if (dir == null) {
            section("STOCKAGES");
            for (final File r : roots()) {
                action(label(r), ">", new Runnable() {
                    @Override public void run() {
                        dir = r;
                        render();
                    }
                });
            }
            return;
        }

        section(dir.getAbsolutePath());
        action(".. (DOSSIER PARENT)", "", new Runnable() {
            @Override public void run() {
                onBackPressed();
            }
        });
        File[] files = dir.listFiles();
        if (files == null) {
            note("Dossier illisible (autorisation refusee).");
            return;
        }
        Arrays.sort(files, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                if (a.isDirectory() != b.isDirectory()) {
                    return a.isDirectory() ? -1 : 1;
                }
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        int shown = 0;
        for (final File f : files) {
            if (f.getName().startsWith(".") || shown >= 400) {
                continue;
            }
            if (f.isDirectory()) {
                shown++;
                action(f.getName() + "/", ">", new Runnable() {
                    @Override public void run() {
                        dir = f;
                        render();
                    }
                });
                continue;
            }
            String ext = ext(f);
            boolean ok = "apk".equals(mode()) ? ext.equals("apk") : "image".equals(mode()) ? in(ext, IMG) : true;
            if (!ok) {
                continue;
            }
            shown++;
            action(f.getName(), size(f.length()), new Runnable() {
                @Override public void run() {
                    pick(f);
                }
            });
        }
        if (shown == 0) {
            note("Dossier vide (ou rien du type recherche).");
        }
    }

    private Intent pickerIntent() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("apk".equals(mode()) ? "application/vnd.android.package-archive" : "image".equals(mode()) ? "image/*" : "*/*");
        return i;
    }

    private void pick(File f) {
        String ext = ext(f);
        if ("image".equals(mode())) {
            setResult(RESULT_OK, new Intent().putExtra(PATH, f.getAbsolutePath()));
            finish();
        } else if (ext.equals("apk")) {
            startActivity(new Intent(this, ApkActivity.class).putExtra(PATH, f.getAbsolutePath()));
        } else if (in(ext, IMG) || in(ext, MEDIA)) {
            Share.openWithPlayer(this, f);
        } else {
            Ui.toast(this, "TYPE DE FICHIER NON PRIS EN CHARGE");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri u = data.getData();
        if ("image".equals(mode())) {
            setResult(RESULT_OK, new Intent().setData(u));
            finish();
        } else if ("apk".equals(mode()) || "application/vnd.android.package-archive".equals(getContentResolver().getType(u))) {
            startActivity(new Intent(this, ApkActivity.class).setData(u));
        } else {
            Ui.open(this, new Intent(Intent.ACTION_VIEW).setDataAndType(u, getContentResolver().getType(u)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }
    }

    // ------------------------------------------------------------------ utilitaires

    private List<File> roots() {
        List<File> out = new ArrayList<File>();
        File[] st = new File("/storage").listFiles();
        if (st != null) {
            for (File f : st) {
                if (!f.getName().equals("self") && !f.getName().equals("emulated") && f.canRead()) {
                    out.add(f);
                }
            }
        }
        // certains volumes USB ne sont listables qu'à partir des dossiers d'appli
        File[] ext = getExternalFilesDirs(null);
        if (ext != null) {
            for (File f : ext) {
                if (f == null) {
                    continue;
                }
                String p = f.getAbsolutePath();
                int i = p.indexOf("/Android/data/");
                File root = i > 0 ? new File(p.substring(0, i)) : null;
                if (root != null && !contains(out, root)) {
                    out.add(root);
                }
            }
        }
        File internal = Environment.getExternalStorageDirectory();
        if (internal != null && !contains(out, internal)) {
            out.add(internal);
        }
        return out;
    }

    private static boolean contains(List<File> l, File f) {
        for (File x : l) {
            if (x.getAbsolutePath().equals(f.getAbsolutePath())) {
                return true;
            }
        }
        return false;
    }

    private String label(File r) {
        File internal = Environment.getExternalStorageDirectory();
        if (internal != null && r.getAbsolutePath().equals(internal.getAbsolutePath())) {
            return "STOCKAGE INTERNE";
        }
        return "USB / CARTE  " + r.getName();
    }

    static String ext(File f) {
        String n = f.getName();
        int d = n.lastIndexOf('.');
        return d < 0 ? "" : n.substring(d + 1).toLowerCase(Locale.ROOT);
    }

    private static boolean in(String ext, String[] list) {
        for (String s : list) {
            if (s.equals(ext)) {
                return true;
            }
        }
        return false;
    }

    static String size(long b) {
        if (b < 1024 * 1024) {
            return (b / 1024) + " KO";
        }
        return String.format(Locale.ROOT, "%.1f MO", b / (1024.0 * 1024));
    }
}
