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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jaahu.mail.AppState
import de.jaahu.mail.ComposeKind
import de.jaahu.mail.PhoneScreen
import de.jaahu.mail.model.MailSummary
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Handy-Ansicht (Android): Posteingang, Lesen, Schreiben – ohne untere Leiste, mit Gesten. */
@Composable
fun PhoneLayout(state: AppState) {
    val j = LocalJ.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    PlatformBackHandler(enabled = drawer.isOpen || state.phoneScreen != PhoneScreen.LIST) {
        if (drawer.isOpen) scope.launch { drawer.close() } else state.phoneBack()
    }

    when (state.phoneScreen) {
        PhoneScreen.LIST -> ModalNavigationDrawer(
            drawerState = drawer,
            drawerContent = {
                ModalDrawerSheet(drawerContainerColor = j.surface, modifier = Modifier.width(320.dp)) {
                    FolderPanel(
                        state,
                        Modifier.fillMaxHeight().padding(10.dp),
                        onSettings = {
                            scope.launch { drawer.close() }
                            state.showSettings = true
                        },
                    ) {
                        scope.launch { drawer.close() }
                    }
                }
            },
        ) {
            PhoneInbox(state, openDrawer = { scope.launch { drawer.open() } })
        }
        PhoneScreen.READ -> PhoneRead(state)
        PhoneScreen.COMPOSE -> {
            val cs = state.phoneCompose
            if (cs == null) {
                LaunchedEffect(Unit) { state.phoneBack() }
            } else {
                JCard(Modifier.fillMaxSize().padding(10.dp), radius = 22.dp) {
                    ComposeEditor(state, cs, phone = true) { state.phoneBack() }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhoneInbox(state: AppState, openDrawer: () -> Unit) {
    val j = LocalJ.current
    val list = state.visibleMessages
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var sheetFor by remember { mutableStateOf<MailSummary?>(null) }

    // Kommt oben eine neue Mail dazu (Abruf/Push), springt die Liste nach oben.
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

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Kopf – Tipp auf die Überschrift springt nach oben
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolIcon(Icons.Outlined.Menu, "Ordner und Einstellungen", size = 44.dp, corner = 14.dp, background = j.card, onClick = openDrawer)
                AppIcon(36.dp, 10.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClickLabel = "Nach oben") { scope.launch { listState.animateScrollToItem(0) } },
                ) {
                    Text(state.selectionTitle, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = j.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "JaaHu · ${state.selectionScope} · ${state.totalUnread} ungelesen",
                        fontSize = 12.sp, color = j.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    if (state.loading) {
                        CircularProgressIndicator(color = j.accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    }
                }
            }

            UpdateBanner(state, compact = true)

            SearchField(state.search, { state.search = it }, Modifier.fillMaxWidth(), height = 44.dp, corner = 14.dp)

            // Filter
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Pill("Alle", state.accountFilter == null && !state.onlyFlagged, dot = j.accent, height = 32.dp, fontSize = 13, strongActive = true) {
                    state.accountFilter = null
                    state.onlyFlagged = false
                }
                state.accounts.forEach { a ->
                    Pill(a.label, state.accountFilter == a.id, dot = Color(a.color), height = 32.dp, fontSize = 13, strongActive = true) {
                        state.accountFilter = if (state.accountFilter == a.id) null else a.id
                    }
                }
                Pill("Markiert", state.onlyFlagged, dot = Color(0xFFE0A030), height = 32.dp, fontSize = 13, strongActive = true) {
                    state.onlyFlagged = !state.onlyFlagged
                }
                Pill("Ungelesen", state.onlyUnread, height = 32.dp, fontSize = 13, strongActive = true) {
                    state.onlyUnread = !state.onlyUnread
                }
            }

            // Liste – nach unten ziehen ruft neue Mails ab
            JCard(Modifier.weight(1f).fillMaxWidth(), radius = 18.dp) {
                PullToRefreshBox(
                    isRefreshing = state.loading,
                    onRefresh = { state.refresh() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (list.isEmpty() && !state.loading) {
                        EmptyHint(if (state.messages.isEmpty()) "Keine Nachrichten" else "Keine Treffer")
                    } else {
                        LazyColumn(Modifier.fillMaxSize().padding(6.dp), state = listState) {
                            items(list, key = { "${it.ref.accountId}|${it.ref.folder}|${it.ref.uid}" }) { m ->
                                SwipeableMailRow(
                                    state = state,
                                    m = m,
                                    onOpen = { state.open(m) },
                                    onLongPress = { sheetFor = m },
                                )
                            }
                            item { Spacer(Modifier.height(80.dp)) }
                        }
                    }
                }
            }
        }

        // Schreiben-Knopf
        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 22.dp, bottom = 26.dp)
                .shadow(8.dp, RoundedCornerShape(18.dp))
                .height(52.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(j.accent)
                .clickable { state.compose(ComposeKind.NEW) }
                .semantics { role = Role.Button }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text("Schreiben", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    sheetFor?.let { m ->
        MailActionSheet(state, m) { sheetFor = null }
    }
}

@Composable
private fun PhoneRead(state: AppState) {
    val j = LocalJ.current
    val haptic = LocalHapticFeedback.current
    val ref = state.selectedRef
    if (ref == null) {
        LaunchedEffect(Unit) { state.phoneBack() }
        return
    }
    val current = state.summaryFor(ref)
    var dragX by remember { mutableFloatStateOf(0f) }
    // Bei HTML-Mails gehört das Wischen der Webansicht (Verschieben beim Zoomen)
    val isHtml = state.details[ref]?.html != null

    Column(
        Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ToolIcon(Icons.Outlined.ArrowBack, "Zurück", size = 44.dp, corner = 14.dp, background = j.card) { state.phoneBack() }
            Spacer(Modifier.weight(1f))
            if (current != null) {
                ToolIcon(
                    if (current.flagged) Icons.Filled.Flag else Icons.Outlined.Flag,
                    if (current.flagged) "Markierung entfernen" else "Markieren",
                    size = 44.dp, corner = 14.dp,
                    tint = if (current.flagged) Color(0xFFE0A030) else j.text,
                ) { state.toggleFlag(current) }
                ToolIcon(Icons.Outlined.MarkEmailUnread, "Als ungelesen markieren", size = 44.dp, corner = 14.dp) {
                    if (current.seen) state.toggleSeen(current)
                    state.phoneBack()
                }
                ToolIcon(Icons.Outlined.Archive, "Archivieren", size = 44.dp, corner = 14.dp) { state.archive(current) }
                ToolIcon(Icons.Outlined.Delete, "Löschen", size = 44.dp, corner = 14.dp) { state.delete(current) }
            }
        }

        // Nach links/rechts wischen blättert zur nächsten/vorigen Mail
        JCard(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = dragX * 0.6f
                    alpha = 1f - (abs(dragX) / 1400f).coerceAtMost(0.35f)
                }
                .then(if (isHtml) Modifier else Modifier.swipeToPage(
                    key = ref,
                    onOffset = { dragX = it },
                    onPage = { dir ->
                        if (state.openAdjacent(dir)) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else {
                            state.toast(if (dir > 0) "Das war die letzte Mail in der Liste" else "Das ist die neueste Mail")
                        }
                    },
                )),
            radius = 18.dp,
        ) {
            MailReader(
                state, ref, Modifier.fillMaxSize(), compact = true,
                bodyModifier = Modifier.pinchToScale(
                    current = { state.textScale },
                    onScale = { value, persist -> state.changeTextScale(value, persist) },
                ),
                onSubjectDoubleTap = {
                    val s = state.summaryFor(ref)
                    if (s != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        state.toggleFlag(s)
                        state.toast(if (s.flagged) "Markierung entfernt" else "Markiert")
                    }
                },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentButton("Antworten", Modifier.weight(1f), height = 44.dp, corner = 14.dp) { state.compose(ComposeKind.REPLY, ref) }
            SoftButton("Allen", Modifier.weight(1f), height = 44.dp, corner = 14.dp) { state.compose(ComposeKind.REPLY_ALL, ref) }
            SoftButton("Weiterleiten", Modifier.weight(1f), height = 44.dp, corner = 14.dp) { state.compose(ComposeKind.FORWARD, ref) }
        }
    }
}
