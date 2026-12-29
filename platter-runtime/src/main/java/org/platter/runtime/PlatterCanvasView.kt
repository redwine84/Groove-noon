package org.platter.runtime

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/** Native Canvas backend for the shared Platter theme model. */
class PlatterCanvasView(context: Context) : View(context) {
    var theme: PlatterTheme? = null
        set(value) { field = value; invalidate() }
    var nowPlaying: PlatterNowPlaying = PlatterNowPlaying()
        set(value) { field = value; invalidate() }
    var actionSink: PlatterActionSink? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bitmapCache = ConcurrentHashMap<String, Bitmap>()
    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = theme ?: return
        val s = min(width / t.canvasWidth, height / t.canvasHeight).coerceAtLeast(0.01f)
        scale = s
        offsetX = (width - t.canvasWidth * s) / 2f
        offsetY = (height - t.canvasHeight * s) / 2f
        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(s, s)
        canvas.drawColor(Color.TRANSPARENT)
        t.layers.forEach { layer -> drawLayer(canvas, t, layer) }
        canvas.restore()
    }

    private fun drawLayer(canvas: Canvas, t: PlatterTheme, l: PlatterLayer) {
        val rect = RectF(l.x, l.y, l.x + l.width, l.y + l.height)
        when (l.type) {
            "image" -> l.source?.let { drawAsset(canvas, t, it, rect) }
            "artwork" -> {
                paint.color = 0xFF34313D.toInt()
                canvas.drawRoundRect(rect, l.raw.optDouble("round", 0.0).toFloat(), l.raw.optDouble("round", 0.0).toFloat(), paint)
                paint.color = Color.WHITE
                paint.textSize = min(rect.width(), rect.height()) * .28f
                canvas.drawText("♪", rect.centerX() - paint.textSize * .2f, rect.centerY() + paint.textSize * .35f, paint)
            }
            "text" -> drawText(canvas, l, rect)
            "button" -> drawButton(canvas, t, l, rect)
            "seekbar" -> {
                val back = l.raw.optString("back")
                if (back.isNotBlank() && back != "null") drawAsset(canvas, t, back, rect)
                else { paint.color = 0x66888888; canvas.drawRoundRect(rect, rect.height(), rect.height(), paint) }
                val duration = nowPlaying.durationMs
                if (duration > 0) {
                    val fill = l.raw.optString("fill")
                    val progressRect = RectF(rect.left, rect.top, rect.left + rect.width() * (nowPlaying.positionMs.toFloat() / duration).coerceIn(0f, 1f), rect.bottom)
                    if (fill.isNotBlank() && fill != "null") drawAsset(canvas, t, fill, progressRect)
                    else { paint.color = Color.WHITE; canvas.drawRoundRect(progressRect, rect.height(), rect.height(), paint) }
                }
            }
            "rating" -> {
                paint.color = Color.WHITE; paint.textSize = max(10f, rect.height() * .8f)
                canvas.drawText("★".repeat(l.raw.optInt("rating", 0).coerceIn(0, 5)), rect.left, rect.bottom, paint)
            }
        }
    }

    private fun drawText(canvas: Canvas, l: PlatterLayer, r: RectF) {
        val value = when (l.binding) {
            "title" -> nowPlaying.title
            "artist" -> nowPlaying.artist
            "album" -> nowPlaying.album
            "position" -> formatTime(nowPlaying.positionMs)
            "length" -> formatTime(nowPlaying.durationMs)
            else -> l.raw.optString("text")
        }
        val font = l.raw.optJSONObject("font")
        paint.color = parseColor(l.color)
        paint.textSize = (font?.optDouble("size", 12.0) ?: 12.0).toFloat().coerceIn(1f, 256f)
        paint.typeface = if (font?.optString("weight") == "bold") Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
        val align = l.raw.optString("align")
        paint.textAlign = when (align) { "center" -> Paint.Align.CENTER; "right" -> Paint.Align.RIGHT; else -> Paint.Align.LEFT }
        val x = when (paint.textAlign) { Paint.Align.CENTER -> r.centerX(); Paint.Align.RIGHT -> r.right; else -> r.left }
        val shadow = l.raw.optJSONObject("shadow")
        if (shadow != null) paint.setShadowLayer(2f, shadow.optDouble("dx", 0.0).toFloat(), shadow.optDouble("dy", 0.0).toFloat(), parseColor(shadow.optString("color")))
        canvas.save()
        canvas.clipRect(r)
        canvas.drawText(value, x, r.top + paint.textSize, paint)
        canvas.restore()
        paint.clearShadowLayer()
    }

    private fun drawButton(canvas: Canvas, t: PlatterTheme, l: PlatterLayer, r: RectF) {
        val action = l.action ?: return
        val stateName = if (action == "play_pause" && nowPlaying.playing) "playing" else "default"
        val state = l.raw.optJSONObject("states")?.optJSONObject(stateName)
            ?: l.raw.optJSONObject("states")?.optJSONObject("default")
        val image = state?.optString("normal").orEmpty()
        if (image.isNotBlank() && image != "null") drawAsset(canvas, t, image, r)
        else {
            paint.color = 0xFFEDEAF5.toInt()
            paint.textSize = r.height() * .7f
            val symbol = when (action) { "previous" -> "◀"; "next" -> "▶"; "play_pause" -> if (nowPlaying.playing) "Ⅱ" else "▶"; else -> "•" }
            canvas.drawText(symbol, r.centerX() - paint.textSize * .25f, r.centerY() + paint.textSize * .3f, paint)
        }
    }

    private fun drawAsset(canvas: Canvas, t: PlatterTheme, path: String, rect: RectF) {
        val file = runCatching { PlatterThemeRuntime.safeAsset(t.folder, path) }.getOrNull() ?: return
        if (!file.isFile || file.length() > 12L * 1024 * 1024) return
        val bitmap = bitmapCache[file.absolutePath] ?: runCatching {
            BitmapFactory.decodeFile(file.absolutePath)?.also { bitmapCache[file.absolutePath] = it }
        }.getOrNull() ?: return
        paint.alpha = 255
        canvas.drawBitmap(bitmap, null, rect, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_UP) return true
        val t = theme ?: return false
        val x = (event.x - offsetX) / scale
        val y = (event.y - offsetY) / scale
        val layer = t.layers.asReversed().firstOrNull { it.type == "button" &&
            x >= it.x && x <= it.x + it.width && y >= it.y && y <= it.y + it.height } ?: return true
        when (layer.action) {
            "previous" -> actionSink?.perform(PlatterAction.PREVIOUS)
            "next" -> actionSink?.perform(PlatterAction.NEXT)
            "play_pause" -> actionSink?.perform(PlatterAction.PLAY_PAUSE)
        }
        return true
    }

    private fun parseColor(value: String?): Int = runCatching { Color.parseColor(value ?: "#ffffffff") }.getOrDefault(Color.WHITE)
    private fun formatTime(ms: Long): String = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)
}
