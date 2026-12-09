package com.yiner.hyperostoolbox

import com.yiner.hyperostoolbox.signal.StatusBarIconBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatusBarIconBandTest {
    private fun image(w: Int, h: Int, top: Int, bottom: Int): IntArray {
        val bg = 0xFF0B4A91.toInt()
        val fg = 0xFFE6EEF8.toInt()
        return IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if (y in top..bottom && x % 12 < 8) fg else bg
        }
    }

    @Test fun findsBand() {
        val b = StatusBarIconBand.detect(image(160, 169, 68, 114), 160, 169, 25, 100)!!
        assertEquals(68, b.top)
        assertEquals(114, b.bottom)
        assertEquals(91.5f, b.center, 0.01f)
        val b2 = StatusBarIconBand.detect(image(160, 169, 64, 110), 160, 169, 25, 100)!!
        assertEquals(87.5f, b2.center, 0.01f)
    }

    @Test fun rejectsEmptyOrHuge() {
        assertNull(StatusBarIconBand.detect(image(160, 169, 5, 5).also { }, 160, 169, 25, 100))
        assertNull(StatusBarIconBand.detect(image(160, 169, 0, 168), 160, 169, 25, 100))
    }
}
