package de.jaahu.mail

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.jaahu.mail.data.NewMailTracker
import de.jaahu.mail.model.Account
import de.jaahu.mail.model.MailSummary
import de.jaahu.mail.model.Settings
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

/** Benachrichtigungen über neue Mails auf dem Handy – eine pro Mail, gebündelt, mit Schnellaktionen. */
object MailNotifications {

    const val CHANNEL_MAIL = "neue_mails"
    const val CHANNEL_PUSH = "push_status"
    private const val GROUP = "de.jaahu.mail.NEUE_MAILS"
    private const val SUMMARY_ID = 1
    const val PUSH_ID = 2
    private const val WORK_NAME = "jaahu-mail-check"

    const val EXTRA_ACCOUNT = "jaahu.account"
    const val EXTRA_FOLDER = "jaahu.folder"
    const val EXTRA_UID = "jaahu.uid"
    const val EXTRA_NOTIF = "jaahu.notif"
    const val KEY_REPLY = "jaahu.reply"

    private val json = Json { ignoreUnknownKeys = true }

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MAIL, "Neue Mails", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Meldet neue Mails in deinen Posteingängen"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PUSH, "Push-Verbindung", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Dauer-Hinweis, solange JaaHu auf neue Mails wartet. Kann ausgeblendet werden."
                setShowBadge(false)
            },
        )
    }

    /** Reserve: prüft zusätzlich alle 15 Minuten im Hintergrund (Android erlaubt nicht öfter). */
    fun schedule(ctx: Context) {
        val request = PeriodicWorkRequestBuilder<MailCheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun settings(platform: AndroidPlatform): Settings =
        platform.storage.read("settings.json")?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() }
            ?: Settings()

    fun accounts(platform: AndroidPlatform): List<Account> =
        platform.storage.read("accounts.json")
            ?.let { runCatching { json.decodeFromString<List<Account>>(it) }.getOrNull() }.orEmpty()

    /** Posteingang eines Kontos prüfen und neue Mails melden. */
    suspend fun checkAccount(ctx: Context, platform: AndroidPlatform, account: Account) {
        val pw = platform.storage.getSecret("pw_${account.id}").orEmpty()
        val inbox = platform.mail.messages(account, pw, "INBOX", 25)
        val fresh = NewMailTracker(platform.storage).fresh(account.id, inbox)
        if (fresh.isNotEmpty()) {
            if (settings(platform).notifications && !platform.appVisible) {
                fresh.take(8).forEach { show(ctx, account, it) }
            }
            platform.signalPush()
        }
    }

    private fun canPost(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notificationId(accountId: String, uid: Long): Int = (accountId.hashCode() * 31 + uid.hashCode()) or 0x100

    private fun actionIntent(ctx: Context, action: String, account: Account, m: MailSummary, id: Int): Intent =
        Intent(ctx, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_ACCOUNT, account.id)
            putExtra(EXTRA_FOLDER, m.ref.folder)
            putExtra(EXTRA_UID, m.ref.uid)
            putExtra(EXTRA_NOTIF, id)
        }

    /** Eine Mail – mit Spam · Löschen · Antworten; Tippen öffnet genau diese Mail. */
    fun show(ctx: Context, account: Account, m: MailSummary) {
        if (!canPost(ctx)) return
        val id = notificationId(account.id, m.ref.uid)

        val open = PendingIntent.getActivity(
            ctx, id,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_ACCOUNT, account.id)
                .putExtra(EXTRA_FOLDER, m.ref.folder)
                .putExtra(EXTRA_UID, m.ref.uid),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun broadcast(action: String, code: Int, mutable: Boolean = false) = PendingIntent.getBroadcast(
            ctx, id * 4 + code, actionIntent(ctx, action, account, m, id),
            (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE) or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val replyInput = RemoteInput.Builder(KEY_REPLY).setLabel("Antwort an ${m.fromName}").build()
        val replyAction = NotificationCompat.Action.Builder(0, "Antworten", broadcast(NotificationActionReceiver.ACTION_REPLY, 3, mutable = true))
            .addRemoteInput(replyInput)
            .setAllowGeneratedReplies(false)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .build()

        val notification = NotificationCompat.Builder(ctx, CHANNEL_MAIL)
            .setSmallIcon(R.drawable.ic_stat_mail)
            .setColor(0xFFDC0103.toInt())
            .setContentTitle(m.fromName)
            .setContentText(m.subject)
            .setSubText(account.label)
            .setStyle(NotificationCompat.BigTextStyle().bigText(m.subject))
            .setWhen(m.date.takeIf { it > 0 } ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_EMAIL)
            .setGroup(GROUP)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Spam", broadcast(NotificationActionReceiver.ACTION_SPAM, 1))
            .addAction(0, "Löschen", broadcast(NotificationActionReceiver.ACTION_DELETE, 2))
            .addAction(replyAction)
            .build()

        val summary = NotificationCompat.Builder(ctx, CHANNEL_MAIL)
            .setSmallIcon(R.drawable.ic_stat_mail)
            .setColor(0xFFDC0103.toInt())
            .setContentTitle("Neue Mails")
            .setStyle(NotificationCompat.InboxStyle().setSummaryText("JaaHu"))
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    ctx, SUMMARY_ID, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()

        runCatching {
            val nm = NotificationManagerCompat.from(ctx)
            nm.notify(id, notification)
            nm.notify(SUMMARY_ID, summary)
        }
    }

    /** Kurze Rückmeldung in der Benachrichtigung (z. B. „Antwort gesendet“), danach weg. */
    fun showDone(ctx: Context, id: Int, text: String) {
        if (!canPost(ctx)) return
        val n = NotificationCompat.Builder(ctx, CHANNEL_MAIL)
            .setSmallIcon(R.drawable.ic_stat_mail)
            .setColor(0xFFDC0103.toInt())
            .setContentTitle(text)
            .setGroup(GROUP)
            .setSilent(true)
            .setTimeoutAfter(4000)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    fun cancel(ctx: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(ctx).cancel(id) }
    }

    /** Dauer-Hinweis des Push-Dienstes. */
    fun pushNotification(ctx: Context): android.app.Notification =
        NotificationCompat.Builder(ctx, CHANNEL_PUSH)
            .setSmallIcon(R.drawable.ic_stat_mail)
            .setColor(0xFFDC0103.toInt())
            .setContentTitle("JaaHu wartet auf neue Mails")
            .setContentText("Neue Mails kommen sofort an. Ausschalten: Einstellungen → Push")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(
                PendingIntent.getActivity(
                    ctx, PUSH_ID, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
}

/** Reserve-Prüfung alle 15 Minuten, falls die Push-Verbindung einmal hängt. */
class MailCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val platform = AndroidPlatform.get(applicationContext)
        if (!MailNotifications.settings(platform).notifications) return Result.success()
        for (a in MailNotifications.accounts(platform)) {
            runCatching { MailNotifications.checkAccount(applicationContext, platform, a) }
        }
        return Result.success()
    }
}
