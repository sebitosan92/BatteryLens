package pl.batterylens.update

import org.junit.Assert.*
import org.junit.Test

class UpdaterTest {
    @Test fun comparesVersionsNumerically() {
        assertTrue(isNewer("1.2.10", "1.2.9"))
        assertTrue(isNewer("v2.0", "1.9.9"))
        assertTrue(isNewer("1.1.1", "1.1"))
        assertFalse(isNewer("1.1.0", "1.1"))
        assertFalse(isNewer("1.0.9", "1.1.0"))
        assertFalse(isNewer("1.1.0-beta", "1.1.0"))
    }
    @Test fun parsesLatestReleaseWithApk() {
        val r = parseRelease("""{"tag_name":"v1.2.0","body":" Zmiany\n- A ","html_url":"https://github.com/x/y/releases/tag/v1.2.0",
            "assets":[{"name":"notes.txt","browser_download_url":"https://x/n"},
                      {"name":"BatteryLens-1.2.0.apk","size":1234,"browser_download_url":"https://github.com/x/y/releases/download/v1.2.0/BatteryLens-1.2.0.apk"}]}""")!!
        assertEquals("1.2.0", r.version)
        assertEquals("Zmiany\n- A", r.notes)
        assertEquals(1234L, r.size)
        assertTrue(r.apkUrl.endsWith(".apk"))
    }
    @Test fun skipsReleasesWithoutApkOrPrerelease() {
        assertNull(parseRelease("""{"tag_name":"v1","assets":[]}"""))
        assertNull(parseRelease("""{"tag_name":"v1","prerelease":true,"assets":[{"name":"a.apk","browser_download_url":"u"}]}"""))
    }
}
