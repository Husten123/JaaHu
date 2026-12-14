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
