package dev.omalauncher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialGlassTest {
    @Test fun theEdgeIsTheOriginalsAtTheHeightsItWasTunedFor() {
        for ((height, bevel, extrusion) in listOf(Triple(32f, 6f, 2.5f), Triple(40f, 8f, 3f), Triple(56f, 12f, 4f), Triple(96f, 20f, 6f))) {
            assertEquals(bevel, MaterialGlass.bevel(height), 0.001f)
            assertEquals(extrusion, MaterialGlass.extrusion(height), 0.001f)
        }
    }

    @Test fun theEdgeGrowsWithThePiece() {
        assertEquals(6f, MaterialGlass.bevel(10f), 0.001f)
        assertEquals(40f, MaterialGlass.bevel(196f), 0.01f)
        val heights = (20..300 step 4).map { MaterialGlass.bevel(it.toFloat()) }
        assertEquals(heights.sorted(), heights)
    }

    @Test fun aSmallPieceNeedsMoreOfWhatIsAroundIt() {
        assertTrue(MaterialGlass.reach(40f, 1f) > MaterialGlass.reach(400f, 1f))
    }
}
