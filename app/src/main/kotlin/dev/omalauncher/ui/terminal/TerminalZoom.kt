package dev.omalauncher.ui.terminal

import android.content.Context
import androidx.core.content.edit

class TerminalZoom(
    context: Context,
) {
    private val prefs = context.getSharedPreferences("terminal", Context.MODE_PRIVATE)

    operator fun get(screenWidthDp: Int) = prefs.getFloat(key(screenWidthDp), 1f)

    operator fun set(
        screenWidthDp: Int,
        zoom: Float,
    ) = prefs.edit { if (zoom == 1f) remove(key(screenWidthDp)) else putFloat(key(screenWidthDp), zoom) }

    fun messageOpen(agent: Boolean) = prefs.getBoolean(message(agent), agent)

    fun keepMessageOpen(
        agent: Boolean,
        open: Boolean,
    ) = prefs.edit { putBoolean(message(agent), open) }

    private fun message(agent: Boolean) = if (agent) "message-agent" else "message-shell"

    private fun key(screenWidthDp: Int) = "zoom-$screenWidthDp"
}
