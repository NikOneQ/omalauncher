package dev.omalauncher.widgets.outside

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.SystemClock
import android.app.ActivityManager
import android.view.MotionEvent
import android.view.View
import android.util.Log
import android.view.Display
import android.view.SurfaceControlViewHost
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
import dev.omalauncher.theme.Palette
import dev.omalauncher.ui.home.LocalOffscreen
import dev.omalauncher.ui.home.WidgetTile
import dev.omalauncher.widgets.render.OffscreenOwner
import dev.omalauncher.widgets.WidgetEngine

/**
 * The user's widgets in other launchers: each Android widget of [OutsideWidgetProvider] shows one .owl widget, picked
 * in [OutsideWidgetPicker].
 *
 * Android's widgets are RemoteViews, which can't draw a tile, so what they carry is only a stand-in (the widget's name).
 * The live tile comes in through Omalauncher+'s Vector module, which runs in the other launcher: it puts a SurfaceView
 * over the stand-in and asks [LiveWidgetsProvider] for the tile, which is drawn here, by the same WidgetTile as on home,
 * in a [SurfaceControlViewHost] whose surface the launcher's SurfaceView shows. It's a real window of this app inside the
 * other launcher's: it animates and its terminal runs. Its surface is under the launcher's window (so the launcher's
 * folders and menus still cover it), which therefore gets the touches: the module sends a copy of each to [Attached.input],
 * and the launcher keeps its own, for a long press that moves the widget.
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
    /** A live tile for the launcher: its surface, and where the module sends the widget's touches. */
    class Attached(
        val surface: SurfaceControlViewHost.SurfacePackage,
        val input: Messenger,
        val transfersTouches: Boolean,
    )

    @RequiresApi(Build.VERSION_CODES.R)
    private class Live(
        val host: SurfaceControlViewHost,
        val owner: OffscreenOwner,
        val file: MutableState<String>,
        val view: View,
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
        /** The module's, in the launcher: starts what the tile opens, see [launchFromLauncher]. */
        launcher: Messenger?,
    ): Attached? {
        val file = fileOf(app, id) ?: return null
        detach(app, id)
        app.runtime.start()
        val engine = app.runtime.widgets
        val displays = app.getSystemService(DisplayManager::class.java)
        val display = displays.getDisplay(displayId) ?: displays.getDisplay(Display.DEFAULT_DISPLAY)
        val context = app.createDisplayContext(display)
        val host = SurfaceControlViewHost(context, display, hostToken)
        val owner = OffscreenOwner()
        val chosen = mutableStateOf(file)
        val view =
            ComposeView(context).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                // Offscreen: the tile mustn't tell home's widgets about this window's insets.
                setContent { CompositionLocalProvider(LocalOffscreen provides true) { LauncherDirection { Tile(engine, chosen.value) } } }
            }
        // SurfaceControlViewHost turns hardware drawing on for its window itself, which a terminal's TextureView needs.
        val transfers = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        val root = if (transfers) TouchesToHost(context, host).apply { addView(view) } else view
        host.setView(root, width.coerceAtLeast(1), height.coerceAtLeast(1))
        if (live.isEmpty()) engine.homeStarted()
        live[id] = Live(host, owner, chosen, view)
        Log.i(TAG, "widget $id shows $file live, ${width}x$height on display ${display.displayId}")
        val surface = host.surfacePackage ?: return null
        // The launcher's touches on the widget, in the tile's own coordinates.
        val input =
            Messenger(
                Handler(Looper.getMainLooper()) { msg ->
                    if (msg.obj !is MotionEvent) Log.w(TAG, "widget $id: not a touch: ${msg.obj}")
                    (msg.obj as? MotionEvent)?.let { event ->
                        // Only to this tile: an older one's messenger may still be in the launcher.
                        if (liveOf(id)?.view === view) {
                            touchedAt = SystemClock.uptimeMillis()
                            touchedFrom = launcher
                            val took = view.dispatchTouchEvent(event)
                            if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                                Log.i(TAG, "widget $id: ${MotionEvent.actionToString(event.actionMasked)} at ${event.x.toInt()},${event.y.toInt()} of ${view.width}x${view.height}, taken $took")
                            }
                        }
                        event.recycle()
                    }
                    true
                },
            )
        return Attached(surface, input, transfers)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private class TouchesToHost(
        context: Context,
        private val host: SurfaceControlViewHost,
    ) : android.widget.FrameLayout(context) {
        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) host.transferTouchGestureToHost()
            return true
        }
    }

    @Volatile private var touchedAt = 0L
    @Volatile private var touchedFrom: Messenger? = null
    private var request = 0

    /**
     * Something a live tile opens (a terminal, an app) right after a touch, while this app is in the background: Android
     * doesn't let a background app start activities, so the module in the launcher, which is in front, starts it from a
     * PendingIntent of ours. True if it went that way; [App.startActivity] starts it itself otherwise.
     */
    fun launchFromLauncher(
        app: Context,
        intent: Intent,
        options: android.os.Bundle?,
    ): Boolean {
        val via = touchedFrom ?: return false
        if (SystemClock.uptimeMillis() - touchedAt > TOUCH_LAUNCH_MS) return false
        val me = ActivityManager.RunningAppProcessInfo().also { ActivityManager.getMyMemoryState(it) }
        if (me.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) return false
        return runCatching {
            val pending =
                PendingIntent.getActivity(
                    app,
                    ++request,
                    Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_ONE_SHOT,
                    options,
                )
            via.send(Message.obtain().apply { obj = pending })
            Log.i(TAG, "opened from a live tile through the launcher: ${intent.component?.shortClassName ?: intent.action}")
        }.isSuccess
    }

    /** How long after a touch on a live tile what it opens is taken to come from that touch. */
    private const val TOUCH_LAUNCH_MS = 3_000L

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
            // The launcher it's in frames its widgets its own way, if at all; the widget's own look shows as it is.
            framed = false,
        )
    }
}
