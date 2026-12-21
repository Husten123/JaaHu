package de.jaahu.mail.data

import de.jaahu.mail.model.Account
import de.jaahu.mail.model.AttachmentInfo
import de.jaahu.mail.model.Draft
import de.jaahu.mail.model.FolderInfo
import de.jaahu.mail.model.FolderRole
import de.jaahu.mail.model.MailDetail
import de.jaahu.mail.model.MailRef
import de.jaahu.mail.model.MailSummary
import de.jaahu.mail.model.Provider
import de.jaahu.mail.model.Security
import jakarta.activation.DataHandler
import jakarta.mail.Address
import jakarta.mail.AuthenticationFailedException
import jakarta.mail.FetchProfile
import jakarta.mail.Flags
import jakarta.mail.Folder
import jakarta.mail.FolderClosedException
import jakarta.mail.Message
import jakarta.mail.MessagingException
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.Store
import jakarta.mail.StoreClosedException
import jakarta.mail.UIDFolder
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeBodyPart
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import jakarta.mail.internet.MimeUtility
import jakarta.mail.util.ByteArrayDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.eclipse.angus.mail.imap.IMAPFolder
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Date
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap

/** IMAP/SMTP über Jakarta Mail (Angus). Läuft auf Android und am PC. */
class JakartaMailService : MailService {

    private companion object {
        const val MAX_INLINE_ONE = 4 * 1024 * 1024
        const val MAX_INLINE_TOTAL = 12 * 1024 * 1024
    }

    private val stores = ConcurrentHashMap<String, Store>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    private fun lockFor(id: String): Mutex = locks.computeIfAbsent(id) { Mutex() }

    // ---------- Verbindung ----------

    private fun imapProtocol(a: Account) = if (a.imapPort == 993) "imaps" else "imap"

    private fun imapSession(a: Account): Session {
        val proto = imapProtocol(a)
        val p = Properties()
        p.setProperty("mail.store.protocol", proto)
        p.setProperty("mail.$proto.host", a.imapHost)
        p.setProperty("mail.$proto.port", a.imapPort.toString())
        p.setProperty("mail.$proto.connectiontimeout", "20000")
        p.setProperty("mail.$proto.timeout", "60000")
        p.setProperty("mail.$proto.partialfetch", "false")
        p.setProperty("mail.$proto.ssl.checkserveridentity", "true")
        if (proto == "imap") {
            p.setProperty("mail.imap.starttls.enable", "true")
            p.setProperty("mail.imap.starttls.required", "true")
        }
        return Session.getInstance(p)
    }

    private fun smtpSession(a: Account): Session {
        val p = Properties()
        p.setProperty("mail.smtp.host", a.smtpHost)
        p.setProperty("mail.smtp.port", a.smtpPort.toString())
        p.setProperty("mail.smtp.auth", "true")
        p.setProperty("mail.smtp.connectiontimeout", "20000")
        p.setProperty("mail.smtp.timeout", "60000")
        p.setProperty("mail.smtp.writetimeout", "60000")
        p.setProperty("mail.smtp.ssl.checkserveridentity", "true")
        if (a.smtpSecurity == Security.SSL) {
            p.setProperty("mail.smtp.ssl.enable", "true")
        } else {
            p.setProperty("mail.smtp.starttls.enable", "true")
            p.setProperty("mail.smtp.starttls.required", "true")
        }
        return Session.getInstance(p)
    }

    private fun connect(a: Account, password: String): Store {
        val store = imapSession(a).getStore(imapProtocol(a))
        store.connect(a.imapHost, a.imapPort, a.username, password)
        return store
    }

    /** Eigene, getrennte Verbindung (z. B. für Push/IDLE). Blockiert – nur im Hintergrund aufrufen. */
    fun openStore(a: Account, password: String): Store = connect(a, password)

    private fun isConnectionProblem(e: Throwable): Boolean =
        e is StoreClosedException || e is FolderClosedException || e.cause is IOException

    private suspend fun <T> withStore(a: Account, password: String, block: (Store) -> T): T =
        guard {
            withContext(Dispatchers.IO) {
                lockFor(a.id).withLock {
                    val existing = stores[a.id]
                    val store: Store = if (existing != null && existing.isConnected) {
                        existing
                    } else {
                        runCatching { existing?.close() }
                        connect(a, password).also { stores[a.id] = it }
                    }
                    try {
                        block(store)
                    } catch (e: MessagingException) {
                        if (!isConnectionProblem(e)) throw e
                        // Verbindung war abgerissen: einmal neu verbinden und wiederholen.
                        runCatching { store.close() }
                        val fresh = connect(a, password)
                        stores[a.id] = fresh
                        block(fresh)
                    }
                }
            }
        }

    private suspend fun <T> guard(block: suspend () -> T): T {
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: MailError) {
            throw e
        } catch (e: Throwable) {
            throw MailError(friendly(e))
        }
    }

    private fun friendly(e: Throwable): String {
        var t: Throwable? = e
        while (t != null) {
            when (t) {
                is AuthenticationFailedException ->
                    return "Anmeldung fehlgeschlagen – bitte E-Mail und Passwort prüfen (bei Gmail ein App-Passwort verwenden)."
                is UnknownHostException -> return "Server nicht gefunden – bitte Internetverbindung und Servername prüfen."
                is SocketTimeoutException -> return "Der Server antwortet nicht (Zeitüberschreitung)."
            }
            t = t.cause
        }
        val msg = e.message?.takeIf { it.isNotBlank() } ?: e::class.simpleName ?: "Unbekannter Fehler"
        return if (msg.contains("535") || msg.contains("Authentication", ignoreCase = true)) {
            "Anmeldung beim Senden fehlgeschlagen – Passwort prüfen (bei Gmail ein App-Passwort verwenden)."
        } else {
            "Fehler: $msg"
        }
    }

    override fun disconnect(accountId: String) {
        stores.remove(accountId)?.let { runCatching { it.close() } }
    }

    // ---------- Konto prüfen ----------

    override suspend fun test(account: Account, password: String) = guard {
        withContext(Dispatchers.IO) {
            val store = connect(account, password)
            runCatching { store.close() }
            val transport = smtpSession(account).getTransport("smtp")
            transport.connect(account.smtpHost, account.smtpPort, account.username, password)
            runCatching { transport.close() }
            Unit
        }
    }

    // ---------- Ordner ----------

    override suspend fun folders(account: Account, password: String): List<FolderInfo> =
        withStore(account, password) { store ->
            store.defaultFolder.list("*").mapNotNull { f ->
                val attrs = (f as? IMAPFolder)?.attributes?.map { it.lowercase() }.orEmpty()
                if ("\\noselect" in attrs || "\\nonexistent" in attrs) return@mapNotNull null
                if ((f.type and Folder.HOLDS_MESSAGES) == 0) return@mapNotNull null
                val role = when {
                    f.fullName.equals("INBOX", ignoreCase = true) -> FolderRole.INBOX
                    "\\sent" in attrs -> FolderRole.SENT
                    "\\drafts" in attrs -> FolderRole.DRAFTS
                    "\\trash" in attrs -> FolderRole.TRASH
                    "\\junk" in attrs -> FolderRole.JUNK
                    "\\archive" in attrs -> FolderRole.ARCHIVE
                    "\\all" in attrs -> FolderRole.ALL
                    "\\flagged" in attrs -> FolderRole.FLAGGED
                    else -> guessRole(f.name)
                }
                val unread = if (role == FolderRole.INBOX || role == FolderRole.OTHER ||
                    role == FolderRole.ARCHIVE || role == FolderRole.JUNK
                ) runCatching { f.unreadMessageCount }.getOrDefault(0).coerceAtLeast(0) else 0
                val sep = runCatching { f.separator }.getOrDefault('/')
                FolderInfo(
                    accountId = account.id,
                    fullName = f.fullName,
                    name = roleName(role) ?: f.name,
                    role = role,
                    unread = unread,
                    depth = f.fullName.count { it == sep },
                )
            }
                .distinctBy { it.fullName }
                .sortedWith(compareBy<FolderInfo>({ roleOrder(it.role) }, { it.fullName.lowercase() }))
        }

    private fun guessRole(name: String): FolderRole {
        val n = name.lowercase()
        return when {
            n in setOf("sent", "sent items", "sent messages", "gesendet", "gesendete objekte", "gesendete elemente") -> FolderRole.SENT
            n in setOf("drafts", "entwürfe", "entwurf") -> FolderRole.DRAFTS
            n in setOf("trash", "papierkorb", "deleted", "deleted items", "gelöschte elemente", "bin") -> FolderRole.TRASH
            n in setOf("spam", "junk", "junk e-mail", "junk-e-mail") -> FolderRole.JUNK
            n in setOf("archive", "archives", "archiv") -> FolderRole.ARCHIVE
            else -> FolderRole.OTHER
        }
    }

    private fun roleName(role: FolderRole): String? = when (role) {
        FolderRole.INBOX -> "Posteingang"
        FolderRole.SENT -> "Gesendet"
        FolderRole.DRAFTS -> "Entwürfe"
        FolderRole.TRASH -> "Papierkorb"
        FolderRole.JUNK -> "Spam"
        FolderRole.ARCHIVE -> "Archiv"
        FolderRole.ALL -> "Alle Nachrichten"
        FolderRole.FLAGGED -> "Markiert"
        FolderRole.OTHER -> null
    }

    private fun roleOrder(role: FolderRole): Int = when (role) {
        FolderRole.INBOX -> 0
        FolderRole.DRAFTS -> 1
        FolderRole.SENT -> 2
        FolderRole.ARCHIVE -> 3
        FolderRole.ALL -> 4
        FolderRole.FLAGGED -> 5
        FolderRole.JUNK -> 6
        FolderRole.TRASH -> 7
        FolderRole.OTHER -> 8
    }

    // ---------- Nachrichten ----------

    override suspend fun messages(account: Account, password: String, folder: String, limit: Int): List<MailSummary> =
        withStore(account, password) { store ->
            val f = store.getFolder(folder) as IMAPFolder
            f.open(Folder.READ_ONLY)
            try {
                val count = f.messageCount
                if (count <= 0) {
                    emptyList()
                } else {
                    val start = maxOf(1, count - limit + 1)
                    val msgs = f.getMessages(start, count)
                    val fp = FetchProfile()
                    fp.add(FetchProfile.Item.ENVELOPE)
                    fp.add(FetchProfile.Item.FLAGS)
                    fp.add(FetchProfile.Item.CONTENT_INFO)
                    fp.add(UIDFolder.FetchProfileItem.UID)
                    f.fetch(msgs, fp)
                    msgs.mapNotNull { m -> runCatching { summary(account, f, m as MimeMessage) }.getOrNull() }
                        .sortedByDescending { it.date }
                }
            } finally {
                if (f.isOpen) runCatching { f.close(false) }
            }
        }

    private fun summary(a: Account, f: IMAPFolder, m: MimeMessage): MailSummary {
        val from = m.from?.firstOrNull() as? InternetAddress
        val to = m.getRecipients(Message.RecipientType.TO)?.firstOrNull() as? InternetAddress
        return MailSummary(
            ref = MailRef(a.id, f.fullName, f.getUID(m)),
            fromName = from?.personal?.takeIf { it.isNotBlank() } ?: from?.address ?: "Unbekannt",
            fromAddress = from?.address.orEmpty(),
            toName = to?.personal?.takeIf { it.isNotBlank() } ?: to?.address.orEmpty(),
            subject = m.subject?.takeIf { it.isNotBlank() } ?: NO_SUBJECT,
            date = (m.sentDate ?: m.receivedDate)?.time ?: 0L,
            seen = m.isSet(Flags.Flag.SEEN),
            flagged = m.isSet(Flags.Flag.FLAGGED),
            hasAttachments = runCatching { m.isMimeType("multipart/mixed") }.getOrDefault(false),
            messageId = runCatching { m.messageID }.getOrNull(),
        )
    }

    private class Parsed {
        var text: String? = null
        var html: String? = null
        val attachments = mutableListOf<AttachmentInfo>()
        val inline = mutableMapOf<String, ByteArray>()
        var inlineBytes = 0
    }

    private fun walk(p: Part, path: List<Int>, out: Parsed) {
        val disposition = runCatching { p.disposition }.getOrNull()
        val fileName = runCatching { p.fileName?.let { MimeUtility.decodeText(it) } }.getOrNull()
        when {
            p.isMimeType("multipart/*") -> {
                val mp = p.content as Multipart
                for (i in 0 until mp.count) walk(mp.getBodyPart(i), path + i, out)
            }
            p.isMimeType("image/*") && !Part.ATTACHMENT.equals(disposition, ignoreCase = true) &&
                contentId(p) != null && out.inlineBytes < MAX_INLINE_TOTAL -> {
                // eingebettetes Bild (cid:) für die Anzeige in der Mail
                val bytes = runCatching { p.inputStream.use { it.readBytes() } }.getOrNull()
                if (bytes != null && bytes.size <= MAX_INLINE_ONE) {
                    out.inline[contentId(p)!!] = bytes
                    out.inlineBytes += bytes.size
                }
            }
            p.isMimeType("message/rfc822") -> {
                out.attachments += AttachmentInfo(fileName ?: "Nachricht.eml", p.size, path)
            }
            Part.ATTACHMENT.equals(disposition, ignoreCase = true) || fileName != null -> {
                out.attachments += AttachmentInfo(fileName ?: "Anhang", p.size, path)
            }
            p.isMimeType("text/plain") && out.text == null -> out.text = p.content?.toString()
            p.isMimeType("text/html") && out.html == null -> out.html = p.content?.toString()
        }
    }

    private fun contentId(p: Part): String? =
        runCatching { p.getHeader("Content-ID")?.firstOrNull() }.getOrNull()
            ?.trim()?.removePrefix("<")?.removeSuffix(">")?.takeIf { it.isNotBlank() }

    private fun addressText(addrs: Array<Address>?): String =
        addrs.orEmpty().joinToString(", ") { addr ->
            (addr as? InternetAddress)?.toUnicodeString() ?: addr.toString()
        }

    private fun emails(addrs: Array<Address>?): List<String> =
        addrs.orEmpty().mapNotNull { (it as? InternetAddress)?.address }

    override suspend fun detail(account: Account, password: String, ref: MailRef): MailDetail =
        withStore(account, password) { store ->
            val f = store.getFolder(ref.folder) as IMAPFolder
            f.open(Folder.READ_WRITE)
            try {
                val m = f.getMessageByUID(ref.uid) as? MimeMessage
                    ?: throw MailError("Die Nachricht wurde nicht gefunden (evtl. verschoben oder gelöscht).")
                val parsed = Parsed()
                walk(m, emptyList(), parsed)
                if (!m.isSet(Flags.Flag.SEEN)) runCatching { m.setFlag(Flags.Flag.SEEN, true) }
                val body = parsed.text?.takeIf { it.isNotBlank() }
                    ?: parsed.html?.let(::htmlToText)
                    ?: ""
                MailDetail(
                    summary = summary(account, f, m).copy(seen = true),
                    toText = addressText(m.getRecipients(Message.RecipientType.TO)),
                    ccText = addressText(m.getRecipients(Message.RecipientType.CC)),
                    toAddresses = emails(m.getRecipients(Message.RecipientType.TO)),
                    ccAddresses = emails(m.getRecipients(Message.RecipientType.CC)),
                    replyTo = (m.replyTo?.firstOrNull() as? InternetAddress)?.address,
                    body = body.replace("\r\n", "\n"),
                    attachments = parsed.attachments,
                    references = m.getHeader("References")?.firstOrNull(),
                    html = parsed.html,
                    inlineImages = parsed.inline,
                )
            } finally {
                if (f.isOpen) runCatching { f.close(false) }
            }
        }

    private fun <T> withMessage(store: Store, ref: MailRef, expunge: Boolean, block: (IMAPFolder, Message) -> T): T? {
        val f = store.getFolder(ref.folder) as IMAPFolder
        f.open(Folder.READ_WRITE)
        try {
            val m = f.getMessageByUID(ref.uid) ?: return null
            return block(f, m)
        } finally {
            if (f.isOpen) runCatching { f.close(expunge) }
        }
    }

    override suspend fun setSeen(account: Account, password: String, ref: MailRef, seen: Boolean) {
        withStore(account, password) { store ->
            withMessage(store, ref, false) { _, m -> m.setFlag(Flags.Flag.SEEN, seen) }
        }
    }

    override suspend fun setFlagged(account: Account, password: String, ref: MailRef, flagged: Boolean) {
        withStore(account, password) { store ->
            withMessage(store, ref, false) { _, m -> m.setFlag(Flags.Flag.FLAGGED, flagged) }
        }
    }

    override suspend fun move(account: Account, password: String, ref: MailRef, targetFolder: String) {
        withStore(account, password) { store ->
            withMessage(store, ref, true) { f, m -> f.moveMessages(arrayOf(m), store.getFolder(targetFolder)) }
        }
    }

    override suspend fun deleteForever(account: Account, password: String, ref: MailRef) {
        withStore(account, password) { store ->
            withMessage(store, ref, true) { _, m -> m.setFlag(Flags.Flag.DELETED, true) }
        }
    }

    override suspend fun attachment(account: Account, password: String, ref: MailRef, path: List<Int>): ByteArray =
        withStore(account, password) { store ->
            withMessage(store, ref, false) { _, m ->
                var part: Part = m
                for (index in path) {
                    part = (part.content as Multipart).getBodyPart(index)
                }
                part.inputStream.use { it.readBytes() }
            } ?: throw MailError("Die Nachricht wurde nicht gefunden.")
        }

    // ---------- Senden ----------

    override suspend fun send(account: Account, password: String, draft: Draft, sentFolder: String?) {
        val message = guard {
            withContext(Dispatchers.IO) {
                val session = smtpSession(account)
                val msg = MimeMessage(session)
                msg.setFrom(InternetAddress(account.email, account.displayName.ifBlank { null }, "UTF-8"))
                msg.setRecipients(Message.RecipientType.TO, parseAddresses(draft.to))
                if (draft.cc.isNotBlank()) msg.setRecipients(Message.RecipientType.CC, parseAddresses(draft.cc))
                msg.setSubject(draft.subject, "UTF-8")
                draft.inReplyTo?.let { msg.setHeader("In-Reply-To", it) }
                draft.references?.let { msg.setHeader("References", it) }
                msg.setHeader("X-Mailer", "JaaHu 0.3.0")
                if (draft.attachments.isEmpty()) {
                    msg.setText(draft.body, "UTF-8")
                } else {
                    val multipart = MimeMultipart()
                    multipart.addBodyPart(MimeBodyPart().apply { setText(draft.body, "UTF-8") })
                    draft.attachments.forEach { att ->
                        multipart.addBodyPart(MimeBodyPart().apply {
                            dataHandler = DataHandler(ByteArrayDataSource(att.bytes, att.mime))
                            fileName = att.name
                            disposition = Part.ATTACHMENT
                        })
                    }
                    msg.setContent(multipart)
                }
                msg.sentDate = Date()
                msg.saveChanges()
                val transport = session.getTransport("smtp")
                transport.connect(account.smtpHost, account.smtpPort, account.username, password)
                try {
                    transport.sendMessage(msg, msg.allRecipients)
                } finally {
                    runCatching { transport.close() }
                }
                msg
            }
        }
        // Gmail legt gesendete Mails selbst ab, bei anderen Anbietern kopieren wir sie in "Gesendet".
        if (sentFolder != null && account.provider != Provider.GMAIL) {
            runCatching {
                withStore(account, password) { store ->
                    message.setFlag(Flags.Flag.SEEN, true)
                    store.getFolder(sentFolder).appendMessages(arrayOf(message))
                }
            }
        }
    }

    private fun parseAddresses(text: String): Array<InternetAddress> {
        val cleaned = text.replace(';', ',').trim().trimEnd(',')
        val list = InternetAddress.parse(cleaned, false)
        if (list.isEmpty()) throw MailError("Bitte mindestens eine gültige E-Mail-Adresse eintragen.")
        return list
    }
}
