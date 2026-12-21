package de.jaahu.mail

import de.jaahu.mail.data.FileStorage
import de.jaahu.mail.data.ImageFetcher
import de.jaahu.mail.data.JakartaMailService
import de.jaahu.mail.data.MailService
import de.jaahu.mail.data.NewMail
import de.jaahu.mail.data.Platform
import de.jaahu.mail.data.Storage
import de.jaahu.mail.data.UpdateResult
import de.jaahu.mail.data.safeFileName
import de.jaahu.mail.data.uniqueFile
import de.jaahu.mail.model.SavedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

class DesktopPlatform : Platform {

    private val dataDir: File = run {
        val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
        val base = xdg?.let(::File) ?: File(System.getProperty("user.home"), ".local/share")
        File(base, "JaaHu").apply { mkdirs() }
    }

    override val mail: MailService = JakartaMailService()

    private val crashFile = File(dataDir, "last_crash.txt")

    init {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { crashFile.writeText("JaaHu – ${java.time.LocalDateTime.now()} – Thread ${thread.name}\n${error.stackTraceToString()}") }
            previous?.uncaughtException(thread, error)
        }
    }

    override fun lastCrash(): String? = crashFile.takeIf { it.exists() }?.readText()

    override fun clearCrash() {
        crashFile.delete()
    }
    override val storage: Storage = FileStorage(dataDir) { loadOrCreateKey() }
    override val canOpenFiles: Boolean = true

    private fun restrict(file: File) {
        runCatching { Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------")) }
    }

    private fun loadOrCreateKey(): SecretKey {
        val file = File(dataDir, "key.bin")
        if (file.exists()) return SecretKeySpec(file.readBytes(), "AES")
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        file.writeBytes(key.encoded)
        restrict(file)
        return key
    }

    override suspend fun saveFile(name: String, bytes: ByteArray): SavedFile = withContext(Dispatchers.IO) {
        val home = File(System.getProperty("user.home"))
        val downloads = listOf(File(home, "Downloads"), File(home, "Download")).firstOrNull { it.isDirectory } ?: home
        val dir = File(downloads, "JaaHu").apply { mkdirs() }
        val file = uniqueFile(dir, safeFileName(name))
        file.writeBytes(bytes)
        SavedFile(file.absolutePath, "Gespeichert: ${file.absolutePath}")
    }

    private val updater = DesktopUpdater()

    override val supportsUpdates: Boolean get() = updater.supported

    override val updateHint: String = "JaaHu startet nach dem Update automatisch neu"

    override suspend fun loadImage(url: String): ByteArray? = ImageFetcher.load(url)

    override suspend fun checkForUpdate(): UpdateResult = withContext(Dispatchers.IO) { updater.check() }

    override suspend fun startUpdate() = updater.start()

    /** Desktop-Benachrichtigung über notify-send (KDE/GNOME auf Bazzite). */
    override fun notifyNewMail(mails: List<NewMail>) {
        if (mails.isEmpty()) return
        val (title, body) = if (mails.size == 1) {
            val m = mails.first()
            "Neue Mail von ${m.from}" to "${m.subject}\n${m.accountLabel}"
        } else {
            "${mails.size} neue Mails" to mails.joinToString("\n") { "${it.from}: ${it.subject}" }
        }
        runCatching {
            ProcessBuilder("notify-send", "-a", "JaaHu", "-i", "jaahu", "-c", "email.arrived", title, body)
                .redirectErrorStream(true)
                .start()
        }
    }

    override fun openUrl(url: String) {
        val ok = runCatching { ProcessBuilder("xdg-open", url).start() }.isSuccess
        if (!ok) runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) }
    }

    override fun openFile(path: String) {
        val ok = runCatching { ProcessBuilder("xdg-open", path).start() }.isSuccess
        if (!ok) runCatching { java.awt.Desktop.getDesktop().open(File(path)) }
    }
}
