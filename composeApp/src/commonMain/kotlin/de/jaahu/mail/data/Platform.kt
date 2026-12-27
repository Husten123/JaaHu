package de.jaahu.mail.data

import de.jaahu.mail.model.Account
import de.jaahu.mail.model.Draft
import de.jaahu.mail.model.FolderInfo
import de.jaahu.mail.model.MailDetail
import de.jaahu.mail.model.MailRef
import de.jaahu.mail.model.MailSummary
import de.jaahu.mail.model.Provider
import de.jaahu.mail.model.SavedFile
import de.jaahu.mail.model.Security

/** Fehler mit verständlichem deutschen Text für die Oberfläche. */
class MailError(message: String) : Exception(message)

/** Zugriff auf Postfächer (IMAP zum Lesen, SMTP zum Senden). */
interface MailService {
    suspend fun test(account: Account, password: String)
    suspend fun folders(account: Account, password: String): List<FolderInfo>
    suspend fun messages(account: Account, password: String, folder: String, limit: Int): List<MailSummary>
    suspend fun detail(account: Account, password: String, ref: MailRef): MailDetail
    suspend fun setSeen(account: Account, password: String, ref: MailRef, seen: Boolean)
    suspend fun setFlagged(account: Account, password: String, ref: MailRef, flagged: Boolean)
    suspend fun move(account: Account, password: String, ref: MailRef, targetFolder: String)
    suspend fun deleteForever(account: Account, password: String, ref: MailRef)
    suspend fun attachment(account: Account, password: String, ref: MailRef, path: List<Int>): ByteArray
    suspend fun send(account: Account, password: String, draft: Draft, sentFolder: String?)
    fun disconnect(accountId: String)
}

/** Einfache Dateiablage plus verschlüsselte Geheimnisse (Passwörter). */
interface Storage {
    fun read(name: String): String?
    fun write(name: String, text: String)
    fun getSecret(key: String): String?
    fun setSecret(key: String, value: String?)
}

/** Ergebnis der Update-Prüfung (nur PC-Version). */
sealed interface UpdateResult {
    data class Available(val buildDate: String) : UpdateResult
    data object UpToDate : UpdateResult
    data object NotSupported : UpdateResult
    data class Failed(val message: String) : UpdateResult
}

interface Platform {
    val mail: MailService
    val storage: Storage
    val canOpenFiles: Boolean
    suspend fun saveFile(name: String, bytes: ByteArray): SavedFile
    fun openFile(path: String)
    /** Öffnet einen Link aus einer Mail im Browser (bzw. mailto: im Mailprogramm). */
    fun openUrl(url: String)

    /** true, wenn diese Version sich selbst aktualisieren kann. */
    val supportsUpdates: Boolean get() = false
    /** true, wenn der GitHub-Zugangsschlüssel in der App eingegeben wird (Android). */
    val needsUpdateToken: Boolean get() = false
    /** Kurzer Hinweis, was beim Aktualisieren passiert. */
    val updateHint: String get() = ""
    suspend fun checkForUpdate(): UpdateResult = UpdateResult.NotSupported

    /** Zeigt eine Benachrichtigung über neue Mails (PC). Android meldet über den Hintergrunddienst. */
    fun notifyNewMail(mails: List<NewMail>) {}

    /** Meldet, wenn die Hintergrundprüfung neue Mails gefunden hat (Android). */
    val mailPushes: kotlinx.coroutines.flow.Flow<Unit> get() = kotlinx.coroutines.flow.emptyFlow()
    /** Prüfintervall oder Konten geändert – Hintergrundprüfung neu planen (Android). */
    fun rescheduleChecks() {}

    /** Mail, die geöffnet werden soll (z. B. nach Tippen auf eine Benachrichtigung). */
    val openRequests: kotlinx.coroutines.flow.StateFlow<de.jaahu.mail.model.MailRef?>
        get() = kotlinx.coroutines.flow.MutableStateFlow(null)
    fun clearOpenRequest() {}

    /** Text des letzten Absturzes (zum Weitergeben an den Entwickler), sonst null. */
    fun lastCrash(): String? = null
    fun clearCrash() {}

    /** Lädt ein Bild aus einer Mail (http(s) oder data:). null, wenn es nicht geht. */
    suspend fun loadImage(url: String): ByteArray? = null
    /** Lädt und installiert das Update (PC: JaaHu beendet sich und startet neu). */
    suspend fun startUpdate() {}
}

/** Schlüsselname für den GitHub-Zugangsschlüssel im verschlüsselten Speicher. */
const val UPDATE_TOKEN_KEY = "update_token"

/** Repository, aus dem die Updates kommen. */
const val UPDATE_REPO = "Husten123/JaaHu"

expect fun formatListDate(millis: Long): String
expect fun formatFullDate(millis: Long): String
expect fun newId(): String

object Presets {
    const val GMAIL_COLOR = 0xFF4A8BEA
    const val INFOMANIAK_COLOR = 0xFF2FA57D
    const val WEBDE_COLOR = 0xFFF2C200
    private val otherColors = listOf(0xFFE0A030, 0xFF9B6BD6, 0xFFE06C8C, 0xFF3FB6C6)

    fun build(
        provider: Provider,
        label: String,
        displayName: String,
        email: String,
        imapHost: String,
        imapPort: Int,
        smtpHost: String,
        smtpPort: Int,
        security: Security,
        existingCount: Int,
    ): Account {
        val mail = email.trim()
        return when (provider) {
            Provider.GMAIL -> Account(
                id = newId(), label = label.ifBlank { "Gmail" }, displayName = displayName.trim(), email = mail,
                provider = provider, imapHost = "imap.gmail.com", imapPort = 993,
                smtpHost = "smtp.gmail.com", smtpPort = 465, smtpSecurity = Security.SSL,
                username = mail, color = GMAIL_COLOR,
            )
            Provider.INFOMANIAK -> Account(
                id = newId(), label = label.ifBlank { "Infomaniak" }, displayName = displayName.trim(), email = mail,
                provider = provider, imapHost = "mail.infomaniak.com", imapPort = 993,
                smtpHost = "mail.infomaniak.com", smtpPort = 587, smtpSecurity = Security.STARTTLS,
                username = mail, color = INFOMANIAK_COLOR,
            )
            Provider.WEBDE -> Account(
                id = newId(), label = label.ifBlank { "web.de" }, displayName = displayName.trim(), email = mail,
                provider = provider, imapHost = "imap.web.de", imapPort = 993,
                smtpHost = "smtp.web.de", smtpPort = 587, smtpSecurity = Security.STARTTLS,
                username = mail, color = WEBDE_COLOR,
            )
            Provider.OTHER -> Account(
                id = newId(), label = label.ifBlank { mail.substringAfter('@') }, displayName = displayName.trim(),
                email = mail, provider = provider, imapHost = imapHost.trim(), imapPort = imapPort,
                smtpHost = smtpHost.trim(), smtpPort = smtpPort, smtpSecurity = security,
                username = mail, color = otherColors[existingCount % otherColors.size],
            )
        }
    }
}
