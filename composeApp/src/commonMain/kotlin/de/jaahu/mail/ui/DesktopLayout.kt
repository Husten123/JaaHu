package de.jaahu.mail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Forward
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Reply
import androidx.compose.material.icons.outlined.ReplyAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jaahu.mail.AppState
import de.jaahu.mail.ComposeKind
import de.jaahu.mail.ComposeTab
import de.jaahu.mail.MailboxTab
import de.jaahu.mail.MessageTab
import de.jaahu.mail.Selection
import de.jaahu.mail.Tab

/** PC-Ansicht (Linux/Bazzite): Unified-Layout mit Tabs, Ordnern, Liste und Lesebereich. */
@Composable
fun DesktopLayout(state: AppState) {
    Column(
        Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TabBar(state)
        UpdateBanner(state)
        Toolbar(state)
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Rail(state)
            when (val tab = state.activeTab) {
                is MessageTab -> JCard(Modifier.weight(1f).fillMaxHeight()) {
                    MailReader(state, tab.ref, Modifier.fillMaxSize())
                }
                is ComposeTab -> JCard(Modifier.weight(1f).fillMaxHeight()) {
                    ComposeEditor(state, tab.compose, phone = false) { state.closeTab(tab) }
                }
                else -> {
                    if (state.showFolders) {
                        FolderPanel(state, Modifier.width(260.dp).fillMaxHeight())
                    }
                    MessageListCard(state, Modifier.width(430.dp).fillMaxHeight())
                    JCard(Modifier.weight(1f).fillMaxHeight()) {
                        val ref = state.selectedRef
                        if (ref != null) {
                            MailReader(state, ref, Modifier.fillMaxSize())
                        } else {
                            EmptyHint("Wähle links eine Nachricht aus")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateBanner(state: AppState) {
    val j = LocalJ.current
    val date = state.updateDate ?: return
    if (state.updateDismissed) return
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(j.card)
            .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Outlined.Download, contentDescription = null, tint = j.accentText, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text("Neue JaaHu-Version verfügbar", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = j.text)
            Text("Bau vom $date · JaaHu startet nach dem Update automatisch neu", fontSize = 12.sp, color = j.muted)
        }
        SoftButton("Später", height = 34.dp) { state.updateDismissed = true }
        AccentButton(
            if (state.updateStarting) "Wird gestartet …" else "Jetzt aktualisieren",
            busy = state.updateStarting, height = 34.dp,
        ) { state.installUpdate() }
    }
}

@Composable
private fun TabBar(state: AppState) {
    val j = LocalJ.current
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.padding(end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppIcon(26.dp, 7.dp)
            Text("JaaHu", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = j.text)
        }
        Row(
            Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            state.tabs.forEach { tab -> TabPill(state, tab) }
        }
        ToolIcon(Icons.Outlined.Add, "Neue Nachricht", size = 36.dp, corner = 12.dp) { state.compose(ComposeKind.NEW) }
    }
}

@Composable
private fun TabPill(state: AppState, tab: Tab) {
    val j = LocalJ.current
    val active = state.activeTab.key == tab.key
    val title = when (tab) {
        is MessageTab -> tab.title
        is ComposeTab -> tab.compose.title
        else -> if (state.selection is Selection.Unified) "${state.selectionTitle} (alle Konten)" else "${state.selectionTitle} · ${state.selectionScope}"
    }
    val fg = if (active) Color.White else j.text
    Row(
        Modifier
            .height(36.dp)
            .widthIn(max = 260.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) j.accent else Color.Transparent)
            .clickable { state.activeTab = tab }
            .semantics { role = Role.Tab }
            .padding(start = 16.dp, end = if (tab === MailboxTab) 16.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            title, fontSize = 13.sp, color = fg,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
        if (tab !== MailboxTab) {
            ToolIcon(Icons.Outlined.Close, "Tab schließen", tint = fg, size = 24.dp, corner = 8.dp) { state.closeTab(tab) }
        }
    }
}

@Composable
private fun Toolbar(state: AppState) {
    val j = LocalJ.current
    val ref = (state.activeTab as? MessageTab)?.ref ?: state.selectedRef.takeIf { state.activeTab === MailboxTab }
    val current = ref?.let { state.summaryFor(it) }
    val hasMail = current != null
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ToolIcon(Icons.Outlined.Menu, "Ordner ein-/ausblenden") { state.showFolders = !state.showFolders }
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            if (state.loading) {
                CircularProgressIndicator(color = j.accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                ToolIcon(Icons.Outlined.Refresh, "Abrufen") { state.refresh() }
            }
        }
        Spacer(Modifier.width(if (state.showFolders) 210.dp else 8.dp))
        SearchField(state.search, { state.search = it }, Modifier.weight(1f).widthIn(max = 640.dp))
        Spacer(Modifier.weight(0.01f))
        ToolIcon(Icons.Outlined.Reply, "Antworten", enabled = hasMail) { ref?.let { state.compose(ComposeKind.REPLY, it) } }
        ToolIcon(Icons.Outlined.ReplyAll, "Allen antworten", enabled = hasMail) { ref?.let { state.compose(ComposeKind.REPLY_ALL, it) } }
        ToolIcon(Icons.Outlined.Forward, "Weiterleiten", enabled = hasMail) { ref?.let { state.compose(ComposeKind.FORWARD, it) } }
        ToolIcon(
            if (current?.flagged == true) Icons.Filled.Flag else Icons.Outlined.Flag,
            if (current?.flagged == true) "Markierung entfernen" else "Markieren",
            enabled = hasMail,
            tint = if (current?.flagged == true) Color(0xFFE0A030) else j.text,
        ) { current?.let(state::toggleFlag) }
        ToolIcon(Icons.Outlined.MarkEmailUnread, "Als ungelesen/gelesen markieren", enabled = hasMail) { current?.let(state::toggleSeen) }
        ToolIcon(Icons.Outlined.OpenInNew, "In eigenem Tab öffnen", enabled = hasMail && state.activeTab === MailboxTab) { current?.let(state::openInTab) }
        ToolIcon(Icons.Outlined.Archive, "Archivieren", enabled = hasMail) { current?.let(state::archive) }
        ToolIcon(Icons.Outlined.Delete, "Löschen", enabled = hasMail) { current?.let(state::delete) }
    }
}

@Composable
private fun Rail(state: AppState) {
    val j = LocalJ.current
    Column(
        Modifier.width(44.dp).fillMaxHeight().padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ToolIcon(
            Icons.Outlined.Mail, "Mail", size = 40.dp, corner = 12.dp,
            tint = j.accentText, background = if (state.activeTab === MailboxTab) j.card else Color.Transparent,
        ) { state.activeTab = MailboxTab }
        ToolIcon(Icons.Outlined.PersonAdd, "Konto hinzufügen", size = 40.dp, corner = 12.dp) {
            state.accountError = null
            state.showAddAccount = true
        }
        Spacer(Modifier.weight(1f))
        ToolIcon(Icons.Outlined.Settings, "Einstellungen", size = 40.dp, corner = 12.dp) { state.showSettings = true }
    }
}
