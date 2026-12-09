package com.yiner.hyperostoolbox

import com.yiner.hyperostoolbox.signal.A11yServices
import com.yiner.hyperostoolbox.signal.IconBlacklist
import com.yiner.hyperostoolbox.signal.SignalLevels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalHelpersTest {
    @Test fun blacklistAddsAndRemovesMobileOnly() {
        assertEquals("rotate,ime,mobile", IconBlacklist.withMobile("rotate,ime"))
        assertEquals("rotate,ime,mobile", IconBlacklist.withMobile("rotate,ime,mobile"))
        assertEquals("mobile", IconBlacklist.withMobile(null))
        assertEquals("rotate,ime", IconBlacklist.withoutMobile("rotate,mobile,ime"))
        assertTrue(IconBlacklist.hidesMobile(" rotate , mobile"))
        assertFalse(IconBlacklist.hidesMobile("rotate,ime,mobile_hd"))
    }

    @Test fun blacklistHideOnlyTokens() {
        assertEquals("rotate,ime,mobile", IconBlacklist.withTokens("rotate,ime", listOf("mobile")))
        assertEquals("rotate,ime,mobile,wifi", IconBlacklist.withTokens("rotate,ime", listOf("mobile", "wifi")))
        assertEquals("wifi,mobile", IconBlacklist.withTokens("wifi", listOf("mobile", "wifi")))
        assertEquals("mobile", IconBlacklist.withTokens(null, listOf("mobile")))
    }

    @Test fun a11yAppendsWithoutClobbering() {
        val ours = "com.yiner.hyperostoolbox/com.yiner.hyperostoolbox.signal.StackedSignalService"
        val short = "com.yiner.hyperostoolbox/.signal.StackedSignalService"
        val orig = "li.songe.gkd/com.google.android.accessibility.selecttospeak.SelectToSpeakServicePrivileged"
        val added = A11yServices.add(orig, ours, short)
        assertEquals("$orig:$ours", added)
        assertEquals(added, A11yServices.add(added, ours, short))
        assertEquals(orig, A11yServices.remove(added, ours, short))
        assertEquals(orig, A11yServices.remove("$orig:$short", ours, short))
        assertEquals(ours, A11yServices.add(null, ours, short))
    }

    @Test fun prefersMiuiLevel() {
        val desc = "SignalStrength:{mLte=CellSignalStrengthLte: rssi=-61 level=1 miuiLevel = 4,mNr=CellSignalStrengthNr:{ level = 1 miuiLevel = 3 }}"
        assertEquals(4, SignalLevels.level(desc, 1))
        assertEquals(2, SignalLevels.level("no miui", 2))
        assertEquals(4, SignalLevels.level("miuiLevel = 6", 0))
        assertEquals(0, SignalLevels.level("miuiLevel = -1", 3))
    }
}
