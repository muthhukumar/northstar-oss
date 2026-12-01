package com.muthukumar.northstar.domain

/** Tasks whose whole title is a web link (what the share sheet and quick captures often produce). */
object Links {
    private val bare = Regex("""^(?:https?://|www\.)\S+$""", RegexOption.IGNORE_CASE)

    /** The URL when [title] is nothing but one link (http(s):// or www.), else null. "www." gets https://. */
    fun titleLink(title: String): String? {
        val t = title.trim()
        if (!bare.matches(t)) return null
        return if (t.startsWith("www.", ignoreCase = true)) "https://$t" else t
    }

    /** Readable title from a page title: whitespace collapsed, at most 200 characters. Null when nothing useful is left. */
    fun cleanTitle(raw: String?): String? {
        val t = raw?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (t.isEmpty() || titleLink(t) != null) return null
        return if (t.length <= 200) t else t.take(199).trimEnd() + "…"
    }

    /** Notes after moving the link out of the title: the link first, then whatever was already there. */
    fun notesWithLink(url: String, notes: String): String =
        if (notes.contains(url)) notes else if (notes.isBlank()) url else "$url\n\n$notes"
}
