package dev.freetv.launcher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Locale;

/**
 * Fournisseur minimal (lecture seule) pour passer un fichier de clé USB au lecteur vidéo / audio / photo
 * de la TV. Seuls les fichiers sous /storage ou /mnt/media_rw sont servis ; accès accordé au cas par cas.
 */
public class Share extends ContentProvider {

    static final String AUTH = "dev.freetv.launcher.share";

    static Uri uri(File f) {
        return new Uri.Builder().scheme("content").authority(AUTH).path(f.getAbsolutePath()).build();
    }

    static String mime(String name) {
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        if (m == null && ext.equals("mkv")) {
            m = "video/x-matroska";
        }
        return m == null ? "application/octet-stream" : m;
    }

    private static File file(Uri u) throws FileNotFoundException {
        String p = u.getPath();
        if (p == null) {
            throw new FileNotFoundException();
        }
        try {
            File f = new File(p).getCanonicalFile();
            String c = f.getPath();
            if (!(c.startsWith("/storage/") || c.startsWith("/mnt/media_rw/")) || !f.isFile()) {
                throw new FileNotFoundException(c);
            }
            return f;
        } catch (IOException e) {
            throw new FileNotFoundException(p);
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) {
            throw new SecurityException("lecture seule");
        }
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return mime(uri.getLastPathSegment() == null ? "" : uri.getLastPathSegment());
    }

    @Override
    public Cursor query(Uri uri, String[] proj, String sel, String[] args, String sort) {
        try {
            File f = file(uri);
            MatrixCursor c = new MatrixCursor(new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
            c.addRow(new Object[] {f.getName(), f.length()});
            return c;
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    @Override
    public Uri insert(Uri uri, ContentValues v) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String s, String[] a) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues v, String s, String[] a) {
        throw new UnsupportedOperationException();
    }

    static boolean openWithPlayer(Context c, File f) {
        android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW)
            .setDataAndType(uri(f), mime(f.getName()))
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return Ui.open(c, i);
    }
}
