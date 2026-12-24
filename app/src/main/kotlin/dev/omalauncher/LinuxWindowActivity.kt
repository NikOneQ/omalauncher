package dev.omalauncher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import dev.omalauncher.graphics.drawWallpaper
import dev.omalauncher.theme.LauncherStyle
import dev.omalauncher.theme.Palette
import dev.omalauncher.theme.Style
import dev.omalauncher.theme.WallpaperPlace
import dev.omalauncher.ui.ExtraKeys
import dev.omalauncher.ui.GlassBackdrop
import dev.omalauncher.ui.GlassBackdropHost
import dev.omalauncher.ui.ImagePicker
import dev.omalauncher.ui.KeyboardSink
import dev.omalauncher.ui.LeftToRight
import dev.omalauncher.ui.LocalGlassBackdrop
import dev.omalauncher.ui.Mark
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.WidgetAsks
import dev.omalauncher.ui.linuxWindowInput
import dev.omalauncher.theme.liquidGlassSupported
import dev.omalauncher.ui.pickedGlass
import dev.omalauncher.ui.pressedCorner
import dev.omalauncher.ui.rememberGlassBackdrop
import dev.omalauncher.ui.springPress
import dev.omalauncher.ui.terminal.AsciiArt
import dev.omalauncher.ui.terminal.LaunchSplash
import dev.omalauncher.ui.terminal.Message
import dev.omalauncher.ui.terminal.MessageBar
import dev.omalauncher.ui.terminal.NativeTerminalView
import dev.omalauncher.ui.terminal.TerminalColors
import dev.omalauncher.ui.terminal.TerminalWindows
import dev.omalauncher.ui.terminal.TerminalZoom
import dev.omalauncher.wayland.WindowRenderer
import dev.omalauncher.wayland.XdgToplevel
import dev.omalauncher.widgets.render.FrostCache
import kotlinx.coroutines.flow.first

class LinuxWindowActivity : InstantActivity() {
    private var window: XdgToplevel? = null
    private val imagePicker = ImagePicker(this) { runtime }
    private val asks = WidgetAsks(this)

    private var terminal: TerminalWindows.Window? = null
    private var terminalView: NativeTerminalView? = null

    private var facesLoaded = false
    private val closeWhenEnded = { closeInstantly() }

    override fun create(savedInstanceState: Bundle?) {
        openOverPrevious { runtime.linuxWindowShown.tryEmit(Unit) }
        if (intent.data?.host == TerminalWindows.HOST) return createTerminal()
        val window = runtime.wm.windowByHandle(intent.data?.lastPathSegment)
        if (window == null) {
            finishAndRemoveTask()
            return
        }
        this.window = window
        setInstantContent {
            LeftToRight { AppWindow(runtime, window) }
            BackHandler { backInstantly() }
            LaunchedEffect(window) {
                snapshotFlow { window in runtime.wm.appWindows }.first { !it }
                closeInstantly()
            }
            val label = runtime.displayName(window.appId, window.title)
            val appIcon = runtime.iconNamed(runtime.agentOf(window.appId, label)?.name ?: label)
            val task = runtime.taskLabel(window.appId, label)
            LaunchedEffect(task, appIcon, Palette.accent) { describeTask(task, appIcon?.asAndroidBitmap()) }
        }
    }

    private fun createTerminal() {
        val terminal = runtime.terminalWindows[intent.data?.lastPathSegment]
        if (terminal == null) {
            finishAndRemoveTask()
            return
        }
        this.terminal = terminal
        terminal.onEnd = closeWhenEnded
        val font = runtime.terminalFont
        setInstantContent {
            LeftToRight { TerminalWindow(terminal) }
            BackHandler { backInstantly() }
            val theme = runtime.themes.current
            LaunchedEffect(theme) { terminalView?.colors = TerminalColors.from(theme?.colors.orEmpty()) }
            LaunchedEffect(font.size) {
                terminalView?.let {
                    it.emPx = font.emPx(terminal.ownSize ?: font.size)
                    it.padPx = font.padPx
                }
            }
            LaunchedEffect(font.family) {
                val faces = runtime.terminalWindows.faces(font.family)
                terminalView?.let {
                    it.faces = faces
                    facesLoaded = true
                    startTerminal(it)
                }
            }
            val appIcon = runtime.iconNamed(terminal.agent?.name ?: terminal.name)
            LaunchedEffect(appIcon, Palette.accent) { describeTask(terminal.name, appIcon?.asAndroidBitmap()) }
        }
    }

    @Composable
    private fun TerminalWindow(terminal: TerminalWindows.Window) {
        var sink by remember { mutableStateOf<KeyboardSink?>(null) }
        val agent = terminal.agent != null
        val zooms = remember { TerminalZoom(this) }
        val screen by rememberUpdatedState(LocalConfiguration.current.smallestScreenWidthDp)
        LaunchedEffect(screen) { terminalView?.zoom = zooms[screen] }
        val opacity = LauncherStyle.style[Style.TERMINAL_OPACITY].toFloat()
        LaunchedEffect(opacity) { terminalView?.opacity = opacity }
        val message = remember { message.also { it.open = LauncherStyle.style[Style.MESSAGE_BUTTON] && zooms.messageOpen(agent) } }
        val focusManager = LocalFocusManager.current
        LaunchedEffect(message.focused) {
            if (message.focused) sink?.handOver()
            takeKeyboard()
        }

        fun openMessage() {
            message.take(terminalView?.takeTyped(agent))
            message.openToWrite()
            zooms.keepMessageOpen(agent, true)
        }

        fun writeInTerminal() {
            val keys = sink ?: return
            if (message.focused) {
                focusManager.clearFocus()
                message.left()
            } else if (keys.wanted && keys.showing) {
                return
            }
            keys.show()
        }

        fun closeMessage() {
            val writing = message.focused
            focusManager.clearFocus()
            message.close()
            zooms.keepMessageOpen(agent, false)
            if (writing) sink?.show()
        }
        val splash =
            remember {
                if (terminal.session != null) return@remember null
                val picked = LauncherStyle.style[Style.TERMINAL_SPLASH]
                AsciiArt.ALL.filter { it.name in picked }.randomOrNull()
            }
        var ready by remember { mutableStateOf(false) }
        var typed by remember { mutableStateOf(false) }
        val density = LocalDensity.current
        val own = sink?.wanted == true || message.focused
        val keyboard = ownKeyboardHeight(own)
        val glass = rememberGlassBackdrop().takeIf { LauncherStyle.style[Style.TILE_LIQUID] && liquidGlassSupported }
        Box(Modifier.fillMaxSize().background(Palette.background)) {
            if (opacity < 1f) TerminalBackdrop(runtime)
        }
        Box(Modifier.fillMaxSize().systemBarsPadding()) {
            AndroidView(factory = { KeyboardSink(it, runtime.keyboard).also { v -> sink = v } }, modifier = Modifier.size(1.dp))
            Column(Modifier.fillMaxSize().padding(bottom = with(density) { keyboard.toDp() })) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    MaybeGlass(glass) {
                    AndroidView(
                        factory = { context ->
                            NativeTerminalView(context).also { v ->
                                terminalView = v
                                v.zoom = zooms[screen]
                                v.onZoomed = { zooms[screen] = it }
                                v.opacity = opacity
                                val font = runtime.terminalFont
                                v.emPx = font.emPx(terminal.ownSize ?: font.size)
                                v.padPx = font.padPx
                                v.colors = TerminalColors.from(runtime.themes.current?.colors.orEmpty())
                                v.tapWrites = agent
                                v.onTap = { writeInTerminal() }
                                v.onFirstContent = { ready = true }
                                v.onInput = { typed = true }
                                v.onGrid = { _, _, _, _ -> startTerminal(v) }
                                terminal.session?.let { v.session = it }
                                if (hasWindowFocus()) takeKeyboard()
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    }
                    if (splash != null) LaunchSplash(terminal.name, ready, typed, splash, Modifier.background(Palette.background))
                    if (!message.open) {
                        CompositionLocalProvider(LocalGlassBackdrop provides glass) {
                            Column(Modifier.align(Alignment.BottomEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (LauncherStyle.style[Style.MESSAGE_BUTTON]) CornerButton("✎", "edit", stringResource(R.string.terminal_message)) { openMessage() }
                                if (LauncherStyle.style[Style.KEYBOARD_BUTTON]) CornerButton("⌨", "keyboard", stringResource(R.string.style_keyboard_button)) { sink?.toggle() }
                            }
                        }
                    }
                }
                Box(Modifier.ridesKeyboard(own, keyboard)) {
                    val view = terminalView
                    if (message.open && view != null) {
                        MessageBar(message, view, inTerminal = sink?.wanted == true, onImages = runtime.keyboard::pickImages, onClose = { closeMessage() })
                    } else if (keyboard > 0) {
                        ExtraKeys(runtime, Modifier.background(Palette.background))
                    }
                }
            }
        }
    }

    private val message by lazy { Message(this) }

    /** Claude Code doesn't draw its first frame again whole after a resize. */
    private fun startTerminal(v: NativeTerminalView) {
        val terminal = terminal ?: return
        if (terminal.session != null || !facesLoaded || v.columns == 0) return
        v.session =
            runCatching { runtime.terminalWindows.start(terminal, v.columns, v.rows, v.cellWidth, v.cellHeight) }.getOrElse {
                Log.w(TAG, "can't start the terminal", it)
                runtime.terminalWindows.close(terminal)
                closeInstantly()
                return
            }
    }

    private fun takeKeyboard() {
        val v = terminalView ?: return
        runtime.keyboard.target = if (message.focused) message else v
        v.keyboardFocus = true
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        val v = terminalView ?: return
        if (hasFocus) {
            takeKeyboard()
        } else {
            if (runtime.keyboard.target === v || runtime.keyboard.target === message) runtime.keyboard.target = null
            v.keyboardFocus = false
        }
    }

    override fun onStart() {
        super.onStart()
        runtime.screenStarted()
    }

    override fun onResume() {
        super.onResume()
        window?.let(runtime.wm::focus)
        if (terminal != null) takeKeyboard()
        runtime.keyboard.imagePicker = imagePicker
        asks.resumed(runtime)
    }

    override fun onStop() {
        super.onStop()
        runtime.screenStopped()
    }

    override fun onDestroy() {
        super.onDestroy()
        terminal?.let { t ->
            if (runtime.keyboard.target === terminalView || runtime.keyboard.target === message) runtime.keyboard.target = null
            if (t.onEnd === closeWhenEnded) t.onEnd = null
            if (isFinishing) runtime.terminalWindows.close(t)
        }
        val w = window ?: return
        if (isFinishing && w in runtime.wm.appWindows) runtime.wm.close(w)
    }

    // Lint flags super.dispatchKeyEvent: ComponentActivity marks its override @RestrictTo, but Activity's is public API.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_ESCAPE && event.isMetaPressed && event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) backInstantly()
            return true
        }
        if (terminal != null) {
            if (event.keyCode == KeyEvent.KEYCODE_W && event.isMetaPressed && event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) closeInstantly()
                return true
            }
            if (runtime.keyboard.target === terminalView && runtime.keyboard.handle(event)) return true
            return super.dispatchKeyEvent(event)
        }
        if (runtime.keyboard.handle(event)) return true
        return super.dispatchKeyEvent(event)
    }

    /** Android sends the lift of keys held as the window goes, like Super, elsewhere. */
    override fun onPause() {
        super.onPause()
        runtime.keyboard.releaseHeld()
        if (runtime.keyboard.imagePicker === imagePicker) runtime.keyboard.imagePicker = null
        asks.paused(runtime)
    }

    private companion object {
        const val TAG = "linux-window"
    }
}

/** Android gives a window opened over a shown keyboard that keyboard's insets until it has hidden it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ownKeyboardHeight(own: Boolean): Int {
    val density = LocalDensity.current
    val height = WindowInsets.imeAnimationTarget.getBottom(density) - WindowInsets.navigationBars.getBottom(density)
    return if (own) height.coerceAtLeast(0) else 0
}

/** Android moves the keyboard over many frames: what sits on it is laid out once, where it ends, and drawn where the keyboard is now. */
@Composable
private fun Modifier.ridesKeyboard(
    own: Boolean,
    height: Int,
): Modifier {
    val ime = WindowInsets.ime
    val bars = WindowInsets.navigationBars
    return offset { IntOffset(0, if (own) height - (ime.getBottom(this) - bars.getBottom(this)).coerceAtLeast(0) else 0) }
}

@Composable
private fun MaybeGlass(
    glass: GlassBackdrop?,
    content: @Composable () -> Unit,
) = if (glass == null) content() else GlassBackdropHost(glass) { content() }

@Composable
private fun TerminalBackdrop(runtime: Runtime) {
    val context = LocalContext.current
    val file = runtime.themes.imageOn(WallpaperPlace.Home) ?: return
    val radius = FrostCache.radius(Style.TILE_FROST_DP, LocalDensity.current.density)
    val image by produceState<ImageBitmap?>(null, file, radius) { value = FrostCache.get(file, radius, context) }
    ComposeCanvas(Modifier.fillMaxSize()) { image?.let { drawWallpaper(it, 0.5f) } }
}

/** Recents shows the manifest label, but it does use the task icon. */
internal fun taskIcon(
    name: String,
    background: Int,
    accent: Int,
): Bitmap {
    val size = 192
    val bmp = createBitmap(size, size)
    val canvas = Canvas(bmp)
    canvas.drawColor(background)
    val words = name.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }
    val initials =
        when {
            words.size >= 2 -> "${words[0][0]}${words[1][0]}".uppercase()
            words.isNotEmpty() -> words[0].take(2).replaceFirstChar(Char::uppercase)
            else -> "◆"
        }
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = size * 0.42f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    val y = size / 2f - (paint.descent() + paint.ascent()) / 2
    canvas.drawText(initials, size / 2f, y, paint)
    return bmp
}

@Composable
private fun AppWindow(
    runtime: Runtime,
    window: XdgToplevel,
) {
    var sink by remember { mutableStateOf<KeyboardSink?>(null) }
    var surfaceView by remember { mutableStateOf<WindowSurfaceView?>(null) }
    val background = Palette.background.toArgb()
    val density = LocalDensity.current
    val keyboard = ownKeyboardHeight(sink?.wanted == true)
    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.background)
            .systemBarsPadding(),
    ) {
        AndroidView(
            factory = { KeyboardSink(it, runtime.keyboard).also { v -> sink = v } },
            modifier = Modifier.size(1.dp),
        )
        // A SurfaceView that changes size shows its last frame stretched until the next one.
        AndroidView(
            factory = { context -> WindowSurfaceView(context, runtime, window).also { surfaceView = it } },
            update = { it.background = background },
            modifier = Modifier.fillMaxSize(),
        )
        val keyboardHeight = with(density) { keyboard.toDp() }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(keyboardHeight).background(Palette.background))
        Column(Modifier.fillMaxSize().padding(bottom = keyboardHeight)) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { surfaceView?.visibleHeight = it.height },
            ) {
                // Over the SurfaceView, which Compose's pointer input doesn't reach.
                Box(Modifier.fillMaxSize().linuxWindowInput(runtime.wm, window) { sink?.takeUnless { it.showing }?.show() })
                if (LauncherStyle.style[Style.KEYBOARD_BUTTON]) {
                    CornerButton("⌨", "keyboard", stringResource(R.string.style_keyboard_button), Modifier.align(Alignment.BottomEnd).padding(12.dp)) { sink?.toggle() }
                }
            }
            // Only over a docked keyboard: a hardware keyboard's toolbar takes no height.
            if (keyboard > 0) ExtraKeys(runtime, Modifier.background(Palette.background))
        }
    }
}

/** Android gives a focused button the key that comes before the window has the keyboard, like the Enter that opened it. */
@Composable
private fun CornerButton(
    glyph: String,
    pixel: String,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val glass = LocalGlassBackdrop.current != null
    Box(
        modifier
            .springPress(source, 1.22f)
            .size(40.dp)
            .then(if (glass) Modifier.pickedGlass(pressedCorner(source, rest = 20f, heightDp = 40f)) else Modifier.background(Palette.overlay, CircleShape))
            .focusProperties { canFocus = false }
            .clickable(source, null, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Mark(glyph, pixel, if (glass && LauncherStyle.materialTiles) Palette.tileForeground else Palette.foreground)
    }
}

private class WindowSurfaceView(
    context: Context,
    private val runtime: Runtime,
    private val window: XdgToplevel,
) : SurfaceView(context),
    SurfaceHolder.Callback {
    private val renderer = WindowRenderer(runtime.server, window, display = ::getDisplay)

    var background by renderer::background

    private var surfaceWidth = 0
    private var surfaceHeight = 0

    var visibleHeight = 0
        set(value) {
            if (value == field) return
            field = value
            layoutWindow()
        }

    private fun layoutWindow() {
        if (surfaceWidth == 0) return
        val h = if (visibleHeight in 1..surfaceHeight) visibleHeight else surfaceHeight
        renderer.visibleHeight = h
        runtime.wm.applyAppLayout(window, surfaceWidth, h)
    }

    init {
        holder.addCallback(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        window.renderer = renderer
    }

    override fun onDetachedFromWindow() {
        if (window.renderer === renderer) window.renderer = null
        renderer.release()
        super.onDetachedFromWindow()
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit

    override fun surfaceChanged(
        holder: SurfaceHolder,
        format: Int,
        width: Int,
        height: Int,
    ) {
        surfaceWidth = width
        surfaceHeight = height
        renderer.attach(holder.surface, width, height)
        layoutWindow()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) = renderer.detach()
}
