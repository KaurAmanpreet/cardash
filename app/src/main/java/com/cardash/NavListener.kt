package com.cardash

import android.app.Notification
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap

/**
 * Reads Google Maps' turn-by-turn notification and finds the media session
 * (Brave playing YouTube Music, or any other player) so CarDash can show and control it.
 */
class NavListener : NotificationListenerService() {

    private var msm: MediaSessionManager? = null
    private var current: MediaController? = null
    private val main = Handler(Looper.getMainLooper())
    private var lastPkg: String? = null

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = push()
        override fun onMetadataChanged(metadata: MediaMetadata?) = push()
        override fun onSessionDestroyed() = refreshSessions()
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        msm = getSystemService(MediaSessionManager::class.java)
        try {
            msm?.addOnActiveSessionsChangedListener(sessionsListener, ComponentName(this, NavListener::class.java), main)
        } catch (e: Exception) {
        }
        refreshSessions()
        try {
            activeNotifications?.forEach { handle(it) }
        } catch (e: Exception) {
        }
    }

    override fun onListenerDisconnected() {
        try {
            msm?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (e: Exception) {
        }
        current?.unregisterCallback(callback)
        current = null
        CarState.controller = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (isNav(sbn)) {
            Actions.destination = null
            CarState.set { it.copy(nav = NavInfo(), route = null) }
        }
    }

    // ---------- music ----------

    private fun refreshSessions() {
        val list = try {
            msm?.getActiveSessions(ComponentName(this, NavListener::class.java))
        } catch (e: Exception) {
            null
        }
        pick(list)
    }

    private fun pick(list: List<MediaController>?) {
        val all = list.orEmpty()
        val playing = all.filter { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        // Stick with the player you used last when nothing is playing (so Play resumes it).
        val chosen = playing.firstOrNull { it.packageName == Actions.BRAVE }
            ?: playing.firstOrNull()
            ?: all.firstOrNull { it.packageName == lastPkg }
            ?: all.firstOrNull { it.packageName == Actions.BRAVE }
            ?: all.firstOrNull()
        if (chosen != null && chosen.playbackState?.state == PlaybackState.STATE_PLAYING) lastPkg = chosen.packageName
        if (chosen?.sessionToken != current?.sessionToken) {
            current?.unregisterCallback(callback)
            current = chosen
            chosen?.registerCallback(callback, main)
        }
        push()
    }

    private fun push() {
        val c = current
        CarState.controller = c
        if (c == null) {
            CarState.set { it.copy(music = MusicInfo()) }
            return
        }
        val md = c.metadata
        val st = c.playbackState
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val app = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(c.packageName, 0)).toString()
        } catch (e: Exception) {
            c.packageName
        }
        if (st?.state == PlaybackState.STATE_PLAYING) lastPkg = c.packageName
        val info = MusicInfo(
            available = true,
            title = title,
            artist = artist,
            app = when (c.packageName) {
                Actions.BRAVE -> "YouTube Music"
                packageName -> "Radio"
                else -> app
            },
            playing = st?.state == PlaybackState.STATE_PLAYING,
            positionMs = st?.position ?: 0L,
            positionUpdatedAt = st?.lastPositionUpdateTime ?: 0L,
            speed = st?.playbackSpeed ?: 1f,
            durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            art = art,
        )
        CarState.set { it.copy(music = info) }
    }

    // ---------- Google Maps ----------

    private fun isNav(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName != Actions.MAPS) return false
        val n = sbn.notification
        val ongoing = n.flags and Notification.FLAG_ONGOING_EVENT != 0
        val navLike = n.category == Notification.CATEGORY_NAVIGATION ||
            (n.channelId?.contains("nav", ignoreCase = true) == true)
        return ongoing && navLike
    }

    private val distRx = Regex("""(\d+(?:[.,]\d+)?)\s?(km|m|mi|ft|yd)\b""", RegexOption.IGNORE_CASE)
    private val etaRx = Regex("""\b(\d{1,2}:\d{2})(\s?[AaPp]\.?\s?[Mm]\.?)?""")
    private val minRx = Regex("""(?:(\d+)\s?(?:h|hr|hrs)\s*)?(\d+)\s?min""", RegexOption.IGNORE_CASE)

    private fun handle(sbn: StatusBarNotification) {
        if (!isNav(sbn)) return
        val n = sbn.notification
        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val sub = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val all = listOf(title, text, sub).joinToString("  ")

        val distMatch = distRx.find(title) ?: distRx.find(text)
        val distance = distMatch?.value?.replace(Regex("\\s+"), " ")
        var instruction = title
        if (distMatch != null && title.contains(distMatch.value)) {
            instruction = title.replace(distMatch.value, "").trim(' ', '-', '·', ',', '–', '—')
        }
        if (instruction.isBlank()) instruction = text

        val eta = etaRx.find(all)?.value?.trim()
        val mins = minRx.find(all)?.let { m ->
            val h = m.groupValues[1].toIntOrNull() ?: 0
            val mm = m.groupValues[2].toIntOrNull() ?: 0
            h * 60 + mm
        }
        val detail = listOf(text, sub).filter { it.isNotBlank() && it != instruction }.joinToString(" · ")

        val arrow = try {
            n.getLargeIcon()?.loadDrawable(this)?.toBitmap(192, 192)
        } catch (e: Exception) {
            null
        }

        CarState.set {
            it.copy(
                nav = NavInfo(
                    active = true,
                    distance = distance,
                    instruction = instruction,
                    detail = detail,
                    eta = eta,
                    minutesLeft = mins,
                    arrow = arrow,
                )
            )
        }
    }
}
