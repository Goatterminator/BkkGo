package hu.bkkmenetrend.util

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.core.text.HtmlCompat

/** A BKK forgalmi hírek HTML-t tartalmaznak (<ul>, <strong>, <p>); ezt formázott szöveggé alakítjuk. */
fun String.htmlToAnnotated(): AnnotatedString {
    if (!contains('<') && !contains('&')) return AnnotatedString(trim())
    val normalized = trim()
        // a listaelemeket és bekezdéseket sortöréssé/felsorolássá alakítjuk, hogy ne ragadjanak össze
        .replace(Regex("(?i)<li>\\s*"), "<br>• ")
        .replace(Regex("(?i)</li>|</?ul>|</?ol>"), "")
        .replace(Regex("(?i)<p>\\s*"), "<br>")
        .replace(Regex("(?i)</p>"), "")
        .replace(Regex("^(\\s*<br>)+", RegexOption.IGNORE_CASE), "")
    val a = AnnotatedString.fromHtml(normalized)
    // felesleges üres sorok a végén/elején
    val text = a.text
    var start = 0; var end = text.length
    while (start < end && text[start].isWhitespace()) start++
    while (end > start && text[end - 1].isWhitespace()) end--
    return a.subSequence(start, end)
}

/** HTML → sima szöveg (értesítésekhez). */
fun String.htmlToPlain(): String =
    if (!contains('<') && !contains('&')) trim()
    else HtmlCompat.fromHtml(replace(Regex("(?i)<li>"), "<br>• "), HtmlCompat.FROM_HTML_MODE_COMPACT).toString()
        .replace(Regex("\n{2,}"), "\n").trim()

/** Első betű nagybetűvel (a BKK címek gyakran kisbetűvel kezdődnek). */
fun String.capitalizeFirst(): String = replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
