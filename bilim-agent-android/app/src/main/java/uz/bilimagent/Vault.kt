package uz.bilimagent

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Parollar seyfi: login/parollar AES-256-GCM bilan shifrlangan faylda saqlanadi.
 * Kalit Android Keystore'da turadi va faqat telefonning asosiy paroli (PIN, chizma, parol)
 * yoki barmoq izi bilan tasdiqlangandan keyin ishlaydi.
 */
object Vault {
    private const val ALIAS = "bilim_vault_key"
    private const val AUTH_SECONDS = 300
    private const val SESSION_MS = 5 * 60_000L

    private var plain: String? = null      // ochiq holatdagi ma'lumot (faqat xotirada)
    private var lastActive = 0L
    private val revealTimes = ArrayDeque<Long>()

    private fun file(ctx: Context) = File(ctx.filesDir, "vault.enc")

    fun isDeviceSecure(ctx: Context) = ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun exists(ctx: Context) = file(ctx).exists()

    fun isUnlocked(): Boolean {
        if (plain != null && System.currentTimeMillis() - lastActive > SESSION_MS) lock()
        return plain != null
    }

    fun lock() { plain = null; revealTimes.clear() }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val b = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
        if (Build.VERSION.SDK_INT >= 30) {
            b.setUserAuthenticationParameters(AUTH_SECONDS,
                KeyProperties.AUTH_DEVICE_CREDENTIAL or KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION") b.setUserAuthenticationValidityDurationSeconds(AUTH_SECONDS)
        }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(b.build()) }.generateKey()
    }

    /** Telefon paroli tasdiqlangandan keyin chaqiriladi: faylni ochadi. */
    fun openAfterAuth(ctx: Context): String {
        return try {
            val f = file(ctx)
            plain = if (!f.exists()) "[]" else {
                val bytes = f.readBytes()
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
                String(c.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
            }
            lastActive = System.currentTimeMillis()
            "ok"
        } catch (e: KeyPermanentlyInvalidatedException) {
            "invalidated"
        } catch (e: Exception) {
            "error:" + (e.message ?: e.javaClass.simpleName)
        }
    }

    fun read(): String? {
        if (!isUnlocked()) return null
        lastActive = System.currentTimeMillis()
        return plain
    }

    fun save(ctx: Context, json: String): String {
        if (!isUnlocked()) return "locked"
        return try {
            JSONArray(json) // tekshiruv
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key())
            val out = c.iv + c.doFinal(json.toByteArray(Charsets.UTF_8))
            val tmp = File(ctx.filesDir, "vault.tmp")
            tmp.writeBytes(out)
            tmp.renameTo(file(ctx))
            plain = json
            lastActive = System.currentTimeMillis()
            "ok"
        } catch (e: Exception) {
            "error:" + (e.message ?: e.javaClass.simpleName)
        }
    }

    /** Telefon qulfi o'chirilgan/o'zgartirilgan bo'lsa: eski kalit va fayl yaroqsiz. */
    fun reset(ctx: Context) {
        try { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) } catch (_: Exception) { }
        file(ctx).delete(); lock()
    }

    /** Parolni ko'rsatish/nusxalash: 60 soniyada 10 tadan ko'p bo'lsa — ommaviy o'g'irlash belgisi. */
    fun noteReveal(): Boolean {
        val now = System.currentTimeMillis()
        revealTimes.addLast(now)
        while (revealTimes.isNotEmpty() && now - revealTimes.first() > 60_000) revealTimes.removeFirst()
        lastActive = now
        return revealTimes.size > 10
    }

    fun copySecret(ctx: Context, label: String, text: String) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        val clip = ClipData.newPlainText(label, text)
        clip.description.extras = PersistableBundle().apply {
            putBoolean(if (Build.VERSION.SDK_INT >= 33) android.content.ClipDescription.EXTRA_IS_SENSITIVE
                       else "android.content.extra.IS_SENSITIVE", true)
        }
        cm.setPrimaryClip(clip)
        // 45 soniyadan keyin buferni tozalash
        Handler(Looper.getMainLooper()).postDelayed({
            val cur = cm.primaryClip?.getItemAt(0)?.text?.toString()
            if (cur == text) {
                if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }, 45_000)
    }
}

/** Himoya jurnali (Himoyachi uslubida): kirishlar, ruxsatlar, hujum/urinishlar va oxirgi hodisalar. */
object VaultLog {
    @Synchronized fun add(amal: String, holat: String, tafsilot: String = "", hujum: Boolean = false, ruxsat: Boolean = false) {
        val o = Store.getRaw("vaultLog")?.let { JSONObject(it) } ?: JSONObject()
            .put("jami", 0).put("ruxsat", 0).put("hujum", 0).put("events", JSONArray())
        o.put("jami", o.optInt("jami") + 1)
        if (ruxsat) o.put("ruxsat", o.optInt("ruxsat") + 1)
        if (hujum) o.put("hujum", o.optInt("hujum") + 1)
        val ev = o.getJSONArray("events")
        val next = JSONArray().put(JSONObject().put("t", System.currentTimeMillis()).put("amal", amal)
            .put("holat", holat).put("tafsilot", tafsilot.take(200)).put("hujum", hujum))
        for (i in 0 until minOf(ev.length(), 199)) next.put(ev.get(i))
        o.put("events", next)
        Store.put("vaultLog", o.toString())
    }
}
