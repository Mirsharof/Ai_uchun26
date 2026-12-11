package uz.bilimagent

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService

/**
 * YouTube, podkast, musiqa va boshqa pleyerlarda nima ijro etilayotganini (nomi, kanali, qancha vaqt)
 * tizimning media sessiyasi orqali yozadi. Bildirishnomalar matni o'qilmaydi.
 */
class MediaListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private val callbacks = HashMap<MediaController, MediaController.Callback>()

    private class Playing(val pkg: String, val title: String, val artist: String) {
        var since = 0L       // ijro boshlangan payt (0 = pauza)
        var pendingMs = 0L
    }
    private val playing = HashMap<String, Playing>()   // paket -> joriy media

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> attach(list ?: emptyList()) }

    private val tick = object : Runnable {
        override fun run() { flushAll(); main.postDelayed(this, 30_000) }
    }

    override fun onListenerConnected() {
        Store.init(this)
        val msm = getSystemService(MediaSessionManager::class.java)
        val me = ComponentName(this, MediaListener::class.java)
        try {
            msm.addOnActiveSessionsChangedListener(sessionsListener, me, main)
            attach(msm.getActiveSessions(me))
        } catch (_: SecurityException) { }
        main.postDelayed(tick, 30_000)
    }

    override fun onListenerDisconnected() {
        flushAll()
        main.removeCallbacks(tick)
        try { getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: Exception) { }
        callbacks.forEach { (c, cb) -> c.unregisterCallback(cb) }
        callbacks.clear()
    }

    private fun attach(list: List<MediaController>) {
        callbacks.keys.filter { old -> list.none { it.sessionToken == old.sessionToken } }.forEach {
            it.unregisterCallback(callbacks.remove(it)!!)
        }
        for (c in list) {
            if (callbacks.keys.any { it.sessionToken == c.sessionToken } || c.packageName == packageName) continue
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(m: MediaMetadata?) = update(c)
                override fun onPlaybackStateChanged(s: PlaybackState?) = update(c)
                override fun onSessionDestroyed() { stop(c.packageName) }
            }
            c.registerCallback(cb, main)
            callbacks[c] = cb
            update(c)
        }
    }

    private fun update(c: MediaController) {
        val m = c.metadata
        val title = (m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: "").trim()
        val artist = (m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: "").trim()
        val isPlaying = c.playbackState?.state == PlaybackState.STATE_PLAYING
        val pkg = c.packageName
        var cur = playing[pkg]
        if (title.isEmpty()) { stop(pkg); return }
        if (cur == null || cur.title != title) {
            stop(pkg)
            cur = Playing(pkg, title, artist).also { playing[pkg] = it }
        }
        val now = SystemClock.elapsedRealtime()
        if (isPlaying && cur.since == 0L) cur.since = now
        if (!isPlaying && cur.since != 0L) { cur.pendingMs += now - cur.since; cur.since = 0; flush(cur) }
    }

    private fun stop(pkg: String) {
        val cur = playing.remove(pkg) ?: return
        if (cur.since != 0L) cur.pendingMs += SystemClock.elapsedRealtime() - cur.since
        cur.since = 0
        flush(cur)
    }

    private fun flushAll() {
        val now = SystemClock.elapsedRealtime()
        for (cur in playing.values) {
            if (cur.since != 0L) { cur.pendingMs += now - cur.since; cur.since = now }
            flush(cur)
        }
    }

    private fun flush(p: Playing) {
        val sec = p.pendingMs / 1000
        if (sec < 5) return
        p.pendingMs = 0
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(p.pkg, 0)).toString() } catch (_: Exception) { p.pkg }
        val isYt = p.pkg.contains("youtube")
        // Havola: YouTube'da shu video qidiruvi, boshqalarda umumiy qidiruv
        val q = Uri.encode(p.title + if (p.artist.isNotEmpty()) " " + p.artist else "")
        val url = if (isYt) "https://www.youtube.com/results?search_query=$q" else "https://www.google.com/search?q=$q"
        Store.updateDay { day ->
            Store.page(day, url, label, "media").apply {
                put("seconds", optLong("seconds") + sec)
                put("title", p.title.take(200))
                put("desc", if (p.artist.isNotEmpty()) "Kanal / muallif: ${p.artist}" else label)
                put("text", "${p.title} ${p.artist}".take(500))
            }
        }
    }
}
