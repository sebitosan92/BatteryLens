package pl.batterylens.domain

/** Dane o aplikacji potrzebne do sugestii (z batterystats od ładowania i z nocnych migawek). */
data class AppInsight(
    val pkg: String, val label: String,
    val mah: Double, val lockMs: Long, val nightLockMs: Long,
    val rarelyUsed: Boolean, val restrictable: Boolean,
)

enum class AppIssue { NightWakelocks, BackgroundWakelocks, UnusedDrain }

/** Sugestia dotycząca konkretnej aplikacji; akcją jest ograniczenie jej działania w tle. */
data class AppSuggestion(val pkg: String, val label: String, val issue: AppIssue, val minutes: Long, val mah: Double)

private const val NIGHT_MIN_MS = 10 * 60_000L
private const val BACKGROUND_MIN_MS = 30 * 60_000L
private const val UNUSED_MIN_MAH = 50.0

/**
 * Najważniejsze problemy z aplikacjami, od największych. Pomija aplikacje, których nie wolno ograniczać
 * (systemowe, chronione, pełniące role systemowe). Każda aplikacja pojawia się najwyżej raz.
 */
fun appSuggestions(apps: List<AppInsight>, limit: Int = 2): List<AppSuggestion> = apps.asSequence()
    .filter { it.restrictable }
    .mapNotNull { a ->
        when {
            a.nightLockMs >= NIGHT_MIN_MS -> AppSuggestion(a.pkg, a.label, AppIssue.NightWakelocks, a.nightLockMs / 60_000, a.mah) to a.nightLockMs.toDouble()
            a.lockMs >= BACKGROUND_MIN_MS && a.rarelyUsed -> AppSuggestion(a.pkg, a.label, AppIssue.BackgroundWakelocks, a.lockMs / 60_000, a.mah) to a.lockMs.toDouble()
            a.mah >= UNUSED_MIN_MAH && a.rarelyUsed -> AppSuggestion(a.pkg, a.label, AppIssue.UnusedDrain, 0, a.mah) to a.mah
            else -> null
        }
    }
    // Najpierw rodzaj problemu (noc > blokowanie uśpienia > zużycie w tle), potem jego wielkość.
    .sortedWith(compareBy<Pair<AppSuggestion, Double>> { it.first.issue.ordinal }.thenByDescending { it.second })
    .map { it.first }
    .distinctBy { it.pkg }
    .take(limit)
    .toList()
