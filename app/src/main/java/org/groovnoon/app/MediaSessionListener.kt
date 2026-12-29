package org.groovnoon.app

import android.content.ComponentName
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NowPlaying(
    val title: String = "Nothing playing",
    val artist: String = "Start music in another app",
    val packageName: String? = null,
    val playing: Boolean = false,
    val connected: Boolean = false,
    val album: String = "",
    val genre: String = "",
    val track: String = "",
    val year: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val artwork: Bitmap? = null
)

object MediaSessionBridge {
    private val _state = MutableStateFlow(NowPlaying())
    val state = _state.asStateFlow()
    internal var controller: MediaController? = null

    internal fun publish(c: MediaController?) {
        controller = c
        if (c == null) {
            _state.value = NowPlaying(connected = true)
            return
        }
        val m = c.metadata
        val p = c.playbackState?.state
        _state.value = NowPlaying(
            title = m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Unknown track",
            artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: "Unknown artist",
            packageName = c.packageName,
            playing = p == PlaybackState.STATE_PLAYING,
            connected = true,
            album = m?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            genre = m?.getString(MediaMetadata.METADATA_KEY_GENRE).orEmpty(),
            track = m?.getLong(MediaMetadata.METADATA_KEY_TRACK_NUMBER)?.toString().orEmpty(),
            year = m?.getLong(MediaMetadata.METADATA_KEY_YEAR)?.toString().orEmpty(),
            positionMs = c.playbackState?.position ?: 0L,
            durationMs = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            artwork = m?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
        )
    }

    fun refresh(service: MediaSessionListener) = service.refreshSessions()
    fun playPause() {
        val c = controller ?: return
        val state = c.playbackState?.state
        if (state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }
    fun next() { controller?.transportControls?.skipToNext() }
    fun previous() { controller?.transportControls?.skipToPrevious() }
    fun seekTo(positionMs: Long) { controller?.transportControls?.seekTo(positionMs.coerceAtLeast(0L)) }
}

class MediaSessionListener : NotificationListenerService() {
    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refreshSessions()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refreshSessions()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshSessions()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refreshSessions()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refreshSessions()

    fun refreshSessions() {
        try {
            val sessions = getSystemService(android.media.session.MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(this, MediaSessionListener::class.java))
            val active = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: sessions.firstOrNull()
            MediaSessionBridge.controller?.unregisterCallback(callback)
            active?.registerCallback(callback)
            MediaSessionBridge.publish(active)
        } catch (_: SecurityException) {
            MediaSessionBridge.publish(null)
        }
    }
}
