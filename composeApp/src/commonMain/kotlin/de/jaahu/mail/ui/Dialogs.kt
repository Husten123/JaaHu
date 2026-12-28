package de.jaahu.mail.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import de.jaahu.mail.AppState
import de.jaahu.mail.SwipeAction
import de.jaahu.mail.data.Presets
import de.jaahu.mail.model.Provider
import de.jaahu.mail.model.Security

@Composable
private fun DialogCard(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val j = LocalJ.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(j.card)
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun InfoBox(text: String) {
    val j = LocalJ.current
    Text(
        text,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = j.text,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(j.cardAlt).padding(12.dp),
    )
}

// ---------------- Konto hinzufügen ----------------

@Composable
fun AccountDialog(state: AppState) {
    val j = LocalJ.current
    var provider by remember { mutableStateOf(Provider.GMAIL) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var imapHost by remember { mutableStateOf("") }
    var imapPort by remember { mutableStateOf("993") }
    var smtpHost by remember { mutableStateOf("") }
    var smtpPort by remember { mutableStateOf("465") }
    var security by remember { mutableStateOf(Security.SSL) }

    val otherOk = provider != Provider.OTHER ||
        (imapHost.isNotBlank() && smtpHost.isNotBlank() && imapPort.toIntOrNull() != null && smtpPort.toIntOrNull() != null)
    val canSave = email.trim().contains('@') && password.isNotBlank() && otherOk && !state.accountBusy

    DialogCard(onDismiss = { if (!state.accountBusy) state.showAddAccount = false }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(36.dp)
            Text("Konto hinzufügen", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = j.text, modifier = Modifier.weight(1f))
            ToolIcon(Icons.Outlined.Close, "Schließen", enabled = !state.accountBusy) { state.showAddAccount = false }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Provider.entries.forEach { p ->
                Pill(p.label, provider == p, height = 34.dp, fontSize = 14, strongActive = true) { provider = p }
            }
        }
        InfoBox(
            when (provider) {
                Provider.GMAIL -> "Gmail braucht ein App-Passwort: Google-Konto → Sicherheit → „Bestätigung in zwei Schritten“ einschalten → „App-Passwörter“ → neues Passwort erstellen (16 Zeichen). Dein normales Google-Passwort funktioniert hier nicht."
                Provider.INFOMANIAK -> "Benutzername ist deine vollständige E-Mail-Adresse. Als Passwort nimmst du das Passwort deiner E-Mail-Adresse – bzw. ein Passwort, das du im Infomaniak-Kundenbereich für Mail-Apps erzeugt hast."
                Provider.WEBDE -> "Benutzername ist deine vollständige web.de-Adresse, dazu dein web.de-Passwort. Wichtig: Einmal auf web.de den Abruf erlauben – oben rechts auf deine Initialen → E-Mail-Einstellungen → POP3/IMAP → „E-Mails über externe Programme abrufen und versenden“ einschalten und speichern."
                Provider.OTHER -> "Trage die IMAP- und SMTP-Daten deines Anbieters ein. IMAP läuft meist über Port 993, SMTP über 465 (SSL/TLS) oder 587 (STARTTLS)."
            },
        )
        OutlinedTextField(name, { name = it }, label = { Text("Dein Name (als Absender)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            email, { email = it }, label = { Text("E-Mail-Adresse") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            password, { password = it },
            label = { Text(if (provider == Provider.GMAIL) "App-Passwort" else "Passwort") },
            singleLine = true,
            visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { showPw = !showPw }) {
                    Icon(
                        if (showPw) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showPw) "Passwort verbergen" else "Passwort anzeigen",
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            label, { label = it },
            label = { Text("Name des Kontos (optional, z. B. „Privat“)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        if (provider == Provider.OTHER) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(imapHost, { imapHost = it }, label = { Text("IMAP-Server") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(
                    imapPort, { imapPort = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(96.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(smtpHost, { smtpHost = it }, label = { Text("SMTP-Server") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(
                    smtpPort, { smtpPort = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(96.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("SMTP-Verschlüsselung:", fontSize = 13.sp, color = j.muted)
                Security.entries.forEach { s ->
                    Pill(s.label, security == s, height = 30.dp, fontSize = 13) {
                        security = s
                        smtpPort = if (s == Security.SSL) "465" else "587"
                    }
                }
            }
        }
        state.accountError?.let {
            Text(it, color = j.accentText, fontSize = 13.sp, lineHeight = 19.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { state.showAddAccount = false }, enabled = !state.accountBusy) {
                Text("Abbrechen", color = j.text)
            }
            AccentButton(
                if (state.accountBusy) "Verbinde …" else "Verbinden & speichern",
                enabled = canSave, busy = state.accountBusy, height = 40.dp,
            ) {
                val account = Presets.build(
                    provider = provider, label = label, displayName = name, email = email,
                    imapHost = imapHost, imapPort = imapPort.toIntOrNull() ?: 993,
                    smtpHost = smtpHost, smtpPort = smtpPort.toIntOrNull() ?: 465,
                    security = security, existingCount = state.accounts.size,
                )
                state.addAccount(account, password.trim().let { if (provider == Provider.GMAIL) it.replace(" ", "") else password })
            }
        }
    }
}

// ---------------- Einstellungen ----------------

@Composable
fun SettingsDialog(state: AppState) {
    val j = LocalJ.current
    var confirmRemove by remember { mutableStateOf<String?>(null) }

    DialogCard(onDismiss = { state.showSettings = false }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(36.dp)
            Text("Einstellungen", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = j.text, modifier = Modifier.weight(1f))
            ToolIcon(Icons.Outlined.Close, "Schließen") { state.showSettings = false }
        }

        Text("Darstellung", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = j.text)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Themes.forEach { t ->
                val active = state.theme == t.key
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .border(BorderStroke(if (active) 2.dp else 1.dp, if (active) j.accent else j.line), RoundedCornerShape(14.dp))
                        .clickable { state.changeTheme(t.key) }
                        .semantics { role = Role.Button }
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(10.dp)).background(t.surface).padding(6.dp)) {
                        Box(Modifier.fillMaxWidth(0.62f).height(42.dp).clip(RoundedCornerShape(7.dp)).background(t.card))
                        Box(Modifier.align(Alignment.BottomEnd).size(14.dp).clip(CircleShape).background(t.accent))
                    }
                    Text(t.title, fontSize = 12.sp, color = j.text, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }

        Text("Allgemein", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = j.text)
        SwitchRow(
            "Benachrichtigungen bei neuen Mails",
            if (state.wide) "Solange Mail geöffnet ist" else "Auch wenn Mail geschlossen ist",
            state.notificationsOn,
        ) { state.changeNotifications(it) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Nach neuen Mails sehen", fontSize = 14.sp, color = j.text)
            Text(
                if (state.wide) "So oft prüft Mail, solange es geöffnet ist."
                else "Liegt das Handy still mit ausgeschaltetem Bildschirm, bremst Android auf etwa alle 10–15 Minuten – das schont den Akku.",
                fontSize = 12.sp, color = j.muted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppState.CHECK_CHOICES.forEach { m ->
                    Pill(if (m == 1) "Jede Minute" else "Alle $m Min.", state.checkMinutes == m, height = 32.dp, fontSize = 13, strongActive = true) {
                        state.changeCheckMinutes(m)
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Mails dunkel anzeigen", fontSize = 14.sp, color = j.text)
            Text("Abdunkeln der Mails im dunklen Design – Bilder bleiben, wie sie sind.", fontSize = 12.sp, color = j.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("AUTO" to "Wie Design", "DARK" to "Immer dunkel", "LIGHT" to "Immer hell").forEach { (key, label) ->
                    Pill(label, state.mailDark == key, height = 32.dp, fontSize = 13, strongActive = true) { state.changeMailDark(key) }
                }
            }
        }
        SwitchRow(
            "Bilder aus dem Internet laden",
            "Aus: Bilder erst nach Tippen auf „Externe Bilder anzeigen“ (schützt vor Zählpixeln)",
            state.remoteImages,
        ) { state.changeRemoteImages(it) }

        if (!state.wide) {
            Text("Gesten", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = j.text)
            SwipeChoice("Mail nach links wischen", state.swipeLeft) { state.changeSwipe(left = it) }
            SwipeChoice("Mail nach rechts wischen", state.swipeRight) { state.changeSwipe(right = it) }
            Text(
                "Steht „nach rechts“ auf „Nichts“, öffnet das Wischen nach rechts das Seitenmenü.",
                fontSize = 12.sp, color = j.muted, lineHeight = 17.sp,
            )
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(j.cardAlt).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GestureHelp.forEach { (gesture, effect) ->
                    Column {
                        Text(gesture, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = j.text)
                        Text(effect, fontSize = 12.sp, color = j.muted, lineHeight = 17.sp)
                    }
                }
            }
        }

        Text("Konten", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = j.text)
        if (state.accounts.isEmpty()) {
            Text("Noch kein Konto eingerichtet.", color = j.muted, fontSize = 13.sp)
        }
        state.accounts.toList().forEach { a ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(j.cardAlt).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(a.color)))
                Column(Modifier.weight(1f)) {
                    Text(a.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = j.text)
                    Text(a.email, fontSize = 12.sp, color = j.muted)
                }
                if (confirmRemove == a.id) {
                    TextButton(onClick = { confirmRemove = null }) { Text("Nein", color = j.text) }
                    TextButton(onClick = {
                        state.removeAccount(a.id)
                        confirmRemove = null
                    }) { Text("Wirklich entfernen", color = j.accentText) }
                } else {
                    TextButton(onClick = { confirmRemove = a.id }) { Text("Entfernen", color = j.accentText) }
                }
            }
        }
        SoftButton("+ Konto hinzufügen", modifier = Modifier.fillMaxWidth(), height = 40.dp) {
            state.showSettings = false
            state.accountError = null
            state.showAddAccount = true
        }
        BackupSection(state)

        if (state.platform.supportsUpdates) {
            Text("Updates", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = j.text)
            Text(
                "Mail sucht beim Start und alle 6 Stunden selbst nach einer neuen Version.",
                fontSize = 13.sp, color = j.muted,
            )
            if (state.platform.needsUpdateToken) {
                UpdateTokenField(state)
            }
            SoftButton("Jetzt nach Updates suchen", modifier = Modifier.fillMaxWidth(), height = 40.dp) {
                state.showSettings = false
                state.checkUpdates(manual = true)
            }
        }

        CrashReport(state)

        Spacer(Modifier.height(4.dp))
        Text(
            "Mail 0.6.3 · Passwörter werden verschlüsselt nur auf diesem Gerät gespeichert.",
            fontSize = 12.sp, color = j.muted,
        )
    }
}

@Composable
private fun UpdateTokenField(state: AppState) {
    val j = LocalJ.current
    var editing by remember { mutableStateOf(!state.hasUpdateToken) }
    var token by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    if (!editing) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(j.cardAlt).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("GitHub-Zugangsschlüssel ist gespeichert", fontSize = 13.sp, color = j.text, modifier = Modifier.weight(1f))
            TextButton(onClick = { editing = true }) { Text("Ändern", color = j.accentText) }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Dafür braucht Mail einmal deinen GitHub-Zugangsschlüssel (beginnt mit github_pat_ oder ghp_) – denselben wie am PC.",
            fontSize = 13.sp, lineHeight = 19.sp, color = j.muted,
        )
        OutlinedTextField(
            token, { token = it.trim() },
            label = { Text("GitHub-Zugangsschlüssel") },
            singleLine = true,
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { show = !show }) {
                    Icon(
                        if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (show) "Schlüssel verbergen" else "Schlüssel anzeigen",
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (state.hasUpdateToken) {
                TextButton(onClick = { editing = false }) { Text("Abbrechen", color = j.text) }
            }
            AccentButton("Speichern & prüfen", enabled = token.length >= 20, height = 40.dp) {
                state.saveUpdateToken(token)
                token = ""
                editing = false
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val j = LocalJ.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, color = j.text)
            Text(subtitle, fontSize = 12.sp, color = j.muted, lineHeight = 17.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = j.accent, checkedThumbColor = Color.White),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeChoice(title: String, current: SwipeAction, onPick: (SwipeAction) -> Unit) {
    val j = LocalJ.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 13.sp, color = j.text)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SwipeAction.entries.forEach { action ->
                Pill(action.label, current == action, height = 32.dp, fontSize = 13, strongActive = true) { onPick(action) }
            }
        }
    }
}

/** Zeigt den letzten Absturz an – zum Kopieren und Weitergeben. */
@Composable
private fun CrashReport(state: AppState) {
    val j = LocalJ.current
    var crash by remember { mutableStateOf(state.platform.lastCrash()) }
    val text = crash ?: return
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(j.cardAlt).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Letzter Absturz", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = j.accentText)
        Text(
            text.lines().take(8).joinToString("\n"),
            fontSize = 11.sp, lineHeight = 15.sp, color = j.text, maxLines = 8,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentButton("Kopieren", height = 36.dp) {
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(text))
                state.toast("Absturzbericht kopiert – einfach im Chat einfügen")
            }
            SoftButton("Löschen", height = 36.dp) {
                state.platform.clearCrash()
                crash = null
            }
        }
    }
}

/** Konten sichern: verschlüsselte Datei mit allen Konten, Passwörtern und Einstellungen. */
@Composable
private fun BackupSection(state: AppState) {
    val j = LocalJ.current
    // null = zu, "export" oder "import"
    var mode by remember { mutableStateOf<String?>(null) }
    var file by remember { mutableStateOf<ByteArray?>(null) }
    var fileName by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val pick = rememberAttachmentPicker { picked ->
        picked.firstOrNull()?.let {
            file = it.bytes
            fileName = it.name
            pw = ""
            error = null
            mode = "import"
        }
    }
    fun close() {
        mode = null; file = null; pw = ""; pw2 = ""; error = null; show = false
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(j.cardAlt).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Konten sichern", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = j.text)
        Text(
            "Speichert alle Konten mit Passwörtern und deine Einstellungen als Datei – verschlüsselt mit einem Passwort, das du selbst wählst. " +
                "Damit richtest du Mail nach einer Neuinstallation oder auf einem anderen Gerät in Sekunden wieder ein.",
            fontSize = 12.sp, lineHeight = 17.sp, color = j.muted,
        )
        when (mode) {
            null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton("Exportieren", height = 36.dp) {
                    if (state.accounts.isEmpty()) state.toast("Noch kein Konto eingerichtet") else { mode = "export"; error = null }
                }
                SoftButton("Importieren", height = 36.dp) { pick() }
            }
            else -> {
                val export = mode == "export"
                Text(
                    if (export) "Passwort für die Sicherung wählen (mind. 8 Zeichen). Ohne dieses Passwort lässt sich die Datei nicht öffnen – gut merken!"
                    else "Datei: $fileName – Passwort der Sicherung eingeben.",
                    fontSize = 12.sp, lineHeight = 17.sp, color = j.text,
                )
                val visual = if (show) VisualTransformation.None else PasswordVisualTransformation()
                OutlinedTextField(
                    pw, { pw = it; error = null }, label = { Text("Passwort der Sicherung") }, singleLine = true,
                    visualTransformation = visual,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { show = !show }) {
                            Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = "Passwort anzeigen")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (export) {
                    OutlinedTextField(
                        pw2, { pw2 = it; error = null }, label = { Text("Passwort wiederholen") }, singleLine = true,
                        visualTransformation = visual,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { Text(it, fontSize = 12.sp, color = j.accentText) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onClick = { close() }) { Text("Abbrechen", color = j.text) }
                    if (export) {
                        AccentButton("Sicherung speichern", height = 40.dp, enabled = !state.backupBusy && pw.length >= 8) {
                            if (pw != pw2) {
                                error = "Die Passwörter stimmen nicht überein."
                            } else {
                                state.exportAccounts(pw)
                                close()
                            }
                        }
                    } else {
                        AccentButton(if (state.backupBusy) "Wird gelesen …" else "Einlesen", height = 40.dp, enabled = !state.backupBusy && pw.isNotEmpty()) {
                            val bytes = file ?: return@AccentButton
                            state.importAccounts(bytes, pw) { err -> if (err == null) close() else error = err }
                        }
                    }
                }
            }
        }
    }
}
