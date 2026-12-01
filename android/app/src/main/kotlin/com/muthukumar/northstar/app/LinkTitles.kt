package com.muthukumar.northstar.app

import com.muthukumar.northstar.data.TaskStore
import com.muthukumar.northstar.domain.Links
import com.muthukumar.northstar.model.TaskStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * A task whose title is just a link gets the page's title (og:title, then twitter:title, then <title>), and the link
 * moves to the top of its notes. Runs for every open task that has a bare-link title, wherever it came from: Quick Add,
 * the share sheet, another device or an agent, so tasks captured before this existed are fixed on the next launch too.
 * A link whose page can't be read (offline, no title, not HTML) keeps the link as the title and is tried again next launch;
 * the title stays tappable meanwhile.
 */
object LinkTitles {
    private val tried = mutableSetOf<String>()

    fun start(store: TaskStore, model: AppModel, scope: CoroutineScope) {
        scope.launch {
            store.snapshot.filter { it.loaded }.collect { snap ->
                snap.tasks.values.forEach { t ->
                    if (t.status != TaskStatus.Open) return@forEach
                    val url = Links.titleLink(t.title) ?: return@forEach
                    if (!tried.add(t.id + "|" + url)) return@forEach
                    scope.launch {
                        val title = withContext(Dispatchers.IO) { runCatching { fetchTitle(url) }.getOrNull() } ?: return@launch
                        val now = model.task(t.id) ?: return@launch
                        if (now.title.trim() != t.title.trim()) return@launch // renamed meanwhile: leave it
                        model.edit(now, now.copy(title = title, notes = Links.notesWithLink(url, now.notes)), "Title from link")
                    }
                }
            }
        }
    }

    private fun fetchTitle(url: String): String? {
        // X/Twitter pages are a script shell titled "X"; their public oEmbed endpoint has the post's author and text.
        if (Regex("""^https?://(www\.|mobile\.)?(x|twitter)\.com/[^/]+/status/""", RegexOption.IGNORE_CASE).containsMatchIn(url)) {
            return runCatching { tweetTitle(url) }.getOrNull()
        }
        // YouTube serves a consent wall to cookieless requests in some regions; its oEmbed has the video title.
        if (Regex("""^https?://((www|m|music)\.)?(youtube\.com|youtu\.be)/""", RegexOption.IGNORE_CASE).containsMatchIn(url)) {
            runCatching { oembedTitle("https://www.youtube.com/oembed?format=json&url=" + java.net.URLEncoder.encode(url, "UTF-8")) }.getOrNull()?.let { return it }
        }
        var target = URL(url)
        repeat(5) {
            val c = (target.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000; readTimeout = 8_000; instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36")
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("Accept-Language", "en")
            }
            try {
                val code = c.responseCode
                if (code in 300..399) {
                    // Follow redirects ourselves: HttpURLConnection won't switch http ↔ https.
                    target = URL(target, c.getHeaderField("Location") ?: return null); return@repeat
                }
                if (code !in 200..299) return null
                if (c.contentType?.contains("html", ignoreCase = true) == false) return null
                // The head is enough; cap what we read.
                val head = c.inputStream.bufferedReader(charset(c)).use { r ->
                    val buf = CharArray(256 * 1024); var n = 0
                    while (n < buf.size) { val k = r.read(buf, n, buf.size - n); if (k < 0) break; n += k
                        if (String(buf, 0, n).contains("</head>", ignoreCase = true)) break }
                    String(buf, 0, n)
                }
                return parseTitles(head).firstNotNullOfOrNull { raw -> Links.cleanTitle(decode(raw))?.takeUnless { generic(it, target) } }
            } finally { c.disconnect() }
        }
        return null
    }

    /** A site's name or a login wall says nothing about the link: keep the link as the title instead. */
    private fun generic(title: String, url: URL): Boolean {
        val t = title.lowercase().trim()
        val host = url.host.lowercase().removePrefix("www.").removePrefix("m.")
        return t.length < 3 || t == host || t == host.substringBefore('.') ||
            t in setOf("x", "twitter", "youtube", "instagram", "facebook", "linkedin", "reddit", "tiktok", "log in", "login", "sign in",
                "just a moment...", "attention required!", "access denied", "403 forbidden", "404 not found", "page not found",
                "check out this chat", "chatgpt", "before you continue", "before you continue to youtube")
    }

    private fun tweetTitle(url: String): String? {
        val api = URL("https://publish.twitter.com/oembed?omit_script=1&dnt=1&url=" + java.net.URLEncoder.encode(url.substringBefore('?'), "UTF-8"))
        val c = (api.openConnection() as HttpURLConnection).apply { connectTimeout = 8_000; readTimeout = 8_000 }
        try {
            if (c.responseCode !in 200..299) return null
            val json = org.json.JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val author = json.optString("author_name").trim()
            // html is <blockquote><p>text</p>&mdash; Author (@handle) <a>date</a></blockquote>
            val p = Regex("<p[^>]*>([\\s\\S]*?)</p>", RegexOption.IGNORE_CASE).find(json.optString("html"))?.groupValues?.get(1).orEmpty()
            val text = decode(p.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " ")).replace(Regex("https?://t\\.co/\\S+"), "").trim()
            val title = when {
                author.isNotEmpty() && text.isNotEmpty() -> "$author: $text"
                author.isNotEmpty() -> "Post by $author"
                else -> text
            }
            return Links.cleanTitle(title)
        } finally { c.disconnect() }
    }

    private fun oembedTitle(api: String): String? {
        val c = (URL(api).openConnection() as HttpURLConnection).apply { connectTimeout = 8_000; readTimeout = 8_000 }
        try {
            if (c.responseCode !in 200..299) return null
            return Links.cleanTitle(org.json.JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optString("title"))
        } finally { c.disconnect() }
    }

    private fun charset(c: HttpURLConnection) =
        Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(c.contentType.orEmpty())?.groupValues?.get(1)
            ?.let { runCatching { charset(it) }.getOrNull() } ?: Charsets.UTF_8

    /** Candidates in order: og:title, twitter:title, <title>. */
    private fun parseTitles(html: String): List<String> {
        val metas = Regex("<meta\\s[^>]*>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }.toList()
        fun meta(key: String) = metas.firstOrNull {
            Regex("(?:property|name)\\s*=\\s*[\"']${Regex.escape(key)}[\"']", RegexOption.IGNORE_CASE).containsMatchIn(it)
        }?.let { Regex("content\\s*=\\s*(\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE).find(it) }
            ?.let { m -> m.groupValues[2].ifEmpty { m.groupValues[3] } }?.takeIf { it.isNotBlank() }
        return listOfNotNull(meta("og:title"), meta("twitter:title"),
            Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1))
    }

    private fun decode(s: String): String =
        android.text.Html.fromHtml(s, android.text.Html.FROM_HTML_MODE_LEGACY).toString()
}
