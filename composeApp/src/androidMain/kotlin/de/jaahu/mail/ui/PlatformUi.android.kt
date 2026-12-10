package de.jaahu.mail.ui

import android.provider.OpenableColumns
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
