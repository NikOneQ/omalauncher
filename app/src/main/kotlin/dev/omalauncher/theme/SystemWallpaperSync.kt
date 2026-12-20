package dev.omalauncher.theme

import android.app.WallpaperManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import java.io.File

/**
 * Omalauncher+: keeps Android's wallpaper the launcher's background (style.toml's wallpaper.system), so the phone's
 * own screens (lock screen, recents, an app opening over home) show what home shows and nothing flashes between the
 * two. Each of home and the lock screen is set only while our live wallpaper isn't Android's there: that one already
 * follows the theme.
 * Each background is set once; [sync] remembers the last in [prefs].
 *
 * A Samsung foldable keeps a wallpaper for each screen, picked by a screen bit next to FLAG_SYSTEM and FLAG_LOCK (4 the
 * inner screen, 16 the cover screen); without one only one screen gets it, so there both are set.
 */
internal object SystemWallpaperSync {
    private const val TAG = "SystemWallpaperSync"

    /** v2: set again once, as the first version reached only one screen of a Samsung foldable. */
    private const val SYNCED = "system_wallpaper_synced_v2"
    private const val SAMSUNG_MAIN_SCREEN = 4
    private const val SAMSUNG_COVER_SCREEN = 16

    /** Sets [file] as Android's wallpaper unless it already is; blocking, so off the main thread. */
    fun sync(
        context: Context,
        prefs: SharedPreferences,
        file: File?,
        homeLive: Boolean,
        lockLive: Boolean,
    ) {
        if (file == null || !file.isFile) return
        val which = (if (homeLive) 0 else WallpaperManager.FLAG_SYSTEM) or (if (lockLive) 0 else WallpaperManager.FLAG_LOCK)
        if (which == 0) return
        val stamp = "${file.path}|${file.lastModified()}|${file.length()}|$which"
        if (prefs.getString(SYNCED, null) == stamp) return
        runCatching {
            val wm = WallpaperManager.getInstance(context)
            if (!wm.isWallpaperSupported || !wm.isSetWallpaperAllowed) return
            val screens =
                if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) listOf(SAMSUNG_MAIN_SCREEN, SAMSUNG_COVER_SCREEN) else emptyList()
            val perScreen =
                screens.count { screen ->
                    runCatching { file.inputStream().use { wm.setStream(it, null, true, which or screen) } }
                        .onFailure { Log.w(TAG, "Android's wallpaper not set for screen $screen", it) }
                        .isSuccess
                }
            if (perScreen == 0) file.inputStream().use { wm.setStream(it, null, true, which) }
            Log.i(TAG, "Android's wallpaper set to $file${if (perScreen > 0) " on $perScreen screens" else ""}")
            prefs.edit().putString(SYNCED, stamp).apply()
        }.onFailure { Log.w(TAG, "Android's wallpaper not set to $file", it) }
    }
}
