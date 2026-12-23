package com.turbogauge.app.net

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Una versione pubblicata su GitHub, più nuova di quella installata. */
data class AvailableUpdate(val versionName: String, val apkUrl: String, val notes: String)

/**
 * Auto-aggiornamento dalle GitHub Release del repository pubblico.
 * Ogni release ha tag "vX.Y.Z" e un APK allegato, firmato con la stessa
 * chiave dell'app installata (altrimenti Android rifiuta l'installazione).
 * L'installazione la conferma sempre l'utente nella schermata di sistema.
 */
class AppUpdater(private val context: Context) {

    companion object {
        private const val TAG = "TurboGaugeUpdater"
        private const val RELEASES_URL =
            "https://api.github.com/repos/FataLTheDark/turbo-gauge-f30/releases"
        private const val TIMEOUT_MS = 10_000

        /** "v0.2.10" -> [0, 2, 10]; parti non numeriche ignorate. */
        private fun parseVersion(text: String): List<Int> =
            text.trim().removePrefix("v").split('.', '-').mapNotNull { it.toIntOrNull() }

        fun isNewer(candidate: String, installed: String): Boolean {
            val a = parseVersion(candidate)
            val b = parseVersion(installed)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }

    val installedVersion: String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    private fun fetchRelease(url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Note della release della versione installata ("Cosa c'è di nuovo"),
     * o null se non raggiungibili o vuote.
     */
    suspend fun notesForInstalled(): String? = withContext(Dispatchers.IO) {
        try {
            fetchRelease("$RELEASES_URL/tags/v$installedVersion").optString("body").takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.i(TAG, "Note di versione non disponibili", e)
            null
        }
    }

    /** Ritorna l'aggiornamento se l'ultima release è più nuova, null altrimenti (anche senza rete). */
    suspend fun check(): AvailableUpdate? = withContext(Dispatchers.IO) {
        try {
            val release = fetchRelease("$RELEASES_URL/latest")
            val tag = release.getString("tag_name")
            if (!isNewer(tag, installedVersion)) return@withContext null
            val assets = release.getJSONArray("assets")
            val apkUrl = (0 until assets.length())
                .map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") }
                ?.getString("browser_download_url")
                ?: return@withContext null
            AvailableUpdate(tag.removePrefix("v"), apkUrl, release.optString("body"))
        } catch (e: Exception) {
            Log.i(TAG, "Controllo aggiornamenti non riuscito (rete assente?)", e)
            null
        }
    }

    /** Scarica l'APK nella cache; [onProgress] riceve 0..1 (o -1 se la dimensione è ignota). */
    suspend fun download(update: AvailableUpdate, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "TurboGauge-${update.versionName}.apk")
        val connection = (URL(update.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        val total = connection.contentLengthLong
        connection.inputStream.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    done += n
                    onProgress(if (total > 0) done.toFloat() / total else -1f)
                }
            }
        }
        connection.disconnect()
        target
    }

    /** True se Android permette a questa app di installare APK (Android 8+: permesso per-app). */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Apre l'impostazione di sistema "Installa app sconosciute" per questa app. */
    fun openInstallPermissionSettings() {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Passa l'APK all'installer di sistema, che chiede conferma all'utente. */
    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
