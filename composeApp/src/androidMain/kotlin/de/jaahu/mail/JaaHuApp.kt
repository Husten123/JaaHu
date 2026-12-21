package de.jaahu.mail

import android.app.Application
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Merkt sich Abstürze in einer Datei, damit sie in den Einstellungen angezeigt werden können. */
class JaaHuApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val time = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.GERMAN).format(Date())
                val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull()
                File(filesDir, CRASH_FILE).writeText("JaaHu $version – $time – Thread ${thread.name}\n$sw")
            }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        const val CRASH_FILE = "last_crash.txt"
    }
}
