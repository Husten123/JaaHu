package de.jaahu.mail.data

import de.jaahu.mail.model.MailSummary
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Eine neue Mail für eine Benachrichtigung. */
data class NewMail(
    val accountId: String,
    val accountLabel: String,
    val from: String,
    val subject: String,
    val folder: String = "INBOX",
    val uid: Long = 0L,
)

/**
 * Merkt sich je Konto die höchste bereits gemeldete UID im Posteingang.
 * Beim allerersten Mal wird nur der Stand gemerkt, damit nicht alte Mails gemeldet werden.
 * Wird von der App und vom Android-Hintergrunddienst gemeinsam benutzt.
 */
class NewMailTracker(private val storage: Storage) {

    private val json = Json { ignoreUnknownKeys = true }

    private fun load(): MutableMap<String, Long> =
        storage.read(FILE)?.let { runCatching { json.decodeFromString<Map<String, Long>>(it) }.getOrNull() }
            ?.toMutableMap() ?: mutableMapOf()

    /** Liefert die noch nicht gemeldeten, ungelesenen Mails und merkt sich den neuen Stand. */
    fun fresh(accountId: String, inbox: List<MailSummary>): List<MailSummary> {
        if (inbox.isEmpty()) return emptyList()
        val state = load()
        val known = state[accountId]
        val maxUid = inbox.maxOf { it.ref.uid }
        val result = if (known == null) {
            emptyList()
        } else {
            inbox.filter { it.ref.uid > known && !it.seen }.sortedByDescending { it.date }
        }
        if (known == null || maxUid > known) {
            state[accountId] = maxOf(maxUid, known ?: 0L)
            storage.write(FILE, json.encodeToString(state.toMap()))
        }
        return result
    }

    fun forget(accountId: String) {
        val state = load()
        if (state.remove(accountId) != null) storage.write(FILE, json.encodeToString(state.toMap()))
    }

    private companion object {
        const val FILE = "notify_state.json"
    }
}
