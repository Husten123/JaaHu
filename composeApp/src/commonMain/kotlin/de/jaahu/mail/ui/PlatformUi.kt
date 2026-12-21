package de.jaahu.mail.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import de.jaahu.mail.model.OutAttachment

/** Android: Zurück-Taste abfangen. PC: ohne Wirkung. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/** Liefert eine Funktion, die die Dateiauswahl für Anhänge öffnet. */
@Composable
expect fun rememberAttachmentPicker(onPicked: (List<OutAttachment>) -> Unit): () -> Unit

/** Wandelt Bilddaten (PNG, JPEG, GIF, WebP …) in ein anzeigbares Bild um. */
expect fun decodeImage(bytes: ByteArray): ImageBitmap?

/** Zeigt eine HTML-Mail wie im Browser an (Android: WebView, PC: JavaFX WebView). */
@Composable
expect fun HtmlView(html: String, allowRemote: Boolean, dark: Boolean, onLink: (String) -> Unit, modifier: Modifier)
