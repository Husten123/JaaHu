package de.jaahu.mail.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import de.jaahu.mail.model.OutAttachment
import java.awt.FileDialog
import java.awt.Frame
import java.nio.file.Files

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Am PC gibt es keine Zurück-Taste.
}

@Composable
actual fun rememberAttachmentPicker(onPicked: (List<OutAttachment>) -> Unit): () -> Unit = {
    val dialog = FileDialog(null as Frame?, "Anhang auswählen", FileDialog.LOAD)
    dialog.isMultipleMode = true
    dialog.isVisible = true
    val picked = dialog.files.orEmpty().mapNotNull { file ->
        runCatching {
            OutAttachment(
                name = file.name,
                bytes = file.readBytes(),
                mime = Files.probeContentType(file.toPath()) ?: "application/octet-stream",
            )
        }.getOrNull()
    }
    if (picked.isNotEmpty()) onPicked(picked)
}

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

/** Hält die JavaFX-WebView einer Mail (läuft im JavaFX-Thread). */
private class FxHolder {
    var engine: javafx.scene.web.WebEngine? = null
    var html: String? = null

    fun show(newHtml: String) {
        if (newHtml == html) return
        html = newHtml
        val e = engine ?: return
        javafx.application.Platform.runLater { e.loadContent(newHtml) }
    }
}

@androidx.compose.runtime.Composable
actual fun HtmlView(html: String, allowRemote: Boolean, dark: Boolean, onLink: (String) -> Unit, modifier: androidx.compose.ui.Modifier) {
    val shown = if (dark) de.jaahu.mail.data.injectCss(html, de.jaahu.mail.data.DARK_INVERT_CSS) else html
    val link = androidx.compose.runtime.rememberUpdatedState(onLink)
    val holder = androidx.compose.runtime.remember { FxHolder() }
    androidx.compose.ui.awt.SwingPanel(
        background = if (dark) androidx.compose.ui.graphics.Color(0xFF1E1E1E) else androidx.compose.ui.graphics.Color.White,
        modifier = modifier,
        factory = {
            javafx.embed.swing.JFXPanel().also { panel ->
                javafx.application.Platform.setImplicitExit(false)
                javafx.application.Platform.runLater {
                    val view = javafx.scene.web.WebView()
                    view.isContextMenuEnabled = false
                    val engine = view.engine
                    engine.isJavaScriptEnabled = false
                    engine.locationProperty().addListener { _, _, location ->
                        if (location != null && (location.startsWith("http") || location.startsWith("mailto:"))) {
                            link.value(location)
                            // Mail wieder anzeigen statt der Webseite
                            holder.html?.let { h -> javafx.application.Platform.runLater { engine.loadContent(h) } }
                        }
                    }
                    holder.engine = engine
                    panel.scene = javafx.scene.Scene(view)
                    holder.html?.let { engine.loadContent(it) }
                }
            }
        },
        update = { holder.show(shown) },
    )
}
