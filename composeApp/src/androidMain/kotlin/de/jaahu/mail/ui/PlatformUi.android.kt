package de.jaahu.mail.ui

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun HtmlView(html: String, allowRemote: Boolean, onLink: (String) -> Unit, modifier: Modifier) {
    val link by rememberUpdatedState(onLink)
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.WHITE)
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                // Breite Newsletter auf Bildschirmbreite verkleinern, Zoomen mit zwei Fingern erlaubt
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.textZoom = 100
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        link(request.url.toString())
                        return true
                    }
                }
            }
        },
        update = { view ->
            view.settings.blockNetworkImage = !allowRemote
            if (view.tag != html) {
                view.tag = html
                view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        },
    )
}
