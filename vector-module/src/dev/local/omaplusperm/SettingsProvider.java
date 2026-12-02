package dev.local.omaplusperm;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/** Hands the module's settings to SystemUI ("get"); notes when SystemUI last asked, for the settings screen. */
public class SettingsProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!Prefs.GET.equals(method) || getContext() == null) return null;
        android.content.SharedPreferences p = Prefs.of(getContext());
        if (Prefs.SYSTEM_UI.equals(getCallingPackage())) p.edit().putLong(Prefs.SEEN, System.currentTimeMillis()).apply();
        return Prefs.toBundle(p);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
