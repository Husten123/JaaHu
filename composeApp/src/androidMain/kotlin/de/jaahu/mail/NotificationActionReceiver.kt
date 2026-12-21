package de.jaahu.mail

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import de.jaahu.mail.data.quoteForReply
import de.jaahu.mail.data.withPrefix
import de.jaahu.mail.model.Draft
import de.jaahu.mail.model.FolderRole
import de.jaahu.mail.model.MailRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Schnellaktionen aus der Benachrichtigung: Spam, Löschen, Antworten – ohne die App zu öffnen. */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val accountId = intent.getStringExtra(MailNotifications.EXTRA_ACCOUNT) ?: return
        val folder = intent.getStringExtra(MailNotifications.EXTRA_FOLDER) ?: "INBOX"
        val uid = intent.getLongExtra(MailNotifications.EXTRA_UID, -1L)
        val notifId = intent.getIntExtra(MailNotifications.EXTRA_NOTIF, 0)
        if (uid < 0) return
        val replyText = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(MailNotifications.KEY_REPLY)?.toString()?.trim()
        val action = intent.action ?: return
        val ctx = context.applicationContext
        val pending = goAsync()

        scope.launch {
            val platform = AndroidPlatform.get(ctx)
            try {
                val account = MailNotifications.accounts(platform).firstOrNull { it.id == accountId }
                    ?: error("Konto nicht gefunden")
                val pw = platform.storage.getSecret("pw_${account.id}").orEmpty()
                val ref = MailRef(account.id, folder, uid)
                when (action) {
                    ACTION_SPAM, ACTION_DELETE -> {
                        MailNotifications.cancel(ctx, notifId)
                        val folders = platform.mail.folders(account, pw)
                        val role = if (action == ACTION_SPAM) FolderRole.JUNK else FolderRole.TRASH
                        val target = folders.firstOrNull { it.role == role }
                        if (target != null && target.fullName != folder) {
                            platform.mail.move(account, pw, ref, target.fullName)
                        } else if (action == ACTION_DELETE) {
                            platform.mail.deleteForever(account, pw, ref)
                        } else {
                            error("Kein Spam-Ordner gefunden")
                        }
                    }
                    ACTION_REPLY -> {
                        if (replyText.isNullOrBlank()) {
                            MailNotifications.showDone(ctx, notifId, "Keine Antwort eingegeben")
                        } else {
                            val d = platform.mail.detail(account, pw, ref)
                            val s = d.summary
                            val sent = platform.mail.folders(account, pw).firstOrNull { it.role == FolderRole.SENT }?.fullName
                            platform.mail.send(
                                account, pw,
                                Draft(
                                    to = d.replyTo ?: s.fromAddress,
                                    cc = "",
                                    subject = withPrefix("Re: ", s.subject),
                                    body = replyText + quoteForReply(d),
                                    inReplyTo = s.messageId,
                                    references = listOfNotNull(d.references, s.messageId).joinToString(" ").ifBlank { null },
                                    attachments = emptyList(),
                                ),
                                sent,
                            )
                            MailNotifications.showDone(ctx, notifId, "Antwort an ${s.fromName} gesendet")
                        }
                    }
                }
                platform.signalPush()
            } catch (e: Throwable) {
                MailNotifications.showDone(ctx, notifId, "Hat nicht geklappt: ${e.message ?: "Fehler"}")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SPAM = "de.jaahu.mail.action.SPAM"
        const val ACTION_DELETE = "de.jaahu.mail.action.DELETE"
        const val ACTION_REPLY = "de.jaahu.mail.action.REPLY"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
