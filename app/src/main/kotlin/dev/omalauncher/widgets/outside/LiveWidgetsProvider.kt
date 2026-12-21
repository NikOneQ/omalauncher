package dev.omalauncher.widgets.outside

import android.appwidget.AppWidgetManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import dev.omalauncher.App
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Where Omalauncher+'s Vector module, inside another launcher, gets a widget's live tile ([OutsideWidgets.attach]):
 * [ATTACH] with the Android widget's id, its size, the launcher's SurfaceView's host token and display, answered with a
 * SurfacePackage and a Messenger for the widget's touches; [RESIZE] and [DETACH] after. Only ids of this app's own Android widgets get an answer.
 */
class LiveWidgetsProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(
        method: String,
        arg: String?,
        extras: Bundle?,
    ): Bundle? {
        // SurfaceControlViewHost is Android 11's.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val app = context?.applicationContext as? App ?: return null
        val e = extras ?: return null
        val id = e.getInt(ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (!OutsideWidgets.isOurs(app, id)) return null
        val width = e.getInt(WIDTH)
        val height = e.getInt(HEIGHT)
        return onMain {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@onMain null
            when (method) {
                ATTACH -> {
                    val token: IBinder? = e.getBinder(HOST_TOKEN)
                    // The typed getParcelable is Android 13's.
                    @Suppress("DEPRECATION")
                    val launcher: android.os.Messenger? = e.getParcelable(LAUNCHER)
                    OutsideWidgets.attach(app, id, width, height, token, e.getInt(DISPLAY), launcher)?.let {
                        Bundle().apply {
                            putParcelable(PACKAGE, it.surface)
                            putParcelable(INPUT, it.input)
                            putBoolean(TRANSFERS_TOUCHES, it.transfersTouches)
                        }
                    }
                }
                RESIZE -> Bundle().also { OutsideWidgets.resize(id, width, height) }
                DETACH -> Bundle().also { OutsideWidgets.detach(app, id) }
                else -> null
            }
        }
    }

    /** Views are made and changed on the main thread; a binder call waits for it a few seconds at most. */
    private fun onMain(block: () -> Bundle?): Bundle? {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        var result: Bundle? = null
        val done = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            try {
                result = block()
            } catch (t: Throwable) {
                Log.w("OutsideWidgets", "live tile request failed", t)
            } finally {
                done.countDown()
            }
        }
        done.await(5, TimeUnit.SECONDS)
        return result
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0

    companion object {
        const val ATTACH = "attach"
        const val TRANSFERS_TOUCHES = "transfersTouches"
        const val RESIZE = "resize"
        const val DETACH = "detach"
        const val ID = "id"
        const val WIDTH = "width"
        const val HEIGHT = "height"
        const val HOST_TOKEN = "hostToken"
        const val DISPLAY = "displayId"
        const val PACKAGE = "package"
        const val INPUT = "input"
        const val LAUNCHER = "launcher"
    }
}
