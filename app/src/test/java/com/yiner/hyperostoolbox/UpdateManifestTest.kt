package com.yiner.hyperostoolbox

import com.yiner.hyperostoolbox.update.UpdateException
import com.yiner.hyperostoolbox.update.UpdateManifests
import com.yiner.hyperostoolbox.update.UpdateSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestTest {
    @Test
    fun parsesLatestJson() {
        val r = UpdateManifests.parse(
            """{"versionCode":2,"versionName":"1.1.0","changelog":"修复","downloadUrl":"https://github.com/a/b/releases/download/v1.1.0/x.apk"}""",
        )
        assertEquals(2, r.versionCode)
        assertEquals("1.1.0", r.versionName)
        assertEquals("修复", r.changelog)
        assertTrue(UpdateManifests.isNewer(r, 1))
        assertFalse(UpdateManifests.isNewer(r, 2))
    }

    @Test
    fun comparesOnlyVersionCode() {
        val r = UpdateManifests.parse(
            """{"versionCode":1,"versionName":"9.9.9","changelog":"","downloadUrl":"https://x/y.apk"}""",
        )
        assertFalse(UpdateManifests.isNewer(r, 1))
    }

    @Test
    fun parsesGitHubApiFallback() {
        val r = UpdateManifests.parse(
            """{"tag_name":"v1.2.0","body":"新功能\nversionCode: 3","assets":[{"name":"latest.json","browser_download_url":"https://x/latest.json"},{"name":"t.apk","browser_download_url":"https://x/t.apk"}]}""",
        )
        assertEquals(3, r.versionCode)
        assertEquals("1.2.0", r.versionName)
        assertEquals("新功能", r.changelog)
        assertEquals("https://x/t.apk", r.downloadUrl)
    }

    @Test(expected = UpdateException::class)
    fun rejectsHttp() {
        UpdateManifests.parse("""{"versionCode":2,"versionName":"1","downloadUrl":"http://x/y.apk"}""")
    }

    @Test(expected = UpdateException::class)
    fun rejectsMissingUrl() {
        UpdateManifests.parse("""{"versionCode":2,"versionName":"1"}""")
    }

    @Test
    fun rateLimitMessage() {
        assertEquals(UpdateSources.RATE_LIMIT, UpdateSources.limitMessage(403))
        assertEquals(UpdateSources.RATE_LIMIT, UpdateSources.limitMessage(429))
        assertNull(UpdateSources.limitMessage(500))
    }
}
