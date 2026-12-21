package de.jaahu.mail

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import de.jaahu.mail.data.ImapIdleWatcher
import de.jaahu.mail.data.JakartaMailService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Push: hält pro Konto eine IMAP-IDLE-Verbindung zum Posteingang offen.
 * Neue Mails werden so innerhalb von Sekunden gemeldet – auch wenn JaaHu geschlossen ist.
 */
class MailPushService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val watchers = ConcurrentHashMap<String, ImapIdleWatcher>()
    private val pending = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    override fun onBind(intent: Intent?): IBinder? = null

    private var foreground = false

    override fun onCreate() {
        super.onCreate()
        try {
            MailNotifications.createChannels(this)
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
            ServiceCompat.startForeground(this, MailNotifications.PUSH_ID, MailNotifications.pushNotification(this), type)
            foreground = true
        } catch (e: Exception) {
            // Android hat den Start im Hintergrund nicht erlaubt – beim nächsten Öffnen der App klappt es.
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!foreground) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            reload()
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    /** Verbindungen passend zu den eingerichteten Konten (neu) aufbauen. */
    private fun reload() {
        watchers.values.forEach { it.stop() }
        watchers.clear()
        val platform = AndroidPlatform.get(this)
        val accounts = MailNotifications.accounts(platform)
        if (accounts.isEmpty()) {
            stopSelf()
            return
        }
        val mail = platform.mail as? JakartaMailService ?: return
        accounts.forEach { account ->
            val pw = platform.storage.getSecret("pw_${account.id}").orEmpty()
            val watcher = ImapIdleWatcher(
                name = account.id.take(8),
                openStore = { mail.openStore(account, pw) },
                onChange = { onNewMail(account.id) },
            )
            watchers[account.id] = watcher
            watcher.start()
        }
    }

    /** Neue Mails kurz bündeln (z. B. mehrere auf einmal) und dann melden. */
    private fun onNewMail(accountId: String) {
        if (!foreground) return
        pending[accountId]?.cancel()
        pending[accountId] = scope.launch {
            delay(1200)
            val platform = AndroidPlatform.get(this@MailPushService)
            val account = MailNotifications.accounts(platform).firstOrNull { it.id == accountId } ?: return@launch
            runCatching { MailNotifications.checkAccount(this@MailPushService, platform, account) }
        }
    }

    override fun onDestroy() {
        watchers.values.forEach { it.stop() }
        watchers.clear()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, MailPushService::class.java)) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, MailPushService::class.java)) }
        }
    }
}

/** Startet den Push-Dienst nach dem Einschalten des Handys bzw. nach einem App-Update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val platform = AndroidPlatform.get(context)
        val settings = MailNotifications.settings(platform)
        if (settings.push && MailNotifications.accounts(platform).isNotEmpty()) {
            MailPushService.start(context.applicationContext)
        }
    }
}
