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
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.view.WindowManager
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
    /** Tasdiqlash oynasi yoki fayl tanlash ochiq: bu paytda seyf qulflanmaydi */
    var expectingResult = false

    fun js(code: String) = runOnUiThread { web.evaluateJavascript(code, null) }

    /** Telefonning asosiy paroli (PIN/chizma/parol) yoki barmoq izi bilan tasdiqlash */
    fun authenticate() = runOnUiThread {
        if (!Vault.isDeviceSecure(this)) {
            js("window.__vaultAuth && __vaultAuth(false, 'nosecure')"); return@runOnUiThread
        }
        expectingResult = true
        if (Build.VERSION.SDK_INT >= 30) {
            val prompt = BiometricPrompt.Builder(this)
                .setTitle("Parollar seyfi")
                .setSubtitle("Telefon paroli, PIN, chizma yoki barmoq izi bilan oching")
                .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
            prompt.authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { authDone(true, "") }
                override fun onAuthenticationFailed() {
                    VaultLog.add("Ochish urinishi", "Barmoq izi mos kelmadi", hujum = true)
                }
                override fun onAuthenticationError(code: Int, msg: CharSequence) {
                    val lockout = code == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT || code == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT
                    authDone(false, msg.toString(), lockout)
                }
            })
        } else {
            @Suppress("DEPRECATION")
            val i = getSystemService(android.app.KeyguardManager::class.java)
                .createConfirmDeviceCredentialIntent("Parollar seyfi", "Telefon paroli bilan oching")
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_AUTH)
        }
    }

    private fun authDone(ok: Boolean, msg: String, lockout: Boolean = false) {
        expectingResult = false
        if (!ok) {
            VaultLog.add("Seyfni ochish", if (lockout) "Ko'p xato urinish — bloklandi" else "Rad etildi / bekor qilindi", msg, hujum = lockout)
            js("window.__vaultAuth && __vaultAuth(false, ${JSONObject.quote(msg)})"); return
        }
        val r = Vault.openAfterAuth(this)
        if (r == "ok") {
            VaultLog.add("Seyfni ochish", "Ruxsat berildi (telefon paroli)", ruxsat = true)
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else VaultLog.add("Seyfni ochish", "Xato", r, hujum = false)
        js("window.__vaultAuth && __vaultAuth(${r == "ok"}, ${JSONObject.quote(r)})")
    }

    fun pickImport() = runOnUiThread {
        expectingResult = true
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel"))
        @Suppress("DEPRECATION") startActivityForResult(i, REQ_IMPORT)
    }

    fun lockVault() = runOnUiThread {
        Vault.lock()
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_AUTH) authDone(resultCode == RESULT_OK, if (resultCode == RESULT_OK) "" else "bekor qilindi")
        if (requestCode == REQ_FILE) {
            expectingResult = false
            val uri = data?.data
            if (resultCode != RESULT_OK || uri == null) return
            val text = try { contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: "" } catch (_: Exception) { "" }
            js("window[${JSONObject.quote(fileCallback)}] && window[${JSONObject.quote(fileCallback)}](${JSONObject.quote(text)})")
        }
        if (requestCode == REQ_IMPORT) {
            expectingResult = false
            val uri = data?.data
            if (resultCode != RESULT_OK || uri == null || !Vault.isUnlocked()) return
            val text = try { contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: "" } catch (_: Exception) { "" }
            VaultLog.add("Import", "Fayldan parollar qo'shildi", uri.lastPathSegment ?: "", ruxsat = true)
            js("window.__vaultImport && __vaultImport(${JSONObject.quote(text)})")
        }
    }

    override fun onPause() {
        super.onPause()
        if (!expectingResult && Vault.isUnlocked()) {
            lockVault()
            VaultLog.add("Seyf qulflandi", "Ilovadan chiqildi")
        }
    }

    companion object { const val REQ_AUTH = 41; const val REQ_IMPORT = 42; const val REQ_FILE = 43 }

    private var fileCallback = ""
    fun pickFile(cb: String) = runOnUiThread {
        fileCallback = cb; expectingResult = true
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        @Suppress("DEPRECATION") startActivityForResult(i, REQ_FILE)
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        Collectors.saveShared(this, text, intent.getStringExtra(Intent.EXTRA_SUBJECT))
        android.widget.Toast.makeText(this, "Bilim Agentiga saqlandi", android.widget.Toast.LENGTH_SHORT).show()
        if (::web.isInitialized) web.postDelayed({ web.reload() }, 3000)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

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
        handleShare(intent)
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
class Bridge(private val a: MainActivity) {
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
        JSONObject().put("usage", Collectors.hasUsage(a)).put("a11y", Collectors.hasA11y(a))
            .put("notif", Collectors.hasNotif(a)).put("a11yStat", Store.getRaw("a11yStat")?.let { JSONObject(it) } ?: JSONObject()).toString()

    @JavascriptInterface fun openNotif() { a.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
    @JavascriptInterface fun pickFile(cb: String) { a.pickFile(cb) }

    @JavascriptInterface fun openUsage() { a.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    @JavascriptInterface fun openA11y() { a.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    @JavascriptInterface fun openAppInfo() {
        a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + a.packageName)))
    }

    // --- Parollar seyfi ---
    @JavascriptInterface fun vaultStatus(): String = JSONObject().put("secure", Vault.isDeviceSecure(a))
        .put("exists", Vault.exists(a)).put("unlocked", Vault.isUnlocked()).toString()
    @JavascriptInterface fun vaultUnlock() { a.authenticate() }
    @JavascriptInterface fun vaultRead(): String = Vault.read() ?: ""
    @JavascriptInterface fun vaultSave(json: String): String = Vault.save(a, json)
    @JavascriptInterface fun vaultLock() { a.lockVault(); VaultLog.add("Seyf qulflandi", "Qo'lda / vaqt tugadi") }
    @JavascriptInterface fun vaultImport() { if (Vault.isUnlocked()) a.pickImport() }
    @JavascriptInterface fun vaultReset() { Vault.reset(a); VaultLog.add("Seyf tozalandi", "Kalit yaroqsiz bo'lgani uchun", hujum = false) }

    /** Parolni ko'rsatish/nusxalash. Ommaviy urinishda seyf qulflanadi va hujum deb yoziladi. */
    @JavascriptInterface fun vaultReveal(kind: String, title: String, secret: String): String {
        if (!Vault.isUnlocked()) return "locked"
        if (Vault.noteReveal()) {
            a.lockVault()
            VaultLog.add("Ommaviy urinish", "60 soniyada 10 dan ortiq parol ochildi — seyf qulflandi", title, hujum = true)
            return "locked"
        }
        if (kind == "copy") Vault.copySecret(a, title, secret)
        VaultLog.add(if (kind == "copy") "Parol nusxalandi" else "Parol ko'rildi", "Ruxsat", title, ruxsat = true)
        return "ok"
    }

    @JavascriptInterface fun vaultLogEvent(amal: String, holat: String, tafsilot: String, hujum: Boolean, ruxsat: Boolean) {
        VaultLog.add(amal, holat, tafsilot, hujum, ruxsat)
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
