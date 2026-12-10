package de.jaahu.mail.model

import kotlinx.serialization.Serializable

@Serializable
enum class Provider(val label: String) {
    GMAIL("Gmail"),
    INFOMANIAK("Infomaniak"),
    OTHER("Andere"),
}

@Serializable
enum class Security(val label: String) {
    SSL("SSL/TLS"),
    STARTTLS("STARTTLS"),
}

@Serializable
data class Account(
    val id: String,
    val label: String,
    val displayName: String,
    val email: String,
    val provider: Provider,
    val imapHost: String,
    val imapPort: Int,
    val smtpHost: String,
    val smtpPort: Int,
    val smtpSecurity: Security,
    val username: String,
    val color: Long,
)

@Serializable
data class Settings(
    val theme: String = "hell",
)

enum class FolderRole { INBOX, SENT, DRAFTS, TRASH, JUNK, ARCHIVE, ALL, FLAGGED, OTHER }

data class FolderInfo(
    val accountId: String,
    val fullName: String,
    val name: String,
    val role: FolderRole,
    val unread: Int,
    val depth: Int,
)

data class MailRef(
    val accountId: String,
    val folder: String,
    val uid: Long,
)

data class MailSummary(
    val ref: MailRef,
    val fromName: String,
    val fromAddress: String,
    val toName: String,
    val subject: String,
    val date: Long,
    val seen: Boolean,
    val flagged: Boolean,
    val hasAttachments: Boolean,
    val messageId: String?,
)

data class AttachmentInfo(
    val name: String,
    val size: Int,
    val path: List<Int>,
)

data class MailDetail(
    val summary: MailSummary,
    val toText: String,
    val ccText: String,
    val toAddresses: List<String>,
    val ccAddresses: List<String>,
    val replyTo: String?,
    val body: String,
    val attachments: List<AttachmentInfo>,
    val references: String?,
)

class OutAttachment(
    val name: String,
    val bytes: ByteArray,
    val mime: String = "application/octet-stream",
)

data class Draft(
    val to: String,
    val cc: String,
    val subject: String,
    val body: String,
    val inReplyTo: String?,
    val references: String?,
    val attachments: List<OutAttachment>,
)

data class SavedFile(
    val path: String,
    val message: String,
)
