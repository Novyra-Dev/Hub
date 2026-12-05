package dev.hub.app

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI

data class Site(
    val id: Long,
    val name: String,
    val url: String,
    val lastVisited: Long = 0L,
    val visits: Int = 0,
    val pinned: Boolean = false,
)

/** Returns a clean http(s) link, or null if the input is not a usable web address. */
fun normalizeUrl(input: String): String? {
    val t = input.trim()
    if (t.isEmpty() || t.any { it.isWhitespace() }) return null
    val full = if (t.contains("://")) {
        if (!t.startsWith("http://", ignoreCase = true) && !t.startsWith("https://", ignoreCase = true)) return null
        t
    } else {
        "https://$t"
    }
    val host = runCatching { URI(full).host }.getOrNull()
    if (host.isNullOrBlank()) return null
    if (!host.contains('.') && host != "localhost") return null
    return full
}

/** Short display name for a link: the host without "www.". */
fun hostOf(url: String): String =
    runCatching { URI(url).host }.getOrNull()
        ?.removePrefix("www.")
        ?.takeIf { it.isNotBlank() }
        ?: url

fun relativeTime(now: Long, then: Long): String {
    if (then <= 0L) return "Never visited"
    val s = ((now - then) / 1000).coerceAtLeast(0)
    return when {
        s < 60 -> "Just now"
        s < 3600 -> "${s / 60} min ago"
        s < 86_400 -> "${s / 3600} h ago"
        s < 2 * 86_400 -> "Yesterday"
        s < 30 * 86_400 -> "${s / 86_400} days ago"
        s < 365 * 86_400 -> "${s / (30 * 86_400)} mo ago"
        else -> "${s / (365 * 86_400)} y ago"
    }
}

/** What a share from another app carries: a link, plus a title if the app sent one. */
data class SharedLink(val url: String, val name: String)

private val linkRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

/** Finds the link in shared text ("Title https://..." or just "github.com"). Null if there is no usable link. */
fun extractSharedLink(text: String?, subject: String?): SharedLink? {
    val t = text?.trim().orEmpty()
    if (t.isEmpty()) return null
    val m = linkRegex.find(t)
    val raw = m?.value?.trimEnd('.', ',', ')', ']', '!', '?', ';', ':') ?: t
    val url = normalizeUrl(raw) ?: return null
    val before = if (m != null) t.substring(0, m.range.first).trim().lineSequence().firstOrNull().orEmpty() else ""
    val name = subject?.trim().orEmpty().ifEmpty { before }.take(100)
    return SharedLink(url, name)
}

/** Same link written two ways ("https://a.com/" and "https://A.com") counts as one site. */
fun urlKey(url: String): String = url.trim().trimEnd('/').lowercase()

enum class SortMode(val label: String) {
    RECENT("Recent"),
    VISITS("Most visited"),
    NAME("A\u2013Z"),
    ADDED("Newest"),
}

/** Pinned sites always come first; [mode] orders the rest. */
fun sortSites(sites: List<Site>, mode: SortMode): List<Site> {
    val recent = compareByDescending<Site> { maxOf(it.lastVisited, it.id) }
    val order: Comparator<Site> = when (mode) {
        SortMode.RECENT -> recent
        SortMode.VISITS -> compareByDescending<Site> { it.visits }.then(recent)
        SortMode.NAME -> Comparator<Site> { a, b -> a.name.compareTo(b.name, ignoreCase = true) }
        SortMode.ADDED -> compareByDescending<Site> { it.id }
    }
    return sites.sortedWith(compareByDescending<Site> { it.pinned }.then(order))
}

class MergeResult(val sites: List<Site>, val added: Int, val skipped: Int)

/** Adds [incoming] to [existing]. Duplicates and links that are not http(s) are skipped; new sites get fresh ids. */
fun mergeSites(existing: List<Site>, incoming: List<Site>, now: Long): MergeResult {
    val seen = existing.map { urlKey(it.url) }.toMutableSet()
    var nextId = maxOf(now, (existing.maxOfOrNull { it.id } ?: 0L) + 1)
    val added = mutableListOf<Site>()
    var skipped = 0
    for (s in incoming) {
        val url = normalizeUrl(s.url)
        if (url == null || !seen.add(urlKey(url))) {
            skipped++
            continue
        }
        added += Site(
            id = nextId++,
            name = s.name.trim().take(100).ifEmpty { hostOf(url) },
            url = url,
            lastVisited = s.lastVisited.coerceAtLeast(0L),
            visits = s.visits.coerceAtLeast(0),
            pinned = s.pinned,
        )
    }
    return MergeResult(existing + added, added.size, skipped)
}

/** Reads a stream fully, or returns null if it is bigger than [maxBytes]. */
fun readLimited(input: InputStream, maxBytes: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        if (out.size() + n > maxBytes) return null
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

fun exportFileName(now: Long): String =
    "hub-sites-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(now)) + ".json"
