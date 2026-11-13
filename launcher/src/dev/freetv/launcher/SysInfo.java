package dev.freetv.launcher;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.lang.reflect.Method;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lecture seule de l'état de la TV, avec les seules API publiques (aucune permission dangereuse).
 * Chaque fonction renvoie des paires {libellé, valeur} ; ce qu'Android cache est signalé comme tel.
 */
final class SysInfo {

    private SysInfo() {
    }

    private static String[] kv(String k, String v) {
        return new String[] {k, v == null || v.isEmpty() ? "?" : v};
    }

    // ------------------------------------------------------------------ appareil

    static List<String[]> device(Context c) {
        List<String[]> l = new ArrayList<String[]>();
        l.add(kv("FABRICANT", Build.MANUFACTURER));
        l.add(kv("MODELE", Build.MODEL + " (" + Build.DEVICE + ")"));
        l.add(kv("ANDROID", Diag.sdk()));
        if (Build.VERSION.SDK_INT >= 23) {
            l.add(kv("CORRECTIF DE SECURITE", Build.VERSION.SECURITY_PATCH));
        }
        l.add(kv("FIRMWARE", Build.DISPLAY));
        l.add(kv("BUILD", Build.FINGERPRINT));
        l.add(kv("LAUNCHER FREE_TV", Version.NAME + " (" + Version.CODE + ")"));
        long up = SystemClock.elapsedRealtime() / 60000L;
        l.add(kv("ALLUMEE DEPUIS", (up / 1440) + " J " + (up / 60 % 24) + " H " + (up % 60) + " MIN"));
        return l;
    }

    // ------------------------------------------------------------------ processeur, GPU, température

    static List<String[]> cpu(Context c) {
        List<String[]> l = new ArrayList<String[]>();
        l.add(kv("ARCHITECTURE", join(Build.SUPPORTED_ABIS)));
        l.add(kv("COEURS", String.valueOf(Runtime.getRuntime().availableProcessors())));
        String hw = null;
        String model = null;
        for (String line : lines("/proc/cpuinfo", 200)) {
            String low = line.toLowerCase(Locale.ROOT);
            if (low.startsWith("hardware") && hw == null) {
                hw = after(line);
            } else if ((low.startsWith("model name") || low.startsWith("processor\t: arm")) && model == null) {
                model = after(line);
            }
        }
        if (Build.VERSION.SDK_INT >= 31) {
            hw = hw == null ? Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL : hw;
        }
        l.add(kv("PUCE", hw == null ? Build.HARDWARE : hw));
        if (model != null) {
            l.add(kv("COEUR", model));
        }
        String max = first("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq");
        if (max != null) {
            try {
                l.add(kv("FREQUENCE MAX", (Long.parseLong(max.trim()) / 1000) + " MHZ"));
            } catch (NumberFormatException ignored) {
                // illisible
            }
        }
        return l;
    }

    /** Nom du GPU via un contexte OpenGL ES hors écran (1x1). */
    static String gpu() {
        EGLDisplay d = null;
        EGLContext ctx = null;
        EGLSurface s = null;
        try {
            d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] v = new int[2];
            if (!EGL14.eglInitialize(d, v, 0, v, 1)) {
                return null;
            }
            int[] attr = {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE};
            EGLConfig[] cfgs = new EGLConfig[1];
            int[] n = new int[1];
            if (!EGL14.eglChooseConfig(d, attr, 0, cfgs, 0, 1, n, 0) || n[0] == 0) {
                return null;
            }
            ctx = EGL14.eglCreateContext(d, cfgs[0], EGL14.EGL_NO_CONTEXT, new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            s = EGL14.eglCreatePbufferSurface(d, cfgs[0], new int[] {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
            EGL14.eglMakeCurrent(d, s, s, ctx);
            String r = GLES20.glGetString(GLES20.GL_RENDERER);
            String ven = GLES20.glGetString(GLES20.GL_VENDOR);
            String ver = GLES20.glGetString(GLES20.GL_VERSION);
            return (ven == null ? "" : ven + " ") + (r == null ? "" : r) + (ver == null ? "" : " / " + ver);
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                if (d != null) {
                    EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                    if (s != null) {
                        EGL14.eglDestroySurface(d, s);
                    }
                    if (ctx != null) {
                        EGL14.eglDestroyContext(d, ctx);
                    }
                    EGL14.eglTerminate(d);
                }
            } catch (Throwable ignored) {
                // rien
            }
        }
    }

    /** Températures lisibles dans /sys/class/thermal (souvent bloqué par SELinux : liste vide alors). */
    static List<String[]> thermal() {
        List<String[]> l = new ArrayList<String[]>();
        for (int i = 0; i < 12; i++) {
            String t = first("/sys/class/thermal/thermal_zone" + i + "/temp");
            if (t == null) {
                continue;
            }
            String type = first("/sys/class/thermal/thermal_zone" + i + "/type");
            try {
                double v = Double.parseDouble(t.trim());
                if (v > 1000) {
                    v /= 1000;
                }
                if (v > 0 && v < 150) {
                    l.add(kv(type == null ? "ZONE " + i : type.trim().toUpperCase(Locale.ROOT), String.format(Locale.ROOT, "%.0f C", v)));
                }
            } catch (NumberFormatException ignored) {
                // illisible
            }
        }
        return l;
    }

    /** Première température plausible (pour le panneau rapide), ou null. */
    static String cpuTemp() {
        List<String[]> t = thermal();
        return t.isEmpty() ? null : t.get(0)[1];
    }

    // ------------------------------------------------------------------ mémoire et stockage

    static List<String[]> memory(Context c) {
        List<String[]> l = new ArrayList<String[]>();
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            l.add(kv("RAM LIBRE", mb(mi.availMem) + " / " + mb(mi.totalMem) + (mi.lowMemory ? "  (MEMOIRE BASSE)" : "")));
        }
        l.add(kv("STOCKAGE LIBRE", freeStorage() + " / " + gb(totalStorage())));
        return l;
    }

    static String freeStorage() {
        try {
            StatFs s = new StatFs(Environment.getDataDirectory().getPath());
            return gb(s.getAvailableBytes());
        } catch (RuntimeException e) {
            return "?";
        }
    }

    private static long totalStorage() {
        try {
            return new StatFs(Environment.getDataDirectory().getPath()).getTotalBytes();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    static String freeRam(Context c) {
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) {
            return "?";
        }
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mb(mi.availMem);
    }

    // ------------------------------------------------------------------ affichage

    static Display screen(Context c) {
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        return wm == null ? null : wm.getDefaultDisplay();
    }

    static List<String[]> display(Context c) {
        List<String[]> l = new ArrayList<String[]>();
        Display d = screen(c);
        if (d == null) {
            return l;
        }
        if (Build.VERSION.SDK_INT >= 23) {
            Display.Mode m = d.getMode();
            l.add(kv("SORTIE VIDEO", m.getPhysicalWidth() + " x " + m.getPhysicalHeight() + " @ " + Math.round(m.getRefreshRate()) + " HZ"));
            StringBuilder sb = new StringBuilder();
            for (Display.Mode x : d.getSupportedModes()) {
                String s = x.getPhysicalWidth() + "x" + x.getPhysicalHeight() + "@" + Math.round(x.getRefreshRate());
                if (sb.indexOf(s) < 0) {
                    sb.append(sb.length() == 0 ? "" : "  ").append(s);
                }
            }
            l.add(kv("MODES DISPONIBLES", sb.toString()));
        } else {
            l.add(kv("TAUX DE RAFRAICHISSEMENT", Math.round(d.getRefreshRate()) + " HZ"));
        }
        android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
        l.add(kv("INTERFACE", dm.widthPixels + " x " + dm.heightPixels + " (" + dm.densityDpi + " DPI)"));
        l.add(kv("HDR", hdr(c)));
        return l;
    }

    static String hdr(Context c) {
        Display d = screen(c);
        if (d == null || Build.VERSION.SDK_INT < 24) {
            return "INCONNU";
        }
        Display.HdrCapabilities h = d.getHdrCapabilities();
        if (h == null || h.getSupportedHdrTypes().length == 0) {
            return "NON";
        }
        StringBuilder sb = new StringBuilder();
        for (int t : h.getSupportedHdrTypes()) {
            String n = t == 1 ? "DOLBY VISION" : t == 2 ? "HDR10" : t == 3 ? "HLG" : t == 4 ? "HDR10+" : "TYPE " + t;
            sb.append(sb.length() == 0 ? "" : ", ").append(n);
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ réseau

    static List<String[]> network(Context c) {
        List<String[]> l = new ArrayList<String[]>();
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        boolean eth = false;
        boolean wifi = false;
        boolean online = false;
        try {
            if (cm != null && Build.VERSION.SDK_INT >= 23) {
                Network n = cm.getActiveNetwork();
                NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
                if (nc != null) {
                    eth = nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
                    wifi = nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                    online = nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                }
                LinkProperties lp = n == null ? null : cm.getLinkProperties(n);
                if (lp != null) {
                    StringBuilder dns = new StringBuilder();
                    for (InetAddress a : lp.getDnsServers()) {
                        dns.append(dns.length() == 0 ? "" : ", ").append(a.getHostAddress());
                    }
                    l.add(kv("DNS", dns.toString()));
                    if (Build.VERSION.SDK_INT >= 28) {
                        String pd = lp.getPrivateDnsServerName();
                        l.add(kv("DNS PRIVE", pd != null ? pd : lp.isPrivateDnsActive() ? "AUTOMATIQUE" : "NON"));
                    }
                    l.add(kv("INTERFACE", lp.getInterfaceName()));
                }
            } else if (cm != null) {
                NetworkInfo ni = cm.getActiveNetworkInfo();
                if (ni != null) {
                    eth = ni.getType() == ConnectivityManager.TYPE_ETHERNET;
                    wifi = ni.getType() == ConnectivityManager.TYPE_WIFI;
                    online = ni.isConnected();
                }
            }
        } catch (RuntimeException ignored) {
            // permission ACCESS_NETWORK_STATE absente ?
        }
        l.add(0, kv("CONNEXION", eth ? "ETHERNET" : wifi ? "WI-FI" : "AUCUNE"));
        l.add(1, kv("INTERNET", online ? "EN LIGNE" : "HORS LIGNE / NON VERIFIE"));
        l.add(2, kv("ADRESSE IP", ip()));
        l.add(kv("ETHERNET", eth ? "CONNECTE" : hasIface("eth") ? "CABLE NON ACTIF" : "ABSENT"));
        if (wifi) {
            l.addAll(wifi(c));
        }
        l.add(kv("ADRESSE MAC", mac()));
        return l;
    }

    @SuppressLint("MissingPermission")
    static List<String[]> wifi(Context c) {
        List<String[]> l = new ArrayList<String[]>();
        try {
            WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            WifiInfo wi = wm == null ? null : wm.getConnectionInfo();
            if (wi == null) {
                return l;
            }
            String ssid = wi.getSSID();
            if (ssid == null || ssid.contains("unknown ssid")) {
                ssid = "MASQUE PAR ANDROID (demande la localisation)";
            } else {
                ssid = ssid.replace("\"", "");
            }
            l.add(kv("WI-FI", ssid));
            int level = WifiManager.calculateSignalLevel(wi.getRssi(), 5);
            l.add(kv("SIGNAL", bars(level, 4) + "  " + wi.getRssi() + " DBM"));
            l.add(kv("DEBIT DU LIEN", wi.getLinkSpeed() + " MBIT/S"));
        } catch (RuntimeException ignored) {
            // rien
        }
        return l;
    }

    /** Nom court du réseau pour le panneau rapide. */
    static String netShort(Context c) {
        List<String[]> n = network(c);
        String type = n.get(0)[1];
        String ip = n.get(2)[1];
        for (String[] x : n) {
            if (x[0].equals("WI-FI") && !x[1].startsWith("MASQUE")) {
                return x[1] + " / " + ip;
            }
        }
        return type + " / " + ip;
    }

    static String ip() {
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (ni.isLoopback() || !ni.isUp()) {
                    continue;
                }
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress ad = addrs.nextElement();
                    if (ad instanceof Inet4Address && !ad.isLoopbackAddress()) {
                        return ad.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
            // pas d'info réseau
        }
        return null;
    }

    private static boolean hasIface(String prefix) {
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                if (nis.nextElement().getName().startsWith(prefix)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
            // rien
        }
        return false;
    }

    private static String mac() {
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (ni.isLoopback() || !ni.isUp()) {
                    continue;
                }
                byte[] b = ni.getHardwareAddress();
                if (b != null && b.length == 6) {
                    StringBuilder sb = new StringBuilder();
                    for (byte x : b) {
                        sb.append(sb.length() == 0 ? "" : ":").append(String.format("%02X", x & 0xFF));
                    }
                    return sb + " (" + ni.getName() + ")";
                }
            }
        } catch (Exception ignored) {
            // rien
        }
        return "MASQUEE PAR ANDROID";
    }

    // ------------------------------------------------------------------ Bluetooth

    @SuppressLint("MissingPermission")
    static List<String[]> bluetooth(Context c) {
        List<String[]> l = new ArrayList<String[]>();
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null) {
            l.add(kv("BLUETOOTH", "ABSENT"));
            return l;
        }
        if (!btAllowed(c)) {
            l.add(kv("BLUETOOTH", "AUTORISATION « APPAREILS A PROXIMITE » REFUSEE"));
            return l;
        }
        try {
            l.add(kv("BLUETOOTH", ad.isEnabled() ? "ACTIVE" : "DESACTIVE"));
            Set<BluetoothDevice> bonded = ad.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice d : bonded) {
                    String name = d.getName() == null ? d.getAddress() : d.getName();
                    l.add(kv("  " + name.toUpperCase(Locale.ROOT), connected(d) ? "CONNECTE" : "ASSOCIE"));
                }
            }
        } catch (SecurityException e) {
            l.add(kv("BLUETOOTH", "ACCES REFUSE"));
        }
        return l;
    }

    static boolean btAllowed(Context c) {
        return Build.VERSION.SDK_INT < 31 || c.checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == PackageManager.PERMISSION_GRANTED;
    }

    /** isConnected() est caché : appel par réflexion, faux si indisponible. */
    private static boolean connected(BluetoothDevice d) {
        try {
            Method m = d.getClass().getMethod("isConnected");
            return Boolean.TRUE.equals(m.invoke(d));
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ audio

    static List<String[]> audio(Context c) {
        List<String[]> l = new ArrayList<String[]>();
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) {
            return l;
        }
        l.add(kv("VOLUME", volume(c)));
        if (Build.VERSION.SDK_INT >= 23) {
            for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                String name = audioType(d.getType());
                if (name == null) {
                    continue;
                }
                StringBuilder enc = new StringBuilder();
                for (int e : d.getEncodings()) {
                    String n = encoding(e);
                    if (n != null && enc.indexOf(n) < 0) {
                        enc.append(enc.length() == 0 ? "" : ", ").append(n);
                    }
                }
                String pn = d.getProductName() == null ? "" : d.getProductName().toString();
                l.add(kv("SORTIE " + name, (pn.isEmpty() ? "" : pn + " ") + (enc.length() == 0 ? "PCM" : enc.toString())));
            }
        }
        String pass = global(c, "encoded_surround_output");
        if (pass != null) {
            String[] m = {"AUTO", "JAMAIS", "TOUJOURS", "MANUEL"};
            int i = parse(pass);
            l.add(kv("SON SURROUND / PASSTHROUGH", i >= 0 && i < m.length ? m[i] : pass));
        }
        return l;
    }

    static String volume(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) {
            return "?";
        }
        int v = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        boolean muted = Build.VERSION.SDK_INT >= 23 && am.isStreamMute(AudioManager.STREAM_MUSIC);
        return muted ? "COUPE" : v + " / " + max;
    }

    private static String audioType(int t) {
        switch (t) {
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: return "HAUT-PARLEURS TV";
            case AudioDeviceInfo.TYPE_HDMI: return "HDMI";
            case AudioDeviceInfo.TYPE_HDMI_ARC: return "HDMI ARC";
            case 29: return "HDMI EARC";
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: return "BLUETOOTH";
            case 26: return "BLUETOOTH LE";
            case AudioDeviceInfo.TYPE_USB_DEVICE:
            case AudioDeviceInfo.TYPE_USB_HEADSET: return "USB";
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_WIRED_HEADSET: return "CASQUE";
            case AudioDeviceInfo.TYPE_LINE_DIGITAL: return "OPTIQUE / SPDIF";
            case AudioDeviceInfo.TYPE_LINE_ANALOG: return "LIGNE ANALOGIQUE";
            default: return null;
        }
    }

    private static String encoding(int e) {
        switch (e) {
            case 5: return "DOLBY DIGITAL";
            case 6: return "DOLBY DIGITAL+";
            case 7: return "DTS";
            case 8: return "DTS-HD";
            case 14: return "DOLBY TRUEHD";
            case 18: return "DOLBY ATMOS (DD+ JOC)";
            case 19: return "DOLBY AC-4";
            default: return null;
        }
    }

    // ------------------------------------------------------------------ capacités

    static List<String[]> features(Context c) {
        PackageManager pm = c.getPackageManager();
        String[][] f = {
            {"android.software.leanback", "ANDROID TV (LEANBACK)"},
            {"android.software.live_tv", "TV EN DIRECT (TIF)"},
            {"android.hardware.hdmi.cec", "HDMI-CEC"},
            {"android.hardware.wifi", "WI-FI"},
            {"android.hardware.ethernet", "ETHERNET"},
            {"android.hardware.bluetooth", "BLUETOOTH"},
            {"android.hardware.bluetooth_le", "BLUETOOTH LE"},
            {"android.software.picture_in_picture", "PICTURE-IN-PICTURE"},
            {"android.hardware.microphone", "MICROPHONE"},
            {"android.hardware.usb.host", "USB (HOTE)"},
            {"android.hardware.touchscreen", "ECRAN TACTILE"},
            {"android.software.app_widgets", "WIDGETS"},
            {"android.hardware.type.television", "TYPE TELEVISION"},
        };
        List<String[]> l = new ArrayList<String[]>();
        for (String[] x : f) {
            l.add(kv(x[1], pm.hasSystemFeature(x[0]) ? "OUI" : "NON"));
        }
        l.add(kv("HDR", hdr(c)));
        l.add(kv("GOOGLE CAST", installed(c, "com.google.android.apps.mediashell") ? "OUI" : "NON DETECTE"));
        return l;
    }

    static boolean installed(Context c, String pkg) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, 0);
            return pi != null && pi.applicationInfo.enabled;
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ utilitaires

    static String global(Context c, String key) {
        try {
            return Settings.Global.getString(c.getContentResolver(), key);
        } catch (RuntimeException e) {
            return null;
        }
    }

    static int parse(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return -1;
        }
    }

    static String bars(int level, int max) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < max; i++) {
            sb.append(i < level ? '#' : '.');
        }
        return sb.append(']').toString();
    }

    static String mb(long b) {
        return (b / (1024 * 1024)) + " MO";
    }

    static String gb(long b) {
        return String.format(Locale.ROOT, "%.1f GO", b / (1024.0 * 1024 * 1024));
    }

    private static String join(String[] a) {
        StringBuilder sb = new StringBuilder();
        for (String s : a) {
            sb.append(sb.length() == 0 ? "" : ", ").append(s);
        }
        return sb.toString();
    }

    private static String after(String line) {
        int i = line.indexOf(':');
        return i < 0 ? line.trim() : line.substring(i + 1).trim();
    }

    private static String first(String path) {
        List<String> l = lines(path, 1);
        return l.isEmpty() ? null : l.get(0);
    }

    private static List<String> lines(String path, int max) {
        List<String> out = new ArrayList<String>();
        File f = new File(path);
        if (!f.canRead()) {
            return out;
        }
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String s;
            while (out.size() < max && (s = r.readLine()) != null) {
                out.add(s);
            }
        } catch (Exception ignored) {
            // illisible (SELinux)
        } finally {
            try {
                if (r != null) {
                    r.close();
                }
            } catch (Exception ignored) {
                // rien
            }
        }
        return out;
    }
}
