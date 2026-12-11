package uz.bilimagent

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class MainActivity : Activity() {
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        Collectors.scheduleReminder(this)
        Collectors.scheduleDanger(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) = loader.shouldInterceptRequest(r.url)
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                if (r.url.host == "appassets.androidplatform.net") return false
                if (r.url.scheme == "app") return true
                try { startActivity(Intent(Intent.ACTION_VIEW, r.url)) } catch (_: Exception) { }
                return true
            }
        }
        web.addJavascriptInterface(Bridge(this), "Android")
        setContentView(web)
        web.loadUrl("https://appassets.androidplatform.net/assets/review.html")
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized) web.evaluateJavascript("window.__onResume && __onResume()", null)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else @Suppress("DEPRECATION") super.onBackPressed()
    }
}

/** Veb sahifalar uchun ko'prik: chrome.storage o'rnini bosadi va ruxsatlarni boshqaradi. */
class Bridge(private val a: Activity) {
    @JavascriptInterface fun get(keys: String): String = Store.get(keys)

    @JavascriptInterface fun set(obj: String) {
        Store.set(obj)
        if (JSONObject(obj).has("settings")) Collectors.scheduleReminder(a)
    }

    @JavascriptInterface fun remove(keys: String) {
        when (val p = JSONTokener(keys).nextValue()) {
            is JSONArray -> (0 until p.length()).forEach { Store.remove(p.getString(it)) }
            is String -> Store.remove(p)
        }
    }

    @JavascriptInterface fun refresh() {
        Collectors.refreshUsage(a)
        Collectors.refreshDownloads(a)
    }

    @JavascriptInterface fun status(): String =
        JSONObject().put("usage", Collectors.hasUsage(a)).put("a11y", Collectors.hasA11y(a)).toString()

    @JavascriptInterface fun openUsage() { a.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    @JavascriptInterface fun openA11y() { a.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    @JavascriptInterface fun openAppInfo() {
        a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + a.packageName)))
    }

    /** Eksport: tizimning "Ulashish" oynasi orqali (Telegram, Drive, Fayllar...) */
    @JavascriptInterface fun saveFile(name: String, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, name).putExtra(Intent.EXTRA_TEXT, text)
        a.startActivity(Intent.createChooser(send, name))
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        val day = Store.getRaw("day:" + Store.dayKey())?.let { JSONObject(it) }
        if (day == null || day.optBoolean("confirmed")) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("remind", "Kunlik tasdiqlash", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(ctx, "remind")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Bilim Agenti")
            .setContentText("Bugungi kun tahlili tayyor. Ko'rib chiqib tasdiqlaysizmi?")
            .setContentIntent(pi).setAutoCancel(true).build()
        try { nm.notify(1, n) } catch (_: SecurityException) { }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Store.init(ctx)
        Collectors.scheduleReminder(ctx)
        Collectors.scheduleDanger(ctx)
    }
}
