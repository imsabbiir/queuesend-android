package com.personal.queuesend.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordinateMathTest {

    @Test
    fun normalizedPixelRoundTripMatchesPhysicalBounds() {
        val norm = CoordinateMath.toNormalized(540f, 1080)
        assertEquals(0.5f, norm, 0.0001f)
        val px = CoordinateMath.toPixel(norm, 1080)
        assertEquals(540f, px, 0.0001f)
    }

    @Test
    fun clampOverlayOriginKeepsPillInsideSafeBounds() {
        val (x, y) = CoordinateMath.clampOverlayOrigin(
            x = 2000,
            y = -50,
            viewWidth = 300,
            viewHeight = 120,
            screenWidth = 1080,
            screenHeight = 2400,
            topInset = 80,
            bottomInset = 120,
            marginPx = 20
        )
        assertEquals(760, x)
        assertEquals(100, y)
    }

    @Test
    fun detectsImeAndOwnOverlayOcclusion() {
        val ime = IntBox(left = 0, top = 1400, right = 1080, bottom = 2400)
        assertTrue(CoordinateMath.isOccluded(920f, 1850f, ime))
        assertFalse(CoordinateMath.isOccluded(920f, 1200f, ime))
        assertFalse(CoordinateMath.isOccluded(920f, 1850f, null))
    }

    @Test
    fun graphemeCounterPreservesBengaliAndEmojiClusters() {
        assertEquals(2, GraphemeCounter.count("ক\u200Dষ"))
        assertTrue(GraphemeCounter.count("🔥🙏") == 2)
    }
}
