package uz.bilimagent

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject

/**
 * Ijtimoiy tarmoq ilovalarida (va Chrome'da) ekrandagi postni, unda qancha turilganini,
 * like / saqlash bosilganini va yozilgan izohlarni yozib boradi.
 */
class AgentAccessibilityService : AccessibilityService() {

    private val like = Regex("(?i)\\b(like|нравится|yoqdi|layk|upvote)\\b")
    private val notLike = Regex("(?i)(unlike|dislike|liked|не нравится|remove|undo|убрать)")
    private val save = Regex("(?i)(save|bookmark|сохран|закладк|saqla|watch later)")
    private val notSave = Regex("(?i)(unsave|saved|remove|удал|убрать)")
    private val submit = Regex("(?i)^(post|reply|comment|send|publish|отправить|ответить|опубликовать|yuborish|joylash)")

    // Hozir ekrandagi post
    private var curKey: String? = null
    private var curPkg = ""
    private var curMain = ""
    private var curText = ""
    private var curStart = 0L
    private var curMs = 0L

    private var lastScan = 0L
    private var evCount = 0L
    private var statT = 0L
    private var savedCount = 0L
    private var draft = ""
    private var draftT = 0L
    private var settingsT = 0L
    private var enabled = true
    private val labels = HashMap<String, String>()

    override fun onServiceConnected() { Store.init(this) }

    // --- Taqiqlangan manbalar ---
    private val member = Regex("(?i)^(subscribed|following|joined|unsubscribe|leave channel|leave group|mute|unmute|obuna bo.lgansiz|obunadasiz|kuzatilmoqda|вы подписаны|подписки|отписаться|покинуть канал|выкл\\. звук|вкл\\. звук|ovozni o.chirish|ovozni yoqish)$")
    private val join = Regex("(?i)^(subscribe|follow|follow back|join|join channel|join group|obuna bo.lish|obuna|kuzatish|qo.shilish|подписаться|вступить|присоединиться)$")
    private var lastCheckSig = 0
    private fun isTelegram(pkg: String) = pkg.contains("telegram") || pkg.contains("challegram")

    /** Ekran tepasidagi nomlar, @handle'lar va a'zolik belgilari bo'yicha tekshiruv. */
    private fun checkScreen(pkg: String, root: AccessibilityNodeInfo, url: String?, joined: Boolean) {
        val top = ArrayList<String>(); val handles = HashSet<String>(); var isMember = joined
        val limit = resources.displayMetrics.heightPixels * 0.22
        val r = android.graphics.Rect()
        fun walk(n: AccessibilityNodeInfo?, d: Int) {
            if (n == null || d > 35) return
            if (n.isVisibleToUser && !n.isEditable) {
                val t = (n.text ?: n.contentDescription)?.toString()?.trim()
                if (!t.isNullOrEmpty() && t.length < 80) {
                    n.getBoundsInScreen(r)
                    if (r.top < limit && top.size < 12) top.add(t)
                    Regex("@[\\w.]{3,}").findAll(t).forEach { handles.add(it.value.drop(1).trimEnd('.')) }
                    if (member.matches(t)) isMember = true
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), d + 1)
        }
        walk(root, 0)
        val sig = (top.joinToString("|") + handles.joinToString("|") + url + isMember).hashCode()
        if (sig == lastCheckSig && !joined) return
        lastCheckSig = sig
        Restricted.ensure(this)
        val matches = Restricted.match(Restricted.platformOfPackage(pkg), url, top, handles)
        Restricted.report(this, matches, url ?: "app://$pkg", isMember)
        if (matches.isNotEmpty() && curKey != null && !isTelegram(pkg)) Store.updateDay { day ->
            day.getJSONObject("pages").optJSONObject(curKey!!)?.put("restricted", true)
        }
    }
    override fun onInterrupt() {}

    private fun isEnabled(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - settingsT > 30_000) { settingsT = now; enabled = Store.settings().optBoolean("enabled", true) }
        return enabled
    }

    private fun label(pkg: String) = labels.getOrPut(pkg) {
        try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (!isEnabled()) return
        evCount++
        val nowT = System.currentTimeMillis()
        if (nowT - statT > 30_000) {   // xizmat ishlayotganini ko'rsatish uchun
            statT = nowT
            Store.put("a11yStat", JSONObject().put("t", nowT).put("pkg", pkg).put("events", evCount).put("saved", savedCount).toString())
        }
        when (e.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> onClick(e, pkg)
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> onText(e, pkg)
            else -> {
                val now = SystemClock.elapsedRealtime()
                if (now - lastScan > 2000) { lastScan = now; scan(pkg) }
            }
        }
    }

    // --- Ekrandagi matn ---
    private class Collected { val sb = StringBuilder(); var longest = "" }

    private fun collect(n: AccessibilityNodeInfo?, c: Collected, depth: Int) {
        if (n == null || depth > 35 || c.sb.length > 2500) return
        if (n.isVisibleToUser && !n.isPassword && !n.isEditable) {
            val t = (n.text ?: n.contentDescription)?.toString()?.trim()
            if (t != null && t.length > 3) {
                c.sb.append(t).append(" | ")
                if (t.length > c.longest.length) c.longest = t
            }
        }
        for (i in 0 until n.childCount) collect(n.getChild(i), c, depth + 1)
    }

    private fun scan(pkg: String) {
        val root = rootInActiveWindow ?: return
        var url: String? = null
        if (pkg == "com.android.chrome") {
            root.findAccessibilityNodeInfosByViewId("com.android.chrome:id/url_bar").firstOrNull()
                ?.text?.toString()?.takeIf { it.isNotBlank() && it.contains('.') }
                ?.let { url = if (it.startsWith("http")) it else "https://$it" }
        }
        checkScreen(pkg, root, url, false)
        if (isTelegram(pkg)) return // Telegram: faqat tekshiruv, matn saqlanmaydi
        val c = Collected()
        collect(root, c, 0)
        val text = c.sb.toString().take(1500)
        if (text.length < 30) return
        val main = c.longest.take(300)
        val key = url ?: ("app://$pkg/" + Integer.toHexString(main.hashCode()))
        val now = SystemClock.elapsedRealtime()
        if (key == curKey) {
            curMs += minOf(now - curStart, 30_000L)
            curStart = now
            curText = text
            if (curMs >= 60_000) commit()
            return
        }
        if (curKey != null) curMs += minOf(now - curStart, 30_000L)
        commit()
        curKey = key; curPkg = pkg; curMain = main; curText = text; curStart = now; curMs = 0
    }

    /** Joriy postda o'tgan vaqtni omborga yozish (kamida 5 soniya bo'lsa). */
    private fun commit() {
        val key = curKey ?: return
        val sec = curMs / 1000
        curMs = 0
        if (sec < 5) return
        savedCount++
        Store.updateDay { day ->
            Store.page(day, key, label(curPkg), "post").apply {
                put("seconds", optLong("seconds") + sec)
                if (optString("title").isEmpty()) put("title", curMain.take(100))
                if (optString("desc").length < curMain.length) put("desc", curMain.take(400))
                put("text", curText)
            }
        }
    }

    // --- Like, saqlash, izoh ---
    private fun contextOf(n: AccessibilityNodeInfo?): String {
        var p = n
        repeat(6) {
            p = p?.parent ?: return@repeat
            val c = Collected()
            collect(p, c, 0)
            if (c.sb.length > 80) return c.sb.toString().take(600)
        }
        return curMain
    }

    private fun record(pkg: String, kind: String, snippet: String, text: String) {
        val key = curKey ?: ("app://$pkg/" + Integer.toHexString(snippet.take(300).hashCode()))
        Store.updateDay { day ->
            Store.page(day, key, label(pkg), "post").apply {
                when (kind) {
                    "like" -> put("likes", optInt("likes") + 1)
                    "save" -> put("saves", optInt("saves") + 1)
                    "comment" -> getJSONArray("comments").put(text.take(500))
                }
                if (optString("title").isEmpty()) put("title", (curMain.ifEmpty { snippet }).take(100))
                if (optString("desc").length < snippet.length) put("desc", snippet.take(400))
            }
            day.getJSONArray("events").put(JSONObject().put("t", System.currentTimeMillis()).put("kind", kind)
                .put("url", key).put("snippet", snippet.take(300)).put("text", text.take(500)))
        }
    }

    private fun onClick(e: AccessibilityEvent, pkg: String) {
        val src = e.source
        val label = listOfNotNull(e.contentDescription, e.text.joinToString(" ").ifBlank { null },
            src?.contentDescription, src?.text).joinToString(" ").take(120)
        if (join.matches(label.trim()) || join.matches((src?.text ?: e.text.joinToString(" ")).toString().trim())) {
            rootInActiveWindow?.let { checkScreen(pkg, it, null, true) }
        }
        if (isTelegram(pkg)) return
        if (submit.containsMatchIn(label) && draft.length > 2) {
            record(pkg, "comment", contextOf(src), draft); draft = ""; return
        }
        val kind = when {
            like.containsMatchIn(label) && !notLike.containsMatchIn(label) -> "like"
            save.containsMatchIn(label) && !notSave.containsMatchIn(label) -> "save"
            else -> return
        }
        record(pkg, kind, contextOf(src), "")
    }

    private fun onText(e: AccessibilityEvent, pkg: String) {
        if (e.isPassword || isTelegram(pkg)) return
        val src = e.source
        if (src?.viewIdResourceName?.contains("search", true) == true) return
        val s = e.text.joinToString("").trim()
        val now = SystemClock.elapsedRealtime()
        if (s.isEmpty() || s == src?.hintText?.toString()) {
            // Maydon birdaniga tozalandi: izoh yuborilgan bo'lishi mumkin
            if (draft.length > 2 && now - draftT < 120_000) record(pkg, "comment", contextOf(src), draft)
            draft = ""
        } else {
            draft = s; draftT = now
        }
    }
}
