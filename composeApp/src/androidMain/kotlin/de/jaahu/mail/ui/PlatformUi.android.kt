package de.jaahu.mail.ui

import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import de.jaahu.mail.model.OutAttachment

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun rememberAttachmentPicker(onPicked: (List<OutAttachment>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val callback by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val resolver = context.contentResolver
        val picked = uris.mapNotNull { uri ->
            runCatching {
                val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: "Anhang"
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                OutAttachment(name, bytes, resolver.getType(uri) ?: "application/octet-stream")
            }.getOrNull()
        }
        if (picked.isNotEmpty()) callback(picked)
    }
    return { launcher.launch(arrayOf("*/*")) }
}

actual fun decodeImage(bytes: ByteArray): ImageBitmap? = runCatching {
    // Sehr große Bilder verkleinert laden, damit der Speicher reicht.
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 2400 || bounds.outHeight / sample > 4000) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
}.getOrNull()
