package com.example.ai

import com.example.model.WebSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

data class WebSearchResponse(
    val query: String,
    val results: List<WebSearchResult> = emptyList(),
    val errorMessage: String? = null,
    val engineUsed: String = ""
)

/**
 * Real-time HTTP web search client using DuckDuckGo HTML and Wikipedia OpenSearch API.
 * Never fabricates or hardcodes search results.
 */
object RealWebSearchClient {

    suspend fun search(query: String, maxResults: Int = 10): WebSearchResponse = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) {
            return@withContext WebSearchResponse(query = clean, errorMessage = "Enter a search query first.")
        }

        val ddgOutcome = runCatching { queryDuckDuckGoHtml(clean, maxResults) }
        val ddgResults = ddgOutcome.getOrNull().orEmpty()
        if (ddgResults.isNotEmpty()) {
            return@withContext WebSearchResponse(
                query = clean,
                results = ddgResults,
                engineUsed = "DuckDuckGo Web"
            )
        }

        val wikiOutcome = runCatching { queryWikipediaOpenSearch(clean, maxResults.coerceAtMost(8)) }
        val wikiResults = wikiOutcome.getOrNull().orEmpty()
        if (wikiResults.isNotEmpty()) {
            return@withContext WebSearchResponse(
                query = clean,
                results = wikiResults,
                engineUsed = "Wikipedia Search"
            )
        }

        val failure = ddgOutcome.exceptionOrNull() ?: wikiOutcome.exceptionOrNull()
        val msg = when (failure) {
            is UnknownHostException -> "DNS lookup failed while reaching search engines. Check internet or DNS settings."
            is SSLHandshakeException -> "Secure TLS handshake failed while contacting web search."
            is SocketTimeoutException -> "Web search timed out. Try again or check network speed."
            null -> "No live search results were returned for \"$clean\"."
            else -> "Web search failed: ${failure.localizedMessage ?: failure.javaClass.simpleName}"
        }
        WebSearchResponse(query = clean, errorMessage = msg)
    }

    private fun queryDuckDuckGoHtml(query: String, maxResults: Int): List<WebSearchResult> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://html.duckduckgo.com/html/?q=$encoded")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val html = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299 || html.isBlank()) {
                emptyList()
            } else {
                parseDuckDuckGoHtml(html, maxResults)
            }
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseDuckDuckGoHtml(html: String, maxResults: Int = 10): List<WebSearchResult> {
        val linkRegex = Regex(
            """<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val snippetRegex = Regex(
            """<(?:a|div)[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</(?:a|div)>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val links = linkRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).toList()
        val results = mutableListOf<WebSearchResult>()

        links.forEachIndexed { idx, match ->
            if (results.size >= maxResults) return@forEachIndexed
            val rawHref = unescapeHtml(match.groupValues[1])
            val resolvedUrl = unwrapDuckDuckGoRedirect(rawHref)
            val title = stripHtmlTags(match.groupValues[2]).trim()
            val snippet = snippets.getOrNull(idx)?.let { stripHtmlTags(it.groupValues[1]).trim() }.orEmpty()
            if (title.isNotBlank() && (resolvedUrl.startsWith("http://") || resolvedUrl.startsWith("https://"))) {
                results += WebSearchResult(
                    title = title,
                    url = resolvedUrl,
                    snippet = snippet.ifBlank { resolvedUrl },
                    source = "DuckDuckGo"
                )
            }
        }
        return results
    }

    private fun queryWikipediaOpenSearch(query: String, limit: Int): List<WebSearchResult> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://en.wikipedia.org/w/api.php?action=opensearch&format=json&limit=$limit&search=$encoded")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 9_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "JarvisAndroidAssistant/5.0")
        }
        return try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299 || body.isBlank()) {
                emptyList()
            } else {
                parseWikipediaOpenSearch(body)
            }
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseWikipediaOpenSearch(jsonBody: String): List<WebSearchResult> {
        val root = JSONArray(jsonBody)
        if (root.length() < 4) return emptyList()
        val titles = root.optJSONArray(1) ?: return emptyList()
        val descriptions = root.optJSONArray(2)
        val urls = root.optJSONArray(3) ?: return emptyList()
        val list = mutableListOf<WebSearchResult>()
        val count = minOf(titles.length(), urls.length())
        for (i in 0 until count) {
            val t = titles.optString(i).trim()
            val u = urls.optString(i).trim()
            val d = descriptions?.optString(i)?.trim().orEmpty()
            if (t.isNotBlank() && u.startsWith("http")) {
                list += WebSearchResult(
                    title = t,
                    url = u,
                    snippet = d.ifBlank { "Wikipedia article for $t" },
                    source = "Wikipedia"
                )
            }
        }
        return list
    }

    internal fun unwrapDuckDuckGoRedirect(rawHref: String): String {
        val href = when {
            rawHref.startsWith("//") -> "https:$rawHref"
            else -> rawHref
        }
        val uddgMatch = Regex("""[?&]uddg=([^&]+)""").find(href)
        if (uddgMatch != null) {
            return runCatching {
                URLDecoder.decode(uddgMatch.groupValues[1], "UTF-8")
            }.getOrDefault(href)
        }
        return href
    }

    private fun stripHtmlTags(raw: String): String {
        return unescapeHtml(raw.replace(Regex("<[^>]+>"), " "))
            .replace(Regex("\\s+"), " ")
    }

    private fun unescapeHtml(raw: String): String {
        return raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
    }
}
