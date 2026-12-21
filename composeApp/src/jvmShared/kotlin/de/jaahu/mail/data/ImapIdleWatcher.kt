package de.jaahu.mail.data

import jakarta.mail.Folder
import jakarta.mail.MessagingException
import jakarta.mail.Store
import org.eclipse.angus.mail.imap.IMAPFolder

/**
 * Push über IMAP IDLE: hält eine eigene Verbindung zum Posteingang offen. Der Server meldet
 * neue Mails sofort, dann wird [onChange] aufgerufen. Läuft in einem eigenen Thread,
 * verbindet sich bei Abbrüchen selbst neu und frischt die Verbindung alle 9 Minuten auf.
 */
class ImapIdleWatcher(
    private val name: String,
    private val openStore: () -> Store,
    private val onChange: () -> Unit,
) {
    @Volatile private var running = false
    @Volatile private var store: Store? = null
    @Volatile private var folder: IMAPFolder? = null
    private var worker: Thread? = null
    private var keepAlive: Thread? = null

    fun start() {
        if (running) return
        running = true
        worker = Thread({ loop() }, "jaahu-idle-$name").apply { isDaemon = true; start() }
        keepAlive = Thread({
            while (running) {
                try {
                    Thread.sleep(KEEP_ALIVE_MS)
                } catch (_: InterruptedException) {
                    break
                }
                // Ein Befehl aus einem anderen Thread beendet IDLE; danach wird neu gestartet.
                try {
                    folder?.takeIf { it.isOpen }?.messageCount
                } catch (_: Throwable) {
                }
            }
        }, "jaahu-idle-keepalive-$name").apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        keepAlive?.interrupt()
        runCatching { store?.close() }
        worker?.interrupt()
    }

    private fun loop() {
        var backoff = MIN_BACKOFF_MS
        while (running) {
            try {
                val s = openStore()
                store = s
                val f = s.getFolder("INBOX") as IMAPFolder
                f.open(Folder.READ_ONLY)
                folder = f
                var count = f.messageCount
                onChange() // nach (Neu-)Verbindung einmal nachsehen, was in der Zwischenzeit kam
                backoff = MIN_BACKOFF_MS
                var idleSupported = true
                while (running && f.isOpen) {
                    if (idleSupported) {
                        try {
                            f.idle(true)
                        } catch (e: MessagingException) {
                            if (e.message?.contains("IDLE", ignoreCase = true) == true) {
                                idleSupported = false
                            } else {
                                throw e
                            }
                        }
                    } else {
                        Thread.sleep(POLL_MS)
                    }
                    val now = f.messageCount
                    if (now > count) onChange()
                    count = now
                }
            } catch (_: InterruptedException) {
                break
            } catch (_: Throwable) {
                // Verbindung weg (Netzwechsel, Server) – gleich neu versuchen
            } finally {
                runCatching { store?.close() }
                folder = null
                store = null
            }
            if (!running) break
            try {
                Thread.sleep(backoff)
            } catch (_: InterruptedException) {
                break
            }
            backoff = (backoff * 2).coerceAtMost(MAX_BACKOFF_MS)
        }
    }

    private companion object {
        const val KEEP_ALIVE_MS = 9 * 60_000L
        const val POLL_MS = 60_000L
        const val MIN_BACKOFF_MS = 15_000L
        const val MAX_BACKOFF_MS = 5 * 60_000L
    }
}
