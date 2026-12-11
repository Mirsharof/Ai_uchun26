package uz.bilimagent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject
import java.text.Normalizer

/** Taqiqlangan manbalar ro'yxati (Oliy sud) bilan solishtirish. bilim-agent/restricted.js ning Kotlin nusxasi. */
object Restricted {
    class Item(val p: String, val name: String)
    class Match(val item: Item, val level: String, val key: String)

    private var ids = HashMap<String, Item>()
    private var names = HashMap<String, Item>()
    private var prefixes = ArrayList<Triple<String, Item, Boolean>>()
    private var loaded = -1L

    private val cyr = mapOf('а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo", 'ж' to "j",
        'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "x", 'ц' to "s", 'ч' to "ch", 'ш' to "sh", 'щ' to "sh", 'ъ' to "",
        'ы' to "i", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya", 'ў' to "o", 'қ' to "q", 'ғ' to "g", 'ҳ' to "h")
    private val generic = setOf("abdulloh", "alhamdulilah", "abu umar", "abu abdulloh", "islom", "tavhid", "abdulox", "hamza")

    fun fold(s: String): String {
        val sb = StringBuilder()
        for (c in s.lowercase()) sb.append(cyr[c] ?: c)
        return Normalizer.normalize(sb, Normalizer.Form.NFKD).replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[ʻʼ’‘`'´]"), "").replace('x', 'h').replace('q', 'k').replace('w', 'v')
            .replace(Regex("[^a-z0-9]+"), " ").replace(Regex("(.)\\1+"), "$1").trim()
    }

    fun platformOf(host: String): String {
        val h = host.removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
        fun ends(vararg d: String) = d.any { h == it || h.endsWith(".$it") }
        return when {
            ends("t.me", "telegram.me", "telegram.org") -> "telegram"
            ends("instagram.com") -> "instagram"
            ends("threads.net", "threads.com") -> "threads"
            ends("youtube.com", "youtu.be") -> "youtube"
            ends("tiktok.com") -> "tiktok"
            ends("facebook.com", "fb.com") -> "facebook"
            ends("ok.ru") -> "ok"
            else -> "site"
        }
    }

    fun platformOfPackage(pkg: String) = when {
        pkg.startsWith("com.instagram.barcelona") -> "threads"
        pkg.startsWith("com.instagram") -> "instagram"
        pkg.contains("musically") || pkg.contains("trill") -> "tiktok"
        pkg == "com.google.android.youtube" -> "youtube"
        pkg == "com.facebook.katana" -> "facebook"
        pkg == "ru.ok.android" -> "ok"
        pkg.contains("telegram") || pkg.contains("challegram") -> "telegram"
        else -> "site"
    }

    private fun idFromUrl(raw: String): Pair<String, String>? {
        val u = try { Uri.parse(raw) } catch (_: Exception) { return null }
        val host = u.host ?: return null
        val p = platformOf(host)
        val seg = u.pathSegments ?: emptyList()
        var id = when (p) {
            "telegram" -> Regex("@(\\w+)|domain=(\\w+)").find((u.fragment ?: "") + (u.query ?: ""))
                ?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
                ?: if (host.startsWith("web.")) "" else if (seg.firstOrNull() == "s") seg.getOrNull(1) ?: "" else seg.firstOrNull() ?: ""
            "tiktok", "youtube" -> seg.firstOrNull { it.startsWith("@") }?.drop(1)
                ?: if (seg.firstOrNull() in listOf("c", "user", "channel")) seg.getOrNull(1) ?: "" else ""
            "instagram", "threads", "facebook", "ok" ->
                if (seg.firstOrNull() in listOf("stories", "groups", "group", "profile")) seg.getOrNull(1) ?: "" else seg.firstOrNull() ?: ""
            else -> ""
        }
        if (id in listOf("p", "reel", "reels", "explore", "watch", "share", "feed")) id = ""
        return p to id.removePrefix("@").lowercase()
    }

    @Synchronized fun ensure(ctx: Context) {
        val stored = Store.lastModified("restricted")
        if (stored == loaded && ids.isNotEmpty()) return
        val src = Store.getRaw("restricted") ?: ctx.assets.open("restricted.json").bufferedReader().readText()
        val list = JSONObject(src).getJSONArray("items")
        val nIds = HashMap<String, Item>(); val nNames = HashMap<String, Item>(); val nPre = ArrayList<Triple<String, Item, Boolean>>()
        fun clean(l: String) = l.lowercase().removePrefix("https://").removePrefix("http://").removePrefix("www.")
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            val it = Item(o.getString("p"), o.getString("name"))
            val la = o.getJSONArray("links"); val links = (0 until la.length()).map { clean(la.getString(it)) }
            for (low in links) {
                if (!low.contains('/')) { if (links.none { x -> x.startsWith("$low/") }) nPre.add(Triple(low, it, true)); continue }
                val r = idFromUrl("https://$low")
                if (r != null && r.first != "site" && r.second.isNotEmpty()) nIds.putIfAbsent(r.first + ":" + r.second, it)
                else nPre.add(Triple(low, it, false))
            }
            val ha = o.getJSONArray("handles")
            for (j in 0 until ha.length()) nIds.putIfAbsent(it.p + ":" + ha.getString(j).lowercase(), it)
            val nm = it.name.trim()
            if (it.p != "site" && it.p != "other") {
                if (Regex("^@?[\\w.]{4,}$").matches(nm)) nIds.putIfAbsent(it.p + ":" + nm.removePrefix("@").lowercase(), it)
                val f = fold(nm.replace(Regex("\\(.*?\\)"), ""))
                if (f.length >= 5 && f !in generic) nNames.putIfAbsent(it.p + ":" + f, it)
            }
        }
        ids = nIds; names = nNames; prefixes = nPre; loaded = stored
    }

    fun match(platformHint: String, url: String?, cNames: Collection<String>, handles: Collection<String>): List<Match> {
        val out = LinkedHashMap<String, Match>()
        val r = url?.let { idFromUrl(it) }
        val platform = if (platformHint != "site") platformHint else r?.first ?: "site"
        if (r != null && r.second.isNotEmpty()) ids[r.first + ":" + r.second]?.let { out.putIfAbsent(r.first + ":" + r.second, Match(it, "aniq", r.first + ":" + r.second)) }
        if (url != null) {
            val low = url.lowercase().removePrefix("https://").removePrefix("http://").removePrefix("www.")
            val host = low.split('/', '?', '#').first()
            for ((pre, item, isDomain) in prefixes) {
                val hit = if (isDomain) host == pre || host.endsWith(".$pre") else low.startsWith(pre)
                if (hit) out.putIfAbsent("site:$pre", Match(item, "aniq", "site:$pre"))
            }
        }
        for (h in handles) { val k = platform + ":" + h.removePrefix("@").lowercase(); ids[k]?.let { out.putIfAbsent(k, Match(it, "aniq", k)) } }
        for (n in cNames) { val k = platform + ":" + fold(n); names[k]?.let { out.putIfAbsent(k, Match(it, "ehtimoliy", k)) } }
        return out.values.toList()
    }

    /** Moslik topilsa ogohlantirishni yozadi va bildirishnoma chiqaradi (format restricted.js bilan bir xil). */
    fun report(ctx: Context, matches: List<Match>, url: String, member: Boolean) {
        if (matches.isEmpty()) return
        synchronized(Store) {
            val alerts = Store.getRaw("alerts")?.let { JSONObject(it) } ?: JSONObject()
            for (m in matches) {
                val a = alerts.optJSONObject(m.key) ?: JSONObject().put("key", m.key).put("name", m.item.name)
                    .put("platform", m.item.p).put("level", m.level).put("url", url).put("first", System.currentTimeMillis())
                    .put("visits", 0).put("member", false).put("resolved", false).put("dismissed", false).also { alerts.put(m.key, it) }
                val wasMember = a.optBoolean("member") && !a.optBoolean("resolved")
                val now = System.currentTimeMillis()
                val recent = now - a.optLong("last") < 10 * 60_000
                a.put("last", now).put("url", url)
                if (!recent) a.put("visits", a.optInt("visits") + 1)
                if (member) a.put("member", true).put("resolved", false)
                if (a.optBoolean("dismissed")) continue
                if (a.optBoolean("member") && !a.optBoolean("resolved") && !wasMember) dangerNotice(ctx, listOf(a))
                else if (a.optInt("visits") == 1 && !recent) Notifier.show(ctx, false, m.key.hashCode(), "⚠️ Taqiqlangan manba",
                    "Ochilgan sahifa O'zbekiston Oliy sudi ro'yxatidagi manbaga " +
                        (if (m.level == "aniq") "mos keladi" else "o'xshaydi") + ": ${m.item.name} (${m.item.p}). Uni ko'rish, saqlash va tarqatish taqiqlangan.")
            }
            Store.put("alerts", alerts.toString())
        }
    }

    fun dangerNotice(ctx: Context, list: List<JSONObject>) {
        val names = list.take(3).joinToString(", ") { it.optString("name") + " (" + it.optString("platform") + ")" }
        Notifier.show(ctx, true, 7777, "🚨 JIDDIY OGOHLANTIRISH",
            "Siz O'zbekistonda taqiqlangan manbaga a'zo bo'lgansiz: $names. Darhol a'zolikdan chiqing, so'ng ilovada «A'zolikdan chiqdim» ni bosing.")
    }

    fun activeMemberships(): List<JSONObject> {
        val alerts = Store.getRaw("alerts")?.let { JSONObject(it) } ?: return emptyList()
        return alerts.keys().asSequence().map { alerts.getJSONObject(it) }
            .filter { it.optBoolean("member") && !it.optBoolean("resolved") && !it.optBoolean("dismissed") }.toList()
    }
}

object Notifier {
    fun show(ctx: Context, urgent: Boolean, id: Int, title: String, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val ch = if (urgent) "danger" else "warn"
        nm.createNotificationChannel(NotificationChannel(ch, if (urgent) "Jiddiy ogohlantirishlar" else "Ogohlantirishlar",
            if (urgent) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(ctx, ch)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title).setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pi).setAutoCancel(!urgent).build()
        try { nm.notify(id, n) } catch (_: SecurityException) { }
    }
}

/** Har soatda: a'zolik saqlanib turgan bo'lsa jiddiy signal. */
class DangerReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        val list = Restricted.activeMemberships()
        if (list.isNotEmpty()) Restricted.dangerNotice(ctx, list)
    }
}
