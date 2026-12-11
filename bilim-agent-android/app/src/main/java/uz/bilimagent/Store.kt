package uz.bilimagent

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Kengaytmadagi chrome.storage.local bilan bir xil kalit-qiymat ombori (har kalit alohida faylda). */
object Store {
    private lateinit var dir: File

    fun init(ctx: Context) {
        if (!::dir.isInitialized) dir = File(ctx.applicationContext.filesDir, "store").apply { mkdirs() }
    }

    private fun file(key: String) = File(dir, URLEncoder.encode(key, "UTF-8") + ".json")

    @Synchronized fun getRaw(key: String): String? = file(key).takeIf { it.exists() }?.readText()

    @Synchronized fun put(key: String, json: String) {
        val tmp = File(dir, "write.tmp")
        tmp.writeText(json)
        tmp.renameTo(file(key))
    }

    @Synchronized fun remove(key: String) { file(key).delete() }

    @Synchronized fun lastModified(key: String): Long = file(key).let { if (it.exists()) it.lastModified() else 0L }

    @Synchronized fun keys(): List<String> =
        dir.listFiles()?.filter { it.name.endsWith(".json") }
            ?.map { URLDecoder.decode(it.name.removeSuffix(".json"), "UTF-8") } ?: emptyList()

    /** chrome.storage.local.get(keys) semantikasi: satr, massiv, obyekt yoki null (hammasi). */
    fun get(keysJson: String): String {
        val ks = when (val p = JSONTokener(keysJson).nextValue()) {
            is String -> listOf(p)
            is JSONArray -> (0 until p.length()).map { p.getString(it) }
            is JSONObject -> p.keys().asSequence().toList()
            else -> keys()
        }
        val out = JSONObject()
        for (k in ks) getRaw(k)?.let { out.put(k, JSONTokener(it).nextValue()) }
        return out.toString()
    }

    fun set(objJson: String) {
        val o = JSONObject(objJson)
        o.keys().forEach { put(it, o.get(it).toString()) }
    }

    fun dayKey(t: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(t))

    fun settings(): JSONObject = getRaw("settings")?.let { JSONObject(it) } ?: JSONObject()

    @Synchronized fun updateDay(fn: (JSONObject) -> Unit) {
        val key = "day:" + dayKey()
        val day = getRaw(key)?.let { JSONObject(it) } ?: JSONObject()
            .put("pages", JSONObject()).put("downloads", JSONArray())
            .put("events", JSONArray()).put("confirmed", false)
        fn(day)
        put(key, day.toString())
    }

    fun page(day: JSONObject, url: String, domain: String, kind: String): JSONObject {
        val pages = day.getJSONObject("pages")
        return pages.optJSONObject(url) ?: JSONObject().apply {
            put("url", url); put("domain", domain); put("title", ""); put("desc", ""); put("text", "")
            put("seconds", 0); put("likes", 0); put("saves", 0); put("comments", JSONArray())
            put("first", System.currentTimeMillis()); put("kind", kind)
            pages.put(url, this)
        }
    }
}
