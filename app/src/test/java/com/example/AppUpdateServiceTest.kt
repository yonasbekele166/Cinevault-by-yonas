package com.example

import com.example.services.AppUpdateService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateServiceTest {

    @Test
    fun comparesSemanticVersionsCorrectly() {
        assertTrue(AppUpdateService.isRemoteNewer("1.1.0", "1.0"))
        assertTrue(AppUpdateService.isRemoteNewer("1.0.1", "1.0.0"))
        assertTrue(AppUpdateService.isRemoteNewer("v2.0.0", "1.9.9"))
        assertFalse(AppUpdateService.isRemoteNewer("1.0.0", "1.0"))
        assertFalse(AppUpdateService.isRemoteNewer("0.9.9", "1.0.0"))
        assertEquals("V1.0.0", AppUpdateService.formatDisplayVersion("1.0"))
        assertEquals("V1.1.0", AppUpdateService.formatDisplayVersion("v1.1.0"))
    }

    @Test
    fun parsesVersionJsonAndRejectsOlderOrInvalidPayloads() {
        val validJson = """
            {
              "latestVersion": "1.1.0",
              "forceUpdate": true,
              "changelog": [
                "Improved streaming speed",
                "Volume boost & subtitle sync"
              ],
              "downloadUrl": "https://github.com/yonasbekele166/Cinevault-by-yonas/releases/latest",
              "note": "Free up 80 MB if install fails.",
              "telegram": "@cinevault_support"
            }
        """.trimIndent()

        val parsed = AppUpdateService.parseVersionJson(validJson, "1.0")
        assertNotNull(parsed)
        assertEquals("V1.0.0", parsed?.currentDisplayVersion)
        assertEquals("V1.1.0", parsed?.latestDisplayVersion)
        assertTrue(parsed?.forceUpdate == true)
        assertEquals(listOf("Improved streaming speed", "Volume boost & subtitle sync"), parsed?.changelog)
        assertEquals("https://t.me/cinevault_support", AppUpdateService.resolveSupportLaunchUrl(parsed?.supportContact.orEmpty()))

        assertNull(AppUpdateService.parseVersionJson(validJson, "1.1.0"))
        assertNull(AppUpdateService.parseVersionJson("not json", "1.0"))
        assertNull(
            AppUpdateService.parseVersionJson(
                """{"latestVersion":"1.2.0","downloadUrl":"javascript:alert(1)"}""",
                "1.0"
            )
        )
    }
}
