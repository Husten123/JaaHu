package de.jaahu.mail.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Speichert Einstellungen als Dateien. Passwörter werden mit AES-GCM verschlüsselt
 * (Schlüssel: Android-Keystore bzw. eigene Schlüsseldatei am PC).
 */
class FileStorage(
    private val dir: File,
    keyProvider: () -> SecretKey,
) : Storage {

    private val secretKey: SecretKey by lazy(keyProvider)
    private val json = Json { ignoreUnknownKeys = true }
    private var secretsCache: MutableMap<String, String>? = null

    init {
        dir.mkdirs()
    }

    override fun read(name: String): String? =
        File(dir, name).takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }

    @Synchronized
    override fun write(name: String, text: String) {
        val target = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
        }
    }

    @Synchronized
    private fun secrets(): MutableMap<String, String> =
        secretsCache ?: runCatching {
            json.decodeFromString<Map<String, String>>(read(SECRETS) ?: "{}")
        }.getOrDefault(emptyMap()).toMutableMap().also { secretsCache = it }

    @Synchronized
    override fun getSecret(key: String): String? =
        secrets()[key]?.let { runCatching { decrypt(it) }.getOrNull() }

    @Synchronized
    override fun setSecret(key: String, value: String?) {
        val map = secrets()
        if (value == null) map.remove(key) else map[key] = encrypt(value)
        write(SECRETS, json.encodeToString(map.toMap()))
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(byteArrayOf(iv.size.toByte()) + iv + data)
    }

    private fun decrypt(encoded: String): String {
        val raw = Base64.getDecoder().decode(encoded)
        val ivLen = raw[0].toInt()
        val iv = raw.copyOfRange(1, 1 + ivLen)
        val data = raw.copyOfRange(1 + ivLen, raw.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    private companion object {
        const val SECRETS = "secrets.json"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/** Dateinamen bereinigen, damit sie auf jedem System gespeichert werden können. */
fun safeFileName(name: String): String =
    name.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_").trim().ifBlank { "Anhang" }.take(150)

fun uniqueFile(dir: File, name: String): File {
    var file = File(dir, name)
    if (!file.exists()) return file
    val base = name.substringBeforeLast('.', name)
    val ext = name.substringAfterLast('.', "").let { if (it.isEmpty() || it == name) "" else ".$it" }
    var i = 2
    while (file.exists()) {
        file = File(dir, "$base ($i)$ext")
        i++
    }
    return file
}
