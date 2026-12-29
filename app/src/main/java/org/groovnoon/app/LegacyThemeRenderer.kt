package org.groovnoon.app

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.platter.runtime.PlatterAction
import org.platter.runtime.PlatterActionSink
import org.platter.runtime.PlatterCanvasView
import org.platter.runtime.PlatterNowPlaying
import org.platter.runtime.PlatterThemeRuntime

/** App adapter: the independent runtime owns theme parsing and rendering. */
@Composable
fun LegacyThemeRenderer(theme: ImportedTheme, now: NowPlaying, modifier: Modifier = Modifier) {
    val parsed = remember(theme.id, theme.folder.absolutePath) {
        runCatching { PlatterThemeRuntime.load(theme.folder) }.getOrNull()
    }
    if (parsed == null) {
        Text("This theme could not be loaded. Groove-noon Default is still available.")
        return
    }
    val sink = remember {
        object : PlatterActionSink {
            override fun perform(action: PlatterAction, positionMs: Long?) {
                when (action) {
                    PlatterAction.PREVIOUS -> MediaSessionBridge.previous()
                    PlatterAction.NEXT -> MediaSessionBridge.next()
                    PlatterAction.PLAY_PAUSE -> MediaSessionBridge.playPause()
                    PlatterAction.SEEK -> positionMs?.let { MediaSessionBridge.seekTo(it) }
                    PlatterAction.MUTE, PlatterAction.QUIT -> Unit
                }
            }
        }
    }
    AndroidView(
        factory = { context ->
            PlatterCanvasView(context).apply {
                this.theme = parsed
                actionSink = sink
            }
        },
        update = { view ->
            view.theme = parsed
            view.nowPlaying = PlatterNowPlaying(
                title = now.title,
                artist = now.artist,
                album = now.album,
                genre = now.genre,
                track = now.track,
                year = now.year,
                player = now.packageName.orEmpty(),
                positionMs = now.positionMs,
                durationMs = now.durationMs,
                playing = now.playing,
                artwork = now.artwork
            )
            view.actionSink = sink
        },
        modifier = modifier.aspectRatio(parsed.canvasWidth / parsed.canvasHeight)
    )
}
