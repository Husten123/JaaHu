package de.jaahu.mail.data

import de.jaahu.mail.model.MailDetail

private val namedEntities = mapOf(
    "nbsp" to " ", "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
    "auml" to "ä", "ouml" to "ö", "uuml" to "ü", "Auml" to "Ä", "Ouml" to "Ö", "Uuml" to "Ü",
    "szlig" to "ß", "euro" to "€", "copy" to "©", "reg" to "®", "ndash" to "–", "mdash" to "—",
    "hellip" to "…", "laquo" to "«", "raquo" to "»", "bdquo" to "„", "ldquo" to "“", "rdquo" to "”",
    "lsquo" to "‘", "rsquo" to "’", "bull" to "•", "middot" to "·", "zwnj" to "", "shy" to "",
)

/** Wandelt HTML-Mails in gut lesbaren Text um (Version 0.1 zeigt Mails als Text). */
fun htmlToText(html: String): String {
    var s = html
    s = s.replace(Regex("(?is)<(script|style|head|title)[^>]*>.*?</\\1\\s*>"), "")
    s = s.replace(Regex("(?is)<!--.*?-->"), "")
    s = s.replace(Regex("(?i)<br\\s*/?>"), "\n")
    s = s.replace(Regex("(?i)</(p|div|tr|h[1-6]|table|blockquote|section|article)\\s*>"), "\n")
    s = s.replace(Regex("(?i)<li[^>]*>"), "\n• ")
    s = s.replace(Regex("(?i)</t[dh]\\s*>"), "  ")
    s = s.replace(Regex("(?s)<[^>]+>"), "")
    s = s.replace(Regex("&#[xX]([0-9a-fA-F]+);")) { m ->
        m.groupValues[1].toIntOrNull(16)?.let(::codePointText) ?: ""
    }
    s = s.replace(Regex("&#(\\d+);")) { m ->
        m.groupValues[1].toIntOrNull()?.let(::codePointText) ?: ""
    }
    s = s.replace(Regex("&([a-zA-Z]+);")) { m -> namedEntities[m.groupValues[1]] ?: m.value }
    val lines = s.lines().map { it.replace(Regex("[ \\t\\u00A0]+"), " ").trim() }
    val out = StringBuilder()
    var blank = 0
    for (line in lines) {
        if (line.isEmpty()) {
            blank++
            if (blank <= 1 && out.isNotEmpty()) out.append('\n')
        } else {
            blank = 0
            out.append(line).append('\n')
        }
    }
    return out.toString().trim()
}

private fun codePointText(code: Int): String =
    if (code in 0..0xFFFF) code.toChar().toString() else ""

fun withPrefix(prefix: String, subject: String): String {
    val s = if (subject == NO_SUBJECT) "" else subject
    return if (s.trim().startsWith(prefix.trim(), ignoreCase = true)) s else prefix + s
}

const val NO_SUBJECT = "(kein Betreff)"

fun quoteForReply(d: MailDetail): String = buildString {
    append("\n\n")
    append("Am ").append(formatFullDate(d.summary.date)).append(" schrieb ").append(d.summary.fromName).append(":\n")
    d.body.trimEnd().lines().forEach { append("> ").append(it).append('\n') }
}

fun forwardText(d: MailDetail): String = buildString {
    append("\n\n---------- Weitergeleitete Nachricht ----------\n")
    append("Von: ").append(d.summary.fromName)
    if (d.summary.fromAddress.isNotBlank()) append(" <").append(d.summary.fromAddress).append('>')
    append('\n')
    append("Datum: ").append(formatFullDate(d.summary.date)).append('\n')
    append("Betreff: ").append(d.summary.subject).append('\n')
    if (d.toText.isNotBlank()) append("An: ").append(d.toText).append('\n')
    append('\n').append(d.body)
}

fun formatSize(bytes: Int): String = when {
    bytes <= 0 -> ""
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> {
        val tenth = bytes * 10L / (1024 * 1024)
        "${tenth / 10},${tenth % 10} MB"
    }
}

/** Teil eines Mailtextes: Text oder Bild. */
sealed interface BodyBlock {
    data class Text(val text: String) : BodyBlock
    data class Image(val src: String, val alt: String) : BodyBlock
}

private fun htmlAttr(tag: String, name: String): String? {
    val m = Regex("(?is)(?<![\\w-])$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))").find(tag) ?: return null
    return (m.groups[2] ?: m.groups[3] ?: m.groups[4])?.value?.replace("&amp;", "&")?.trim()
}

/** Zerlegt eine HTML-Mail in Text- und Bildteile. Winzige Bilder (Zählpixel) werden weggelassen. */
fun htmlToBlocks(html: String): List<BodyBlock> {
    val images = mutableListOf<BodyBlock.Image>()
    val cleaned = Regex("(?is)<(script|style|head|title)[^>]*>.*?</\\1\\s*>").replace(html, "")
    val marked = Regex("(?is)<img\\b[^>]*>").replace(cleaned) { m ->
        val tag = m.value
        val src = htmlAttr(tag, "src")
        val w = htmlAttr(tag, "width")?.filter(Char::isDigit)?.toIntOrNull()
        val h = htmlAttr(tag, "height")?.filter(Char::isDigit)?.toIntOrNull()
        val hidden = tag.contains("display:none", ignoreCase = true) || tag.contains("display: none", ignoreCase = true)
        if (src.isNullOrBlank() || hidden || (w != null && w <= 2) || (h != null && h <= 2)) {
            " "
        } else {
            images += BodyBlock.Image(src, htmlAttr(tag, "alt").orEmpty())
            "\n\u27E6IMG${images.size - 1}\u27E7\n"
        }
    }
    val text = htmlToText(marked)
    val blocks = mutableListOf<BodyBlock>()
    var last = 0
    Regex("\u27E6IMG(\\d+)\u27E7").findAll(text).forEach { m ->
        val before = text.substring(last, m.range.first).trim()
        if (before.isNotEmpty()) blocks += BodyBlock.Text(before)
        images.getOrNull(m.groupValues[1].toInt())?.let { blocks += it }
        last = m.range.last + 1
    }
    val rest = text.substring(last).trim()
    if (rest.isNotEmpty()) blocks += BodyBlock.Text(rest)
    return blocks
}

private fun imageMime(bytes: ByteArray): String = when {
    bytes.size > 3 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() -> "image/png"
    bytes.size > 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "image/jpeg"
    bytes.size > 3 && bytes[0] == 0x47.toByte() && bytes[1] == 0x49.toByte() -> "image/gif"
    bytes.size > 11 && bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte() -> "image/webp"
    else -> "image/png"
}

/**
 * Bereitet eine HTML-Mail für die Webansicht vor: eingebettete Bilder (cid:) werden direkt
 * eingesetzt, externe Bilder bei Bedarf gesperrt, und die Mail wird an die Breite angepasst.
 */
@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
fun prepareHtml(html: String, inline: Map<String, ByteArray>, allowRemote: Boolean): String {
    var s = html
    s = Regex("(?i)cid:([^\"'\\s>)]+)").replace(s) { m ->
        val id = m.groupValues[1]
        val bytes = inline[id] ?: inline.entries.firstOrNull { it.key.equals(id, ignoreCase = true) }?.value
        if (bytes == null) m.value else "data:${imageMime(bytes)};base64,${kotlin.io.encoding.Base64.Default.encode(bytes)}"
    }
    if (!allowRemote) {
        s = Regex("(?i)(<img\\b[^>]*?\\s)src(\\s*=\\s*[\"']?\\s*(?:https?:)?//)").replace(s) { m ->
            m.groupValues[1] + "data-jaahu-src" + m.groupValues[2]
        }
        s = Regex("(?i)url\\(\\s*([\"']?)\\s*(https?:)?//").replace(s) { "url(${it.groupValues[1]}about:blank#" }
    }
    // Eigene Viewport-Angaben der Mail entfernen (verhindern oft das Einpassen/Zoomen)
    s = Regex("(?i)<meta[^>]+name\\s*=\\s*[\"']?viewport[^>]*>").replace(s, "")
    val head = "<meta charset=\"utf-8\">" +
        "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
        "<style>html,body{margin:0;padding:0;background:#ffffff;}" +
        "body{padding:8px;word-wrap:break-word;-webkit-text-size-adjust:100%;}" +
        "img{max-width:100%;}</style>"
    val headTag = Regex("(?i)<head[^>]*>").find(s)
    val htmlTag = Regex("(?i)<html[^>]*>").find(s)
    return when {
        headTag != null -> s.substring(0, headTag.range.last + 1) + head + s.substring(headTag.range.last + 1)
        htmlTag != null -> s.substring(0, htmlTag.range.last + 1) + "<head>$head</head>" + s.substring(htmlTag.range.last + 1)
        else -> "<!DOCTYPE html><html><head>$head</head><body>$s</body></html>"
    }
}

/** Dunkle Darstellung per Umfärbung (Bilder bleiben unverändert). Für den PC und als Rückfall am Handy. */
const val DARK_INVERT_CSS =
    "html,body{background:#e1e1e1!important;}" +
        "html{filter:invert(1) hue-rotate(180deg);-webkit-filter:invert(1) hue-rotate(180deg);}" +
        "img,video,picture,svg,canvas,[style*=\"background-image\"],[background]" +
        "{filter:invert(1) hue-rotate(180deg);-webkit-filter:invert(1) hue-rotate(180deg);}"

/** Fügt CSS in den Kopfbereich einer (mit [prepareHtml] vorbereiteten) Mail ein. */
fun injectCss(html: String, css: String): String {
    val tag = "<style>$css</style>"
    val end = html.indexOf("</head>", ignoreCase = true)
    return if (end >= 0) html.substring(0, end) + tag + html.substring(end) else tag + html
}
