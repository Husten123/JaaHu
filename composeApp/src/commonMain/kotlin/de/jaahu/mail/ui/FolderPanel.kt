package de.jaahu.mail.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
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
import de.jaahu.mail.Selection
import de.jaahu.mail.UnifiedKind
import de.jaahu.mail.model.FolderRole

/** Ordnerliste: „Alle Konten“ plus ein Kasten je Konto. */
@Composable
fun FolderPanel(
    state: AppState,
    modifier: Modifier = Modifier,
    onSettings: (() -> Unit)? = null,
    onPicked: () -> Unit = {},
) {
    val j = LocalJ.current
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        JCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Mail", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = j.text)
                Spacer(Modifier.weight(1f))
                AccentButton("Schreiben", icon = Icons.Outlined.Edit, height = 34.dp) {
                    state.compose(ComposeKind.NEW)
                    onPicked()
                }
            }
        }

        FolderGroup("Alle Konten", j.accent) {
            UnifiedKind.entries.forEach { kind ->
                val count = when (kind) {
                    UnifiedKind.INBOX, UnifiedKind.UNREAD -> state.totalUnread
                    UnifiedKind.FLAGGED -> 0
                }
                FolderItem(kind.title, count, state.selection == Selection.Unified(kind)) {
                    state.select(Selection.Unified(kind))
                    onPicked()
                }
            }
        }

        state.accounts.forEach { account ->
            FolderGroup(account.label, Color(account.color), subtitle = account.email) {
                val list = state.folders[account.id]
                if (list == null) {
                    Text("Wird geladen …", color = j.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 24.dp, top = 4.dp, bottom = 6.dp))
                } else {
                    list.forEach { folder ->
                        val sel = Selection.Folder(account.id, folder.fullName, folder.name, folder.role)
                        val current = state.selection
                        val active = current is Selection.Folder && current.accountId == account.id && current.fullName == folder.fullName
                        val indent = if (folder.role == FolderRole.OTHER) (folder.depth * 12).dp else 0.dp
                        FolderItem(folder.name, folder.unread, active, indent.value.toInt()) {
                            state.select(sel)
                            onPicked()
                        }
                    }
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(BorderStroke(1.dp, j.line), RoundedCornerShape(12.dp))
                .clickable {
                    state.accountError = null
                    state.showAddAccount = true
                    onPicked()
                }
                .semantics { role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            Text("+ Konto hinzufügen", color = j.text, fontSize = 13.sp)
        }

        if (onSettings != null) {
            JCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onSettings)
                        .semantics { role = Role.Button }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, tint = j.text, modifier = Modifier.size(20.dp))
                    Text("Einstellungen", fontSize = 14.sp, color = j.text, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun FolderGroup(title: String, dot: Color, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val j = LocalJ.current
    JCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                Column {
                    Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = j.text)
                    if (subtitle != null && subtitle != title) {
                        Text(subtitle, fontSize = 11.sp, color = j.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun FolderItem(name: String, count: Int, active: Boolean, indentDp: Int = 0, onClick: () -> Unit) {
    val j = LocalJ.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) j.soft else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(start = (24 + indentDp).dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            fontSize = 13.sp,
            color = j.text,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        CountBadge(count)
    }
}
