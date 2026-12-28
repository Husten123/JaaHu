package de.jaahu.mail

import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import de.jaahu.mail.res.Res
import de.jaahu.mail.res.jaahu_icon
import de.jaahu.mail.ui.App
import org.jetbrains.compose.resources.painterResource
import java.awt.Dimension

fun main() = application {
    val platform = remember { DesktopPlatform() }
    val windowState = rememberWindowState(width = 1440.dp, height = 900.dp)
    Window(
        onCloseRequest = ::exitApplication,
        title = "JaaHu Mail",
        icon = painterResource(Res.drawable.jaahu_icon),
        state = windowState,
    ) {
        window.minimumSize = Dimension(960, 620)
        App(platform)
    }
}
