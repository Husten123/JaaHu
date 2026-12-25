package de.jaahu.mail

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.jaahu.mail.data.NewMail
import de.jaahu.mail.data.NewMailTracker
import de.jaahu.mail.data.Platform
import de.jaahu.mail.data.UPDATE_TOKEN_KEY
import de.jaahu.mail.data.UpdateResult
import de.jaahu.mail.data.forwardText
import de.jaahu.mail.data.newId
import de.jaahu.mail.data.BackupAccount
import de.jaahu.mail.data.BackupCrypto
import de.jaahu.mail.data.BackupData
import de.jaahu.mail.data.quoteForReply
import de.jaahu.mail.data.withPrefix
import de.jaahu.mail.model.Account
import de.jaahu.mail.model.AttachmentInfo
import de.jaahu.mail.model.Draft
import de.jaahu.mail.model.FolderInfo
import de.jaahu.mail.model.FolderRole
import de.jaahu.mail.model.MailCache
import de.jaahu.mail.model.MailDetail
import de.jaahu.mail.model.MailRef
import de.jaahu.mail.model.MailSummary
import de.jaahu.mail.model.OutAttachment
import de.jaahu.mail.model.Provider
import de.jaahu.mail.model.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class UnifiedKind(val title: String) {
    INBOX("Posteingang"),
    UNREAD("Ungelesen"),
    FLAGGED("Markiert"),
}

sealed interface Selection {
    data class Unified(val kind: UnifiedKind) : Selection
    data class Folder(val accountId: String, val fullName: String, val title: String, val role: FolderRole) : Selection
}

enum class ComposeKind { NEW, REPLY, REPLY_ALL, FORWARD }

/** Was beim Wischen über eine Mail passiert. */
enum class SwipeAction(val label: String, val removesMail: Boolean) {
    READ("Gelesen/Ungelesen", false),
    FLAG("Markieren", false),
    ARCHIVE("Archivieren", true),
    DELETE("Löschen", true),
    NONE("Nichts", false),
}

class ComposeState(
    val id: String,
    accountId: String,
    to: String = "",
    cc: String = "",
    subject: String = "",
    body: String = "",
    val inReplyTo: String? = null,
    val references: String? = null,
) {
    var accountId by mutableStateOf(accountId)
    var to by mutableStateOf(to)
    var cc by mutableStateOf(cc)
    var subject by mutableStateOf(subject)
    var body by mutableStateOf(body)
    var sending by mutableStateOf(false)
    val attachments = mutableStateListOf<OutAttachment>()

    val title: String get() = subject.ifBlank { "Neue Nachricht" }
}

sealed interface Tab {
    val key: String
}

object MailboxTab : Tab {
    override val key: String = "mailbox"
}

data class MessageTab(val ref: MailRef, val title: String) : Tab {
    override val key: String get() = "msg:${ref.accountId}:${ref.folder}:${ref.uid}"
}

class ComposeTab(val compose: ComposeState) : Tab {
    override val key: String get() = "compose:${compose.id}"
}

enum class PhoneScreen { LIST, READ, COMPOSE }

class AppState(val platform: Platform) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val snackbar = SnackbarHostState()

    // Daten
    val accounts = mutableStateListOf<Account>()
    val folders = mutableStateMapOf<String, List<FolderInfo>>()
    val details = mutableStateMapOf<MailRef, MailDetail>()
    var messages by mutableStateOf<List<MailSummary>>(emptyList())
        private set

    // Zustand
    var loaded by mutableStateOf(false)
        private set
    var theme by mutableStateOf("blau")
        private set
    var swipeLeft by mutableStateOf(SwipeAction.ARCHIVE)
        private set
    var swipeRight by mutableStateOf(SwipeAction.NONE)
        private set
    var notificationsOn by mutableStateOf(true)
        private set
    var remoteImages by mutableStateOf(true)
        private set
    var checkMinutes by mutableStateOf(1)
        private set
    /** HTML-Mails dunkel: AUTO (wie Design), DARK, LIGHT */
    var mailDark by mutableStateOf("AUTO")
        private set
    /** Mails, die ausnahmsweise im Original (hell) gezeigt werden. */
    val originalShown = mutableStateListOf<MailRef>()
    /** Schriftgröße beim Lesen (Zwei-Finger-Zoom), 0.8 … 2.0 */
    var textScale by mutableStateOf(1f)
        private set
    var selection by mutableStateOf<Selection>(Selection.Unified(UnifiedKind.INBOX))
        private set
    var loading by mutableStateOf(false)
        private set
    var detailLoading by mutableStateOf(false)
        private set
    var selectedRef by mutableStateOf<MailRef?>(null)
    /** Mails, bei denen externe Bilder ausnahmsweise geladen werden sollen. */
    val remoteAllowed = mutableStateListOf<MailRef>()
    var wide by mutableStateOf(true)

    // Filter
    var search by mutableStateOf("")
    var onlyUnread by mutableStateOf(false)
    var onlyFlagged by mutableStateOf(false)
    var onlyAttachments by mutableStateOf(false)
    var accountFilter by mutableStateOf<String?>(null)

    // PC: Tabs und Seitenleiste
    val tabs = mutableStateListOf<Tab>(MailboxTab)
    var activeTab by mutableStateOf<Tab>(MailboxTab)
    var showFolders by mutableStateOf(true)

    // Handy: Bildschirme
    val phoneStack = mutableStateListOf(PhoneScreen.LIST)
    var phoneCompose by mutableStateOf<ComposeState?>(null)
    val phoneScreen: PhoneScreen get() = phoneStack.last()

    // Dialoge
    var showSettings by mutableStateOf(false)
    var showAddAccount by mutableStateOf(false)
    var accountBusy by mutableStateOf(false)
        private set
    var accountError by mutableStateOf<String?>(null)

    // Updates (PC)
    var updateDate by mutableStateOf<String?>(null)
        private set
    var updateDismissed by mutableStateOf(false)
    var updateStarting by mutableStateOf(false)
        private set
    var hasUpdateToken by mutableStateOf(false)
        private set

    private var loadJob: Job? = null
    private var started = false

    // ---------- Start ----------

    fun start() {
        if (started) return
        started = true
        platform.storage.read(SETTINGS)?.let { text ->
            runCatching { json.decodeFromString<Settings>(text) }.getOrNull()?.let { st ->
                // Einmalig auf das neue blaue Design umstellen
                theme = if (st.designVersion < 2) "blau" else st.theme
                if (st.designVersion < 2) migrateDesign = true
                swipeLeft = SwipeAction.entries.firstOrNull { it.name == st.swipeLeft } ?: SwipeAction.ARCHIVE
                swipeRight = SwipeAction.entries.firstOrNull { it.name == st.swipeRight } ?: SwipeAction.NONE
                textScale = st.textScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
                notificationsOn = st.notifications
                remoteImages = st.remoteImages
                checkMinutes = st.checkMinutes.takeIf { it in CHECK_CHOICES } ?: 1
                mailDark = st.mailDark
            }
        }
        if (migrateDesign) saveSettings()
        platform.storage.read(ACCOUNTS)?.let { text ->
            runCatching { json.decodeFromString<List<Account>>(text) }.getOrNull()?.let { accounts.addAll(it) }
        }
        if (platform.needsUpdateToken) {
            hasUpdateToken = !platform.storage.getSecret(UPDATE_TOKEN_KEY).isNullOrBlank()
        }
        loadCache()
        loaded = true
        // Hintergrundprüfung hat neue Mails gefunden: in die Liste holen
        scope.launch {
            platform.mailPushes.collect { refresh(quiet = true) }
        }
        // Tippen auf eine Benachrichtigung: genau diese Mail öffnen
        scope.launch {
            platform.openRequests.collect { ref ->
                if (ref != null) {
                    openRef(ref)
                    platform.clearOpenRequest()
                }
            }
        }
        platform.rescheduleChecks()
        if (accounts.isNotEmpty()) refresh()
        scope.launch {
            while (isActive) {
                delay(checkMinutes * 60_000L)
                if (accounts.isNotEmpty()) refresh(quiet = true)
            }
        }
        if (platform.supportsUpdates) {
            scope.launch {
                delay(UPDATE_FIRST_CHECK_MS)
                while (isActive) {
                    checkUpdates(manual = false)
                    delay(UPDATE_INTERVAL_MS)
                }
            }
        }
    }

    // ---------- Updates ----------

    fun checkUpdates(manual: Boolean) {
        if (!platform.supportsUpdates) {
            if (manual) toast("Automatische Updates gibt es nur in der installierten PC-Version.")
            return
        }
        scope.launch {
            if (manual) toast("Suche nach Updates …")
            when (val result = platform.checkForUpdate()) {
                is UpdateResult.Available -> {
                    updateDate = result.buildDate
                    updateDismissed = false
                    if (manual) snackbar.currentSnackbarData?.dismiss()
                }
                UpdateResult.UpToDate -> if (manual) toast("Mail ist auf dem neuesten Stand.")
                UpdateResult.NotSupported -> if (manual) toast("Automatische Updates gibt es nur in der installierten PC-Version.")
                is UpdateResult.Failed -> if (manual) toast(result.message)
            }
        }
    }

    fun installUpdate() {
        if (updateStarting) return
        updateStarting = true
        toast("Update wird geladen …")
        scope.launch {
            delay(800)
            try {
                platform.startUpdate()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(e.message ?: "Update konnte nicht gestartet werden.")
            } finally {
                updateStarting = false
            }
        }
    }

    fun saveUpdateToken(token: String) {
        val clean = token.trim()
        platform.storage.setSecret(UPDATE_TOKEN_KEY, clean.ifBlank { null })
        hasUpdateToken = clean.isNotBlank()
        if (hasUpdateToken) checkUpdates(manual = true)
    }

    fun account(id: String): Account? = accounts.firstOrNull { it.id == id }

    private fun password(a: Account): String = platform.storage.getSecret("pw_${a.id}").orEmpty()

    // ---------- Laden ----------

    // ---------- Zwischenspeicher ----------

    private val tracker = NewMailTracker(platform.storage)
    private var cache = MailCache()
    private var cacheJob: Job? = null

    private fun cacheKey(sel: Selection): String = when (sel) {
        is Selection.Unified -> "unified:${sel.kind.name}"
        is Selection.Folder -> "folder:${sel.accountId}:${sel.fullName}"
    }

    private fun loadCache() {
        val text = platform.storage.read(CACHE) ?: return
        val c = runCatching { json.decodeFromString<MailCache>(text) }.getOrNull() ?: return
        val ids = accounts.map { it.id }.toSet()
        cache = MailCache(
            lists = c.lists.mapValues { (_, list) -> list.filter { it.ref.accountId in ids } },
            folders = c.folders.filterKeys { it in ids },
        )
        folders.putAll(cache.folders)
        messages = cache.lists[cacheKey(selection)].orEmpty()
    }

    /** Merkt sich die aktuelle Liste und die Ordner (gebündelt, kurz verzögert). */
    private fun rememberInCache(key: String? = null, list: List<MailSummary>? = null) {
        if (key != null && list != null) {
            val lists = cache.lists.toMutableMap()
            lists.remove(key)
            lists[key] = list.take(CACHE_PER_LIST)
            // nur die zuletzt benutzten Ansichten behalten
            val trimmed = lists.entries.toList().takeLast(CACHE_LISTS).associate { it.key to it.value }
            cache = cache.copy(lists = trimmed)
        }
        cache = cache.copy(folders = folders.toMap())
        cacheJob?.cancel()
        cacheJob = scope.launch {
            delay(1500)
            val text = json.encodeToString(cache)
            platform.storage.write(CACHE, text)
        }
    }

    private fun reportNewMail(a: Account, inbox: List<MailSummary>) {
        val fresh = tracker.fresh(a.id, inbox)
        if (fresh.isEmpty() || !notificationsOn) return
        platform.notifyNewMail(fresh.take(5).map { NewMail(a.id, a.label, it.fromName, it.subject, it.ref.folder, it.ref.uid) })
    }

    fun refresh(quiet: Boolean = false) {
        scope.launch {
            accounts.toList().map { a ->
                async { reloadFolders(a, quiet) }
            }.awaitAll()
        }
        loadMessages(quiet)
    }

    private suspend fun reloadFolders(a: Account, quiet: Boolean) {
        try {
            folders[a.id] = platform.mail.folders(a, password(a))
            rememberInCache()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (!quiet) toast(e)
        }
    }

    fun loadMessages(quiet: Boolean = false) {
        loadJob?.cancel()
        val sel = selection
        val key = cacheKey(sel)
        val previous = messages
        loadJob = scope.launch {
            if (!quiet) loading = true
            try {
                val result = when (sel) {
                    is Selection.Unified -> {
                        val all = accounts.toList().map { a ->
                            async {
                                try {
                                    platform.mail.messages(a, password(a), "INBOX", UNIFIED_LIMIT)
                                        .also { reportNewMail(a, it) }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Throwable) {
                                    if (!quiet) toast("${a.label}: ${e.message}")
                                    // Bei Fehlern die bisherigen Mails dieses Kontos stehen lassen.
                                    previous.filter { it.ref.accountId == a.id }
                                }
                            }
                        }.awaitAll().flatten().sortedByDescending { it.date }
                        when (sel.kind) {
                            UnifiedKind.INBOX -> all
                            UnifiedKind.UNREAD -> all.filter { !it.seen }
                            UnifiedKind.FLAGGED -> all.filter { it.flagged }
                        }
                    }
                    is Selection.Folder -> {
                        val a = account(sel.accountId)
                        if (a == null) emptyList() else platform.mail.messages(a, password(a), sel.fullName, FOLDER_LIMIT)
                    }
                }
                if (selection == sel) messages = result
                rememberInCache(key, result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (!quiet) toast(e)
            } finally {
                loading = false
            }
        }
    }

    val visibleMessages: List<MailSummary>
        get() {
            val q = search.trim()
            return messages.filter { m ->
                (!onlyUnread || !m.seen) &&
                    (!onlyFlagged || m.flagged) &&
                    (!onlyAttachments || m.hasAttachments) &&
                    (accountFilter == null || m.ref.accountId == accountFilter) &&
                    (q.isEmpty() || m.subject.contains(q, true) || m.fromName.contains(q, true) ||
                        m.fromAddress.contains(q, true) || m.toName.contains(q, true))
            }
        }

    val totalUnread: Int
        get() = accounts.sumOf { a -> folders[a.id]?.firstOrNull { it.role == FolderRole.INBOX }?.unread ?: 0 }

    val selectionTitle: String
        get() = when (val s = selection) {
            is Selection.Unified -> s.kind.title
            is Selection.Folder -> s.title
        }

    val selectionScope: String
        get() = when (val s = selection) {
            is Selection.Unified -> "Alle Konten"
            is Selection.Folder -> account(s.accountId)?.label ?: ""
        }

    val isSentView: Boolean
        get() = (selection as? Selection.Folder)?.role == FolderRole.SENT

    fun select(sel: Selection) {
        selection = sel
        selectedRef = null
        activeTab = MailboxTab
        messages = cache.lists[cacheKey(sel)].orEmpty()
        loadMessages()
    }

    // ---------- Nachrichten ----------

    fun summaryFor(ref: MailRef): MailSummary? =
        messages.firstOrNull { it.ref == ref } ?: details[ref]?.summary

    fun open(m: MailSummary) {
        selectedRef = m.ref
        if (!m.seen) updateSummary(m.ref) { it.copy(seen = true) }
        if (details[m.ref] == null) loadDetail(m.ref)
        if (!wide) pushPhone(PhoneScreen.READ)
    }

    /** Öffnet eine Mail direkt (z. B. aus einer Benachrichtigung). */
    fun openRef(ref: MailRef) {
        if (account(ref.accountId) == null) return
        selectedRef = ref
        updateSummary(ref) { it.copy(seen = true) }
        if (details[ref] == null) loadDetail(ref)
        activeTab = MailboxTab
        phoneCompose = null
        phoneStack.clear()
        phoneStack.add(PhoneScreen.LIST)
        phoneStack.add(PhoneScreen.READ)
    }

    fun openInTab(m: MailSummary) {
        open(m)
        val tab = tabs.firstOrNull { it is MessageTab && it.ref == m.ref } ?: MessageTab(m.ref, m.subject).also { tabs.add(it) }
        activeTab = tab
    }

    fun loadDetail(ref: MailRef) {
        val a = account(ref.accountId) ?: return
        scope.launch {
            detailLoading = true
            try {
                details[ref] = platform.mail.detail(a, password(a), ref)
                reloadFolders(a, quiet = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(e)
            } finally {
                detailLoading = false
            }
        }
    }

    private fun updateSummary(ref: MailRef, change: (MailSummary) -> MailSummary) {
        messages = messages.map { if (it.ref == ref) change(it) else it }
        details[ref]?.let { d -> details[ref] = d.copy(summary = change(d.summary)) }
    }

    private fun removeFromView(ref: MailRef) {
        messages = messages.filterNot { it.ref == ref }
        if (selectedRef == ref) selectedRef = null
        tabs.filter { it is MessageTab && it.ref == ref }.forEach { closeTab(it) }
        if (!wide && phoneScreen == PhoneScreen.READ) phoneBack()
    }

    private fun runAction(a: Account, action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(e)
                loadMessages(quiet = true)
            }
            reloadFolders(a, quiet = true)
        }
    }

    fun toggleFlag(m: MailSummary) {
        val a = account(m.ref.accountId) ?: return
        val newValue = !m.flagged
        updateSummary(m.ref) { it.copy(flagged = newValue) }
        runAction(a) { platform.mail.setFlagged(a, password(a), m.ref, newValue) }
    }

    fun toggleSeen(m: MailSummary) {
        val a = account(m.ref.accountId) ?: return
        val newValue = !m.seen
        updateSummary(m.ref) { it.copy(seen = newValue) }
        runAction(a) { platform.mail.setSeen(a, password(a), m.ref, newValue) }
    }

    fun delete(m: MailSummary) {
        val a = account(m.ref.accountId) ?: return
        val trash = folders[a.id]?.firstOrNull { it.role == FolderRole.TRASH }
        removeFromView(m.ref)
        runAction(a) {
            if (trash != null && trash.fullName != m.ref.folder) {
                platform.mail.move(a, password(a), m.ref, trash.fullName)
                toast("In den Papierkorb verschoben")
            } else {
                platform.mail.deleteForever(a, password(a), m.ref)
                toast("Endgültig gelöscht")
            }
        }
    }

    fun archiveFolderFor(accountId: String): FolderInfo? {
        val list = folders[accountId] ?: return null
        val a = account(accountId)
        return list.firstOrNull { it.role == FolderRole.ARCHIVE }
            ?: if (a?.provider == Provider.GMAIL) list.firstOrNull { it.role == FolderRole.ALL } else null
    }

    fun archive(m: MailSummary) {
        val a = account(m.ref.accountId) ?: return
        val target = archiveFolderFor(a.id)
        if (target == null) {
            toast("Kein Archiv-Ordner gefunden")
            return
        }
        if (target.fullName == m.ref.folder) return
        removeFromView(m.ref)
        runAction(a) {
            platform.mail.move(a, password(a), m.ref, target.fullName)
            toast("Archiviert")
        }
    }

    fun saveAttachment(ref: MailRef, att: AttachmentInfo) {
        val a = account(ref.accountId) ?: return
        scope.launch {
            try {
                toast("Anhang wird geladen …")
                val bytes = platform.mail.attachment(a, password(a), ref, att.path)
                val saved = platform.saveFile(att.name, bytes)
                snackbar.currentSnackbarData?.dismiss()
                if (platform.canOpenFiles) {
                    val result = snackbar.showSnackbar(saved.message, actionLabel = "Öffnen", duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) platform.openFile(saved.path)
                } else {
                    snackbar.showSnackbar(saved.message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(e)
            }
        }
    }

    // ---------- Schreiben ----------

    fun compose(kind: ComposeKind, ref: MailRef? = null) {
        val accountId = ref?.accountId?.takeIf { account(it) != null }
            ?: (selection as? Selection.Folder)?.accountId
            ?: accountFilter
            ?: accounts.firstOrNull()?.id
            ?: return
        val own = account(accountId)?.email
        val d = ref?.let { details[it] }
        if (kind != ComposeKind.NEW && d == null) {
            toast("Die Nachricht wird noch geladen …")
            return
        }
        val cs = when (kind) {
            ComposeKind.NEW -> ComposeState(newId(), accountId)
            ComposeKind.REPLY, ComposeKind.REPLY_ALL -> {
                val s = d!!.summary
                val to = d.replyTo ?: s.fromAddress
                val cc = if (kind == ComposeKind.REPLY_ALL) {
                    (d.toAddresses + d.ccAddresses)
                        .filter { !it.equals(own, true) && !it.equals(to, true) }
                        .distinctBy { it.lowercase() }
                        .joinToString(", ")
                } else ""
                ComposeState(
                    id = newId(), accountId = accountId, to = to, cc = cc,
                    subject = withPrefix("Re: ", s.subject), body = quoteForReply(d),
                    inReplyTo = s.messageId,
                    references = listOfNotNull(d.references, s.messageId).joinToString(" ").ifBlank { null },
                )
            }
            ComposeKind.FORWARD -> ComposeState(
                id = newId(), accountId = accountId,
                subject = withPrefix("Fwd: ", d!!.summary.subject), body = forwardText(d),
            )
        }
        if (wide) {
            val tab = ComposeTab(cs)
            tabs.add(tab)
            activeTab = tab
        } else {
            phoneCompose = cs
            pushPhone(PhoneScreen.COMPOSE)
        }
    }

    fun send(cs: ComposeState, onDone: () -> Unit) {
        val a = account(cs.accountId) ?: return
        if (cs.to.isBlank()) {
            toast("Bitte einen Empfänger eintragen")
            return
        }
        if (cs.sending) return
        scope.launch {
            cs.sending = true
            try {
                val sent = folders[a.id]?.firstOrNull { it.role == FolderRole.SENT }?.fullName
                platform.mail.send(
                    a, password(a),
                    Draft(cs.to, cs.cc, cs.subject, cs.body, cs.inReplyTo, cs.references, cs.attachments.toList()),
                    sent,
                )
                toast("Nachricht gesendet")
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(e)
            } finally {
                cs.sending = false
            }
        }
    }

    // ---------- Tabs (PC) ----------

    fun closeTab(tab: Tab) {
        if (tab === MailboxTab) return
        val index = tabs.indexOf(tab)
        tabs.remove(tab)
        if (activeTab == tab) activeTab = tabs.getOrNull((index - 1).coerceAtLeast(0)) ?: MailboxTab
    }

    // ---------- Navigation (Handy) ----------

    fun pushPhone(screen: PhoneScreen) {
        if (phoneStack.last() != screen) phoneStack.add(screen)
    }

    fun phoneBack() {
        if (phoneStack.size > 1) phoneStack.removeAt(phoneStack.lastIndex)
        if (phoneScreen != PhoneScreen.COMPOSE) phoneCompose = null
    }

    // ---------- Konten & Einstellungen ----------

    fun addAccount(account: Account, password: String) {
        if (accountBusy) return
        if (accounts.any { it.email.equals(account.email, true) }) {
            accountError = "Dieses Konto ist schon eingerichtet."
            return
        }
        scope.launch {
            accountBusy = true
            accountError = null
            try {
                platform.mail.test(account, password)
                platform.storage.setSecret("pw_${account.id}", password)
                accounts.add(account)
                saveAccounts()
                showAddAccount = false
                toast("Konto ${account.email} hinzugefügt")
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                accountError = e.message ?: "Verbindung fehlgeschlagen"
            } finally {
                accountBusy = false
            }
        }
    }

    // ---------- Konten sichern ----------

    var backupBusy by mutableStateOf(false)

    private fun currentSettings() = Settings(
        theme = theme, swipeLeft = swipeLeft.name, swipeRight = swipeRight.name, textScale = textScale,
        notifications = notificationsOn, remoteImages = remoteImages, checkMinutes = checkMinutes, mailDark = mailDark,
        designVersion = 2,
    )

    private var migrateDesign = false

    /** Alle Konten (mit Passwörtern) und Einstellungen verschlüsselt als Datei speichern. */
    fun exportAccounts(backupPassword: String) {
        if (backupBusy) return
        scope.launch {
            backupBusy = true
            try {
                val data = BackupData(
                    accounts = accounts.map { BackupAccount(it, password(it)) },
                    settings = currentSettings(),
                )
                val bytes = withContext(Dispatchers.Default) { BackupCrypto.encrypt(json.encodeToString(data), backupPassword) }
                val saved = platform.saveFile("JaaHu-Konten.jaahu", bytes)
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar("${accounts.size} Konto/Konten gesichert. ${saved.message}", duration = SnackbarDuration.Long)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(e)
            } finally {
                backupBusy = false
            }
        }
    }

    /** Sicherung einlesen. Gibt eine Fehlermeldung zurück oder null bei Erfolg. */
    fun importAccounts(file: ByteArray, backupPassword: String, onDone: (String?) -> Unit) {
        if (backupBusy) return
        scope.launch {
            backupBusy = true
            try {
                val text = withContext(Dispatchers.Default) { BackupCrypto.decrypt(file, backupPassword) }
                if (text == null) {
                    onDone("Passwort falsch oder keine JaaHu-Sicherung.")
                    return@launch
                }
                val data = json.decodeFromString<BackupData>(text)
                var added = 0
                var updated = 0
                for (b in data.accounts) {
                    val existing = accounts.firstOrNull { it.email.equals(b.account.email, true) }
                    if (existing != null) {
                        platform.storage.setSecret("pw_${existing.id}", b.password)
                        updated++
                    } else {
                        val acc = if (accounts.any { it.id == b.account.id }) b.account.copy(id = newId()) else b.account
                        platform.storage.setSecret("pw_${acc.id}", b.password)
                        accounts.add(acc)
                        added++
                    }
                }
                data.settings?.let { st ->
                    theme = if (st.designVersion < 2) "blau" else st.theme
                    swipeLeft = SwipeAction.entries.firstOrNull { it.name == st.swipeLeft } ?: swipeLeft
                    swipeRight = SwipeAction.entries.firstOrNull { it.name == st.swipeRight } ?: swipeRight
                    textScale = st.textScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
                    notificationsOn = st.notifications
                    remoteImages = st.remoteImages
                    checkMinutes = st.checkMinutes.takeIf { it in CHECK_CHOICES } ?: checkMinutes
                    mailDark = st.mailDark
                    saveSettings()
                }
                saveAccounts()
                onDone(null)
                toast(
                    buildString {
                        append("Sicherung eingelesen: ")
                        append(if (added == 1) "1 Konto neu" else "$added Konten neu")
                        if (updated > 0) append(", $updated aktualisiert")
                    },
                )
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                onDone("Sicherung konnte nicht gelesen werden: ${e.message ?: "unbekannter Fehler"}")
            } finally {
                backupBusy = false
            }
        }
    }

    fun removeAccount(id: String) {
        accounts.removeAll { it.id == id }
        tracker.forget(id)
        platform.storage.setSecret("pw_$id", null)
        platform.mail.disconnect(id)
        folders.remove(id)
        messages = messages.filterNot { it.ref.accountId == id }
        if (accountFilter == id) accountFilter = null
        if ((selection as? Selection.Folder)?.accountId == id) select(Selection.Unified(UnifiedKind.INBOX))
        tabs.filter { it is MessageTab && it.ref.accountId == id }.forEach { closeTab(it) }
        saveAccounts()
    }

    private fun saveAccounts() {
        platform.storage.write(ACCOUNTS, json.encodeToString(accounts.toList()))
        platform.rescheduleChecks()
    }

    fun changeTheme(key: String) {
        theme = key
        saveSettings()
    }

    fun changeSwipe(left: SwipeAction? = null, right: SwipeAction? = null) {
        left?.let { swipeLeft = it }
        right?.let { swipeRight = it }
        saveSettings()
    }

    fun changeNotifications(on: Boolean) {
        notificationsOn = on
        saveSettings()
        platform.rescheduleChecks()
    }

    fun changeMailDark(mode: String) {
        mailDark = mode
        saveSettings()
    }

    /** Soll diese HTML-Mail dunkel angezeigt werden? */
    fun mailIsDark(ref: MailRef, themeDark: Boolean): Boolean {
        if (ref in originalShown) return false
        return when (mailDark) {
            "DARK" -> true
            "LIGHT" -> false
            else -> themeDark
        }
    }

    fun changeCheckMinutes(minutes: Int) {
        checkMinutes = minutes
        saveSettings()
        platform.rescheduleChecks()
    }

    fun changeRemoteImages(on: Boolean) {
        remoteImages = on
        saveSettings()
    }

    fun changeTextScale(scale: Float, persist: Boolean) {
        textScale = scale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
        if (persist) saveSettings()
    }

    private fun saveSettings() {
        platform.storage.write(SETTINGS, json.encodeToString(currentSettings()))
    }

    // ---------- Gesten ----------

    /** Führt die Wisch-Aktion aus. */
    fun performSwipe(m: MailSummary, action: SwipeAction) {
        when (action) {
            SwipeAction.READ -> toggleSeen(m)
            SwipeAction.FLAG -> toggleFlag(m)
            SwipeAction.ARCHIVE -> archive(m)
            SwipeAction.DELETE -> delete(m)
            SwipeAction.NONE -> Unit
        }
    }

    /** Zur nächsten (+1, ältere) oder vorigen (-1, neuere) Mail der Liste blättern. */
    fun openAdjacent(direction: Int): Boolean {
        val list = visibleMessages
        val index = list.indexOfFirst { it.ref == selectedRef }
        val target = list.getOrNull(index + direction) ?: return false
        if (index < 0) return false
        open(target)
        return true
    }

    /** Antworten/Weiterleiten direkt aus der Liste – lädt die Mail bei Bedarf vorher. */
    fun composeFor(m: MailSummary, kind: ComposeKind) {
        if (details[m.ref] != null) {
            compose(kind, m.ref)
            return
        }
        val a = account(m.ref.accountId) ?: return
        scope.launch {
            try {
                details[m.ref] = platform.mail.detail(a, password(a), m.ref)
                updateSummary(m.ref) { it.copy(seen = true) }
                compose(kind, m.ref)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(e)
            }
        }
    }

    // ---------- Meldungen ----------

    fun toast(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    fun toast(e: Throwable) = toast(e.message ?: "Unbekannter Fehler")

    companion object {
        const val SETTINGS = "settings.json"
        const val ACCOUNTS = "accounts.json"
        const val CACHE = "mail_cache.json"
        const val CACHE_PER_LIST = 100
        const val CACHE_LISTS = 12
        const val UNIFIED_LIMIT = 60
        const val FOLDER_LIMIT = 100
        val CHECK_CHOICES = listOf(1, 5, 15)
        const val UPDATE_FIRST_CHECK_MS = 8_000L
        const val MIN_TEXT_SCALE = 0.8f
        const val MAX_TEXT_SCALE = 2.0f
        const val UPDATE_INTERVAL_MS = 6 * 60 * 60 * 1000L
    }
}
