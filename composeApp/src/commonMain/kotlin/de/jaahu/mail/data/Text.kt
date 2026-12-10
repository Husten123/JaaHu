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
