package dev.omalauncher.widgets.outside

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.Display
import android.view.SurfaceControlViewHost
import android.view.WindowManager
import android.widget.RemoteViews
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.annotation.RequiresApi
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.omalauncher.App
import dev.omalauncher.R
import dev.omalauncher.ui.LauncherDirection
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.Palette
import dev.omalauncher.ui.home.LocalOffscreen
import dev.omalauncher.ui.home.WidgetTile
import dev.omalauncher.widgets.Previews
import dev.omalauncher.widgets.WidgetEngine

/**
 * The user's widgets in other launchers: each Android widget of [OutsideWidgetProvider] shows one .owl widget, picked
 * in [OutsideWidgetPicker].
 *
 * Android's widgets are RemoteViews, which can't draw a tile, so what they carry is only a stand-in (the widget's name).
 * The live tile comes in through Omalauncher+'s Vector module, which runs in the other launcher: it puts a SurfaceView
 * over the stand-in and asks [LiveWidgetsProvider] for the tile, which is drawn here, by the same WidgetTile as on home,
 * in a [SurfaceControlViewHost] whose surface the launcher's SurfaceView shows. It's a real window of this app inside the
 * other launcher's: it animates, its terminal runs, and touches reach it directly.
 */
internal object OutsideWidgets {
    private const val TAG = "OutsideWidgets"
    private const val PREFS = "outside_widgets"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The .owl file Android widget [id] shows, if one was picked. */
    fun fileOf(
        context: Context,
        id: Int,
    ): String? = prefs(context).getString("w$id", null)

    fun choose(
        context: Context,
        id: Int,
        file: String,
    ) {
        prefs(context).edit().putString("w$id", file).apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) liveOf(id)?.file?.value = file
        update(context, id)
    }

    fun forget(
        context: Context,
        id: Int,
    ) {
        prefs(context).edit().remove("w$id").apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) detach(context, id)
    }

    /** Android widget [id] is one of ours: nothing else may ask for a tile. */
    fun isOurs(
        context: Context,
        id: Int,
    ) = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, OutsideWidgetProvider::class.java)).contains(id)

    /** The stand-in: the widget's name, and a tap to pick another. What shows without the module. */
    fun update(
        context: Context,
        id: Int,
    ) {
        val file = fileOf(context, id)
        val name =
            file?.let { f ->
                (context.applicationContext as? App)?.runtime?.widgets?.specs?.firstOrNull { it.file.name == f }?.name ?: f.removeSuffix(".owl")
            } ?: context.getString(R.string.outside_widget_label)
        val pick =
            PendingIntent.getActivity(
                context,
                id,
                Intent(context, OutsideWidgetPicker::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val views =
            RemoteViews(context.packageName, R.layout.outside_widget).apply {
                setTextViewText(R.id.outside_widget_name, name)
                setTextViewText(R.id.outside_widget_hint, context.getString(R.string.outside_widget_hint))
                setOnClickPendingIntent(R.id.outside_widget_root, pick)
            }
        runCatching { AppWidgetManager.getInstance(context).updateAppWidget(id, views) }.onFailure { Log.w(TAG, "widget $id not updated", it) }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private class Live(
        val host: SurfaceControlViewHost,
        val owner: Previews.Owner,
        val file: MutableState<String>,
    )

    /** Main thread only; Android 11 and later, where SurfaceControlViewHost is. */
    private val live = HashMap<Int, Any>()

    @RequiresApi(Build.VERSION_CODES.R)
    private fun liveOf(id: Int) = live[id] as? Live

    /**
     * A live tile for Android widget [id], [width] x [height] pixels, in the window of [hostToken] (the launcher's
     * SurfaceView's) on [displayId]: its SurfacePackage, which that SurfaceView shows. A tile already made for [id] is
     * let go, as the launcher asks again when its widget's view is made anew. Main thread.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun attach(
        app: App,
        id: Int,
        width: Int,
        height: Int,
        hostToken: IBinder?,
        displayId: Int,
    ): SurfaceControlViewHost.SurfacePackage? {
        val file = fileOf(app, id) ?: return null
        detach(app, id)
        app.runtime.start()
        val engine = app.runtime.widgets
        val displays = app.getSystemService(DisplayManager::class.java)
        val display = displays.getDisplay(displayId) ?: displays.getDisplay(Display.DEFAULT_DISPLAY)
        val context = app.createDisplayContext(display)
        val host = SurfaceControlViewHost(context, display, hostToken)
        val owner = Previews.Owner()
        val chosen = mutableStateOf(file)
        val view =
            ComposeView(context).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                // Offscreen: the tile mustn't tell home's widgets about this window's insets.
                setContent { CompositionLocalProvider(LocalOffscreen provides true) { LauncherDirection { Tile(engine, chosen.value) } } }
            }
        // Hardware drawing: a SurfaceControlViewHost's window is software-drawn unless its flags say otherwise, and a
        // terminal's TextureView only draws hardware-accelerated.
        val params =
            WindowManager.LayoutParams(
                width.coerceAtLeast(1),
                height.coerceAtLeast(1),
                WindowManager.LayoutParams.TYPE_APPLICATION,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT,
            )
        host.setView(view, params)
        if (live.isEmpty()) engine.homeStarted()
        live[id] = Live(host, owner, chosen)
        Log.i(TAG, "widget $id shows $file live, ${width}x$height on display ${display.displayId}")
        return host.surfacePackage
    }

    /** The launcher resized widget [id]. Main thread. */
    @RequiresApi(Build.VERSION_CODES.R)
    fun resize(
        id: Int,
        width: Int,
        height: Int,
    ) {
        liveOf(id)?.host?.relayout(width.coerceAtLeast(1), height.coerceAtLeast(1))
    }

    /** The launcher let widget [id]'s view go, or the widget was removed. Main thread. */
    @RequiresApi(Build.VERSION_CODES.R)
    fun detach(
        app: Context,
        id: Int,
    ) {
        val gone = live.remove(id) as? Live ?: return
        runCatching { gone.host.release() }.onFailure { Log.w(TAG, "widget $id not released", it) }
        gone.owner.destroy()
        // Widgets' sources run while a home shows them, this launcher's or a live tile elsewhere.
        if (live.isEmpty()) (app.applicationContext as? App)?.runtime?.widgets?.homeStopped()
    }

    @Composable
    private fun Tile(
        engine: WidgetEngine,
        file: String,
    ) {
        val spec = engine.specs.firstOrNull { it.file.name == file && engine.onHome(it) && !it.isFace }
        if (spec == null) {
            // Not loaded yet, or the file is gone.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BasicText(
                    stringResource(if (engine.loaded) R.string.outside_widget_gone else R.string.outside_widget_loading),
                    style = Mono.copy(color = Palette.muted),
                )
            }
            return
        }
        WidgetTile(
            spec = spec,
            instance = engine.instance(spec),
            cells = engine.cellsOf(spec),
            focused = false,
            modifier = Modifier.fillMaxSize(),
            onTap = {},
            needs = emptyList(),
            install = null,
            onInstall = {},
            onFix = {},
        )
    }
}
