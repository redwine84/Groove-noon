package org.groovnoon.app

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Text
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import kotlin.math.min

@Composable
fun LegacyThemeRenderer(theme: ImportedTheme, now: NowPlaying, modifier: Modifier = Modifier) {
    val canvas = theme.manifest.getJSONObject("canvas")
    val cw = canvas.getDouble("width").toFloat()
    val ch = canvas.getDouble("height").toFloat()
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val scale = min(maxWidth.value / cw, 440f / ch).coerceAtLeast(0.1f)
        val width = (cw * scale).dp
        val height = (ch * scale).dp
        Box(Modifier.width(width).height(height).background(Color(0xFF262331))) {
            val layers = theme.manifest.optJSONArray("layers") ?: return@Box
            for (i in 0 until layers.length()) {
                val layer = layers.optJSONObject(i) ?: continue
                val x = layer.optDouble("x", 0.0).toFloat()
                val y = layer.optDouble("y", 0.0).toFloat()
                val w = layer.optDouble("width", 48.0).toFloat().coerceIn(1f, cw)
                val h = layer.optDouble("height", 32.0).toFloat().coerceIn(1f, ch)
                val pos = Modifier.offset(x = (x * scale).dp, y = (y * scale).dp)
                    .width((w * scale).dp).height((h * scale).dp)
                when (layer.optString("type")) {
                    "image" -> ThemeAsset(theme, layer.optString("src"), pos)
                    "artwork" -> Box(pos.background(Color(0xFF393545)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Album, null, tint = Color(0xFFB7A2FF), modifier = Modifier.fillMaxSize(.55f))
                    }
                    "text" -> {
                        val value = when (layer.optString("bind")) {
                            "title" -> now.title
                            "artist" -> now.artist
                            "album" -> " "
                            "position" -> " "
                            "length" -> " "
                            else -> ""
                        }
                        val font = layer.optJSONObject("font")
                        val color = runCatching { Color(android.graphics.Color.parseColor(layer.optString("color", "#ffffffff").take(9))) }.getOrDefault(Color.White)
                        Text(value, modifier = pos, color = color,
                            fontSize = ((font?.optDouble("size", 12.0) ?: 12.0) * scale).toFloat().sp,
                            fontWeight = if (font?.optString("weight") == "bold") FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = if (layer.optString("align") == "center") TextAlign.Center else TextAlign.Start)
                    }
                    "button" -> ThemeButton(theme, layer, now, pos)
                    "seekbar" -> Box(pos.background(Color(0x55888888)))
                    "rating" -> Unit
                }
            }
        }
    }
}

@Composable
private fun ThemeAsset(theme: ImportedTheme, filename: String, modifier: Modifier) {
    val file = remember(theme.id, filename) {
        val candidate = java.io.File(theme.folder, filename)
        runCatching { if (candidate.canonicalPath.startsWith(theme.folder.canonicalPath + java.io.File.separator)) candidate.takeIf { it.isFile } else null }.getOrNull()
    }
    val bitmap = remember(file?.absolutePath) {
        file?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() }.getOrNull() }
    }
    if (bitmap != null) Image(bitmap, null, modifier, contentScale = ContentScale.FillBounds)
}

@Composable
private fun ThemeButton(theme: ImportedTheme, layer: JSONObject, now: NowPlaying, modifier: Modifier) {
    val action = layer.optString("action")
    val states = layer.optJSONObject("states")
    val state = if (action == "play_pause" && now.playing) "playing" else "default"
    val artwork = states?.optJSONObject(state) ?: states?.optJSONObject("default")
    val src = artwork?.optString("normal").orEmpty()
    Box(modifier.clickable {
        when (action) {
            "previous" -> MediaSessionBridge.previous()
            "next" -> MediaSessionBridge.next()
            "play_pause" -> MediaSessionBridge.playPause()
        }
    }, contentAlignment = Alignment.Center) {
        if (src.isNotBlank() && src != "null") ThemeAsset(theme, src, Modifier.fillMaxSize())
        else {
            val icon = when (action) {
                "previous" -> Icons.Default.SkipPrevious
                "next" -> Icons.Default.SkipNext
                else -> if (now.playing) Icons.Default.Pause else Icons.Default.PlayArrow
            }
            Icon(icon, action, tint = Color.White, modifier = Modifier.fillMaxSize(.8f))
        }
    }
}
