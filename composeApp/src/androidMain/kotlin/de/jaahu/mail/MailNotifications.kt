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
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.jaahu.mail.data.NewMail
import de.jaahu.mail.data.NewMailTracker
import de.jaahu.mail.model.Account
import de.jaahu.mail.model.Settings
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

/** Benachrichtigungen über neue Mails auf dem Handy. */
object MailNotifications {

    private const val CHANNEL_ID = "neue_mails"
    private const val WORK_NAME = "jaahu-mail-check"

    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val channel = NotificationChannel(CHANNEL_ID, "Neue Mails", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Meldet neue Mails in deinen Posteingängen"
        }
        ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    /** Prüft alle 15 Minuten im Hintergrund (Android erlaubt nicht öfter). */
    fun schedule(ctx: Context) {
        val request = PeriodicWorkRequestBuilder<MailCheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun show(ctx: Context, accountId: String, mails: List<NewMail>) {
        if (mails.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val open = PendingIntent.getActivity(
            ctx, accountId.hashCode(),
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mail)
            .setColor(0xFFDC0103.toInt())
            .setAutoCancel(true)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_EMAIL)
        if (mails.size == 1) {
            val m = mails.first()
            builder.setContentTitle(m.from)
                .setContentText(m.subject)
                .setSubText(m.accountLabel)
                .setStyle(NotificationCompat.BigTextStyle().bigText(m.subject))
        } else {
            val style = NotificationCompat.InboxStyle()
            mails.forEach { style.addLine("${it.from}: ${it.subject}") }
            builder.setContentTitle("${mails.size} neue Mails")
                .setContentText(mails.joinToString(", ") { it.from })
                .setSubText(mails.first().accountLabel)
                .setNumber(mails.size)
                .setStyle(style)
        }
        runCatching { NotificationManagerCompat.from(ctx).notify(accountId.hashCode(), builder.build()) }
    }
}

/** Hintergrundprüfung auf neue Mails. */
class MailCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val platform = AndroidPlatform.get(applicationContext)
        val json = Json { ignoreUnknownKeys = true }
        val settings = platform.storage.read("settings.json")
            ?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings()
        if (!settings.notifications) return Result.success()
        val accounts = platform.storage.read("accounts.json")
            ?.let { runCatching { json.decodeFromString<List<Account>>(it) }.getOrNull() }.orEmpty()
        val tracker = NewMailTracker(platform.storage)
        for (a in accounts) {
            runCatching {
                val pw = platform.storage.getSecret("pw_${a.id}").orEmpty()
                val inbox = platform.mail.messages(a, pw, "INBOX", 25)
                val fresh = tracker.fresh(a.id, inbox)
                MailNotifications.show(
                    applicationContext, a.id,
                    fresh.take(6).map { NewMail(a.id, a.label, it.fromName, it.subject) },
                )
            }
        }
        accounts.forEach { platform.mail.disconnect(it.id) }
        return Result.success()
    }
}
