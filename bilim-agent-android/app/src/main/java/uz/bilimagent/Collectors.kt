package uz.bilimagent

import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object Collectors {

    private fun startOfDay(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Suppress("DEPRECATION")
    fun hasUsage(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

    fun hasA11y(ctx: Context): Boolean {
        val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return list.contains(ctx.packageName + "/")
    }

    fun hasNotif(ctx: Context): Boolean =
        (Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: "").contains(ctx.packageName + "/")

    /** Ulashilgan havola: sahifa nomini topib, "saqlangan" sifatida yozadi */
    fun saveShared(ctx: Context, text: String, subject: String?) {
        val url = Regex("https?://\\S+").find(text)?.value?.trimEnd('.', ',', ')') ?: return
        val host = try { android.net.Uri.parse(url).host?.removePrefix("www.")?.removePrefix("m.") ?: "" } catch (_: Exception) { "" }
        Store.updateDay { day ->
            Store.page(day, url, host, "shared").apply {
                put("saves", optInt("saves") + 1)
                val note = text.replace(url, "").trim()
                if (optString("title").isEmpty()) put("title", (subject?.takeIf { it.isNotBlank() } ?: note.ifEmpty { url }).take(200))
                if (note.isNotEmpty()) put("desc", note.take(400))
            }
            day.getJSONArray("events").put(JSONObject().put("t", System.currentTimeMillis()).put("kind", "save")
                .put("url", url).put("snippet", (subject ?: text).take(300)).put("text", ""))
        }
        // Sahifa nomini internetdan olish (YouTube uchun oEmbed: video nomi va kanal)
        Thread {
            try {
                var title = ""; var desc = ""
                if (host.contains("youtube.com") || host.contains("youtu.be")) {
                    val o = JSONObject(fetch("https://www.youtube.com/oembed?format=json&url=" + android.net.Uri.encode(url)))
                    title = o.optString("title"); desc = "Kanal: " + o.optString("author_name")
                } else {
                    val html = fetch(url)
                    title = Regex("(?is)<title[^>]*>(.*?)</title>").find(html)?.groupValues?.get(1)?.trim() ?: ""
                    desc = Regex("(?is)<meta[^>]+(?:name|property)=[\"'](?:og:)?description[\"'][^>]+content=[\"']([^\"']*)").find(html)?.groupValues?.get(1) ?: ""
                    title = android.text.Html.fromHtml(title, 0).toString()
                }
                if (title.isNotEmpty()) Store.updateDay { day ->
                    day.getJSONObject("pages").optJSONObject(url)?.apply {
                        put("title", title.take(200)); if (desc.isNotEmpty()) put("desc", desc.take(400))
                        put("text", "$title $desc".take(800))
                    }
                }
            } catch (_: Exception) { }
        }.start()
    }

    private fun fetch(u: String): String {
        val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) BilimAgent")
        return c.inputStream.use { s -> s.readBytes().take(400_000).toByteArray().toString(Charsets.UTF_8) }
    }

    /** Bugun har bir ilovada o'tgan vaqt (UsageStatsManager hodisalari bo'yicha). */
    @Suppress("DEPRECATION")
    fun refreshUsage(ctx: Context) {
        if (!hasUsage(ctx)) return
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val start = startOfDay()
        val now = System.currentTimeMillis()
        val totals = HashMap<String, Long>()
        val fg = HashMap<String, Long>()
        val events = usm.queryEvents(start, now)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> fg[e.packageName] = e.timeStamp
                UsageEvents.Event.MOVE_TO_BACKGROUND -> fg.remove(e.packageName)?.let {
                    totals[e.packageName] = (totals[e.packageName] ?: 0L) + (e.timeStamp - it)
                }
            }
        }
        fg.forEach { (p, t) -> totals[p] = (totals[p] ?: 0L) + (now - t) }

        val pm = ctx.packageManager
        val home = pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName
        Store.updateDay { day ->
            totals.filter { it.value > 30_000 && it.key != ctx.packageName && it.key != home }.forEach { (pkg, ms) ->
                val label = try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg }
                Store.page(day, "app://$pkg", label, "app").apply {
                    put("title", label); put("desc", "Ilova: $label"); put("seconds", ms / 1000)
                }
            }
        }
    }

    /** Bugun yuklangan fayllar (Android 10+, ruxsat doirasida ko'rinadiganlari). */
    fun refreshDownloads(ctx: Context) {
        if (Build.VERSION.SDK_INT < 29) return
        try {
            ctx.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE,
                    MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED),
                "${MediaStore.MediaColumns.DATE_ADDED} >= ?", arrayOf((startOfDay() / 1000).toString()), null
            )?.use { c ->
                val list = JSONArray()
                while (c.moveToNext()) {
                    list.put(JSONObject().put("t", c.getLong(3) * 1000).put("name", c.getString(0) ?: "")
                        .put("mime", c.getString(1) ?: "").put("size", c.getLong(2)).put("url", "").put("from", ""))
                }
                if (list.length() > 0) Store.updateDay { it.put("downloads", list) }
            }
        } catch (_: Exception) { }
    }

    fun scheduleDanger(ctx: Context) {
        val pi = PendingIntent.getBroadcast(ctx, 2, Intent(ctx, DangerReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        ctx.getSystemService(AlarmManager::class.java).setRepeating(AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + AlarmManager.INTERVAL_HOUR, AlarmManager.INTERVAL_HOUR, pi)
    }

    fun scheduleReminder(ctx: Context) {
        val at = Store.settings().optString("remindAt", "21:00").split(":")
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, at.getOrNull(0)?.toIntOrNull() ?: 21)
            set(Calendar.MINUTE, at.getOrNull(1)?.toIntOrNull() ?: 0)
            set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val pi = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, ReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        ctx.getSystemService(AlarmManager::class.java)
            .setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, pi)
    }
}
