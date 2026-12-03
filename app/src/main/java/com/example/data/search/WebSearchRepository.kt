package com.example.data.search

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.domain.WebSearchOutcome
import com.example.domain.WebSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "WebSearchRepo"

class WebSearchRepository(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun isNetworkAvailable(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            Log.w(TAG, "Connectivity check failed", e)
            false
        }
    }

    fun shouldAutoSearch(query: String): Boolean {
        val q = query.lowercase()
        val triggers = listOf(
            "latest", "current", "today", "news", "recent", "2025", "2026", "2027",
            "who is the", "president", "prime minister", "chief minister", "governor",
            "score", "winner", "result", "date", "schedule", "price", "population",
            "live", "update", "isro", "chandrayaan", "aditya", "budget", "election",
            "search", "google", "internet", "web", "source", "link",
            "ताजा", "नवीनतम", "वर्तमान", "आज", "समाचार", "कौन है", "कब है", "खोजें", "इंटरनेट"
        )
        return triggers.any { q.contains(it) }
    }

    suspend fun searchWeb(query: String): WebSearchOutcome = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext WebSearchOutcome.Unavailable("No active internet connection.")
        }

        val cleanQuery = query.trim().take(220)
        if (cleanQuery.isBlank()) {
            return@withContext WebSearchOutcome.Skipped
        }

        var hadAnyNetworkSuccess = false
        val collected = mutableListOf<WebSource>()

        try {
            coroutineScope {
                val hasDevanagari = cleanQuery.any { it in '\u0900'..'\u097F' }

                val ddgHtmlDeferred = async { fetchDuckDuckGoHtml(cleanQuery) }
                val wikiEnDeferred = async { fetchWikipediaSearch(cleanQuery, lang = "en") }
                val wikiHiDeferred = if (hasDevanagari) {
                    async { fetchWikipediaSearch(cleanQuery, lang = "hi") }
                } else null
                val ddgInstantDeferred = async { fetchDuckDuckGoInstant(cleanQuery) }

                ddgHtmlDeferred.await().let { (ok, items) ->
                    if (ok) hadAnyNetworkSuccess = true
                    collected.addAll(items)
                }
                wikiHiDeferred?.await()?.let { (ok, items) ->
                    if (ok) hadAnyNetworkSuccess = true
                    collected.addAll(items)
                }
                wikiEnDeferred.await().let { (ok, items) ->
                    if (ok) hadAnyNetworkSuccess = true
                    collected.addAll(items)
                }
                ddgInstantDeferred.await().let { (ok, items) ->
                    if (ok) hadAnyNetworkSuccess = true
                    collected.addAll(items)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Web search failed", e)
            return@withContext WebSearchOutcome.Unavailable(
                e.localizedMessage ?: "Live web search failed."
            )
        }

        val deduplicated = collected
            .filter { it.url.startsWith("http") && it.title.isNotBlank() }
            .distinctBy { it.url.substringBefore("#").trimEnd('/') }
            .take(5)

        return@withContext when {
            deduplicated.isNotEmpty() -> WebSearchOutcome.Success(deduplicated)
            hadAnyNetworkSuccess -> WebSearchOutcome.Unavailable(
                "No matching live web sources were returned for this query."
            )
            else -> WebSearchOutcome.Unavailable(
                "Could not reach web search services right now."
            )
        }
    }

    private fun fetchWikipediaSearch(query: String, lang: String): Pair<Boolean, List<WebSource>> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url =
                "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&utf8=&format=json&srlimit=3"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "IAIO-Shivam-EduBot/1.0 (Android)")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Wikipedia ($lang) HTTP ${response.code}")
                    return false to emptyList()
                }
                val body = response.body?.string() ?: return false to emptyList()
                val json = JSONObject(body)
                val queryObj = json.optJSONObject("query") ?: return true to emptyList()
                val searchArray = queryObj.optJSONArray("search") ?: return true to emptyList()

                val results = mutableListOf<WebSource>()
                for (i in 0 until searchArray.length()) {
                    val item = searchArray.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val rawSnippet = item.optString("snippet")
                    val cleanSnippet = stripHtml(rawSnippet)
                    if (title.isNotBlank()) {
                        val pageSlug = URLEncoder.encode(title.replace(' ', '_'), "UTF-8")
                        results.add(
                            WebSource(
                                title = title,
                                url = "https://$lang.wikipedia.org/wiki/$pageSlug",
                                snippet = cleanSnippet,
                                sourceName = if (lang == "hi") "Wikipedia (हिन्दी)" else "Wikipedia"
                            )
                        )
                    }
                }
                true to results
            }
        } catch (e: Exception) {
            Log.w(TAG, "Wikipedia ($lang) search error: ${e.message}")
            false to emptyList()
        }
    }

    private fun fetchDuckDuckGoInstant(query: String): Pair<Boolean, List<WebSource>> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "IAIO-Shivam-EduBot/1.0 (Android)")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false to emptyList()
                val body = response.body?.string() ?: return false to emptyList()
                val json = JSONObject(body)
                val results = mutableListOf<WebSource>()

                val abstractText = json.optString("AbstractText").trim()
                val abstractUrl = json.optString("AbstractURL").trim()
                val heading = json.optString("Heading").trim()
                val source = json.optString("AbstractSource").trim().ifBlank { "DuckDuckGo" }
                if (abstractText.isNotBlank() && abstractUrl.startsWith("http")) {
                    results.add(
                        WebSource(
                            title = heading.ifBlank { source },
                            url = abstractUrl,
                            snippet = abstractText,
                            sourceName = source
                        )
                    )
                }

                val related = json.optJSONArray("RelatedTopics")
                if (related != null) {
                    for (i in 0 until minOf(related.length(), 3)) {
                        val obj = related.optJSONObject(i) ?: continue
                        val firstUrl = obj.optString("FirstURL").trim()
                        val text = obj.optString("Text").trim()
                        if (firstUrl.startsWith("http") && text.isNotBlank()) {
                            results.add(
                                WebSource(
                                    title = text.substringBefore(" - ").take(80),
                                    url = firstUrl,
                                    snippet = text,
                                    sourceName = "Web Reference"
                                )
                            )
                        }
                    }
                }
                true to results
            }
        } catch (e: Exception) {
            Log.w(TAG, "DuckDuckGo instant error: ${e.message}")
            false to emptyList()
        }
    }

    private fun fetchDuckDuckGoHtml(query: String): Pair<Boolean, List<WebSource>> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://html.duckduckgo.com/html/?q=$encoded"
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
                )
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "DDG HTML HTTP ${response.code}")
                    return false to emptyList()
                }
                val html = response.body?.string() ?: return false to emptyList()
                val anchorRegex = Regex(
                    """<a[^>]*class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                )
                val snippetRegex = Regex(
                    """<a[^>]*class="result__snippet"[^>]*>(.*?)</a>""",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                )

                val anchors = anchorRegex.findAll(html).take(4).toList()
                val snippets = snippetRegex.findAll(html).take(4).map { stripHtml(it.groupValues[1]) }.toList()
                val results = mutableListOf<WebSource>()

                anchors.forEachIndexed { index, match ->
                    val rawHref = match.groupValues[1]
                    val resolvedUrl = resolveDdgRedirect(rawHref)
                    val title = stripHtml(match.groupValues[2])
                    val snippet = snippets.getOrNull(index).orEmpty()
                    if (resolvedUrl.startsWith("http") && title.isNotBlank()) {
                        val host = resolvedUrl
                            .substringAfter("://")
                            .substringBefore("/")
                            .removePrefix("www.")
                        results.add(
                            WebSource(
                                title = title,
                                url = resolvedUrl,
                                snippet = snippet,
                                sourceName = host.ifBlank { "Web" }
                            )
                        )
                    }
                }
                true to results
            }
        } catch (e: Exception) {
            Log.w(TAG, "DDG HTML error: ${e.message}")
            false to emptyList()
        }
    }

    private fun resolveDdgRedirect(href: String): String {
        return try {
            val normalized = if (href.startsWith("//")) "https:$href" else href
            if (normalized.contains("uddg=")) {
                val encodedTarget = normalized.substringAfter("uddg=").substringBefore("&")
                URLDecoder.decode(encodedTarget, "UTF-8")
            } else {
                normalized
            }
        } catch (_: Exception) {
            href
        }
    }

    private fun stripHtml(input: String): String {
        return input
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
