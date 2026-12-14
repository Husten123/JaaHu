package de.jaahu.mail

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import de.jaahu.mail.data.MailError
import de.jaahu.mail.data.Storage
import de.jaahu.mail.data.UPDATE_REPO
import de.jaahu.mail.data.UPDATE_TOKEN_KEY
import de.jaahu.mail.data.UpdateResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Sucht im öffentlichen GitHub-Release (Tag "build-<Baunummer>") nach einer neueren APK,
 * lädt sie und öffnet den Android-Installationsdialog. Ein Schlüssel ist nicht nötig.
 *
 * Baunummer n auf GitHub  ->  versionCode 1000 + n (siehe composeApp/build.gradle.kts).
 */
class AndroidUpdater(private val ctx: Context, private val storage: Storage) {

    private val json = Json { ignoreUnknownKeys = true }
    private var pendingUrl: String? = null

    private fun token(): String? = storage.getSecret(UPDATE_TOKEN_KEY)?.takeIf { it.isNotBlank() }

    @Suppress("DEPRECATION")
    private fun installedVersionCode(): Long {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    private fun open(url: String, token: String?): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "JaaHu-Android")
            if (token != null) {
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
        }

    fun check(): UpdateResult = try {
        // Öffentliche Releases – ohne Anmeldung. Ein eingetragener Schlüssel wird nur mitgeschickt.
        val conn = open("https://api.github.com/repos/$UPDATE_REPO/releases/latest", token())
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        val code = conn.responseCode
        if (code == 404) {
            conn.disconnect()
            UpdateResult.UpToDate
        } else if (code !in 200..299) {
            conn.disconnect()
            UpdateResult.Failed("GitHub antwortet nicht richtig (Fehler $code).")
        } else {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val release = json.parseToJsonElement(body).jsonObject
            val build = release["tag_name"]?.jsonPrimitive?.content?.removePrefix("build-")?.toIntOrNull()
            val apk = release["assets"]?.jsonArray.orEmpty().map { it.jsonObject }
                .firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(".apk", ignoreCase = true) == true }
            val url = apk?.get("browser_download_url")?.jsonPrimitive?.content
            if (build == null || url == null || 1000L + build <= installedVersionCode()) {
                UpdateResult.UpToDate
            } else {
                pendingUrl = url
                UpdateResult.Available("${formatDate(release["published_at"]?.jsonPrimitive?.content)} (Bau $build)")
            }
        }
    } catch (e: Exception) {
        UpdateResult.Failed("Update-Prüfung fehlgeschlagen: ${e.message ?: e::class.simpleName}")
    }

    private fun formatDate(iso: String?): String = runCatching {
        Instant.parse(iso).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d. MMMM yyyy, HH:mm 'Uhr'", Locale.GERMAN))
    }.getOrDefault(iso.orEmpty())

    /** Lädt die APK aus dem Release. Läuft im Hintergrund. */
    fun download(): File {
        var url = pendingUrl ?: throw MailError("Bitte zuerst nach Updates suchen.")
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "JaaHu-update.apk")
        repeat(6) {
            val conn = open(url, null)
            val code = conn.responseCode
            when (code) {
                in 300..399 -> {
                    val next = conn.getHeaderField("Location") ?: throw MailError("Download-Adresse fehlt.")
                    conn.disconnect()
                    url = URL(URL(url), next).toString()
                }
                in 200..299 -> {
                    conn.inputStream.use { input -> target.outputStream().use { out -> input.copyTo(out) } }
                    conn.disconnect()
                    if (target.length() < 100_000) throw MailError("Download unvollständig.")
                    return target
                }
                else -> {
                    conn.disconnect()
                    throw MailError("Download fehlgeschlagen (Fehler $code).")
                }
            }
        }
        throw MailError("Download fehlgeschlagen (zu viele Weiterleitungen).")
    }

    /** Öffnet den Android-Installationsdialog für die geladene APK. */
    fun install(apk: File) {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
            throw MailError("Bitte erlaube JaaHu, Apps zu installieren, und tippe dann noch einmal auf „Jetzt aktualisieren“.")
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }
}
