package de.jaahu.mail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jaahu.mail.AppState
import de.jaahu.mail.data.Platform

@Composable
fun App(platform: Platform) {
    val state = remember { AppState(platform) }
    LaunchedEffect(Unit) { state.start() }

    JaaHuTheme(state.theme) {
        val j = LocalJ.current
        Box(
            Modifier
                .fillMaxSize()
                .background(j.surface)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 840.dp
                SideEffect { state.wide = wide }
                when {
                    !state.loaded -> Unit
                    state.accounts.isEmpty() -> Welcome(state)
                    wide -> DesktopLayout(state)
                    else -> PhoneLayout(state)
                }
            }
            SnackbarHost(
                state.snackbar,
                Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = j.text,
                    contentColor = j.surface,
                    actionColor = if (j.dark) j.accent else Color(0xFFFF8A80),
                )
            }
        }

        if (state.showAddAccount) AccountDialog(state)
        if (state.showSettings) SettingsDialog(state)
    }
}

@Composable
private fun Welcome(state: AppState) {
    val j = LocalJ.current
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        JCard(Modifier.widthIn(max = 460.dp).fillMaxWidth(), radius = 22.dp) {
            Column(
                Modifier.fillMaxWidth().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AppIcon(96.dp)
                Text("Willkommen bei Mail", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = j.text)
                Text(
                    "Richte dein erstes Konto ein – Gmail, Infomaniak, web.de oder ein anderes Postfach. Weitere Konten kannst du später jederzeit hinzufügen.",
                    fontSize = 15.sp, lineHeight = 22.sp, color = j.muted, textAlign = TextAlign.Center,
                )
                AccentButton("Konto hinzufügen", icon = Icons.Outlined.PersonAdd, height = 46.dp, corner = 14.dp) {
                    state.accountError = null
                    state.showAddAccount = true
                }
            }
        }
    }
}
