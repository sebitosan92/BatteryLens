package pl.batterylens.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import pl.batterylens.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/** Wydanie z GitHub Releases. */
data class Release(val version: String, val notes: String, val apkUrl: String, val size: Long, val page: String)

/**
 * Aktualizacje z GitHub Releases. To jedyne miejsce w aplikacji, które korzysta z sieci:
 * zapytanie o najnowsze wydanie i pobranie pliku APK. Żadne dane użytkownika nie są wysyłane.
 */
object Updater {
    private const val TAG = "BatteryLens"
    private const val MAX_APK = 100L * 1024 * 1024
    private val allowedHosts = setOf("api.github.com", "github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")
    val releasesPage = "https://github.com/${BuildConfig.UPDATE_REPO}/releases"

    /** Najnowsze wydanie albo null, gdy repozytorium nie ma jeszcze wydań. */
    suspend fun latest(c: Context): Release? = withContext(Dispatchers.IO) {
        val conn = open(URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"))
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            when (val code = conn.responseCode) {
                404 -> null
                200 -> parseRelease(conn.inputStream.bufferedReader().use { it.readText() })
                403, 429 -> throw IOException(c.getString(pl.batterylens.R.string.upd_rate_limited))
                else -> throw IOException(c.getString(pl.batterylens.R.string.upd_http, code))
            }
        } finally { conn.disconnect() }
    }

    /** Pobiera APK do pamięci podręcznej, raportując postęp 0..1. */
    suspend fun download(c: Context, r: Release, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(c.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val target = File(dir, "BatteryLens-${r.version}.apk")
        val conn = open(URL(r.apkUrl))
        try {
            if (conn.responseCode != 200) throw IOException(c.getString(pl.batterylens.R.string.upd_download_failed, conn.responseCode))
            check(conn.url.host in allowedHosts) { c.getString(pl.batterylens.R.string.upd_bad_host, conn.url.host) }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: r.size
            if (total > MAX_APK) throw IOException(c.getString(pl.batterylens.R.string.upd_too_big))
            conn.inputStream.use { input -> target.outputStream().use { out ->
                val buf = ByteArray(64 * 1024); var done = 0L
                while (true) {
                    coroutineContext.ensureActive()
                    val n = input.read(buf); if (n < 0) break
                    done += n; if (done > MAX_APK) throw IOException(c.getString(pl.batterylens.R.string.upd_too_big))
                    out.write(buf, 0, n)
                    if (total > 0) progress((done.toFloat() / total).coerceAtMost(1f))
                }
            } }
            target
        } catch (e: Exception) { target.delete(); throw e } finally { conn.disconnect() }
    }

    /**
     * Sprawdza pobrany plik przed instalacją: ten sam pakiet, wyższa wersja i ten sam certyfikat podpisu
     * co zainstalowana aplikacja. Chroni przed podmienionym lub uszkodzonym plikiem.
     */
    fun verify(c: Context, apk: File) {
        val pm = c.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archive = pm.getPackageArchiveInfo(apk.path, PackageManager.PackageInfoFlags.of(flags.toLong()))
            ?: error(c.getString(pl.batterylens.R.string.upd_not_apk))
        val installed = pm.getPackageInfo(c.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        check(archive.packageName == c.packageName) { c.getString(pl.batterylens.R.string.upd_other_app, archive.packageName) }
        check(archive.longVersionCode > installed.longVersionCode) { c.getString(pl.batterylens.R.string.upd_not_newer) }
        check(signers(archive) == signers(installed)) { c.getString(pl.batterylens.R.string.upd_bad_signature) }
    }

    private fun signers(p: PackageInfo): Set<String> =
        p.signingInfo?.apkContentsSigners.orEmpty().map { it.toCharsString() }.toSet()

    /** Przekazuje APK do systemowego instalatora; system pokaże okno potwierdzenia. */
    fun install(c: Context, apk: File) {
        val installer = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName)
            setSize(apk.length())
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; session.fsync(out) }
            val callback = PendingIntent.getBroadcast(c, id, Intent(c, InstallReceiver::class.java).setPackage(c.packageName),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            session.commit(callback.intentSender)
        }
        Log.i(TAG, "Aktualizacja przekazana do instalatora (sesja $id)")
    }

    private fun open(url: URL): HttpURLConnection {
        require(url.protocol == "https" && url.host in allowedHosts) { "Disallowed update URL" }
        return (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "BatteryLens-Updater")
        }
    }
}

/** Parsuje odpowiedź /releases/latest. Wydanie bez pliku .apk jest pomijane. */
internal fun parseRelease(json: String): Release? {
    val o = JSONObject(json)
    if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
    val assets = o.optJSONArray("assets") ?: return null
    val apk = (0 until assets.length()).map(assets::getJSONObject).firstOrNull { it.optString("name").endsWith(".apk") } ?: return null
    return Release(
        version = o.getString("tag_name").removePrefix("v"),
        notes = o.optString("body").trim(),
        apkUrl = apk.getString("browser_download_url"),
        size = apk.optLong("size"),
        page = o.optString("html_url"),
    )
}

/** Porównuje wersje „1.2.10” > „1.2.9”; brakujące części traktuje jak 0, sufiksy po „-” pomija. */
fun isNewer(remote: String, local: String): Boolean {
    fun parts(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val a = parts(remote); val b = parts(local)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}
