package com.audiofy.app.data.search

import java.text.Normalizer

/**
 * On-device "find" matching shared by every playlist / collection and the add-songs picker.
 *
 * Case-, accent- and punctuation-insensitive; every word typed must appear in at least one field,
 * so "arijit kesariya" finds Kesariya by Arijit Singh and "beyonce" finds "Beyoncé".
 */
object TextMatch {
    private val MARKS = Regex("""\p{M}+""")
    private val NON_WORD = Regex("""[^\p{L}\p{N}]+""")
    private val APOSTROPHES = Regex("""['’`]""")

    fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFKD)
            .replace(MARKS, "")
            .replace(APOSTROPHES, "") // "don't" → "dont", not "don t"
            .replace(NON_WORD, " ")
            .trim()

    fun tokens(query: String): List<String> = normalize(query).split(' ').filter { it.isNotEmpty() }

    /** True when every token of [query] is contained in at least one of [fields]. A blank query matches. */
    fun matches(query: String, vararg fields: String?): Boolean {
        val words = tokens(query)
        if (words.isEmpty()) return true
        val haystacks = fields.mapNotNull { it?.let(::normalize) }
        return words.all { w -> haystacks.any { it.contains(w) } }
    }

    /** Filters [items] with the query prepared once (cheap for long lists filtered on every keystroke). */
    fun <T> filter(items: List<T>, query: String, fields: (T) -> List<String?>): List<T> {
        val words = tokens(query)
        if (words.isEmpty()) return items
        return items.filter { item ->
            val haystacks = fields(item).mapNotNull { it?.let(::normalize) }
            words.all { w -> haystacks.any { it.contains(w) } }
        }
    }
}
