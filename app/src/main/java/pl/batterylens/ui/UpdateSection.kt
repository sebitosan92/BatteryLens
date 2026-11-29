package pl.batterylens.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.MutableStateFlow
import pl.batterylens.BuildConfig
import pl.batterylens.R
import pl.batterylens.update.Release
import pl.batterylens.update.Updater
import pl.batterylens.update.isNewer
import pl.batterylens.ui.theme.Radius
import pl.batterylens.ui.theme.Spacing

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Error(val message: String, val release: Release? = null) : UpdateState
}

/** Logika aktualizacji niezależna od ekranu (trzymana w ViewModelu). */
class UpdateController(private val model: LensModel) {
    val state = MutableStateFlow<UpdateState>(UpdateState.Idle)

    fun check(silent: Boolean = false) = model.task {
        if (!silent) state.value = UpdateState.Checking
        val release = runCatching { Updater.latest(model.app) }.getOrElse {
            if (!silent) state.value = UpdateState.Error(it.message ?: model.app.getString(pl.batterylens.R.string.upd_no_connection))
            return@task
        }
        model.app.getSharedPreferences("aktualizacje", 0).edit().putLong("sprawdzono", System.currentTimeMillis()).apply()
        state.value = if (release != null && isNewer(release.version, BuildConfig.VERSION_NAME)) {
            if (silent) model.message.value = model.app.getString(pl.batterylens.R.string.upd_snackbar, release.version)
            UpdateState.Available(release)
        } else if (silent) state.value else UpdateState.UpToDate
    }

    /** Sprawdzenie w tle przy otwarciu aplikacji, najwyżej raz na dobę. */
    fun checkDaily() {
        val last = model.app.getSharedPreferences("aktualizacje", 0).getLong("sprawdzono", 0)
        if (System.currentTimeMillis() - last > 86_400_000) check(silent = true)
    }

    fun install(release: Release) = model.task {
        try {
            state.value = UpdateState.Downloading(release, 0f)
            val apk = Updater.download(model.app, release) { state.value = UpdateState.Downloading(release, it) }
            Updater.verify(model.app, apk)
            state.value = UpdateState.Installing(release)
            Updater.install(model.app, apk)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { state.value = UpdateState.Error(e.message ?: model.app.getString(pl.batterylens.R.string.upd_failed), release) }
    }
}

@Composable
fun UpdateSection(controller: UpdateController) {
    val c = LocalContext.current
    val state by controller.state.collectAsState()
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(Radius.lg), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(stringResource(R.string.update_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.update_current, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            when (val s = state) {
                UpdateState.Idle -> Button({ controller.check() }) { Text(stringResource(R.string.update_check)) }
                UpdateState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                UpdateState.UpToDate -> {
                    Text(stringResource(R.string.update_up_to_date))
                    OutlinedButton({ controller.check() }) { Text(stringResource(R.string.update_check)) }
                }
                is UpdateState.Available -> {
                    Text(stringResource(R.string.update_available, s.release.version), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary)
                    if (s.release.notes.isNotBlank()) Text(s.release.notes.take(600), style = MaterialTheme.typography.bodySmall)
                    Button({
                        if (c.packageManager.canRequestPackageInstalls()) controller.install(s.release)
                        else c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName)))
                    }) {
                        Text(stringResource(if (c.packageManager.canRequestPackageInstalls()) R.string.update_install else R.string.update_allow_install))
                    }
                }
                is UpdateState.Downloading -> {
                    Text(stringResource(R.string.update_downloading, s.release.version))
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                }
                is UpdateState.Installing -> Text(stringResource(R.string.update_installing))
                is UpdateState.Error -> {
                    Text(s.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        OutlinedButton({ s.release?.let(controller::install) ?: controller.check() }) { Text(stringResource(R.string.update_retry)) }
                        TextButton({ c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updater.releasesPage))) }) {
                            Text(stringResource(R.string.update_open_page))
                        }
                    }
                }
            }
            Text(stringResource(R.string.update_privacy), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
