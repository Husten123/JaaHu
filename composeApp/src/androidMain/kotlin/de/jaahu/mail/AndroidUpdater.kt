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
import kotlinx.serialization.json.booleanOrNull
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
import java.util.zip.ZipInputStream

/**
 * Sucht auf GitHub nach einem neueren Android-Bau (Artefakt "JaaHu-Android-<Baunummer>"),
 * lädt die APK und öffnet den Android-Installationsdialog.
 *
 * Baunummer n auf GitHub  ->  versionCode 1000 + n (siehe composeApp/build.gradle.kts).
 */
class AndroidUpdater(private val ctx: Context, private val storage: Storage) {

    private val json = Json { ignoreUnknownKeys = true }
    private var pendingArtifactId: String? = null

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

    fun check(): UpdateResult {
        val token = token()
            ?: return UpdateResult.Failed("Für Updates bitte in den Einstellungen den GitHub-Zugangsschlüssel eintragen.")
        return try {
            val conn = open("https://api.github.com/repos/$UPDATE_REPO/actions/artifacts?per_page=100", token)
            val code = conn.responseCode
            if (code == 401 || code == 403 || code == 404) {
                conn.disconnect()
                return UpdateResult.Failed("GitHub-Zugangsschlüssel ungültig oder ohne Zugriff – bitte in den Einstellungen neu eintragen.")
            }
            if (code !in 200..299) {
                conn.disconnect()
                return UpdateResult.Failed("GitHub antwortet nicht richtig (Fehler $code).")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val artifacts = json.parseToJsonElement(body).jsonObject["artifacts"]?.jsonArray.orEmpty()
            val newest = artifacts
                .map { it.jsonObject }
                .mapNotNull { a ->
                    val name = a["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val build = name.removePrefix("JaaHu-Android-").takeIf { name.startsWith("JaaHu-Android-") }
                        ?.toIntOrNull() ?: return@mapNotNull null
                    if (a["expired"]?.jsonPrimitive?.booleanOrNull == true) return@mapNotNull null
                    Triple(build, a["id"]?.jsonPrimitive?.content ?: return@mapNotNull null, a["created_at"]?.jsonPrimitive?.content)
                }
                .maxByOrNull { it.first }
                ?: return UpdateResult.UpToDate

            val (build, id, created) = newest
            if (1000L + build > installedVersionCode()) {
                pendingArtifactId = id
                UpdateResult.Available("${formatDate(created)} (Bau $build)")
            } else {
                UpdateResult.UpToDate
            }
        } catch (e: Exception) {
            UpdateResult.Failed("Update-Prüfung fehlgeschlagen: ${e.message ?: e::class.simpleName}")
        }
    }

    private fun formatDate(iso: String?): String = runCatching {
        Instant.parse(iso).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d. MMMM yyyy, HH:mm 'Uhr'", Locale.GERMAN))
    }.getOrDefault(iso.orEmpty())

    /** Lädt das Artefakt (ZIP) und packt die APK aus. Läuft im Hintergrund. */
    fun download(): File {
        val id = pendingArtifactId ?: throw MailError("Bitte zuerst nach Updates suchen.")
        val token = token() ?: throw MailError("Kein GitHub-Zugangsschlüssel eingetragen.")

        // GitHub leitet auf einen Download-Server weiter – dorthin ohne Schlüssel.
        val first = open("https://api.github.com/repos/$UPDATE_REPO/actions/artifacts/$id/zip", token)
        val code = first.responseCode
        val stream = when (code) {
            in 300..399 -> {
                val location = first.getHeaderField("Location") ?: throw MailError("Download-Adresse fehlt.")
                first.disconnect()
                val second = open(location, null)
                if (second.responseCode !in 200..299) throw MailError("Download fehlgeschlagen (Fehler ${second.responseCode}).")
                second.inputStream
            }
            in 200..299 -> first.inputStream
            else -> throw MailError("Download fehlgeschlagen (Fehler $code).")
        }

        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "JaaHu-update.apk")
        var found = false
        ZipInputStream(stream.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
                    target.outputStream().use { out -> zip.copyTo(out) }
                    found = true
                    break
                }
                entry = zip.nextEntry
            }
        }
        if (!found) throw MailError("Im Download ist keine APK.")
        return target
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
