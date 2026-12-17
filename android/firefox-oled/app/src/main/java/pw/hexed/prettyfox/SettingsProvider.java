package pw.hexed.prettyfox;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

public final class SettingsProvider extends ContentProvider {
    static final String AUTHORITY = "pw.hexed.prettyfox.settings";
    static final Uri URI = Uri.parse("content://" + AUTHORITY);
    static final String METHOD_GET = "get_settings";
    static final String KEY_MONET_COLORIZATION = "monet_colorization";
    static final String KEY_BETTER_UI = "better_ui";
    static final String KEY_IMMERSIVE_MODE = "immersive_mode";
    static final String EXTRA_RESTART =
            "pw.hexed.prettyfox.extra.RESTART";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Bundle result = new Bundle();
        if (METHOD_GET.equals(method) && getContext() != null) {
            android.content.SharedPreferences preferences = getContext()
                    .getSharedPreferences("prettyfox", 0);
            result.putBoolean(KEY_MONET_COLORIZATION,
                    preferences.getBoolean(KEY_MONET_COLORIZATION, true));
            result.putBoolean(KEY_BETTER_UI,
                    preferences.getBoolean(KEY_BETTER_UI, true));
            result.putBoolean(KEY_IMMERSIVE_MODE,
                    preferences.getBoolean(KEY_IMMERSIVE_MODE, true));
        }
        return result;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Cursor query(Uri uri, String[] projection, String selection,
            String[] selectionArgs, String sortOrder) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }
    @Override public int update(Uri uri, ContentValues values, String selection,
            String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }
}
