package tachiyomi.core.common.util.lang

import java.text.Collator
import java.util.Locale

private val collator by lazy {
    val locale = Locale.getDefault()
    Collator.getInstance(locale).apply {
        strength = Collator.PRIMARY
    }
}

/**
 * The order titles are shelved in: letters the way the user's language sorts them, and numbers by how much they are, so
 * that volume 2 comes before volume 10.
 */
fun String.compareToWithCollator(other: String): Int {
    var i = 0
    var j = 0
    while (true) {
        val textEnd = endOfRun(i) { !it.isAsciiDigit() }
        val otherTextEnd = other.endOfRun(j) { !it.isAsciiDigit() }
        val byText = collator.compare(substring(i, textEnd), other.substring(j, otherTextEnd))
        if (byText != 0) return byText

        val numberEnd = endOfRun(textEnd) { it.isAsciiDigit() }
        val otherNumberEnd = other.endOfRun(otherTextEnd) { it.isAsciiDigit() }
        val byNumber = compareNumbers(substring(textEnd, numberEnd), other.substring(otherTextEnd, otherNumberEnd))
        if (byNumber != 0) return byNumber

        if (numberEnd == length || otherNumberEnd == other.length) {
            return (length - numberEnd).compareTo(other.length - otherNumberEnd)
        }
        i = numberEnd
        j = otherNumberEnd
    }
}

/** Digits are compared as text, since a number in a title can be longer than any type for it. */
private fun compareNumbers(a: String, b: String): Int {
    if (a.isEmpty() || b.isEmpty()) return a.length.compareTo(b.length)
    val x = a.trimStart('0')
    val y = b.trimStart('0')
    return if (x.length != y.length) x.length.compareTo(y.length) else x.compareTo(y)
}

private inline fun String.endOfRun(start: Int, belongs: (Char) -> Boolean): Int {
    var end = start
    while (end < length && belongs(this[end])) end++
    return end
}

private fun Char.isAsciiDigit() = this in '0'..'9'
