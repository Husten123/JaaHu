package de.jaahu.mail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jaahu.mail.AppState
import de.jaahu.mail.ComposeState
import de.jaahu.mail.data.formatSize

/** Neue Nachricht / Antwort / Weiterleiten – am PC als Tab, am Handy als eigener Bildschirm. */
@Composable
fun ComposeEditor(state: AppState, cs: ComposeState, phone: Boolean, onClose: () -> Unit) {
    val j = LocalJ.current
    val picker = rememberAttachmentPicker { picked -> cs.attachments.addAll(picked) }
    val hPad = if (phone) 18.dp else 28.dp

    Column(Modifier.fillMaxSize()) {
        // Kopfzeile
        Row(
            Modifier.fillMaxWidth().padding(start = if (phone) 8.dp else 22.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (phone) ToolIcon(Icons.Outlined.ArrowBack, "Zurück", size = 44.dp, corner = 14.dp, onClick = onClose)
            Text(
                cs.title, fontSize = if (phone) 18.sp else 20.sp, fontWeight = FontWeight.SemiBold, color = j.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            ToolIcon(Icons.Outlined.AttachFile, "Anhang hinzufügen", onClick = picker)
            AccentButton(
                if (cs.sending) "Sendet …" else "Senden",
                icon = Icons.Outlined.Send, busy = cs.sending, height = 38.dp,
            ) { state.send(cs, onClose) }
            if (!phone) ToolIcon(Icons.Outlined.Close, "Schließen", onClick = onClose)
        }
        HorizontalDivider(color = j.line)

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            FromRow(state, cs, hPad)
            HorizontalDivider(color = j.line)
            FieldRow("An", cs.to, { cs.to = it }, hPad, KeyboardType.Email)
            HorizontalDivider(color = j.line)
            FieldRow("Cc", cs.cc, { cs.cc = it }, hPad, KeyboardType.Email)
            HorizontalDivider(color = j.line)
            FieldRow("Betreff", cs.subject, { cs.subject = it }, hPad, KeyboardType.Text)
            HorizontalDivider(color = j.line)

            if (cs.attachments.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = hPad, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    cs.attachments.toList().forEach { att ->
                        Row(
                            Modifier.clip(RoundedCornerShape(10.dp)).background(j.cardAlt).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.AttachFile, contentDescription = null, tint = j.muted, modifier = Modifier.size(16.dp))
                            Text("${att.name} · ${formatSize(att.bytes.size)}", fontSize = 13.sp, color = j.text, maxLines = 1)
                            ToolIcon(Icons.Outlined.Close, "Anhang entfernen", size = 30.dp, corner = 8.dp) { cs.attachments.remove(att) }
                        }
                    }
                }
                HorizontalDivider(color = j.line)
            }

            Box(Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = 16.dp)) {
                if (cs.body.isEmpty()) Text("Nachricht schreiben …", color = j.muted, fontSize = 15.sp)
                BasicTextField(
                    value = cs.body,
                    onValueChange = { cs.body = it },
                    textStyle = TextStyle(color = j.text, fontSize = 15.sp, lineHeight = 24.sp),
                    cursorBrush = SolidColor(j.accent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 280.dp).semantics { contentDescription = "Nachrichtentext" },
                )
            }
        }
    }
}

@Composable
private fun FieldRow(label: String, value: String, onChange: (String) -> Unit, hPad: androidx.compose.ui.unit.Dp, type: KeyboardType) {
    val j = LocalJ.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 14.sp, color = j.muted, modifier = Modifier.width(64.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = j.text, fontSize = 14.sp),
            cursorBrush = SolidColor(j.accent),
            keyboardOptions = KeyboardOptions(keyboardType = type),
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
    }
}

@Composable
private fun FromRow(state: AppState, cs: ComposeState, hPad: androidx.compose.ui.unit.Dp) {
    val j = LocalJ.current
    var open by remember { mutableStateOf(false) }
    val current = state.account(cs.accountId)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Von", fontSize = 14.sp, color = j.muted, modifier = Modifier.width(64.dp))
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = state.accounts.size > 1) { open = true }.padding(vertical = 2.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(current?.color?.let { Color(it) } ?: j.line))
                Text(
                    current?.let { "${it.displayName.ifBlank { it.email }} <${it.email}>" } ?: "Kein Konto",
                    fontSize = 14.sp, color = j.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (state.accounts.size > 1) Icon(Icons.Outlined.ExpandMore, contentDescription = "Konto wählen", tint = j.muted, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                state.accounts.forEach { a ->
                    DropdownMenuItem(
                        text = { Text("${a.label} – ${a.email}") },
                        onClick = {
                            cs.accountId = a.id
                            open = false
                        },
                    )
                }
            }
        }
        Spacer(Modifier.width(4.dp))
    }
}
