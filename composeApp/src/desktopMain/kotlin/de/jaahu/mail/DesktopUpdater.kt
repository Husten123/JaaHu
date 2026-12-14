package de.jaahu.mail

import de.jaahu.mail.data.UPDATE_REPO
import de.jaahu.mail.data.UpdateResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Sucht auf GitHub nach einem neueren Linux-Bau. Nutzt dieselben Zugangsdaten wie der
 * Befehl "jaahu-update" (~/.config/JaaHu/update.conf) und startet ihn zum Aktualisieren.
 */
class DesktopUpdater {

    private val home = File(System.getProperty("user.home"))
    private val installDir = File(home, ".local/opt/JaaHu")
    private val updater = File(home, ".local/bin/jaahu-update")
    private val config = File(home, ".config/JaaHu/update.conf")
    private val buildFile = File(installDir, ".jaahu-build")
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    /** Nur die installierte Version (in ~/.local/opt/JaaHu) aktualisiert sich selbst. */
    val supported: Boolean
        get() {
            val appPath = System.getProperty("jpackage.app-path") ?: return false
            return runCatching {
                File(appPath).canonicalPath.startsWith(installDir.canonicalPath) && updater.canExecute()
            }.getOrDefault(false)
        }

    /** Repository und optionaler Schlüssel aus ~/.config/JaaHu/update.conf (seit dem öffentlichen Repo nicht mehr nötig). */
    private fun readConfig(): Pair<String, String?> {
        if (!config.exists()) return UPDATE_REPO to null
        val values = config.readLines().mapNotNull { line ->
            val key = line.substringBefore('=', "").trim()
            if (key.isEmpty()) return@mapNotNull null
            key to line.substringAfter('=').trim().removeSurrounding("'").removeSurrounding("\"")
        }.toMap()
        val repo = values["REPO"]?.takeIf { it.isNotBlank() } ?: UPDATE_REPO
        return repo to values["TOKEN"]?.takeIf { it.isNotBlank() }
    }

    fun check(): UpdateResult {
        if (!supported) return UpdateResult.NotSupported
        val (repo, token) = readConfig()
        return try {
            val builder = HttpRequest.newBuilder(URI("https://api.github.com/repos/$repo/releases/latest"))
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .timeout(Duration.ofSeconds(20))
                .GET()
            if (token != null) builder.header("Authorization", "Bearer $token")
            val response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
            when (response.statusCode()) {
                in 200..299 -> Unit
                404 -> return UpdateResult.UpToDate
                else -> return UpdateResult.Failed("GitHub antwortet nicht richtig (Fehler ${response.statusCode()}).")
            }
            val release = json.parseToJsonElement(response.body()).jsonObject
            val tag = release["tag_name"]?.jsonPrimitive?.content ?: return UpdateResult.UpToDate
            val hasLinux = release["assets"]?.jsonArray.orEmpty().any {
                it.jsonObject["name"]?.jsonPrimitive?.content?.endsWith("linux.tar.gz", ignoreCase = true) == true
            }
            if (!hasLinux) return UpdateResult.UpToDate
            val installed = buildFile.takeIf { it.exists() }?.readText()?.trim()
            if (installed == tag) {
                UpdateResult.UpToDate
            } else {
                UpdateResult.Available(formatDate(release["published_at"]?.jsonPrimitive?.content))
            }
        } catch (e: Exception) {
            UpdateResult.Failed("Update-Prüfung fehlgeschlagen: ${e.message ?: e::class.simpleName}")
        }
    }

    private fun formatDate(iso: String?): String = runCatching {
        Instant.parse(iso).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d. MMMM yyyy, HH:mm 'Uhr'", Locale.GERMAN))
    }.getOrDefault(iso.orEmpty())

    /** Startet "jaahu-update --aus-app" unabhängig von JaaHu und beendet JaaHu. */
    fun start() {
        val log = File(System.getProperty("java.io.tmpdir"), "jaahu-update.log")
        ProcessBuilder("setsid", updater.absolutePath, "--aus-app")
            .redirectErrorStream(true)
            .redirectOutput(log)
            .start()
        exitProcess(0)
    }
}
