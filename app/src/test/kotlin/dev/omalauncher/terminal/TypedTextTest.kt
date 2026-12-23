package dev.omalauncher.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TypedTextTest {
    private fun screen(
        text: String,
        cols: Int = 40,
        faint: (Int, Int) -> Boolean = { _, _ -> false },
    ): ScreenText {
        val rows = text.trimIndent().lines().map { it.padEnd(cols) }
        return ScreenText(cols, rows.size, { col, row -> rows[row][col].toString() }, faint)
    }

    private val rule = "─".repeat(40)

    @Test
    fun readsTheLineBetweenAnAgentsRules() {
        val typed = typedText(screen("answer\n$rule\n> fix the build\n$rule\n  ? for shortcuts"), 15, 2)!!
        assertEquals("fix the build", typed.text)
        assertEquals(TypedText(2, 2, 14, 2, "fix the build"), typed)
    }

    @Test
    fun joinsWordsTheAgentWrapped() {
        val typed =
            typedText(
                screen(
                    "$rule\n❯ please look at the launcher and tell\n  me what is wrong with the animation\n  thanks\n$rule",
                ),
                8,
                3,
            )!!
        assertEquals("please look at the launcher and tell me what is wrong with the animation thanks", typed.text)
        assertEquals(3, typed.rows)
    }

    @Test
    fun keepsLineBreaksThatWereTyped() {
        val typed = typedText(screen("$rule\n> first\n  second\n\n  fourth\n$rule"), 8, 4)!!
        assertEquals("first\nsecond\n\nfourth", typed.text)
    }

    @Test
    fun keepsAnAddressBrokenAcrossRowsWhole() {
        val address = "https://github.com/" + "a".repeat(40)
        val typed = typedText(screen("$rule\n> ${address.take(38)}\n  ${address.drop(38)}\n$rule"), 5, 2)!!
        assertEquals(address, typed.text)
    }

    @Test
    fun readsInsideABox() {
        val box = "╭" + "─".repeat(38) + "╮\n│ > hello" + " ".repeat(30) + "│\n╰" + "─".repeat(38) + "╯"
        assertEquals("hello", typedText(screen(box), 9, 1)!!.text)
    }

    @Test
    fun aHintInFaintTextIsNotTyped() {
        assertNull(typedText(screen("$rule\n> Try \"fix lint errors\"\n$rule", faint = { col, row -> row == 1 && col >= 2 }), 2, 1))
    }

    @Test
    fun anEmptyPromptHasNothingTyped() {
        assertNull(typedText(screen("$rule\n>\n$rule"), 2, 1))
        assertNull(typedText(screen("root@phone ~ # "), 15, 0))
    }

    @Test
    fun readsAfterAShellsSign() {
        assertEquals("echo 'a > b'", typedText(screen("root@phone ~ # echo 'a > b'"), 27, 0)!!.text)
    }

    @Test
    fun readsACommandWiderThanTheScreen() {
        val command = "tar --exclude=node_modules -czf backup.tar.gz /root/src"
        val line = "~ $ $command"
        assertEquals(command, typedText(screen("${line.take(40)}\n${line.drop(40)}"), 19, 1)!!.text)
    }

    @Test
    fun outputWithoutAPromptIsNotTyped() {
        assertNull(typedText(screen("compiling the launcher\nstill compiling"), 15, 1))
    }

    @Test
    fun knowsAttachmentsFromWords() {
        assertTrue(typedText(screen("$rule\n> look [Image #1] here\n$rule"), 5, 1)!!.attached)
        assertFalse(typedText(screen("$rule\n> look here\n$rule"), 5, 1)!!.attached)
    }
}
