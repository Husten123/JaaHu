package de.jaahu.mail

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import de.jaahu.mail.model.MailRef
import de.jaahu.mail.ui.App

class MainActivity : ComponentActivity() {

    private val platform by lazy { AndroidPlatform.get(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        MailNotifications.createChannels(this)
        MailNotifications.schedule(this)
        MailAlarm.schedule(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        if (savedInstanceState == null) handleOpen(intent)

        setContent {
            val p = remember { platform }
            App(p)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpen(intent)
    }

    override fun onStart() {
        super.onStart()
        platform.appVisible = true
    }

    override fun onStop() {
        platform.appVisible = false
        super.onStop()
    }

    /** Tippen auf eine Benachrichtigung: genau diese Mail öffnen. */
    private fun handleOpen(intent: Intent?) {
        val i = intent ?: return
        val account = i.getStringExtra(MailNotifications.EXTRA_ACCOUNT) ?: return
        val uid = i.getLongExtra(MailNotifications.EXTRA_UID, -1L)
        if (uid < 0) return
        val folder = i.getStringExtra(MailNotifications.EXTRA_FOLDER) ?: "INBOX"
        MailNotifications.cancel(this, MailNotifications.notificationId(account, uid))
        platform.requestOpen(MailRef(account, folder, uid))
        i.removeExtra(MailNotifications.EXTRA_UID)
    }
}
