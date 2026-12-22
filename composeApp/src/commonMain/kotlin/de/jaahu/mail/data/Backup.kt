package de.jaahu.mail.data

import de.jaahu.mail.model.Account
import de.jaahu.mail.model.Settings
import kotlinx.serialization.Serializable

/** Inhalt einer Kontensicherung (wird verschlüsselt gespeichert). */
@Serializable
data class BackupData(
    val version: Int = 1,
    val accounts: List<BackupAccount>,
    val settings: Settings? = null,
)

@Serializable
data class BackupAccount(val account: Account, val password: String)

/** Verschlüsselt die Sicherung mit einem selbst gewählten Passwort (AES-256-GCM, PBKDF2). */
expect object BackupCrypto {
    fun encrypt(text: String, password: String): ByteArray
    /** null, wenn das Passwort falsch ist oder die Datei keine JaaHu-Sicherung ist. */
    fun decrypt(data: ByteArray, password: String): String?
}
