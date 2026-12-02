package dev.local.omaplusperm;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * The module's own settings: kept by its app (SettingsActivity writes them, SettingsProvider hands them out) and read
 * in SystemUI through that provider, so they work with any home app. Each key's default is what the module did before
 * it had settings.
 */
final class Prefs {
    static final String PKG = "dev.local.omaplusperm";
    static final Uri PROVIDER = Uri.parse("content://dev.local.omaplusperm.settings");
    static final String GET = "get";
    /** Sent to SystemUI when a setting changes, so it reads them again at once. */
    static final String CHANGED = "dev.local.omaplusperm.SETTINGS_CHANGED";
    static final String SYSTEM_UI = "com.android.systemui";

    /** The shrinking window during back, in apps that handle back themselves. */
    static final String PREVIEW = "preview";
    /** While Omalauncher+ is the home app: style, strength, corners and backdrop from its own settings. */
    static final String FOLLOW = "followOmalauncher";
    static final String STYLE = "style";
    static final String STRENGTH = "strength";
    static final String CORNERS = "corners";
    /** Behind the window: "wallpaper" (the phone's own, or Omalauncher+'s background when followed) or "none" (black). */
    static final String BACKDROP = "backdrop";
    static final String BLUR = "blur";
    /** How much darker the backdrop is, in percent. */
    static final String DIM = "dim";
    /** How far the window draws in more when the finger lets go, in percent of the style's own. */
    static final String RELEASE = "release";
    /** Packages where the preview stays off. */
    static final String EXCLUDED = "excluded";
    /** Omalauncher+ plays back to home and apps closing to home, as the phone's own launcher would. */
    static final String BACK_TO_HOME = "backToHome";
    static final String CLOSE_TO_ICON = "closeToIcon";
    /**
     * With another home app, how an app closing after the preview closes, played by the module in SystemUI (see
     * CloseAnimation.motion): "ios", "pixel" (also Nothing's), "oneplus", "fade" (shrinks on and fades) or "android"
     * (Android's, which starts again from full size). Older values: "fall"/"omalauncher" read as ios, "module" as fade.
     */
    static final String CLOSE_STYLE = "closeStyle";
    /** Where the closing window goes: "style" (as its style has it), "center" or "bottom" (just above the dock). */
    static final String CLOSE_TARGET = "closeTarget";
    /** How fast it goes: 1 as the style has it, 2 twice as fast. */
    static final String CLOSE_SPEED = "closeSpeed";
    /** When SystemUI last read the settings (written by the provider), for the settings screen. */
    static final String SEEN = "systemUiSeen";

    static final String[] STYLES = {"card", "slide", "subtle", "follow"};

    static final boolean D_PREVIEW = true, D_FOLLOW = true, D_BLUR = true, D_BACK_TO_HOME = true, D_CLOSE_TO_ICON = true;
    static final String D_STYLE = "card", D_BACKDROP = "wallpaper", D_CLOSE_STYLE = "ios", D_CLOSE_TARGET = "style";
    static final float D_CLOSE_SPEED = 1f;
    static final float D_STRENGTH = 1f, D_CORNERS = 28f;
    static final int D_DIM = 25, D_RELEASE = 100;

    private Prefs() {}

    /** Device-protected, so SystemUI can read them before the phone is first unlocked. */
    static SharedPreferences of(Context ctx) {
        return ctx.createDeviceProtectedStorageContext().getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static Bundle toBundle(SharedPreferences p) {
        Bundle b = new Bundle();
        b.putBoolean(PREVIEW, p.getBoolean(PREVIEW, D_PREVIEW));
        b.putBoolean(FOLLOW, p.getBoolean(FOLLOW, D_FOLLOW));
        b.putString(STYLE, p.getString(STYLE, D_STYLE));
        b.putFloat(STRENGTH, p.getFloat(STRENGTH, D_STRENGTH));
        b.putFloat(CORNERS, p.getFloat(CORNERS, D_CORNERS));
        b.putString(BACKDROP, p.getString(BACKDROP, D_BACKDROP));
        b.putBoolean(BLUR, p.getBoolean(BLUR, D_BLUR));
        b.putInt(DIM, p.getInt(DIM, D_DIM));
        b.putInt(RELEASE, p.getInt(RELEASE, D_RELEASE));
        b.putStringArrayList(EXCLUDED, new ArrayList<>(p.getStringSet(EXCLUDED, Collections.emptySet())));
        b.putBoolean(BACK_TO_HOME, p.getBoolean(BACK_TO_HOME, D_BACK_TO_HOME));
        b.putBoolean(CLOSE_TO_ICON, p.getBoolean(CLOSE_TO_ICON, D_CLOSE_TO_ICON));
        b.putString(CLOSE_STYLE, p.getString(CLOSE_STYLE, D_CLOSE_STYLE));
        b.putString(CLOSE_TARGET, p.getString(CLOSE_TARGET, D_CLOSE_TARGET));
        b.putFloat(CLOSE_SPEED, p.getFloat(CLOSE_SPEED, D_CLOSE_SPEED));
        return b;
    }

    /** What SystemUI goes by: the module app's answer, or the defaults while it can't be asked. */
    static final class Values {
        final boolean preview, follow, blur, backToHome, closeToIcon;
        final String style, backdrop, closeStyle, closeTarget;
        final float closeSpeed;
        final float strength, corners;
        final int dim, release;
        final Set<String> excluded;

        Values(Bundle b) {
            if (b == null) b = new Bundle();
            preview = b.getBoolean(PREVIEW, D_PREVIEW);
            follow = b.getBoolean(FOLLOW, D_FOLLOW);
            style = b.getString(STYLE, D_STYLE);
            strength = b.getFloat(STRENGTH, D_STRENGTH);
            corners = b.getFloat(CORNERS, D_CORNERS);
            backdrop = b.getString(BACKDROP, D_BACKDROP);
            blur = b.getBoolean(BLUR, D_BLUR);
            dim = b.getInt(DIM, D_DIM);
            release = b.getInt(RELEASE, D_RELEASE);
            ArrayList<String> ex = b.getStringArrayList(EXCLUDED);
            excluded = ex != null ? new HashSet<>(ex) : Collections.emptySet();
            backToHome = b.getBoolean(BACK_TO_HOME, D_BACK_TO_HOME);
            closeToIcon = b.getBoolean(CLOSE_TO_ICON, D_CLOSE_TO_ICON);
            String cs = b.getString(CLOSE_STYLE, D_CLOSE_STYLE);
            closeStyle = closeStyle(cs);
            closeTarget = b.getString(CLOSE_TARGET, D_CLOSE_TARGET);
            closeSpeed = b.getFloat(CLOSE_SPEED, D_CLOSE_SPEED);
        }
    }

    /** A closing style as saved, older names read as today's. */
    static String closeStyle(String saved) {
        if (saved == null || "fall".equals(saved) || "omalauncher".equals(saved)) return "ios";
        return "module".equals(saved) ? "fade" : saved;
    }

    private static volatile Values current = new Values(null);

    static Values get() {
        return current;
    }

    /** Asks the module app for its settings (a binder call: not on SystemUI's main thread). */
    static Values load(Context ctx) {
        try {
            Bundle b = ctx.getContentResolver().call(PROVIDER, GET, null, null);
            if (b != null) current = new Values(b);
        } catch (Throwable t) {
            // the app not there or not unlocked yet: keep the last answer
        }
        return current;
    }
}
