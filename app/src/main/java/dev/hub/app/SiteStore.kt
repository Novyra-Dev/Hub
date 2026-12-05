package dev.hub.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Reads and writes sites as JSON. Used for private app storage and for the export/import file. */
object SiteJson {
    private fun toArray(sites: List<Site>): JSONArray {
        val arr = JSONArray()
        sites.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("url", it.url)
                    .put("last", it.lastVisited)
                    .put("visits", it.visits)
                    .put("pinned", it.pinned)
            )
        }
        return arr
    }

    /** Entries that are damaged are skipped instead of failing the whole list. */
    private fun fromArray(arr: JSONArray): List<Site> =
        (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                Site(
                    id = o.optLong("id", 0L),
                    name = o.optString("name", ""),
                    url = o.getString("url"),
                    lastVisited = o.optLong("last", 0L),
                    visits = o.optInt("visits", 0),
                    pinned = o.optBoolean("pinned", false),
                )
            }.getOrNull()
        }

    fun encodeForStore(sites: List<Site>): String = toArray(sites).toString()

    fun decodeFromStore(raw: String): List<Site> =
        runCatching { fromArray(JSONArray(raw)) }.getOrDefault(emptyList())

    /** The export file: {"hub":1,"sites":[...]}. */
    fun exportJson(sites: List<Site>): String =
        JSONObject().put("hub", 1).put("sites", toArray(sites)).toString(2)

    /** Accepts an export file (object with "sites") or a bare list. Null if the text is neither. */
    fun importJson(raw: String): List<Site>? = runCatching {
        val t = raw.removePrefix("\uFEFF").trim()
        val arr = if (t.startsWith("[")) JSONArray(t) else JSONObject(t).getJSONArray("sites")
        fromArray(arr)
    }.getOrNull()
}

/** Keeps the list of sites in private app storage. Nothing leaves the phone. */
class SiteStore(context: Context) {
    private val prefs = context.getSharedPreferences("hub", Context.MODE_PRIVATE)

    fun load(): List<Site> {
        val raw = prefs.getString("sites", null) ?: return emptyList()
        return SiteJson.decodeFromStore(raw)
    }

    fun save(sites: List<Site>) {
        prefs.edit().putString("sites", SiteJson.encodeForStore(sites)).apply()
    }

    fun loadSort(): SortMode =
        runCatching { SortMode.valueOf(prefs.getString("sort", null) ?: "") }.getOrDefault(SortMode.RECENT)

    fun saveSort(mode: SortMode) {
        prefs.edit().putString("sort", mode.name).apply()
    }
}
