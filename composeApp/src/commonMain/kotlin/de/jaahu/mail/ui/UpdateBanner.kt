package de.jaahu.mail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jaahu.mail.AppState

/** Hinweis „Neue JaaHu-Version verfügbar“ – am PC oben, am Handy über der Suche. */
@Composable
fun UpdateBanner(state: AppState, compact: Boolean = false) {
    val j = LocalJ.current
    val date = state.updateDate ?: return
    if (state.updateDismissed) return
    val hint = state.platform.updateHint
    val content: @Composable () -> Unit = {
        Text("Neue JaaHu-Version verfügbar", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = j.text)
        Text(
            if (hint.isBlank()) "Bau vom $date" else "Bau vom $date · $hint",
            fontSize = 12.sp, color = j.muted,
        )
    }
    val buttons: @Composable () -> Unit = {
        SoftButton("Später", height = if (compact) 40.dp else 34.dp) { state.updateDismissed = true }
        AccentButton(
            if (state.updateStarting) "Wird geladen …" else "Jetzt aktualisieren",
            busy = state.updateStarting, height = if (compact) 40.dp else 34.dp,
        ) { state.installUpdate() }
    }
    if (compact) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(j.card).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Download, contentDescription = null, tint = j.accentText, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) { content() }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { buttons() }
        }
    } else {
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
            Column(Modifier.weight(1f)) { content() }
            buttons()
        }
    }
}
