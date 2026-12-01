package com.yiner.hyperostoolbox

import com.yiner.hyperostoolbox.screenshot.ScreenshotMatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotMatcherTest {
    @Test
    fun hyperOsScreenshotFolder() {
        assertTrue(ScreenshotMatcher.isScreenshot("DCIM/Screenshots/", "Screenshot_2026-12-02-01-00-00-123_com.tencent.mm.jpg", null))
    }

    @Test
    fun aospScreenshotFolder() {
        assertTrue(ScreenshotMatcher.isScreenshot("Pictures/Screenshots/", "Screenshot_20261202-010000.png", null))
    }

    @Test
    fun legacyDataPath() {
        assertTrue(ScreenshotMatcher.isScreenshot(null, "x.png", "/storage/emulated/0/DCIM/Screenshots/x.png"))
    }

    @Test
    fun cameraPhotoIsNotScreenshot() {
        assertFalse(ScreenshotMatcher.isScreenshot("DCIM/Camera/", "IMG_20261202_010000.jpg", null))
    }

    @Test
    fun downloadedFileNamedScreenshotIsNot() {
        assertFalse(ScreenshotMatcher.isScreenshot("Download/", "Screenshot_from_friend.png", null))
    }

    @Test
    fun folderNameMustBeWholeSegment() {
        assertFalse(ScreenshotMatcher.isScreenshot("Pictures/MyScreenshotsBackup/", "a.png", null))
    }

    @Test
    fun newIdOnly() {
        assertTrue(ScreenshotMatcher.isNew(11, 10))
        assertFalse(ScreenshotMatcher.isNew(10, 10))
    }
}
