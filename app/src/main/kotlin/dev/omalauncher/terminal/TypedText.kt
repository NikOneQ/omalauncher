package dev.omalauncher.terminal

data class TypedText(
    val startCol: Int,
    val startRow: Int,
    val endCol: Int,
    val endRow: Int,
    val text: String,
) {
    val rows get() = endRow - startRow + 1

    val attached get() = ATTACHMENT.containsMatchIn(text)

    private companion object {
        val ATTACHMENT = Regex("""\[(Pasted text|Image|File) #\d+""")
    }
}

class ScreenText(
    val cols: Int,
    val rows: Int,
    val glyph: (col: Int, row: Int) -> String,
    val faint: (col: Int, row: Int) -> Boolean = { _, _ -> false },
) {
    constructor(cells: Cells) : this(
        cells.cols,
        cells.rows,
        { col, row -> cells.index(col, row).let { if (cells.flags[it] and Cells.SPACER != 0) "" else cells.text(it).ifEmpty { " " } } },
        { col, row -> cells.flags[cells.index(col, row)] and Cells.FAINT != 0 },
    )

    fun blank(
        col: Int,
        row: Int,
    ) = glyph(col, row).isBlank()
}

fun typedText(
    screen: ScreenText,
    cursorCol: Int,
    cursorRow: Int,
): TypedText? {
    if (cursorRow !in 0 until screen.rows || cursorCol !in 0 until screen.cols) return null
    val top = (cursorRow - 1 downTo 0).firstOrNull(screen::isRule)
    val bottom = (cursorRow + 1 until screen.rows).firstOrNull(screen::isRule)
    return if (top != null && bottom != null) screen.boxed(top + 1, bottom - 1) else screen.shell(cursorRow)
}

private const val RULES = "─━═╌╍┄┅┈┉▔▁╭╮╰╯┌┐└┘"
private const val SIDES = "│┃║▌▐"
private const val AGENT_SIGNS = ">❯›»!#$"
private const val SHELL_SIGNS = "$#%❯➜λ»>"

private const val WRAP_SLACK = 3

private fun ScreenText.isRule(row: Int): Boolean {
    var drawn = 0
    var rules = 0
    for (col in 0 until cols) {
        if (blank(col, row)) continue
        drawn++
        if (glyph(col, row).first() in RULES) rules++
    }
    return rules >= cols / 2 && rules * 10 >= drawn * 6
}

private fun ScreenText.boxed(
    first: Int,
    last: Int,
): TypedText? {
    val framed = !blank(0, first) && glyph(0, first).first() in SIDES
    val right = if (framed) cols - 2 else cols - 1
    var left = if (framed) 1 else 0
    while (left < right && blank(left, first)) left++
    if (!blank(left, first) && glyph(left, first).first() in AGENT_SIGNS && blank(left + 1, first)) left += 2
    return collect(first, last, left, right, indented = true)
}

private fun ScreenText.shell(cursorRow: Int): TypedText? {
    var first = cursorRow
    while (first > 0 && !blank(cols - 1, first - 1)) first--
    var last = cursorRow
    while (last < rows - 1 && !blank(cols - 1, last)) last++
    val sign = (0 until cols - 1).firstOrNull { !blank(it, first) && glyph(it, first).first() in SHELL_SIGNS && blank(it + 1, first) } ?: return null
    return collect(first, last, sign + 2, cols - 1, indented = false)
}

private fun ScreenText.collect(
    first: Int,
    last: Int,
    left: Int,
    right: Int,
    indented: Boolean,
): TypedText? {
    fun start(row: Int) = if (indented || row == first) left else 0

    fun end(row: Int): Int {
        var col = right
        while (col >= start(row) && (blank(col, row) || faint(col, row))) col--
        return col
    }
    val ends = (first..last).map(::end)
    val lastTyped = ends.indices.lastOrNull { ends[it] >= start(first + it) } ?: return null
    val lines = (0..lastTyped).map { i -> (start(first + i)..ends[i]).joinToString("") { col -> glyph(col, first + i) } }
    val room = right - left + 1
    val text =
        buildString {
            lines.forEachIndexed { i, line ->
                append(line)
                val next = lines.getOrNull(i + 1) ?: return@forEachIndexed
                append(if (indented) joint(line, next, room) else "")
            }
        }
    return TypedText(left, first, ends[lastTyped], first + lastTyped, text)
}

private fun joint(
    line: String,
    next: String,
    room: Int,
): String {
    val word = next.substringBefore(' ')
    return when {
        line.isEmpty() || word.isEmpty() -> "\n"
        line.length >= room - 1 && ' ' !in line -> ""
        line.length + 1 + word.length > room - WRAP_SLACK -> " "
        else -> "\n"
    }
}
