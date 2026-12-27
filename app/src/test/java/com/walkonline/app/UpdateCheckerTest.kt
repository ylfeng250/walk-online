package com.walkonline.app

import com.walkonline.app.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun comparesDottedVersionsNumerically() {
        assertTrue(UpdateChecker.isNewer("v2.3.0", "2.2.1"))
        assertTrue(UpdateChecker.isNewer("2.10.0", "2.9.9"))
        assertTrue(UpdateChecker.isNewer("2.2.1.1", "2.2.1"))
        assertFalse(UpdateChecker.isNewer("v2.2.1", "2.2.1"))
        assertFalse(UpdateChecker.isNewer("2.2", "2.2.0"))
        assertFalse(UpdateChecker.isNewer("v2.1.0", "2.2.1"))
        assertFalse(UpdateChecker.isNewer("2.2.1-beta", "2.2.1"))
    }

    @Test
    fun parsesLatestReleasePayload() {
        val json = """
            {
              "url": "https://api.github.com/repos/ylfeng250/walk-online/releases/1",
              "html_url": "https://github.com/ylfeng250/walk-online/releases/tag/v2.3.0",
              "id": 499402881,
              "author": {"login": "ylfeng250", "id": 26338012, "site_admin": false},
              "tag_name": "v2.3.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {"name": "checksums.txt", "size": 64, "browser_download_url": "https://example.com/checksums.txt"},
                {"name": "kaijiang-v2.3.0.apk", "size": 10916799, "download_count": 3,
                 "browser_download_url": "https://github.com/ylfeng250/walk-online/releases/download/v2.3.0/kaijiang-v2.3.0.apk"}
              ],
              "body": "### 开疆 v2.3.0 正式版\r\n\r\n- **新增 GPX 导入**\n> 最低支持 Android 8.0\n\u4e2d\u6587"
            }
        """.trimIndent()

        val release = UpdateChecker.parseLatestRelease(json)!!

        assertEquals("2.3.0", release.versionName)
        assertEquals("v2.3.0", release.tagName)
        assertEquals(
            "https://github.com/ylfeng250/walk-online/releases/download/v2.3.0/kaijiang-v2.3.0.apk",
            release.downloadUrl
        )
        assertTrue(release.notes.startsWith("开疆 v2.3.0 正式版"))
        assertTrue(release.notes.contains("- 新增 GPX 导入"))
        assertTrue(release.notes.contains("最低支持 Android 8.0"))
        assertFalse(release.notes.contains("**"))
        assertTrue(release.notes.endsWith("中文"))
    }

    @Test
    fun fallsBackToReleasePageWithoutApkAsset() {
        val json = """{"tag_name":"v3.0.0","html_url":"https://github.com/x/y/releases/tag/v3.0.0","assets":[],"body":null}"""
        val release = UpdateChecker.parseLatestRelease(json)!!
        assertEquals("https://github.com/x/y/releases/tag/v3.0.0", release.downloadUrl)
        assertEquals("", release.notes)
    }

    @Test
    fun rejectsPayloadWithoutTag() {
        assertNull(UpdateChecker.parseLatestRelease("""{"message":"Not Found"}"""))
        assertNull(UpdateChecker.parseLatestRelease("not json"))
    }
}
