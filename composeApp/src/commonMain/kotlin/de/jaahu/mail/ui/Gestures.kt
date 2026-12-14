package de.jaahu.mail.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Forward
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Reply
import androidx.compose.material.icons.outlined.ReplyAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import de.jaahu.mail.SwipeAction
import de.jaahu.mail.model.MailSummary

private val FlagOrange = Color(0xFFE0A030)

/** Farbe, Symbol und Text für eine Wisch-Aktion – abhängig vom Zustand der Mail. */
private data class SwipeLook(val color: Color, val icon: ImageVector, val text: String)

private fun lookFor(action: SwipeAction, m: MailSummary): SwipeLook? = when (action) {
    SwipeAction.READ -> if (m.seen) {
        SwipeLook(Color(0xFF3B6FE0), Icons.Outlined.MarkEmailUnread, "Ungelesen")
    } else {
        SwipeLook(Color(0xFF3B6FE0), Icons.Outlined.Drafts, "Gelesen")
    }
    SwipeAction.FLAG -> SwipeLook(FlagOrange, Icons.Filled.Flag, if (m.flagged) "Markierung weg" else "Markieren")
    SwipeAction.ARCHIVE -> SwipeLook(Color(0xFF2E9E6A), Icons.Outlined.Archive, "Archivieren")
    SwipeAction.DELETE -> SwipeLook(Color(0xFFD32F2F), Icons.Outlined.Delete, "Löschen")
    SwipeAction.NONE -> null
}

/**
 * Mailzeile mit Wischgesten (rechts/links frei einstellbar) und langem Drücken
 * für das Schnellmenü. Ist eine Richtung auf „Nichts“ gestellt, bleibt die Wischbewegung
 * frei – nach rechts öffnet sie dann das Seitenmenü.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SwipeableMailRow(
    state: AppState,
    m: MailSummary,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
) {
    val j = LocalJ.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offset = remember(m.ref) { Animatable(0f) }
    var widthPx by remember { mutableStateOf(1f) }
    val current by rememberUpdatedState(m)
    val left = state.swipeLeft
    val right = state.swipeRight

    val shown = offset.value
    val action = when {
        shown > 0f -> right
        shown < 0f -> left
        else -> null
    }
    val look = action?.let { lookFor(it, m) }
    val passed = abs(shown) > widthPx * SWIPE_THRESHOLD

    Box(Modifier.fillMaxWidth().onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }) {
        if (look != null) {
            Row(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (passed) look.color else look.color.copy(alpha = 0.55f))
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (shown > 0f) Arrangement.Start else Arrangement.End,
            ) {
                Icon(look.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                Spacer(Modifier.size(10.dp))
                Text(look.text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .clip(RoundedCornerShape(12.dp))
                .background(j.card)
                .pointerInput(left, right) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var direction = 0
                        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                            val d = if (over > 0f) 1 else -1
                            val act = if (d > 0) right else left
                            if (act != SwipeAction.NONE) {
                                direction = d
                                change.consume()
                            }
                        } ?: return@awaitEachGesture
                        if (direction == 0) return@awaitEachGesture
                        var x = 0f
                        var wasPassed = false
                        horizontalDrag(start.id) { change ->
                            x += change.positionChange().x
                            val clamped = if (direction > 0) x.coerceAtLeast(0f) else x.coerceAtMost(0f)
                            scope.launch { offset.snapTo(clamped) }
                            val nowPassed = abs(clamped) > widthPx * SWIPE_THRESHOLD
                            if (nowPassed != wasPassed) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                wasPassed = nowPassed
                            }
                            change.consume()
                        }
                        val act = if (direction > 0) right else left
                        val clamped = if (direction > 0) x.coerceAtLeast(0f) else x.coerceAtMost(0f)
                        scope.launch {
                            if (abs(clamped) > widthPx * SWIPE_THRESHOLD) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (act.removesMail) {
                                    offset.animateTo(direction * widthPx, tween(180))
                                    state.performSwipe(current, act)
                                    // Falls die Mail doch bleibt (z. B. kein Archiv-Ordner): zurückschieben
                                    delay(700)
                                    offset.animateTo(0f)
                                } else {
                                    state.performSwipe(current, act)
                                    offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                                }
                            } else {
                                offset.animateTo(0f)
                            }
                        }
                    }
                }
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPress()
                    },
                    onLongClickLabel = "Schnellmenü",
                ),
        ) {
            MailRowPhone(m, state.isSentView, onClick = null)
        }
    }
}

private const val SWIPE_THRESHOLD = 0.35f

/** Schnellmenü nach langem Drücken auf eine Mail. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MailActionSheet(state: AppState, m: MailSummary, onDismiss: () -> Unit) {
    val j = LocalJ.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = j.card,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
                Text(m.fromName, fontSize = 13.sp, color = j.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.subject, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = j.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = j.line)
            SheetItem(Icons.Outlined.Reply, "Antworten") { onDismiss(); state.composeFor(m, ComposeKind.REPLY) }
            SheetItem(Icons.Outlined.ReplyAll, "Allen antworten") { onDismiss(); state.composeFor(m, ComposeKind.REPLY_ALL) }
            SheetItem(Icons.Outlined.Forward, "Weiterleiten") { onDismiss(); state.composeFor(m, ComposeKind.FORWARD) }
            HorizontalDivider(color = j.line)
            SheetItem(
                if (m.seen) Icons.Outlined.MarkEmailUnread else Icons.Outlined.Drafts,
                if (m.seen) "Als ungelesen markieren" else "Als gelesen markieren",
            ) { onDismiss(); state.toggleSeen(m) }
            SheetItem(
                if (m.flagged) Icons.Filled.Flag else Icons.Outlined.Flag,
                if (m.flagged) "Markierung entfernen" else "Markieren",
                tint = FlagOrange,
            ) { onDismiss(); state.toggleFlag(m) }
            SheetItem(Icons.Outlined.Archive, "Archivieren") { onDismiss(); state.archive(m) }
            SheetItem(Icons.Outlined.Delete, "Löschen", tint = j.accentText) { onDismiss(); state.delete(m) }
        }
    }
}

@Composable
private fun SheetItem(icon: ImageVector, text: String, tint: Color? = null, onClick: () -> Unit) {
    val j = LocalJ.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint ?: j.text, modifier = Modifier.size(22.dp))
        Text(text, fontSize = 15.sp, color = j.text)
    }
}

/**
 * Zwei-Finger-Zoom für die Schriftgröße. Ein Finger bleibt frei fürs Scrollen,
 * Markieren und Blättern.
 */
fun Modifier.pinchToScale(current: () -> Float, onScale: (Float, Boolean) -> Unit): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var zoomed = false
            do {
                val event = awaitPointerEvent()
                val fingers = event.changes.count { it.pressed }
                if (fingers >= 2) {
                    val zoom = event.calculateZoom()
                    if (zoom != 1f) {
                        zoomed = true
                        onScale(current() * zoom, false)
                        event.changes.forEach { it.consume() }
                    }
                }
            } while (event.changes.any { it.pressed })
            if (zoomed) onScale(current(), true)
        }
    }

/**
 * Waagerechtes Wischen zum Blättern (links = nächste/ältere Mail, rechts = vorige/neuere).
 * [onOffset] liefert die aktuelle Verschiebung für die Animation.
 */
fun Modifier.swipeToPage(
    key: Any,
    onOffset: (Float) -> Unit,
    onPage: (direction: Int) -> Unit,
): Modifier = pointerInput(key) {
    val threshold = 110.dp.toPx()
    var total = 0f
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onDragEnd = {
            when {
                total < -threshold -> onPage(+1)
                total > threshold -> onPage(-1)
            }
            total = 0f
            onOffset(0f)
        },
        onDragCancel = {
            total = 0f
            onOffset(0f)
        },
    ) { change, amount ->
        change.consume()
        total += amount
        onOffset(total)
    }
}

/** Erklärung der Gesten für die Einstellungen. */
val GestureHelp: List<Pair<String, String>> = listOf(
    "Mail nach links wischen" to "Aktion wie unten eingestellt (Standard: Archivieren)",
    "Nach rechts wischen" to "Seitenmenü mit Ordnern und Einstellungen öffnen (oder eigene Aktion, siehe unten)",
    "Mail lange drücken" to "Schnellmenü: Antworten, Weiterleiten, Markieren, Archivieren, Löschen",
    "Liste nach unten ziehen" to "Neue Mails abrufen",
    "Auf die Überschrift tippen" to "Nach oben springen",
    "Beim Lesen nach links / rechts wischen" to "Nächste / vorige Mail",
    "Beim Lesen mit zwei Fingern zoomen" to "Schrift größer / kleiner",
    "Doppeltipp auf den Betreff" to "Mail markieren",
)
