package de.jaahu.mail.ui

import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import de.jaahu.mail.AppState
import androidx.compose.foundation.horizontalScroll
import de.jaahu.mail.data.prepareHtml
import de.jaahu.mail.model.AttachmentInfo
import de.jaahu.mail.data.formatFullDate
import de.jaahu.mail.data.formatListDate
import de.jaahu.mail.data.formatSize
import de.jaahu.mail.model.MailRef
import de.jaahu.mail.model.MailSummary

private val FlagColor = Color(0xFFE0A030)

// ---------------- PC: Mailliste ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageListCard(state: AppState, modifier: Modifier = Modifier) {
    val j = LocalJ.current
    JCard(modifier) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Zeigen:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = j.text, modifier = Modifier.padding(top = 4.dp, end = 4.dp))
            Pill("Ungelesen", state.onlyUnread) { state.onlyUnread = !state.onlyUnread }
            Pill("Markiert", state.onlyFlagged) { state.onlyFlagged = !state.onlyFlagged }
            Pill("Anhänge", state.onlyAttachments) { state.onlyAttachments = !state.onlyAttachments }
            if (state.accounts.size > 1) {
                state.accounts.forEach { a ->
                    Pill(a.label, state.accountFilter == a.id, dot = Color(a.color)) {
                        state.accountFilter = if (state.accountFilter == a.id) null else a.id
                    }
                }
            }
        }
        HorizontalDivider(color = j.line)
        Box(Modifier.height(3.dp).fillMaxWidth()) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = j.accent, trackColor = Color.Transparent)
        }
        val list = state.visibleMessages
        if (list.isEmpty() && !state.loading) {
            EmptyHint(if (state.messages.isEmpty()) "Keine Nachrichten" else "Keine Treffer für diesen Filter")
        } else {
            val listState = rememberLazyListState()
            val topKey = list.firstOrNull()?.ref
            var lastTop by remember { mutableStateOf<de.jaahu.mail.model.MailRef?>(null) }
            LaunchedEffect(topKey) {
                val prev = lastTop
                lastTop = topKey
                if (topKey == null) return@LaunchedEffect
                // Stand man vorher oben (auf der bisher ersten Mail), geht es zu den neuen Mails hoch.
                val prevIndex = prev?.let { p -> list.indexOfFirst { it.ref == p } } ?: 0
                if (prevIndex >= 0 && listState.firstVisibleItemIndex <= prevIndex + 1) listState.animateScrollToItem(0)
            }
            LazyColumn(Modifier.fillMaxSize(), state = listState) {
                items(list, key = { "${it.ref.accountId}|${it.ref.folder}|${it.ref.uid}" }) { m ->
                    MailRowDesktop(
                        m = m,
                        selected = state.selectedRef == m.ref,
                        accountColor = state.account(m.ref.accountId)?.color?.let { Color(it) } ?: j.line,
                        sentView = state.isSentView,
                        onClick = { state.open(m) },
                        onDoubleClick = { state.openInTab(m) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MailRowDesktop(
    m: MailSummary,
    selected: Boolean,
    accountColor: Color,
    sentView: Boolean,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
) {
    val j = LocalJ.current
    val fg = if (selected) j.onAccent else j.text
    val weight = if (m.seen) FontWeight.Normal else FontWeight.Bold
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) j.sel else Color.Transparent)
            .combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(7.dp).clip(CircleShape)
                .background(if (m.seen) Color.Transparent else if (selected) j.onAccent else j.accentText),
        )
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (sentView) "An: ${m.toName}" else m.fromName,
                    fontSize = 13.sp, fontWeight = weight, color = fg,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (m.flagged) Icon(Icons.Filled.Flag, contentDescription = "Markiert", tint = if (selected) j.onAccent else FlagColor, modifier = Modifier.size(14.dp))
                if (m.hasAttachments) Icon(Icons.Outlined.AttachFile, contentDescription = "Anhang", tint = fg.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
                Text(formatListDate(m.date), fontSize = 12.sp, color = fg.copy(alpha = 0.8f))
            }
            Text(
                m.subject, fontSize = 13.sp, fontWeight = weight, color = fg,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
            )
        }
        Box(Modifier.width(5.dp).height(22.dp).clip(RoundedCornerShape(3.dp)).background(accountColor))
    }
}

// ---------------- Handy: Mailzeile ----------------

@Composable
fun MailRowPhone(m: MailSummary, sentView: Boolean, onClick: (() -> Unit)?) {
    val j = LocalJ.current
    val weight = if (m.seen) FontWeight.Normal else FontWeight.Bold
    val name = if (sentView) "An: ${m.toName}" else m.fromName
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(avatarColor(m.fromAddress.ifBlank { name })),
            contentAlignment = Alignment.Center,
        ) {
            Text(name.removePrefix("An: ").take(1).uppercase(), color = Color(0xFF1C1D22), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, fontSize = 14.sp, fontWeight = weight, color = j.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (m.flagged) Icon(Icons.Filled.Flag, contentDescription = "Markiert", tint = FlagColor, modifier = Modifier.size(14.dp))
                Text(formatListDate(m.date), fontSize = 12.sp, color = j.muted)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                Text(m.subject, fontSize = 13.sp, fontWeight = weight, color = j.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (m.hasAttachments) Icon(Icons.Outlined.AttachFile, contentDescription = "Anhang", tint = j.muted, modifier = Modifier.size(14.dp))
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (m.seen) Color.Transparent else j.accentText))
            }
        }
    }
}

// ---------------- Lesen ----------------

@Composable
fun MailReader(
    state: AppState,
    ref: MailRef,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    bodyModifier: Modifier = Modifier,
    onSubjectDoubleTap: (() -> Unit)? = null,
) {
    val j = LocalJ.current
    val detail = state.details[ref]
    val summary = state.summaryFor(ref)
    LaunchedEffect(ref) {
        if (state.details[ref] == null) state.loadDetail(ref)
    }
    if (detail == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            if (state.detailLoading) {
                CircularProgressIndicator(color = j.accent, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
            } else {
                Text(summary?.subject ?: "Nachricht", color = j.muted)
            }
        }
        return
    }
    val s = detail.summary
    val account = state.account(ref.accountId)
    val folderName = state.folders[ref.accountId]?.firstOrNull { it.fullName == ref.folder }?.name ?: ref.folder
    val hPad = if (compact) 20.dp else 28.dp

    var expanded by remember(ref) { mutableStateOf(false) }
    val header: @Composable () -> Unit = if (compact && !expanded) {
        {
            // Handy: schmaler Kopf – Tippen zeigt alle Details
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (onSubjectDoubleTap != null) {
                            Modifier.pointerInput(ref) {
                                detectTapGestures(onTap = { expanded = true }, onDoubleTap = { onSubjectDoubleTap() })
                            }
                        } else {
                            Modifier.clickable { expanded = true }
                        },
                    )
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    s.subject, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = j.text, lineHeight = 20.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(s.fromName, formatListDate(s.date), account?.label).joinToString(" · "),
                    fontSize = 12.sp, color = j.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else {
        {
        Column(
            Modifier.fillMaxWidth().padding(start = hPad, end = hPad, top = if (compact) 16.dp else 22.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        ) {
            if (onSubjectDoubleTap != null) {
                Text(
                    s.subject, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = j.text, lineHeight = 26.sp,
                    modifier = Modifier.pointerInput(ref) { detectTapGestures(onDoubleTap = { onSubjectDoubleTap() }) },
                )
            } else {
                SelectionContainer {
                    Text(s.subject, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = j.text, lineHeight = 28.sp)
                }
            }
            HeaderLine("Von", if (s.fromAddress.isNotBlank() && s.fromAddress != s.fromName) "${s.fromName} <${s.fromAddress}>" else s.fromName,
                right = listOfNotNull(account?.label, folderName).joinToString(" · ").takeIf { !compact })
            if (!compact) {
                HeaderLine("An", detail.toText.ifBlank { "–" }, right = formatFullDate(s.date))
                if (detail.ccText.isNotBlank()) HeaderLine("Cc", detail.ccText, right = null)
            } else {
                Text(
                    listOfNotNull(formatFullDate(s.date), account?.label).joinToString(" · "),
                    fontSize = 12.sp, color = j.muted,
                )
            }
            if (compact) {
                Text(
                    "Weniger anzeigen",
                    fontSize = 12.sp, color = j.accentText,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { expanded = false }.padding(vertical = 2.dp),
                )
            }
        }
        }
    }

    val html = detail.html
    if (html != null) {
        // HTML-Mail: wie im Browser darstellen (Layout, Bilder, Spalten bleiben erhalten)
        val allowRemote = state.remoteImages || ref in state.remoteAllowed
        val hasRemote = remember(html) { Regex("(?i)<img[^>]+src\\s*=\\s*[\"']?\\s*(https?:)?//").containsMatchIn(html) }
        val prepared = remember(html, allowRemote) { prepareHtml(html, detail.inlineImages, allowRemote) }
        val darkPossible = when (state.mailDark) {
            "DARK" -> true
            "LIGHT" -> false
            else -> j.dark
        }
        val darkWanted = darkPossible && ref !in state.originalShown
        Column(modifier) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(Modifier.weight(1f)) { header() }
                if (darkPossible) {
                    // Kleines Symbol statt eigener Zeile: hell (Original) ↔ dunkel
                    Box(Modifier.padding(top = if (compact) 6.dp else 14.dp, end = if (compact) 8.dp else 16.dp)) {
                        ToolIcon(
                            if (darkWanted) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            if (darkWanted) "Original anzeigen" else "Dunkel anzeigen",
                        ) {
                            if (ref in state.originalShown) state.originalShown.remove(ref) else state.originalShown.add(ref)
                        }
                    }
                }
            }
            if (detail.attachments.isNotEmpty() || (hasRemote && !allowRemote)) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = hPad).padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (hasRemote && !allowRemote) {
                        SoftButton("Externe Bilder anzeigen", height = 36.dp) { state.remoteAllowed.add(ref) }
                    }
                    detail.attachments.forEach { att -> AttachmentChip(state, ref, att, Modifier.widthIn(max = 280.dp)) }
                }
            }
            HtmlView(
                html = prepared,
                allowRemote = allowRemote,
                dark = darkWanted,
                onLink = { state.platform.openUrl(it) },
                modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)),
            )
        }
        return
    }

    // Text-Mail
    Column(modifier.verticalScroll(rememberScrollState())) {
        header()
        HorizontalDivider(color = j.line)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val scale = state.textScale
            SelectionContainer(bodyModifier) {
                Text(
                    detail.body.ifBlank { "(Diese Nachricht hat keinen Text.)" },
                    fontSize = (15 * scale).sp, lineHeight = (24 * scale).sp, color = j.text,
                    modifier = Modifier.widthIn(max = 720.dp),
                )
            }
            detail.attachments.forEach { att -> AttachmentChip(state, ref, att, Modifier.widthIn(max = 380.dp).fillMaxWidth()) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AttachmentChip(state: AppState, ref: MailRef, att: AttachmentInfo, modifier: Modifier) {
    val j = LocalJ.current
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(j.cardAlt)
            .clickable { state.saveAttachment(ref, att) }
            .semantics { role = Role.Button }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val ext = att.name.substringAfterLast('.', "").take(4).uppercase().ifBlank { "DATEI" }
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(j.accent),
            contentAlignment = Alignment.Center,
        ) {
            Text(ext, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f, fill = false)) {
            Text(att.name, fontSize = 13.sp, color = j.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatSize(att.size).ifBlank { "Anhang" }, fontSize = 12.sp, color = j.muted)
        }
        Icon(Icons.Outlined.Download, contentDescription = "Speichern", tint = j.text, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun HeaderLine(label: String, value: String, right: String?) {
    val j = LocalJ.current
    Row(verticalAlignment = Alignment.Top) {
        Text(label, fontSize = 13.sp, color = j.muted, modifier = Modifier.width(50.dp))
        SelectionContainer(Modifier.weight(1f)) {
            Text(value, fontSize = 13.sp, color = j.text)
        }
        if (right != null) {
            Text(right, fontSize = 13.sp, color = j.muted, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    val j = LocalJ.current
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Inbox, contentDescription = null, tint = j.muted, modifier = Modifier.size(40.dp))
            Text(text, color = j.muted, fontSize = 14.sp)
        }
    }
}
