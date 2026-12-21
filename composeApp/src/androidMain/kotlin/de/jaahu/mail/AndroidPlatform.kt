package de.jaahu.mail

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import de.jaahu.mail.data.FileStorage
import de.jaahu.mail.data.ImageFetcher
import de.jaahu.mail.data.JakartaMailService
import de.jaahu.mail.data.MailService
import de.jaahu.mail.data.Platform
import de.jaahu.mail.data.Storage
import de.jaahu.mail.data.UpdateResult
import de.jaahu.mail.data.safeFileName
import de.jaahu.mail.data.uniqueFile
import de.jaahu.mail.model.MailRef
import de.jaahu.mail.model.SavedFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class AndroidPlatform private constructor(context: Context) : Platform {

    private val ctx = context.applicationContext

    override val mail: MailService = JakartaMailService()
    override val storage: Storage = FileStorage(ctx.filesDir) { keystoreKey() }
    override val canOpenFiles: Boolean = Build.VERSION.SDK_INT >= 29

    private val updater by lazy { AndroidUpdater(ctx, storage) }

    // ---------- Push & Benachrichtigungen ----------

    /** true, solange JaaHu sichtbar ist (dann keine Benachrichtigungen). */
    @Volatile
    var appVisible: Boolean = false

    private val pushes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override val mailPushes: Flow<Unit> = pushes

    /** Meldet der geöffneten App, dass sich im Postfach etwas geändert hat. */
    fun signalPush() {
        pushes.tryEmit(Unit)
    }

    override val supportsPush: Boolean = true

    override fun setPushEnabled(enabled: Boolean) {
        if (enabled) MailPushService.start(ctx) else MailPushService.stop(ctx)
    }

    override fun onAccountsChanged() {
        if (MailNotifications.settings(this).push && MailNotifications.accounts(this).isNotEmpty()) {
            MailPushService.start(ctx) // lädt die Konten neu
        }
    }

    private val openRequest = MutableStateFlow<MailRef?>(null)
    override val openRequests: StateFlow<MailRef?> = openRequest

    fun requestOpen(ref: MailRef) {
        openRequest.value = ref
    }

    override fun clearOpenRequest() {
        openRequest.value = null
    }

    override val supportsUpdates: Boolean = true
    override val needsUpdateToken: Boolean = false
    override val updateHint: String = "Die neue Version wird geladen und zur Installation angeboten"

    override suspend fun loadImage(url: String): ByteArray? = ImageFetcher.load(url)

    override suspend fun checkForUpdate(): UpdateResult = withContext(Dispatchers.IO) { updater.check() }

    override suspend fun startUpdate() {
        val apk = withContext(Dispatchers.IO) { updater.download() }
        updater.install(apk)
    }

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override suspend fun saveFile(name: String, bytes: ByteArray): SavedFile = withContext(Dispatchers.IO) {
        val safe = safeFileName(name)
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safe)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/JaaHu")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Datei konnte nicht gespeichert werden.")
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("Datei konnte nicht gespeichert werden.")
            SavedFile(uri.toString(), "Gespeichert in Download/JaaHu")
        } else {
            val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: ctx.filesDir
            val file = uniqueFile(dir, safe)
            file.writeBytes(bytes)
            SavedFile(file.absolutePath, "Gespeichert: ${file.absolutePath}")
        }
    }

    override fun lastCrash(): String? =
        java.io.File(ctx.filesDir, JaaHuApp.CRASH_FILE).takeIf { it.exists() }?.readText()

    override fun clearCrash() {
        java.io.File(ctx.filesDir, JaaHuApp.CRASH_FILE).delete()
    }

    override fun openUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(intent) }
    }

    override fun openFile(path: String) {
        if (!path.startsWith("content://")) return
        val uri = Uri.parse(path)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, ctx.contentResolver.getType(uri) ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(Intent.createChooser(intent, "Öffnen mit").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    companion object {
        private const val KEY_ALIAS = "jaahu_secrets"

        @Volatile
        private var instance: AndroidPlatform? = null

        /** Eine gemeinsame Instanz für App und Hintergrunddienst. */
        fun get(context: Context): AndroidPlatform =
            instance ?: synchronized(this) {
                instance ?: AndroidPlatform(context.applicationContext).also { instance = it }
            }
    }
}
