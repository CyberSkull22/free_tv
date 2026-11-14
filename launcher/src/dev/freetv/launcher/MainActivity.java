package dev.freetv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * FREE_TV : accueil monochrome « brutaliste » pour Android TV.
 * En haut l'heure et la date, puis les favoris en grand, puis les applis (récentes, nouvelles, TV,
 * Android ou par catégorie), les raccourcis système, et en bas deux bandeaux défilants optionnels.
 * Tout se pilote au D-pad ; MENU / appui long = actions sur l'appli ; touches de couleur configurables.
 * Aucune dépendance, aucune ressource : tout est construit en code.
 */
public class MainActivity extends Activity {

    private static final String HIDDEN = "hidden";
    private static final String LOCKED = "locked";
    private static final int REQ_VOICE = 41;
    private static final long NEW_DAYS = 7L * 24 * 3600 * 1000;

    private static final class App {
        String pkg;
        String cls;
        String label;
        Drawable art;
        boolean tv;
        boolean banner;
        long installed;
        long updated;
        int category = -1;
        String version = "";
        String desc = "";
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Cfg cfg;
    private Ui ui;
    private BroadcastReceiver pkgReceiver;
    private BroadcastReceiver screenReceiver;
    private int builtRev = -1;
    private boolean safe;

    private Backdrop backdrop;
    private TextView clock;
    private TextView dateView;
    private TextView sub;
    private TextView infoLine;
    private LinearLayout favBox;
    private LinearLayout content;
    private ScrollView scroll;
    private Ticker newsBand;
    private Ticker quoteBand;
    /** Écran d'accueil dessiné (un des 20 designs) ; null en accueil CLASSIQUE. */
    private Home home;
    /** Applis montrées sur l'écran dessiné, dans l'ordre (favoris d'abord). */
    private final List<App> homeApps = new ArrayList<App>();

    private List<App> all = new ArrayList<App>();
    private boolean showHidden;
    private boolean showAll;
    private String query = "";
    private int appCount;
    private String focusPkg;
    private String curPkg;
    private boolean fetching;
    private long lastFeedCheck;

    /** Déplacement en cours (appli + liste affichée dans laquelle elle bouge). */
    private String movePkg;
    private boolean moveFav;
    private final Map<String, List<String>> groupOf = new HashMap<String, List<String>>();
    private final Map<String, Integer> colsOf = new HashMap<String, Integer>();
    private final List<View> sectionStarts = new ArrayList<View>();
    private final Map<View, Integer> sectionOf = new HashMap<View, Integer>();

    private long lastInput = SystemClock.uptimeMillis();
    private long launchAt;
    private String launchPkg;
    private boolean resumed;
    /** Accueil au repos : fond animé, curseurs et bandeaux arrêtés jusqu'à la prochaine touche. */
    private boolean idle;
    private static final long IDLE_MS = 60000L;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            updateHeader();
            long now = System.currentTimeMillis();
            if (now - lastFeedCheck > 60000L) {
                lastFeedCheck = now;
                refreshFeeds(false);
            }
            long saver = cfg.saverMs();
            if (saver > 0 && resumed && movePkg == null && SystemClock.uptimeMillis() - lastInput >= saver) {
                lastInput = SystemClock.uptimeMillis();
                startActivity(new Intent(MainActivity.this, SaverActivity.class));
            }
            if (resumed && !idle && SystemClock.uptimeMillis() - lastInput >= IDLE_MS) {
                idle = true;
                setAnimating(false);
            }
            handler.postDelayed(this, cfg.secs() ? 1000L : 15000L);
        }
    };

    // ------------------------------------------------------------------ cycle de vie

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        cfg = new Cfg(this);
        safe = Diag.safeMode(this);
        if (safe) {
            Diag.log(this, "MODE SANS ECHEC (3 plantages en 5 min)");
        }
        curPkg = cfg.prefs().getString("lastFocus", null);

        pkgReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                reload();
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        register(pkgReceiver, f);

        screenReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                    Diag.log(MainActivity.this, "VEILLE");
                    Pin.lockNow();
                } else {
                    Diag.log(MainActivity.this, "REVEIL");
                    lastInput = SystemClock.uptimeMillis();
                    updateHeader();
                }
            }
        };
        IntentFilter sf = new IntentFilter(Intent.ACTION_SCREEN_ON);
        sf.addAction(Intent.ACTION_SCREEN_OFF);
        register(screenReceiver, sf);

        detectBoot();
        handleIntent(getIntent());
    }

    private void register(BroadcastReceiver r, IntentFilter f) {
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(r, f, 2 /* Context.RECEIVER_EXPORTED */);
        } else {
            registerReceiver(r, f);
        }
    }

    /** Nouveau démarrage de la TV : mesure le délai, applique « AU DEMARRAGE » (sauf mode sans échec). */
    private void detectBoot() {
        long bootAt = System.currentTimeMillis() - SystemClock.elapsedRealtime();
        long prev = cfg.prefs().getLong("bootAt", 0);
        if (Math.abs(bootAt - prev) < 60000L) {
            return;
        }
        long ready = SystemClock.elapsedRealtime();
        cfg.prefs().edit().putLong("bootAt", bootAt).putLong("bootToHome", ready).apply();
        Diag.log(this, "DEMARRAGE : accueil pret " + (ready / 1000) + " s apres le boot");
        if (safe || ready > 10 * 60000L) {
            return; // launcher relancé longtemps après le boot : pas un démarrage de la TV
        }
        int mode = cfg.get(Cfg.STARTUP);
        if (mode == 1) {
            final String id = cfg.prefs().getString("lastInput", "");
            if (!id.isEmpty()) {
                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        InputsActivity.tune(MainActivity.this, id);
                    }
                }, 1500);
            }
        } else if (mode == 2) {
            final String pkg = cfg.prefs().getString("lastApp", "");
            if (!pkg.isEmpty() && !cfg.set(LOCKED).contains(pkg)) {
                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        Ui.open(MainActivity.this, Ui.launchOf(MainActivity.this, pkg));
                    }
                }, 1500);
            }
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handleIntent(i);
    }

    private void handleIntent(Intent i) {
        if (i != null && "search".equals(i.getStringExtra("do"))) {
            i.removeExtra("do");
            handler.post(new Runnable() {
                @Override public void run() {
                    askSearch();
                }
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        idle = false;
        lastInput = SystemClock.uptimeMillis();
        if (builtRev != cfg.rev()) {
            buildUi();
        } else {
            updateBands();
        }
        setAnimating(true);
        handler.removeCallbacks(tick);
        lastFeedCheck = 0;
        tick.run();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        handler.removeCallbacks(tick);
        setAnimating(false);
        if (launchAt > 0 && launchPkg != null) {
            Diag.noteOpen(this, launchPkg, SystemClock.uptimeMillis() - launchAt);
            launchAt = 0;
        }
        if (curPkg != null) {
            cfg.prefs().edit().putString("lastFocus", curPkg).apply();
        }
    }

    /**
     * Tout ce qui se redessine en continu (fond animé, écran dessiné, bandeaux). Arrêté quand
     * l'accueil est caché ou au repos : sur une TV à 1 Go de RAM et processeur modeste, un écran
     * immobile ne doit rien coûter.
     */
    private void setAnimating(boolean on) {
        if (backdrop != null) {
            if (on) {
                backdrop.start();
            } else {
                backdrop.stop();
            }
        }
        if (home != null) {
            home.setRunning(on);
        }
        for (Ticker t : new Ticker[] {newsBand, quoteBand}) {
            if (t != null) {
                t.setPaused(!on);
            }
        }
    }

    @Override
    protected void onDestroy() {
        for (BroadcastReceiver r : new BroadcastReceiver[] {pkgReceiver, screenReceiver}) {
            try {
                unregisterReceiver(r);
            } catch (RuntimeException ignored) {
                // déjà désenregistré
            }
        }
        super.onDestroy();
    }

    /** L'accueil est la racine : Retour annule une recherche ou un déplacement, sinon ne fait rien. */
    @Override
    public void onBackPressed() {
        if (movePkg != null) {
            endMove();
        } else if (!query.isEmpty()) {
            query = "";
            render(all);
        } else if (showAll) {
            showAll = false;
            render(all);
        }
    }

    // ------------------------------------------------------------------ touches

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        lastInput = SystemClock.uptimeMillis();
        if (idle && resumed) {
            idle = false;
            setAnimating(true);
        }
        int k = e.getKeyCode();
        if (movePkg != null) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                moveKey(k);
            }
            return k != KeyEvent.KEYCODE_HOME && k != KeyEvent.KEYCODE_VOLUME_UP && k != KeyEvent.KEYCODE_VOLUME_DOWN
                || super.dispatchKeyEvent(e);
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && hotKey(k, e)) {
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private boolean hotKey(int k, KeyEvent e) {
        switch (k) {
            case KeyEvent.KEYCODE_MENU: {
                View v = getCurrentFocus();
                if (v != null) {
                    v.performLongClick();
                }
                return true;
            }
            case KeyEvent.KEYCODE_PROG_RED: return run(cfg.keyAction(Cfg.KRED));
            case KeyEvent.KEYCODE_PROG_GREEN: return run(cfg.keyAction(Cfg.KGREEN));
            case KeyEvent.KEYCODE_PROG_YELLOW: return run(cfg.keyAction(Cfg.KYELLOW));
            case KeyEvent.KEYCODE_PROG_BLUE: return run(cfg.keyAction(Cfg.KBLUE));
            case KeyEvent.KEYCODE_SEARCH:
                askSearch();
                return true;
            case KeyEvent.KEYCODE_TV_INPUT:
                return run("inputs");
            case KeyEvent.KEYCODE_INFO:
                return run("info");
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                jumpSection(-1);
                return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_PAGE_DOWN:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                jumpSection(1);
                return true;
            case KeyEvent.KEYCODE_DEL:
                if (!query.isEmpty()) {
                    query = query.substring(0, query.length() - 1);
                    render(all);
                    return true;
                }
                return false;
            default:
                break;
        }
        if (k >= KeyEvent.KEYCODE_1 && k <= KeyEvent.KEYCODE_9 && query.isEmpty() && cfg.get(Cfg.NUMKEYS) == 0) {
            openFav(k - KeyEvent.KEYCODE_1);
            return true;
        }
        if (k >= KeyEvent.KEYCODE_A && k <= KeyEvent.KEYCODE_Z) {
            int ch = e.getUnicodeChar();
            if (ch > 0) {
                query += Character.toString((char) ch);
                render(all);
                return true;
            }
        }
        return false;
    }

    private boolean run(String id) {
        if ("search".equals(id)) {
            askSearch();
        } else if (!"none".equals(id)) {
            Actions.run(this, id);
        }
        return true;
    }

    private void openFav(int n) {
        if (home != null) {
            if (n < homeApps.size()) {
                launch(homeApps.get(n));
            }
            return;
        }
        List<String> favs = cfg.favs();
        Set<String> hidden = cfg.set(HIDDEN);
        int i = 0;
        for (String pkg : favs) {
            App a = find(pkg);
            if (a == null || hidden.contains(pkg)) {
                continue;
            }
            if (i++ == n) {
                launch(a);
                return;
            }
        }
    }

    private App find(String pkg) {
        for (App a : all) {
            if (a.pkg.equals(pkg)) {
                return a;
            }
        }
        return null;
    }

    private void jumpSection(int d) {
        if (sectionStarts.isEmpty()) {
            return;
        }
        View f = getCurrentFocus();
        Integer cur = f == null ? null : sectionOf.get(f);
        int i = cur == null ? 0 : cur + d;
        i = Math.max(0, Math.min(sectionStarts.size() - 1, i));
        View t = sectionStarts.get(i);
        t.requestFocus();
        ui.click(t);
    }

    // ------------------------------------------------------------------ construction de l'écran

    private void buildUi() {
        long t0 = SystemClock.uptimeMillis();
        builtRev = cfg.rev();
        ui = new Ui(this, cfg);
        home = null;
        if (cfg.design() >= 0) {
            buildDesignUi(t0);
            return;
        }
        int layout = cfg.get(Cfg.LAYOUT);
        boolean compact = layout == 1;

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(ui.bg);
        backdrop = new Backdrop(this, ui, safe);
        frame.addView(backdrop, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(ui.dp(32), ui.dp(compact ? 14 : 20), ui.dp(32), 0);
        frame.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (safe) {
            TextView warn = ui.text("MODE SANS ECHEC : LE LAUNCHER A PLANTE 3 FOIS. RESEAU, FOND ET DEMARRAGE AUTO COUPES. VOIR SYSTEM > QUITTER LE MODE SANS ECHEC.", 12, ui.bg, true);
            warn.setBackgroundColor(ui.fg);
            warn.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
            root.addView(warn);
        }

        // en-tête : bloc heure (inversé) + cadre date
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        clock = ui.text("--:--", compact ? 38 : 58, ui.bg, true);
        clock.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        clock.setBackgroundColor(ui.fg);
        clock.setPadding(ui.dp(16), ui.dp(2), ui.dp(16), ui.dp(4));
        clock.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(clock, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout dbox = new LinearLayout(this);
        dbox.setOrientation(LinearLayout.VERTICAL);
        dbox.setGravity(Gravity.CENTER_VERTICAL);
        dbox.setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(4));
        dbox.setBackground(ui.stroked(Ui.alpha(ui.bg, cfg.tileAlpha()), ui.fg, 4));
        dateView = ui.text("", compact ? 17 : 22, ui.fg, true);
        dateView.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        dbox.addView(dateView);
        sub = ui.text("", 11, ui.fg, true);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setPadding(0, ui.dp(3), 0, 0);
        dbox.addView(sub);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        dlp.setMargins(ui.dp(14), 0, 0, 0);
        head.addView(dbox, dlp);
        root.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(compact ? 54 : 74)));

        favBox = new LinearLayout(this);
        favBox.setOrientation(LinearLayout.VERTICAL);
        favBox.setPadding(0, ui.dp(compact ? 8 : 14), 0, 0);
        root.addView(favBox);

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, ui.dp(4), 0, ui.dp(16));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        infoLine = ui.text("", 12, ui.fg, false);
        infoLine.setSingleLine(true);
        infoLine.setEllipsize(TextUtils.TruncateAt.END);
        infoLine.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        infoLine.setVisibility(cfg.desc() ? View.VISIBLE : View.GONE);
        root.addView(infoLine);

        newsBand = new Ticker(this, ui.fg, 15);
        newsBand.setBackground(ui.stroked(Ui.alpha(ui.bg, cfg.tileAlpha()), ui.fg, 3));
        newsBand.setPadding(ui.dp(8), 0, 0, 0);
        newsBand.setVisibility(View.GONE);
        root.addView(newsBand, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(34)));
        quoteBand = new Ticker(this, ui.bg, 15);
        quoteBand.setBackgroundColor(ui.fg);
        quoteBand.setPadding(ui.dp(8), 0, 0, 0);
        quoteBand.setVisibility(View.GONE);
        root.addView(quoteBand, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(34)));
        clickableBand(newsBand, false);
        clickableBand(quoteBand, true);

        setContentView(frame);
        updateHeader();
        updateBands();
        reload();
        refreshFeeds(false);
        long ms = SystemClock.uptimeMillis() - t0;
        if (ms > 500) {
            Diag.log(this, "LENT : construction de l'accueil " + ms + " ms");
        }
    }

    /**
     * Accueil dessiné : l'écran du design occupe toute la hauteur, la liste complète des applis
     * (favoris, récentes, TV, Android, système) est juste dessous, atteinte par la flèche Bas.
     */
    private void buildDesignUi(long t0) {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(ui.bg);
        backdrop = null;
        clock = null;
        dateView = null;
        sub = null;
        infoLine = null;
        newsBand = null;
        quoteBand = null;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        frame.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (safe) {
            TextView warn = ui.text("MODE SANS ECHEC : LE LAUNCHER A PLANTE 3 FOIS. RESEAU ET DEMARRAGE AUTO COUPES. VOIR SYSTEM > QUITTER LE MODE SANS ECHEC.", 12, ui.bg, true);
            warn.setBackgroundColor(ui.fg);
            warn.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
            root.addView(warn);
        }

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        home = new Home(this);
        home.setStyle(cfg.design(), ui.light, cfg.get(Cfg.THEME) == 3, cfg.anim() && !safe, cfg.speedDp());
        home.setListener(new Home.Listener() {
            @Override public void onLaunch(int i) {
                if (movePkg != null) {
                    endMove();
                } else if (i < homeApps.size()) {
                    launch(homeApps.get(i));
                }
            }

            @Override public void onMenu(int i) {
                if (movePkg == null && i < homeApps.size()) {
                    App a = homeApps.get(i);
                    menu(a, cfg.favs().contains(a.pkg));
                }
            }

            @Override public void onSelect(int i) {
                if (i < homeApps.size()) {
                    curPkg = homeApps.get(i).pkg;
                    ui.click(home);
                }
            }

            @Override public void onFeeds() {
                if (movePkg == null) {
                    Actions.run(MainActivity.this, "feeds");
                }
            }
        });
        page.addView(home, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        favBox = new LinearLayout(this); // inutilisé ici : les favoris sont sur l'écran dessiné et en tête de liste
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(ui.dp(32), ui.dp(8), ui.dp(32), ui.dp(16));
        page.addView(content);
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(frame);
        home.setRunning(resumed && !idle);
        updateHeader();
        updateBands();
        reload();
        refreshFeeds(false);
        long ms = SystemClock.uptimeMillis() - t0;
        if (ms > 500) {
            Diag.log(this, "LENT : construction de l'accueil " + ms + " ms");
        }
    }

    /** Remplit l'écran dessiné : favoris d'abord, complétés jusqu'à 8 par les récentes puis les applis TV. */
    private void fillHome(List<App> visible, List<App> favs, Map<String, App> byPkg) {
        homeApps.clear();
        for (App a : favs) {
            if (homeApps.size() < 8) {
                homeApps.add(a);
            }
        }
        List<App> extra = new ArrayList<App>();
        for (String pkg : cfg.recents()) {
            App a = byPkg.get(pkg);
            if (a != null) {
                extra.add(a);
            }
        }
        for (App a : visible) {
            if (a.tv) {
                extra.add(a);
            }
        }
        extra.addAll(visible);
        for (App a : extra) {
            if (homeApps.size() >= 8) {
                break;
            }
            if (!homeApps.contains(a) && !a.pkg.equals(getPackageName())) {
                homeApps.add(a);
            }
        }
        List<String> labels = new ArrayList<String>();
        int sel = -1;
        String want = focusPkg != null ? focusPkg : curPkg;
        for (int i = 0; i < homeApps.size(); i++) {
            labels.add(homeApps.get(i).label);
            if (homeApps.get(i).pkg.equals(want)) {
                sel = i;
            }
        }
        home.setApps(labels);
        if (sel >= 0) {
            home.select(sel);
        }
    }

    // ------------------------------------------------------------------ données

    private void reload() {
        if (content == null) {
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                final List<App> apps = query();
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        all = apps;
                        render(apps);
                    }
                });
            }
        }, "freetv-load").start();
    }

    @SuppressWarnings("deprecation")
    private List<App> query() {
        PackageManager pm = getPackageManager();
        Map<String, App> map = new LinkedHashMap<String, App>();
        collect(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, true, map);
        collect(pm, Intent.CATEGORY_LAUNCHER, false, map);
        for (App a : map.values()) {
            try {
                PackageInfo pi = pm.getPackageInfo(a.pkg, 0);
                a.installed = pi.firstInstallTime;
                a.updated = pi.lastUpdateTime;
                a.version = pi.versionName == null ? "" : pi.versionName;
                ApplicationInfo ai = pi.applicationInfo;
                if (Build.VERSION.SDK_INT >= 26) {
                    a.category = ai.category;
                }
                CharSequence d = ai.loadDescription(pm);
                a.desc = d == null ? "" : d.toString().replace('\n', ' ');
            } catch (Exception ignored) {
                // paquet disparu entre-temps
            }
        }
        return new ArrayList<App>(map.values());
    }

    private void collect(PackageManager pm, String category, boolean tv, Map<String, App> out) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(category);
        List<ResolveInfo> found;
        try {
            found = pm.queryIntentActivities(i, 0);
        } catch (RuntimeException e) {
            return;
        }
        for (ResolveInfo r : found) {
            if (r.activityInfo == null) {
                continue;
            }
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || out.containsKey(pkg)) {
                continue;
            }
            App a = new App();
            a.pkg = pkg;
            a.cls = r.activityInfo.name;
            a.tv = tv;
            CharSequence label = r.loadLabel(pm);
            a.label = label == null ? pkg : label.toString();
            try {
                Drawable banner = tv ? r.activityInfo.loadBanner(pm) : null;
                if (banner == null && tv) {
                    banner = r.activityInfo.applicationInfo.loadBanner(pm);
                }
                a.banner = banner != null;
                a.art = banner != null ? banner : r.loadIcon(pm);
            } catch (RuntimeException e) {
                a.art = null;
            }
            out.put(pkg, a);
        }
    }

    private Comparator<App> comparator() {
        final int sort = cfg.get(Cfg.SORT);
        final Map<String, Integer> pos = new HashMap<String, Integer>();
        if (sort == 4) {
            List<String> order = cfg.order();
            for (int i = 0; i < order.size(); i++) {
                pos.put(order.get(i), i);
            }
        }
        return new Comparator<App>() {
            @Override public int compare(App a, App b) {
                int r = 0;
                if (sort == 1) {
                    r = Long.compare(b.installed, a.installed);
                } else if (sort == 2) {
                    r = Long.compare(b.updated, a.updated);
                } else if (sort == 4) {
                    Integer pa = pos.get(a.pkg);
                    Integer pb = pos.get(b.pkg);
                    r = Integer.compare(pa == null ? Integer.MAX_VALUE : pa, pb == null ? Integer.MAX_VALUE : pb);
                }
                return r != 0 ? r : a.label.compareToIgnoreCase(b.label);
            }
        };
    }

    private static String norm(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ favoris, masquage, verrouillage

    private void toggleSet(String key, String pkg) {
        Set<String> s = cfg.set(key);
        if (!s.remove(pkg)) {
            s.add(pkg);
        }
        cfg.putSet(key, s);
        focusPkg = pkg;
        render(all);
    }

    private void toggleFav(String pkg) {
        List<String> l = cfg.favs();
        if (!l.remove(pkg)) {
            l.add(pkg);
        }
        cfg.setFavs(l);
        focusPkg = pkg;
        render(all);
    }

    private void favFirst(String pkg) {
        List<String> l = cfg.favs();
        l.remove(pkg);
        l.add(0, pkg);
        cfg.setFavs(l);
        focusPkg = pkg;
        render(all);
    }

    // ------------------------------------------------------------------ déplacement

    private void startMove(App a, boolean fav) {
        if (!fav && cfg.get(Cfg.SORT) != 4) {
            // on fige l'ordre actuel dans l'ordre personnalisé, puis on passe en tri PERSONNALISE
            List<App> sorted = new ArrayList<App>(all);
            Collections.sort(sorted, comparator());
            List<String> order = new ArrayList<String>();
            for (App x : sorted) {
                order.add(x.pkg);
            }
            cfg.setOrder(order);
            cfg.prefs().edit().putInt(Cfg.SORT.key, 4).apply();
            Ui.toast(this, "TRI : PERSONNALISE");
        }
        movePkg = a.pkg;
        moveFav = fav;
        focusPkg = a.pkg;
        render(all);
        Ui.toast(this, "FLECHES : DEPLACER    OK : TERMINER");
    }

    private void endMove() {
        focusPkg = movePkg;
        movePkg = null;
        render(all);
    }

    private void moveKey(int k) {
        String key = (moveFav ? "F:" : "L:") + movePkg;
        List<String> group = groupOf.get(key);
        Integer cols = colsOf.get(key);
        int c = cols == null ? 1 : cols;
        int d;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: d = -1; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: d = 1; break;
            case KeyEvent.KEYCODE_DPAD_UP: d = -c; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: d = c; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_MENU:
                endMove();
                return;
            default:
                return;
        }
        if (group == null) {
            return;
        }
        int i = group.indexOf(movePkg);
        int j = Math.max(0, Math.min(group.size() - 1, i + d));
        if (i < 0 || i == j) {
            return;
        }
        String other = group.get(j);
        List<String> target = moveFav ? cfg.favs() : cfg.order();
        if (!target.contains(movePkg)) {
            target.add(movePkg);
        }
        if (!target.contains(other)) {
            target.add(other);
        }
        // l'appli prend la place de sa voisine, les autres glissent d'un cran
        target.remove(movePkg);
        int at = target.indexOf(other);
        target.add(d > 0 ? at + 1 : at, movePkg);
        if (moveFav) {
            cfg.setFavs(target);
        } else {
            cfg.setOrder(target);
        }
        focusPkg = movePkg;
        render(all);
    }

    // ------------------------------------------------------------------ rendu des applis

    private void render(List<App> apps) {
        if (content == null) {
            return;
        }
        long t0 = SystemClock.uptimeMillis();
        Set<String> hidden = cfg.set(HIDDEN);
        Set<String> locked = cfg.set(LOCKED);
        boolean child = cfg.child() && Pin.isSet(cfg);
        int layout = cfg.get(Cfg.LAYOUT);
        groupOf.clear();
        colsOf.clear();
        sectionStarts.clear();
        sectionOf.clear();
        if (home != null) {
            markSection(home);
        }

        List<App> visible = new ArrayList<App>();
        List<App> masked = new ArrayList<App>();
        for (App a : apps) {
            if (child && locked.contains(a.pkg)) {
                continue;
            }
            if (hidden.contains(a.pkg)) {
                masked.add(a);
            } else {
                visible.add(a);
            }
        }
        Collections.sort(visible, comparator());
        Collections.sort(masked, comparator());
        appCount = visible.size();
        Map<String, App> byPkg = new HashMap<String, App>();
        for (App a : visible) {
            byPkg.put(a.pkg, a);
        }

        View first = null;
        View wanted = null;
        String want = focusPkg != null ? focusPkg : curPkg;
        favBox.removeAllViews();
        content.removeAllViews();

        // ---- recherche : uniquement les résultats
        if (!query.isEmpty()) {
            String q = norm(query);
            List<App> res = new ArrayList<App>();
            List<App> pool = new ArrayList<App>(visible);
            if (showHidden) {
                pool.addAll(masked);
            }
            for (App a : pool) {
                if (norm(a.label).contains(q) || a.pkg.toLowerCase(Locale.ROOT).contains(q)) {
                    res.add(a);
                }
            }
            first = addGroup("RECHERCHE : " + query.toUpperCase(Locale.ROOT), res, null, locked);
            View clear = tile("EFFACER LA RECHERCHE", null, false, "[X]");
            clear.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    query = "";
                    render(all);
                }
            });
            GridLayout g = grid();
            g.addView(clear);
            content.addView(g);
            if (first == null) {
                first = clear;
            }
            for (int i = 0; i < res.size(); i++) {
                if (res.get(i).pkg.equals(want)) {
                    wanted = findTile(res.get(i).pkg);
                }
            }
            finishRender(wanted != null ? wanted : first, t0);
            return;
        }

        // ---- favoris
        List<String> favOrder = cfg.favs();
        Set<String> favSet = new HashSet<String>(favOrder);
        List<App> favs = new ArrayList<App>();
        for (String pkg : favOrder) {
            App a = byPkg.get(pkg);
            if (a != null) {
                favs.add(a);
            }
        }
        int slots = cfg.favCols() * cfg.favRows();
        List<App> favTop = favs.subList(0, Math.min(slots, favs.size()));
        List<App> favMore = favs.subList(Math.min(slots, favs.size()), favs.size());
        List<String> favPkgs = new ArrayList<String>();
        for (App a : favs) {
            favPkgs.add(a.pkg);
            groupOf.put("F:" + a.pkg, favPkgs);
            colsOf.put("F:" + a.pkg, layout == 1 ? listCols() : cfg.favCols());
        }

        if (home != null) {
            fillHome(visible, favs, byPkg);
        }

        if (layout == 1 || home != null) {
            // compacte (ou accueil dessiné) : favoris en tuiles normales, en tête de liste
            View v = addGroup("FAVORIS", favs, "F:", locked);
            first = v;
        } else if (favTop.isEmpty()) {
            TextView hint = ui.text("AUCUN FAVORI : APPUIE LONG SUR UNE APPLI (OU MENU) PUIS \"AJOUTER AUX FAVORIS\"", 13, ui.fg, true);
            hint.setPadding(ui.dp(4), ui.dp(10), 0, ui.dp(10));
            favBox.addView(hint);
        } else {
            GridLayout g = new GridLayout(this);
            int fc = cfg.favCols();
            g.setColumnCount(fc);
            int w = (getResources().getDisplayMetrics().widthPixels - ui.dp(64)) / fc - ui.dp(14);
            for (App a : favTop) {
                View t = bigTile(a, w, locked.contains(a.pkg));
                bind(t, a, true);
                g.addView(t);
                if (first == null) {
                    first = t;
                    markSection(t);
                } else {
                    sectionOf.put(t, sectionStarts.size() - 1);
                }
            }
            favBox.addView(g);
        }

        boolean favOnly = layout == 2 && !showAll;
        if (!favOnly) {
            if (layout != 1 && !favMore.isEmpty()) {
                addGroup("AUTRES FAVORIS", favMore, "F:", locked);
            }
            if (cfg.recent() && movePkg == null) {
                List<App> rec = new ArrayList<App>();
                for (String pkg : cfg.recents()) {
                    App a = byPkg.get(pkg);
                    if (a != null && rec.size() < listCols()) {
                        rec.add(a);
                    }
                }
                addGroup("RECENTES", rec, null, locked);
                List<App> fresh = new ArrayList<App>();
                long now = System.currentTimeMillis();
                for (App a : visible) {
                    if (a.installed > 0 && now - a.installed < NEW_DAYS && a.installed - firstBootGuess() > NEW_DAYS) {
                        fresh.add(a);
                    }
                }
                addGroup("NOUVELLES (7 JOURS)", fresh, null, locked);
            }

            int show = cfg.get(Cfg.SHOW);
            List<App> rest = new ArrayList<App>();
            for (App a : visible) {
                if (favSet.contains(a.pkg)) {
                    continue;
                }
                if ((show == 1 && !a.tv) || (show == 2 && a.tv)) {
                    continue;
                }
                rest.add(a);
            }
            if (cfg.get(Cfg.SORT) == 3) {
                Map<String, List<App>> cats = new LinkedHashMap<String, List<App>>();
                for (int c : new int[] {ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_GAME,
                    ApplicationInfo.CATEGORY_NEWS, ApplicationInfo.CATEGORY_IMAGE, ApplicationInfo.CATEGORY_SOCIAL,
                    ApplicationInfo.CATEGORY_PRODUCTIVITY, ApplicationInfo.CATEGORY_MAPS, 8, -1}) {
                    cats.put(AppDetails.category(c), new ArrayList<App>());
                }
                for (App a : rest) {
                    cats.get(AppDetails.category(a.category)).add(a);
                }
                for (Map.Entry<String, List<App>> en : cats.entrySet()) {
                    addGroup(en.getKey(), en.getValue(), "L:", locked);
                }
            } else {
                List<App> tv = new ArrayList<App>();
                List<App> phone = new ArrayList<App>();
                for (App a : rest) {
                    (a.tv ? tv : phone).add(a);
                }
                addGroup("TV APPS", tv, "L:", locked);
                addGroup("ANDROID APPS", phone, "L:", locked);
            }
            if (showHidden) {
                addGroup("MASQUEES", masked, "L:", locked);
            }
        }

        // ---- système
        View mine = systemSection(masked.size(), favOnly);
        if (first == null) {
            first = content.getChildCount() > 0 ? findFirstFocusable() : mine;
        }

        TextView hint = ui.text(movePkg != null ? "DEPLACEMENT : FLECHES POUR BOUGER, OK POUR TERMINER"
            : "OK : LANCER   MENU / APPUI LONG : FAVORI, DEPLACER, MASQUER, INFOS   CH+/CH- : SECTIONS   LETTRES : RECHERCHE", 11, ui.note, false);
        hint.setLetterSpacing(0.08f);
        hint.setPadding(0, ui.dp(18), 0, 0);
        content.addView(hint);

        if (want != null) {
            wanted = findTile(want);
        }
        if (home != null && focusPkg == null && movePkg == null) {
            finishRender(home, t0); // accueil dessiné : l'écran du design d'abord
            return;
        }
        finishRender(wanted != null ? wanted : first != null ? first : mine, t0);
    }

    /** Heure approximative de la première mise en service (pour ne pas tout marquer « nouveau »). */
    private long firstBootGuess() {
        long g = cfg.prefs().getLong("firstSeen", 0);
        if (g == 0) {
            g = System.currentTimeMillis();
            cfg.prefs().edit().putLong("firstSeen", g).apply();
        }
        return g - NEW_DAYS - 1;
    }

    private void finishRender(View target, long t0) {
        if (target != null) {
            target.requestFocus();
        }
        focusPkg = null;
        updateHeader();
        long ms = SystemClock.uptimeMillis() - t0;
        if (ms > 700) {
            Diag.log(this, "LENT : affichage des applis " + ms + " ms (" + all.size() + " applis)");
        }
    }

    private View findTile(String pkg) {
        View v = favBox.findViewWithTag(pkg);
        return v != null ? v : content.findViewWithTag(pkg);
    }

    private View findFirstFocusable() {
        return sectionStarts.isEmpty() ? null : sectionStarts.get(0);
    }

    private int listCols() {
        int c = cfg.cols();
        if (c > 0) {
            return c;
        }
        int usable = getResources().getDisplayMetrics().widthPixels - ui.dp(64);
        return Math.max(3, usable / Math.round(ui.dp(172) * cfg.tileScale()));
    }

    private void markSection(View t) {
        sectionOf.put(t, sectionStarts.size());
        sectionStarts.add(t);
    }

    /** Ajoute un titre + une grille ; prefix != null = groupe où l'on peut déplacer les applis. Renvoie la 1re tuile. */
    private View addGroup(String name, List<App> group, String prefix, Set<String> locked) {
        if (group.isEmpty()) {
            return null;
        }
        content.addView(sectionTitle(name, group.size()));
        GridLayout grid = grid();
        List<String> pkgs = new ArrayList<String>();
        for (App a : group) {
            pkgs.add(a.pkg);
        }
        View first = null;
        for (App a : group) {
            View t = tile(label(a, locked), a.art, a.banner, null);
            t.setTag(a.pkg);
            bind(t, a, "F:".equals(prefix));
            grid.addView(t);
            if (first == null) {
                first = t;
                markSection(t);
            } else {
                sectionOf.put(t, sectionStarts.size() - 1);
            }
            if ("L:".equals(prefix)) {
                groupOf.put("L:" + a.pkg, pkgs);
                colsOf.put("L:" + a.pkg, listCols());
            }
        }
        content.addView(grid);
        return first;
    }

    private String label(App a, Set<String> locked) {
        String s = a.label;
        if (a.pkg.equals(movePkg)) {
            s = "<> " + s;
        }
        if (locked.contains(a.pkg)) {
            s = "[P] " + s;
        }
        return s;
    }

    private View systemSection(int maskedCount, boolean favOnly) {
        content.addView(sectionTitle("SYSTEM", 0));
        GridLayout sys = grid();
        View firstSys = null;
        List<Object[]> items = new ArrayList<Object[]>();
        if (favOnly) {
            items.add(new Object[] {"TOUTES LES APPLIS", "[=]", "showall"});
        }
        items.add(new Object[] {"RECHERCHE", "[?]", "search"});
        items.add(new Object[] {"PANNEAU RAPIDE", "[!]", "quick"});
        items.add(new Object[] {"ENTREES / HDMI", "[>]", "inputs"});
        items.add(new Object[] {"TV EN DIRECT", "[TV]", "live"});
        items.add(new Object[] {"PLAY STORE", "[$]", "store"});
        items.add(new Object[] {"FICHIERS USB", "[/]", "files"});
        items.add(new Object[] {"REGLAGES ANDROID", "[#]", "hub"});
        items.add(new Object[] {"PARAMETRES FREE_TV", "[*]", "settings"});
        items.add(new Object[] {"INFOS SYSTEME", "[i]", "info"});
        if (net()) {
            items.add(new Object[] {"INFOS ET BOURSE", "[%]", "feeds"});
        }
        items.add(new Object[] {"VIE PRIVEE", "[o]", "privacy"});
        items.add(new Object[] {showHidden ? "CACHER LES MASQUEES" : "MASQUEES (" + maskedCount + ")", showHidden ? "[-]" : "[+]", "hidden"});
        if (safe) {
            items.add(new Object[] {"QUITTER LE MODE SANS ECHEC", "[OK]", "unsafe"});
            items.add(new Object[] {"ACCUEIL D'ORIGINE", "[<]", "home"});
        }
        for (Object[] it : items) {
            final String id = (String) it[2];
            View t = tile((String) it[0], null, false, (String) it[1]);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    system(id);
                }
            });
            sys.addView(t);
            if (firstSys == null) {
                firstSys = t;
                markSection(t);
            } else {
                sectionOf.put(t, sectionStarts.size() - 1);
            }
        }
        content.addView(sys);
        return firstSys;
    }

    private void system(String id) {
        switch (id) {
            case "showall":
                showAll = true;
                render(all);
                break;
            case "search":
                askSearch();
                break;
            case "hidden":
                if (showHidden) {
                    showHidden = false;
                    render(all);
                } else {
                    Pin.ask(this, cfg, new Runnable() {
                        @Override public void run() {
                            showHidden = true;
                            render(all);
                        }
                    }, null);
                }
                break;
            case "unsafe":
                Diag.leaveSafeMode(this);
                safe = false;
                cfg.bump();
                buildUi();
                break;
            case "home":
                Ui.open(this, new Intent(Settings.ACTION_HOME_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
                break;
            default:
                Actions.run(this, id);
                break;
        }
    }

    private void bind(View t, final App a, final boolean fav) {
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (movePkg != null) {
                    endMove();
                } else {
                    launch(a);
                }
            }
        });
        t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (movePkg == null) {
                    menu(a, fav);
                }
                return true;
            }
        });
        t.setContentDescription(a.label);
    }

    private GridLayout grid() {
        GridLayout g = new GridLayout(this);
        g.setColumnCount(listCols());
        return g;
    }

    private TextView sectionTitle(String name, int count) {
        TextView t = ui.text("> " + name + (count > 0 ? "  [" + count + "]" : ""), 13, ui.fg, true);
        t.setLetterSpacing(0.16f);
        t.setPadding(ui.dp(4), ui.dp(16), 0, ui.dp(6));
        return t;
    }

    // ------------------------------------------------------------------ tuiles

    private void focused(App a, boolean has) {
        if (!has) {
            return;
        }
        curPkg = a.pkg;
        if (cfg.desc() && infoLine != null) {
            String d = a.desc.isEmpty() ? (a.tv ? "APPLI TV" : "APPLI ANDROID") : a.desc;
            infoLine.setText(a.label.toUpperCase(Locale.ROOT) + (a.version.isEmpty() ? "" : "  v" + a.version) + "  //  " + d);
        }
    }

    /** Favori en grand : cadre épais, ombre dure décalée, icône en haut, nom en bas. */
    private View bigTile(final App a, int width, boolean locked) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setFocusable(true);
        box.setFocusableInTouchMode(false);
        box.setClickable(true);
        box.setTag(a.pkg);
        box.setPadding(ui.dp(12), ui.dp(8), ui.dp(17), ui.dp(13));
        box.setBackground(shadowFrame(false));

        final ImageView img;
        TextView glyph = null;
        if (a.art != null) {
            img = new ImageView(this);
            img.setImageDrawable(a.art);
            img.setScaleType(ImageView.ScaleType.FIT_START);
            img.setColorFilter(Ui.mono(ui.light));
            box.addView(img, new LinearLayout.LayoutParams(a.banner ? ui.dp(96) : ui.dp(34), ui.dp(34)));
        } else {
            img = null;
            glyph = ui.text("[?]", 24, ui.fg, true);
            box.addView(glyph, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(34)));
        }
        View spacer = new View(this);
        box.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));
        String l = (a.pkg.equals(movePkg) ? "<> " : "") + (locked ? "[P] " : "") + a.label;
        final TextView name = ui.text(l.toUpperCase(Locale.ROOT), 15, ui.fg, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView glyphRef = glyph;
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                box.setBackground(shadowFrame(has));
                name.setTextColor(has ? ui.bg : ui.fg);
                if (glyphRef != null) {
                    glyphRef.setTextColor(has ? ui.bg : ui.fg);
                }
                if (img != null) {
                    img.setColorFilter(Ui.mono(has != ui.light));
                }
                pop(box, has);
                focused(a, has);
            }
        });

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = width;
        lp.height = Math.round(ui.dp(86) * cfg.tileScale());
        lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(10), ui.dp(8));
        box.setLayoutParams(lp);
        return box;
    }

    /** Tuile des listes : cadre fin, icône centrée, nom dessous. */
    private View tile(String label, Drawable art, boolean banner, String glyph) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setFocusable(true);
        box.setFocusableInTouchMode(false);
        box.setClickable(true);
        box.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(6));
        final int fill = Ui.alpha(ui.bg, cfg.tileAlpha());
        box.setBackground(ui.stroked(fill, ui.dim, 2));
        box.setContentDescription(label);
        float s = cfg.tileScale();

        final ImageView img;
        TextView g = null;
        int ih = Math.round(ui.dp(56) * s);
        if (art != null) {
            img = new ImageView(this);
            img.setImageDrawable(art);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            img.setColorFilter(Ui.mono(ui.light));
            box.addView(img, new LinearLayout.LayoutParams(banner ? Math.round(ui.dp(132) * s) : ih, ih));
        } else {
            img = null;
            g = ui.text(glyph == null ? "[?]" : glyph, 26, ui.fg, true);
            g.setGravity(Gravity.CENTER);
            box.addView(g, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ih));
        }

        final TextView name = ui.text(label.toUpperCase(Locale.ROOT), 11, ui.fg, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, ui.dp(6), 0, 0);
        box.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView gRef = g;
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                box.setBackground(ui.stroked(has ? ui.fg : fill, has ? ui.fg : ui.dim, 2));
                name.setTextColor(has ? ui.bg : ui.fg);
                if (gRef != null) {
                    gRef.setTextColor(has ? ui.bg : ui.fg);
                }
                if (img != null) {
                    img.setColorFilter(Ui.mono(has != ui.light));
                }
                pop(box, has);
                Object tag = box.getTag();
                if (tag instanceof String) {
                    App a = find((String) tag);
                    if (a != null) {
                        focused(a, has);
                    }
                } else if (has && infoLine != null) {
                    infoLine.setText("");
                }
            }
        });

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = Math.round(ui.dp(160) * s);
        lp.height = Math.round(ui.dp(104) * s);
        lp.setMargins(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        box.setLayoutParams(lp);
        return box;
    }

    private void pop(View v, boolean has) {
        float s = has ? cfg.zoom() : 1f;
        int ms = cfg.animMs();
        if (ms == 0) {
            v.setScaleX(s);
            v.setScaleY(s);
        } else {
            v.animate().scaleX(s).scaleY(s).setDuration(ms).start();
        }
        if (has) {
            ui.click(v);
        }
    }

    /** Cadre épais + ombre dure décalée de 5 dp en bas à droite. */
    private Drawable shadowFrame(boolean focused) {
        GradientDrawable shadow = new GradientDrawable();
        shadow.setColor(ui.fg);
        GradientDrawable box = new GradientDrawable();
        box.setColor(focused ? ui.fg : Ui.alpha(ui.bg, cfg.tileAlpha()));
        box.setStroke(ui.dp(3 * ui.stroke), ui.fg);
        LayerDrawable ld = new LayerDrawable(new Drawable[] {shadow, box});
        ld.setLayerInset(0, ui.dp(5), ui.dp(5), 0, 0);
        ld.setLayerInset(1, 0, 0, ui.dp(5), ui.dp(5));
        return ld;
    }

    // ------------------------------------------------------------------ actions

    private void launch(final App a) {
        if (cfg.set(LOCKED).contains(a.pkg)) {
            Pin.ask(this, cfg, new Runnable() {
                @Override public void run() {
                    doLaunch(a);
                }
            }, null);
        } else {
            doLaunch(a);
        }
    }

    private void doLaunch(App a) {
        Intent i = new Intent(Intent.ACTION_MAIN)
            .addCategory(a.tv ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER)
            .setClassName(a.pkg, a.cls)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        curPkg = a.pkg;
        cfg.pushRecent(a.pkg);
        launchAt = SystemClock.uptimeMillis();
        launchPkg = a.pkg;
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            launchAt = 0;
            Diag.log(this, "LANCEMENT IMPOSSIBLE " + a.pkg + " : " + e);
            Ui.toast(this, "IMPOSSIBLE D'OUVRIR");
        }
    }

    private void menu(final App a, final boolean fromFav) {
        final boolean isFav = cfg.favs().contains(a.pkg);
        final boolean isHidden = cfg.set(HIDDEN).contains(a.pkg);
        final boolean isLocked = cfg.set(LOCKED).contains(a.pkg);
        final List<String> items = new ArrayList<String>();
        items.add(isFav ? "Retirer des favoris" : "Ajouter aux favoris");
        if (isFav) {
            items.add("Mettre en premier");
            items.add("Deplacer dans les favoris");
        }
        if (!fromFav && !isFav) {
            items.add("Deplacer dans la liste");
        }
        items.add(isHidden ? "Ne plus masquer" : "Masquer");
        items.add(isLocked ? "Deverrouiller (PIN)" : "Verrouiller par code PIN");
        items.add("Details (version, taille, autorisations)");
        items.add("Infos Android / autorisations");
        items.add("Desinstaller");
        new AlertDialog.Builder(this)
            .setTitle(a.label)
            .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) {
                    String what = items.get(which);
                    final Uri uri = Uri.parse("package:" + a.pkg);
                    if (what.startsWith("Ajouter") || what.startsWith("Retirer")) {
                        toggleFav(a.pkg);
                    } else if (what.startsWith("Mettre")) {
                        favFirst(a.pkg);
                    } else if (what.equals("Deplacer dans les favoris")) {
                        startMove(a, true);
                    } else if (what.startsWith("Deplacer")) {
                        startMove(a, false);
                    } else if (what.equals("Masquer") || what.startsWith("Ne plus")) {
                        protectedAction(new Runnable() {
                            @Override public void run() {
                                toggleSet(HIDDEN, a.pkg);
                            }
                        });
                    } else if (what.startsWith("Verrouiller") || what.startsWith("Deverrouiller")) {
                        if (!Pin.isSet(cfg)) {
                            Ui.toast(MainActivity.this, "DEFINIS D'ABORD UN CODE PIN (PARAMETRES > CONTROLE PARENTAL)");
                            return;
                        }
                        protectedAction(new Runnable() {
                            @Override public void run() {
                                toggleSet(LOCKED, a.pkg);
                            }
                        });
                    } else if (what.startsWith("Details")) {
                        AppDetails.show(MainActivity.this, a.pkg, a.label);
                    } else if (what.startsWith("Infos")) {
                        Ui.open(MainActivity.this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri));
                    } else {
                        protectedAction(new Runnable() {
                            @Override public void run() {
                                Ui.open(MainActivity.this, new Intent(Intent.ACTION_DELETE, uri));
                            }
                        });
                    }
                }
            })
            .show();
    }

    private void protectedAction(Runnable r) {
        Pin.ask(this, cfg, r, null);
    }

    // ------------------------------------------------------------------ recherche

    private void askSearch() {
        final EditText in = new EditText(this);
        in.setSingleLine(true);
        in.setText(query);
        in.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
            .setTitle("RECHERCHER UNE APPLI")
            .setView(in)
            .setPositiveButton("CHERCHER", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    query = in.getText().toString().trim();
                    render(all);
                }
            })
            .setNegativeButton("ANNULER", null);
        final Intent voice = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "NOM DE L'APPLI");
        if (Ui.resolvable(this, voice)) {
            b.setNeutralButton("VOIX", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    try {
                        startActivityForResult(voice, REQ_VOICE);
                    } catch (RuntimeException e) {
                        Ui.toast(MainActivity.this, "RECONNAISSANCE VOCALE INDISPONIBLE");
                    }
                }
            });
        }
        final AlertDialog dlg = b.create();
        in.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                query = in.getText().toString().trim();
                dlg.dismiss();
                render(all);
                return true;
            }
        });
        dlg.show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_VOICE && res == RESULT_OK && data != null) {
            ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) {
                query = r.get(0).trim();
                render(all);
            }
        }
    }

    // ------------------------------------------------------------------ en-tête et bandeaux

    private void updateHeader() {
        if (clock == null && home == null) {
            return;
        }
        Date now = new Date();
        boolean h24 = cfg.h24();
        String main = new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", Locale.ROOT).format(now);
        String suffix = (h24 ? "" : new SimpleDateFormat(" a", Locale.ENGLISH).format(now).toUpperCase(Locale.ROOT))
            + (cfg.secs() ? new SimpleDateFormat(":ss", Locale.ROOT).format(now) : "");
        if (home != null) {
            updateHome(now, main, suffix);
            return;
        }
        SpannableStringBuilder sb = new SpannableStringBuilder(main + suffix);
        if (!suffix.isEmpty()) {
            sb.setSpan(new RelativeSizeSpan(0.32f), main.length(), sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        clock.setText(sb);

        String[] patterns = {"EEE d MMM yyyy", "dd/MM/yyyy", "EEEE d MMMM"};
        dateView.setText(new SimpleDateFormat(patterns[cfg.get(Cfg.DATEF)], Locale.getDefault()).format(now).toUpperCase(Locale.getDefault()));

        StringBuilder s = new StringBuilder();
        String wx = cfg.prefs().getString("c_wx", "");
        if (net() && cfg.weather() && !wx.isEmpty()) {
            s.append(Feeds.CITIES[cfg.get(Cfg.CITY)]).append(' ').append(wx).append("C  //  ");
        }
        s.append(appCount).append(" APPS  //  ");
        String ip = SysInfo.ip();
        s.append(ip == null ? "HORS LIGNE" : ip);
        if (!net()) {
            s.append("  //  INFOS EN LIGNE OFF"); // la TV a le réseau, mais le launcher ne télécharge rien (réglage INTERNET = NON)
        }
        if (!query.isEmpty()) {
            s.append("  //  RECHERCHE : ").append(query.toUpperCase(Locale.ROOT));
        }
        sub.setText(s.toString());
    }

    private String fmt(String pattern, Date d) {
        String s = new SimpleDateFormat(pattern, Locale.getDefault()).format(d);
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.getDefault()) + s.substring(1);
    }

    /** Heure, date, météo et état réseau de l'écran dessiné. */
    private void updateHome(Date now, String main, String suffix) {
        int df = cfg.get(Cfg.DATEF);
        String[] dl;
        String date;
        String dshort;
        if (df == 1) {
            date = fmt("dd/MM/yyyy", now);
            dl = new String[] {date};
            dshort = date;
        } else if (df == 2) {
            dl = new String[] {fmt("EEEE", now), fmt("d MMMM", now)};
            date = dl[0] + " " + dl[1];
            dshort = dl[0] + " " + fmt("d MMM", now);
        } else {
            dl = new String[] {fmt("EEE", now), fmt("d MMM yyyy", now)};
            date = dl[0] + " " + dl[1];
            dshort = dl[0] + " " + fmt("d MMM", now);
        }
        int minute = Integer.parseInt(new SimpleDateFormat("m", Locale.ROOT).format(now));
        home.setTime(main, suffix, dl, date, dshort, minute);
        String wx = cfg.prefs().getString("c_wx", "");
        String wxl = net() && cfg.weather() && !wx.isEmpty() ? Feeds.CITIES[cfg.get(Cfg.CITY)] + " " + wx + "°C" : "";
        String ip = SysInfo.ip();
        home.setStatus(wxl, ip == null ? "HORS LIGNE" : net() ? "EN LIGNE" : "RESEAU OK / INFOS OFF");
    }

    /** Titres et cours pour l'écran dessiné (vides si INTERNET = NON). */
    private void updateHomeFeeds() {
        List<String> titles = new ArrayList<String>();
        if (net() && cfg.news()) {
            String c = cfg.prefs().getString("c_news", "");
            if (c.isEmpty()) {
                titles.add("CHARGEMENT ...");
            } else {
                String[] t = c.split("\n");
                for (int i = 0; i < t.length && i < cfg.ncount(); i++) {
                    titles.add(t[i]);
                }
            }
        }
        List<Home.Tick> ticks = new ArrayList<Home.Tick>();
        if (net() && cfg.bourse() && !cfg.watchIdx().isEmpty()) {
            for (String line : cfg.prefs().getString("c_quotes", "").split("\n")) {
                String[] p = line.split("\\|");
                if (p.length < 3) {
                    continue;
                }
                double ch;
                try {
                    ch = Double.parseDouble(p[2]);
                } catch (NumberFormatException e) {
                    ch = 0;
                }
                ticks.add(new Home.Tick(p[0], p[1], ch));
            }
        }
        home.setFeeds(cfg.get(Cfg.SRC) == 0 ? "ProPublica" : "Flux RSS", titles, ticks);
    }

    /**
     * Bandeau d'infos ou de cours sélectionnable au D-pad : OK ouvre INFOS ET BOURSE (titre -> article,
     * cours -> page de marché). Le focus inverse ses couleurs. filled = bandeau plein (cours).
     */
    private void clickableBand(final Ticker t, final boolean filled) {
        t.setFocusable(true);
        t.setFocusableInTouchMode(false);
        t.setClickable(true);
        t.setContentDescription(filled ? "BOURSE : OK POUR LES DONNEES DE MARCHE" : "INFOS : OK POUR LIRE LES ARTICLES");
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                boolean full = filled != has; // le focus inverse le bandeau
                if (full) {
                    t.setBackgroundColor(ui.fg);
                } else {
                    t.setBackground(ui.stroked(Ui.alpha(ui.bg, has ? 255 : cfg.tileAlpha()), ui.fg, 3));
                }
                t.setTextColor(full ? ui.bg : ui.fg);
                if (has) {
                    ui.click(t);
                }
            }
        });
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Actions.run(MainActivity.this, "feeds");
            }
        });
    }

    /** Réseau autorisé : réglage INTERNET = OUI et pas en mode sans échec. */
    private boolean net() {
        return cfg.net() && !safe;
    }

    private void updateBands() {
        if (home != null) {
            updateHomeFeeds();
        }
        if (newsBand == null) {
            return;
        }
        float px = cfg.speedDp() * getResources().getDisplayMetrics().density;
        String news = "";
        if (net() && cfg.news()) {
            String c = cfg.prefs().getString("c_news", "");
            String label = cfg.get(Cfg.SRC) == 0 ? "PROPUBLICA" : "FLUX";
            if (c.isEmpty()) {
                news = "* " + label + " * CHARGEMENT ...";
            } else {
                String[] t = c.split("\n");
                StringBuilder sb = new StringBuilder("* " + label + " *");
                for (int i = 0; i < t.length && i < cfg.ncount(); i++) {
                    sb.append(' ').append(t[i]).append(" *");
                }
                news = sb.toString();
            }
        }
        newsBand.setVisibility(news.isEmpty() ? View.GONE : View.VISIBLE);
        newsBand.set(news, px, cfg.anim());

        String quotes = "";
        if (net() && cfg.bourse() && !cfg.watchIdx().isEmpty()) {
            String c = cfg.prefs().getString("c_quotes", "");
            if (c.isEmpty()) {
                quotes = "* BOURSE * CHARGEMENT ...";
            } else {
                StringBuilder sb = new StringBuilder();
                for (String line : c.split("\n")) {
                    String[] p = line.split("\\|");
                    if (p.length < 3) {
                        continue;
                    }
                    boolean up = !p[2].startsWith("-");
                    sb.append(p[0]).append(' ').append(p[1]).append(' ').append(up ? "▲+" : "▼").append(up ? p[2] : p[2].substring(1)).append("% * ");
                }
                quotes = sb.toString().trim();
            }
        }
        quoteBand.setVisibility(quotes.isEmpty() ? View.GONE : View.VISIBLE);
        quoteBand.set(quotes, px, cfg.anim());
    }

    /** Récupère infos, cours et météo en arrière-plan (seulement si INTERNET = OUI). */
    private void refreshFeeds(final boolean force) {
        if (!net() || fetching) {
            return;
        }
        fetching = true;
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ch;
                try {
                    ch = Feeds.refresh(cfg, force);
                } catch (RuntimeException e) {
                    Diag.log(MainActivity.this, "FLUX : " + e);
                    ch = false;
                }
                final boolean changed = ch;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        fetching = false;
                        if (changed) {
                            updateBands();
                            updateHeader();
                        }
                    }
                });
            }
        }, "freetv-feeds").start();
    }
}
