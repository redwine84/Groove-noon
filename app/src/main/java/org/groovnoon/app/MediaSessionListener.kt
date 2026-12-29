package org.groovnoon.app

import android.content.ComponentName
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
    val connected: Boolean = false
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
            connected = true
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
