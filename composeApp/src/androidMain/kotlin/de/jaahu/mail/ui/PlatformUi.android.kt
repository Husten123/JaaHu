package de.jaahu.mail.ui

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.ContextThemeWrapper
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import de.jaahu.mail.data.DARK_INVERT_CSS
import de.jaahu.mail.data.injectCss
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
actual fun HtmlView(html: String, allowRemote: Boolean, dark: Boolean, onLink: (String) -> Unit, modifier: Modifier) {
    val link by rememberUpdatedState(onLink)
    // Algorithmisches Abdunkeln von Android (wie in anderen Mail-Apps); sonst Umfärbung per CSS
    val algorithmic = remember { WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING) }
    val shown = if (dark && !algorithmic) injectCss(html, DARK_INVERT_CSS) else html
    key(dark) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                // Die WebView dunkelt nur ab, wenn ihr Design dunkel ist.
                val themed = if (dark) ContextThemeWrapper(ctx, android.R.style.Theme_Material_NoActionBar) else ctx
                FitWebView(themed).apply {
                    setBackgroundColor(if (dark) 0xFF1E1E1E.toInt() else android.graphics.Color.WHITE)
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    // Breite Newsletter auf Bildschirmbreite verkleinern, Zoomen mit zwei Fingern erlaubt
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.textZoom = 100
                    if (algorithmic) {
                        WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, dark)
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            link(request.url.toString())
                            return true
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            (view as? FitWebView)?.fitSoon()
                        }
                    }
                }
            },
            update = { view ->
                view.settings.blockNetworkImage = !allowRemote
                if (view.tag != shown) {
                    view.tag = shown
                    (view as? FitWebView)?.newPage()
                    view.loadDataWithBaseURL(null, shown, "text/html", "utf-8", null)
                }
            },
        )
    }
}

/**
 * WebView, die zu breite Mails (z. B. Newsletter mit 600 px fester Breite) nach dem Laden
 * auf die Bildschirmbreite verkleinert. Danach kann man mit zwei Fingern wieder hineinzoomen.
 */
private class FitWebView(ctx: android.content.Context) : WebView(ctx) {
    private var userZoomed = false
    private var fitting = false

    fun newPage() {
        userZoomed = false
    }

    /** Mehrmals prüfen – Bilder und Tabellen werden oft erst nach und nach breiter. */
    fun fitSoon() {
        listOf(50L, 350L, 1000L, 2500L).forEach { postDelayed({ fit() }, it) }
    }

    private fun fit() {
        if (userZoomed || width <= 0) return
        val content = computeHorizontalScrollRange()
        if (content > width + 4) {
            fitting = true
            zoomBy((width.toFloat() / content).coerceIn(0.05f, 1f))
            scrollTo(0, scrollY)
            fitting = false
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (w != ow) fitSoon()
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.pointerCount > 1) userZoomed = true
        return super.onTouchEvent(event)
    }
}
