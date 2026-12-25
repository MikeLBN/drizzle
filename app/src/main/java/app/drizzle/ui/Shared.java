// Drizzle, GPL v2.
package app.drizzle.ui;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Locale;

/** Lets another app read the one file that a skin opens, like a picture or a PDF. Nobody can ask it for anything else. */
public final class Shared extends ContentProvider {
    static boolean open(Desktop d, File f) {
        Uri u = new Uri.Builder().scheme("content").authority(d.c.getPackageName() + ".shared").path(f.getAbsolutePath()).build();
        return d.open(new Intent(Intent.ACTION_VIEW).setDataAndType(u, type(f.getName())).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }

    private static String type(String name) {
        String t = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT));
        return t == null ? "*/*" : t;
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { return type(String.valueOf(u.getLastPathSegment())); }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        if (!mode.equals("r") || u.getPath() == null) throw new FileNotFoundException("Only for reading");
        return ParcelFileDescriptor.open(new File(u.getPath()), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u, String[] columns, String where, String[] args, String order) {
        File f = new File(String.valueOf(u.getPath()));
        MatrixCursor m = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        m.addRow(new Object[]{f.getName(), f.length()});
        return m;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int update(Uri u, ContentValues v, String where, String[] args) { return 0; }
    @Override public int delete(Uri u, String where, String[] args) { return 0; }
}
