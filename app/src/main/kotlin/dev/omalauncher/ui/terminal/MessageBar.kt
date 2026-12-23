package dev.omalauncher.ui.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.omalauncher.R
import dev.omalauncher.terminal.Vt
import dev.omalauncher.terminal.VtKey
import dev.omalauncher.theme.LauncherStyle
import dev.omalauncher.theme.Palette
import dev.omalauncher.ui.Glyph
import dev.omalauncher.ui.KeyTarget
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.Symbol
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.springPress

@Stable
class Message(
    private val context: Context,
) : KeyTarget {
    var open by mutableStateOf(false)

    private var toWrite = false

    fun openToWrite() {
        toWrite = true
        open = true
    }

    fun close() {
        open = false
        focused = false
    }

    fun focus() = focus.requestFocus()

    fun left() {
        focused = false
        field = field.copy(selection = TextRange(field.text.length))
    }

    internal fun shown() {
        if (toWrite) focus()
        toWrite = false
    }

    override fun key(
        code: Int,
        pressed: Boolean,
    ) = Unit

    override fun typeCodePoint(cp: Int) = insert(String(Character.toChars(cp)))

    override fun paste(text: String) = insert(text)

    var focused by mutableStateOf(false)
        internal set

    internal val focus = FocusRequester()

    internal var field by mutableStateOf(TextFieldValue())

    fun take(typed: String?) {
        if (typed.isNullOrBlank()) return
        val text = listOf(field.text.trimEnd(), typed).filter { it.isNotEmpty() }.joinToString("\n")
        field = TextFieldValue(text, TextRange(text.length))
    }

    internal fun send(terminal: NativeTerminalView) {
        val text = field.text.trimEnd()
        if (text.isBlank()) return terminal.press(VtKey.ENTER)
        terminal.submit(text)
        field = TextFieldValue()
    }

    internal fun selectAll(
        terminal: NativeTerminalView,
        inTerminal: Boolean,
    ) {
        if (inTerminal || field.text.isEmpty()) {
            if (!terminal.selectTyped()) terminal.selectScreen()
            return
        }
        focus()
        field = field.copy(selection = TextRange(0, field.text.length))
    }

    internal fun copy(terminal: NativeTerminalView) {
        val picked = field.text.substring(field.selection.min, field.selection.max)
        when {
            picked.isNotEmpty() -> clipboard()?.setPrimaryClip(ClipData.newPlainText(null, picked))
            terminal.selecting -> terminal.copyAndClear()
            field.text.isNotEmpty() -> clipboard()?.setPrimaryClip(ClipData.newPlainText(null, field.text))
        }
    }

    internal fun paste() {
        val clip = clipboard()?.primaryClip ?: return
        insert((0 until clip.itemCount).joinToString("") { clip.getItemAt(it).coerceToText(context) })
    }

    private fun insert(text: String) {
        val from = field.selection.min
        field = TextFieldValue(field.text.replaceRange(from, field.selection.max, text), TextRange(from + text.length))
    }

    private fun clipboard() = context.getSystemService(ClipboardManager::class.java)
}

@Composable
internal fun MessageBar(
    message: Message,
    terminal: NativeTerminalView,
    modifier: Modifier = Modifier,
    inTerminal: Boolean = false,
    onImages: () -> Unit,
    onClose: () -> Unit,
) {
    LaunchedEffect(message) { message.shown() }
    Column(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
        Tools(message, terminal, inTerminal, onImages)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            RoundKey(stringResource(R.string.home_news_close), Palette.foreground.copy(alpha = FACE), onClose) { Symbol(Glyph.ChevronDown, Palette.foreground, fontSize = TextSize.Title) }
            Field(message, terminal, Modifier.weight(1f))
            RoundKey(stringResource(R.string.terminal_send), Palette.accent, { message.send(terminal) }) {
                BasicText(if (message.field.text.isBlank()) "⏎" else "↑", style = Mono.copy(color = Palette.background, fontSize = TextSize.Title))
            }
        }
    }
}

@Composable
private fun Field(
    message: Message,
    terminal: NativeTerminalView,
    modifier: Modifier,
) {
    val shape = LauncherStyle.shape(20.dp)
    val label = stringResource(R.string.terminal_message)
    BasicTextField(
        message.field,
        { message.field = it },
        modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(Palette.foreground.copy(alpha = FACE), shape)
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .focusRequester(message.focus)
            .onFocusChanged { message.focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                val typedOnKeys = event.nativeKeyEvent.device?.isVirtual == false
                if (event.key != Key.Enter || event.isShiftPressed || !typedOnKeys) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) message.send(terminal)
                true
            }.semantics { contentDescription = label },
        textStyle = Mono.copy(fontSize = TextSize.Large),
        cursorBrush = SolidColor(Palette.accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = true),
        maxLines = 6,
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (message.field.text.isEmpty()) BasicText(label, style = Mono.copy(color = Palette.muted, fontSize = TextSize.Large), maxLines = 1)
                inner()
            }
        },
    )
}

@Composable
private fun Tools(
    message: Message,
    terminal: NativeTerminalView,
    inTerminal: Boolean,
    onImages: () -> Unit,
) {
    val editing =
        listOf(
            ToolKey(stringResource(android.R.string.selectAll).lowercase()) { message.selectAll(terminal, inTerminal) },
            ToolKey(stringResource(R.string.terminal_select_screen)) { terminal.selectScreen() },
            ToolKey(stringResource(android.R.string.copy).lowercase()) { message.copy(terminal) },
            ToolKey(stringResource(android.R.string.paste).lowercase()) { if (inTerminal) terminal.pasteClipboard() else message.paste() },
            ToolKey(stringResource(R.string.terminal_photo), onClick = onImages),
        )
    val keys =
        listOf(
            ToolKey("A−", stringResource(R.string.terminal_smaller)) { terminal.zoomBy(-1) },
            ToolKey("A+", stringResource(R.string.terminal_larger)) { terminal.zoomBy(1) },
            ToolKey("1:1", stringResource(R.string.terminal_text_reset)) { terminal.zoomBy(0) },
            ToolKey("esc") { terminal.press(VtKey.ESCAPE) },
            ToolKey("tab") { terminal.press(VtKey.TAB) },
            ToolKey("⇧tab") { terminal.press(VtKey.TAB, Vt.SHIFT) },
            ToolKey("^c") { terminal.press(VtKey.C, Vt.CTRL) },
            ToolKey("↑") { terminal.press(VtKey.ARROW_UP) },
            ToolKey("↓") { terminal.press(VtKey.ARROW_DOWN) },
        )
    val screen = LocalConfiguration.current
    val phoneOnItsSide = screen.screenWidthDp >= 720 && screen.screenHeightDp < 500
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in if (phoneOnItsSide) listOf(editing + keys) else listOf(editing, keys)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (key in row) Tool(key, Modifier.weight(key.label.length.coerceAtLeast(3) + 2f))
            }
        }
    }
}

private class ToolKey(
    val label: String,
    val description: String = label,
    val onClick: () -> Unit,
)

@Composable
private fun Tool(
    key: ToolKey,
    modifier: Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val view = LocalView.current
    val shape = LauncherStyle.shape(17.dp)
    Box(
        modifier
            .springPress(source, 1.05f)
            .heightIn(min = 34.dp)
            .clip(shape)
            .background(Palette.foreground.copy(alpha = FACE), shape)
            .focusProperties { canFocus = false }
            .clickable(source, null) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                key.onClick()
            }.semantics { contentDescription = key.description }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            key.label,
            style = Mono.copy(color = Palette.foreground),
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = TextSize.Body * 0.5f, maxFontSize = TextSize.Body, stepSize = 0.5.sp),
        )
    }
}

@Composable
private fun RoundKey(
    description: String,
    face: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val shape = LauncherStyle.shape(20.dp)
    Box(
        Modifier
            .springPress(source)
            .size(40.dp)
            .clip(shape)
            .background(face, shape)
            .focusProperties { canFocus = false }
            .clickable(source, null, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

private const val FACE = 0.12f
