package de.jaahu.mail

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

/**
 * Häufige Prüfung im Hintergrund (z. B. jede Minute) über einen Android-Wecker.
 * Ruht das Handy (Bildschirm aus, liegt still), bremst Android das selbst auf etwa
 * alle 10–15 Minuten – das schont den Akku und lässt sich von keiner App umgehen.
 */
object MailAlarm {
    private const val REQUEST = 7
    private const val QUICK_WORK = "jaahu-mail-quick"

    private fun pending(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, REQUEST, Intent(ctx, MailAlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Nächste Prüfung planen – oder abschalten, wenn die 15-Minuten-Prüfung reicht. */
    fun schedule(ctx: Context) {
        val app = ctx.applicationContext
        runCatching {
            val am = app.getSystemService(AlarmManager::class.java) ?: return
            val platform = AndroidPlatform.get(app)
            val settings = MailNotifications.settings(platform)
            val minutes = settings.checkMinutes
            if (!settings.notifications || minutes >= 15 || MailNotifications.accounts(platform).isEmpty()) {
                am.cancel(pending(app))
                return
            }
            am.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + minutes * 60_000L,
                pending(app),
            )
        }
    }

    /** Eine Prüfung jetzt anstoßen (läuft als kurze Hintergrundarbeit). */
    fun checkNow(ctx: Context) {
        val request = OneTimeWorkRequestBuilder<MailCheckWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(QUICK_WORK, ExistingWorkPolicy.KEEP, request)
    }
}

class MailAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            MailAlarm.schedule(context)
            MailAlarm.checkNow(context)
        }
    }
}
