package dev.omalauncher

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class WindowTasksTest {
    @Test fun anOpenWindowComesBackInsteadOfOpeningTwice() {
        val activities = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml")).getElementsByTagName("activity")
        val window = (0 until activities.length).map { activities.item(it) as Element }.single { it.getAttribute("android:name") == ".LinuxWindowActivity" }
        assertEquals(MESSAGE, "intoExisting", window.getAttribute("android:documentLaunchMode"))
    }

    private companion object {
        const val MESSAGE =
            "With \"always\" Android adds FLAG_ACTIVITY_MULTIPLE_TASK to every start, so Runtime.openWindowTask(newTask = false) " +
                "gives a running session a second Recents card, and closing either card ends the session."
    }
}
