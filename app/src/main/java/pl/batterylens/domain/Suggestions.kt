package pl.batterylens.domain

import pl.batterylens.R
import pl.batterylens.ui.theme.DrainLevel

/** Stan urządzenia i aplikacji, z którego powstają sugestie na Pulpicie. */
data class DeviceStatus(
    val level: Int?, val charging: Boolean, val temp: Double?,
    val hotThreshold: Int, val chargeLimit: Int,
    val monitorOn: Boolean, val monitorStale: Boolean,
    val exempt: Boolean, val notifications: Boolean, val usageAccess: Boolean, val shizuku: Boolean,
    val updateVersion: String?,
)

enum class SuggestionAction { StartMonitor, OpenAccess, OpenBatterySaver, OpenUpdates, None }

/** Sugestia z tekstami jako zasobami (lokalizacja) i akcją do wykonania na Pulpicie. */
data class Suggestion(
    val id: String, val title: Int, val body: Int, val args: List<Any> = emptyList(),
    val severity: DrainLevel, val action: SuggestionAction, val actionLabel: Int? = null,
)

private val order = listOf(DrainLevel.Critical, DrainLevel.High, DrainLevel.Moderate, DrainLevel.Good, DrainLevel.Charging)

/** Najważniejsze sugestie, od najpoważniejszych; najwyżej [limit]. */
fun suggestions(s: DeviceStatus, limit: Int = 4): List<Suggestion> = buildList {
    if (s.temp != null && s.temp >= s.hotThreshold)
        add(Suggestion("hot", R.string.sug_hot_title, R.string.sug_hot_body, listOf(s.temp), DrainLevel.Critical, SuggestionAction.None))
    if (!s.charging && s.level != null && s.level <= 15)
        add(Suggestion("low", R.string.sug_low_title, R.string.sug_low_body, listOf(s.level), DrainLevel.Critical,
            SuggestionAction.OpenBatterySaver, R.string.sug_action_saver))
    if (!s.monitorOn)
        add(Suggestion("monitor", R.string.sug_monitor_off_title, R.string.sug_monitor_off_body, severity = DrainLevel.High,
            action = SuggestionAction.StartMonitor, actionLabel = R.string.sug_action_start))
    else if (s.monitorStale)
        add(Suggestion("stale", R.string.sug_monitor_stale_title, R.string.sug_monitor_stale_body, severity = DrainLevel.High,
            action = SuggestionAction.StartMonitor, actionLabel = R.string.sug_action_restart))
    if (!s.exempt)
        add(Suggestion("exempt", R.string.sug_exempt_title, R.string.sug_exempt_body, severity = DrainLevel.High,
            action = SuggestionAction.OpenAccess, actionLabel = R.string.sug_action_fix))
    if (s.charging && s.level != null && s.level >= s.chargeLimit)
        add(Suggestion("limit", R.string.sug_limit_title, R.string.sug_limit_body, listOf(s.level), DrainLevel.Moderate, SuggestionAction.None))
    if (!s.notifications)
        add(Suggestion("notify", R.string.sug_notify_title, R.string.sug_notify_body, severity = DrainLevel.Moderate,
            action = SuggestionAction.OpenAccess, actionLabel = R.string.sug_action_fix))
    if (!s.usageAccess)
        add(Suggestion("usage", R.string.sug_usage_title, R.string.sug_usage_body, severity = DrainLevel.Moderate,
            action = SuggestionAction.OpenAccess, actionLabel = R.string.sug_action_fix))
    if (!s.shizuku)
        add(Suggestion("shizuku", R.string.sug_shizuku_title, R.string.sug_shizuku_body, severity = DrainLevel.Good,
            action = SuggestionAction.OpenAccess, actionLabel = R.string.sug_action_connect))
    if (s.updateVersion != null)
        add(Suggestion("update", R.string.sug_update_title, R.string.sug_update_body, listOf(s.updateVersion), DrainLevel.Good,
            SuggestionAction.OpenUpdates, R.string.sug_action_update))
}.sortedBy { order.indexOf(it.severity) }.take(limit)
