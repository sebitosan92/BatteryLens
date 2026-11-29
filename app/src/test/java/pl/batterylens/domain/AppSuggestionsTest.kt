package pl.batterylens.domain

import org.junit.Assert.*
import org.junit.Test

class AppSuggestionsTest {
    private fun app(pkg: String, mah: Double = 0.0, lock: Long = 0, night: Long = 0, rare: Boolean = false, ok: Boolean = true) =
        AppInsight(pkg, pkg, mah, lock, night, rare, ok)

    @Test fun nightWakelocksComeFirst() {
        val list = appSuggestions(listOf(
            app("a", mah = 200.0, rare = true),
            app("b", night = 25 * 60_000L),
            app("c", lock = 40 * 60_000L, rare = true),
        ))
        assertEquals(listOf("b", "c"), list.map { it.pkg })
        assertEquals(AppIssue.NightWakelocks, list[0].issue)
        assertEquals(25L, list[0].minutes)
    }
    @Test fun protectedAppsAreNeverSuggested() {
        assertTrue(appSuggestions(listOf(app("sys", night = 3_600_000L, ok = false))).isEmpty())
    }
    @Test fun frequentlyUsedAppsWithBigDrainAreFine() {
        // Duże zużycie aplikacji, której używasz, to nie problem.
        assertTrue(appSuggestions(listOf(app("tiktok", mah = 300.0, lock = 60 * 60_000L, rare = false))).isEmpty())
        assertEquals(AppIssue.UnusedDrain, appSuggestions(listOf(app("x", mah = 80.0, rare = true))).single().issue)
    }
}
