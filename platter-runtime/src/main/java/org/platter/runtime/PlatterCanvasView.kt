package org.platter.runtime

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import com.caverock.androidsvg.SVG
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/** Native Android renderer. Theme packages are declarative data; no theme code is executed. */
class PlatterCanvasView(context: Context) : View(context) {
    var theme: PlatterTheme? = null
        set(value) { field = value; invalidate() }
    var nowPlaying: PlatterNowPlaying = PlatterNowPlaying()
        set(value) { field = value; invalidate() }
    var actionSink: PlatterActionSink? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bitmaps = ConcurrentHashMap<String, Bitmap>()
    private val svgCache = ConcurrentHashMap<String, SVG>()
    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f
    private var activeSeek: PlatterLayer? = null
    private var pressedButton: PlatterLayer? = null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = theme ?: return
        if (width <= 0 || height <= 0) return
        scale = min(width / t.canvasWidth, height / t.canvasHeight).coerceAtLeast(.01f)
        offsetX = (width - t.canvasWidth * scale) / 2f
        offsetY = (height - t.canvasHeight * scale) / 2f
        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)
        t.layers.forEach { layer ->
            val visible = layer.raw.optString("visible", "always")
            if (visible == "playing" && !nowPlaying.playing) return@forEach
            if (visible == "stopped" && nowPlaying.playing) return@forEach
            drawLayer(canvas, t, layer)
        }
        canvas.restore()
    }

    private fun drawLayer(canvas: Canvas, t: PlatterTheme, l: PlatterLayer) {
        val r = RectF(l.x, l.y, l.x + l.width, l.y + l.height)
        val opacity = l.raw.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f)
        val rotation = l.raw.optDouble("rotate", 0.0).toFloat()
        val save = canvas.saveLayerAlpha(r, (opacity * 255).toInt())
        if (rotation != 0f) canvas.rotate(rotation, r.centerX(), r.centerY())
        when (l.type) {
            "image" -> l.source?.let { drawAsset(canvas, t, it, r, l.raw.optInt("round", 0).toFloat()) }
            "artwork" -> drawArtwork(canvas, r, l.raw)
            "text" -> drawText(canvas, l, r)
            "button" -> drawButton(canvas, t, l, r)
            "seekbar" -> drawSeekbar(canvas, t, l, r)
            "rating" -> drawRating(canvas, t, l, r)
        }
        canvas.restoreToCount(save)
    }

    private fun drawArtwork(canvas: Canvas, r: RectF, raw: JSONObject) {
        val round = raw.optDouble("round", 0.0).toFloat()
        val artwork = nowPlaying.artwork
        if (artwork != null && !artwork.isRecycled) {
            val save = canvas.save()
            if (round > 0) canvas.clipPath(Path().apply { addRoundRect(r, round, round, Path.Direction.CW) })
            canvas.drawBitmap(artwork, null, r, paint)
            canvas.restoreToCount(save)
        } else {
            paint.color = 0xFF34313D.toInt()
            canvas.drawRoundRect(r, round, round, paint)
            paint.color = Color.WHITE
            paint.textSize = min(r.width(), r.height()) * .28f
            canvas.drawText("♪", r.centerX() - paint.textSize * .2f, r.centerY() + paint.textSize * .35f, paint)
        }
    }

    private fun drawText(canvas: Canvas, l: PlatterLayer, r: RectF) {
        val raw = l.raw
        val value = when (l.binding) {
            "title" -> nowPlaying.title
            "artist" -> nowPlaying.artist
            "album" -> nowPlaying.album
            "genre" -> nowPlaying.genre
            "track" -> nowPlaying.track
            "year" -> nowPlaying.year
            "player" -> nowPlaying.player
            "position" -> formatTime(nowPlaying.positionMs)
            "length" -> formatTime(nowPlaying.durationMs)
            else -> raw.optString("text")
        }
        val font = raw.optJSONObject("font")
        paint.color = parseColor(l.color)
        paint.textSize = (font?.optDouble("size", 12.0) ?: 12.0).toFloat().coerceIn(1f, 256f)
        val style = when (font?.optString("style")) {
            "italic", "oblique" -> if (font.optString("weight") == "bold") Typeface.BOLD_ITALIC else Typeface.ITALIC
            else -> if (font?.optString("weight") == "bold") Typeface.BOLD else Typeface.NORMAL
        }
        paint.typeface = Typeface.create(font?.optString("family")?.takeIf { it.isNotBlank() } ?: "sans-serif", style)
        paint.textAlign = when (raw.optString("align")) {
            "center" -> Paint.Align.CENTER
            "right" -> Paint.Align.RIGHT
            else -> Paint.Align.LEFT
        }
        val x = when (paint.textAlign) { Paint.Align.CENTER -> r.centerX(); Paint.Align.RIGHT -> r.right; else -> r.left }
        val overflow = raw.optJSONObject("overflow")
        val maxChars = overflow?.optInt("maxchars", 0) ?: 0
        val shown = if (maxChars > 0 && value.length > maxChars) value.take(maxChars) else value
        val text = if (overflow?.optString("mode")?.startsWith("ellipsize") == true) {
            android.text.TextUtils.ellipsize(shown, android.text.TextPaint(paint), r.width(), android.text.TextUtils.TruncateAt.END).toString()
        } else shown
        raw.optJSONObject("shadow")?.let { paint.setShadowLayer(2f, it.optDouble("dx", 0.0).toFloat(), it.optDouble("dy", 0.0).toFloat(), parseColor(it.optString("color"))) }
        val fm = paint.fontMetrics
        val textBox = if (r.height() <= 0f) RectF(r.left, r.top, r.right, r.top + paint.textSize * 1.6f) else r
        val baseline = when (raw.optString("valign")) {
            "top", "" -> textBox.top - fm.ascent
            "bottom" -> textBox.bottom - fm.descent
            else -> textBox.centerY() - (fm.ascent + fm.descent) / 2f
        }
        canvas.save()
        if (textBox.width() > 0 && textBox.height() > 0) canvas.clipRect(textBox)
        canvas.drawText(text, x, baseline, paint)
        canvas.restore()
        paint.clearShadowLayer()
    }

    private fun drawButton(canvas: Canvas, t: PlatterTheme, l: PlatterLayer, r: RectF) {
        val action = l.action ?: return
        val stateName = if (action == "play_pause" && nowPlaying.playing) "playing" else "default"
        val state = l.raw.optJSONObject("states")?.optJSONObject(stateName)
            ?: l.raw.optJSONObject("states")?.optJSONObject("default")
        val stateImage = when {
            pressedButton === l -> state?.optString("pressed")
            else -> null
        }
        val image = (stateImage?.takeIf { it.isNotBlank() && it != "null" } ?: state?.optString("normal")).orEmpty()
        if (image.isNotBlank() && image != "null") drawAsset(canvas, t, image, r)
        else {
            paint.color = Color.WHITE
            paint.textSize = r.height() * .7f
            val glyph = when (action) {
                "previous" -> "◀"; "next" -> "▶"; "play_pause" -> if (nowPlaying.playing) "Ⅱ" else "▶"
                "mute" -> "◖"; else -> "•"
            }
            canvas.drawText(glyph, r.centerX() - paint.textSize * .25f, r.centerY() + paint.textSize * .3f, paint)
        }
    }

    private fun drawSeekbar(canvas: Canvas, t: PlatterTheme, l: PlatterLayer, r: RectF) {
        val vertical = l.raw.optString("orientation") == "vertical"
        val back = l.raw.optString("back")
        if (back.isNotBlank() && back != "null") drawAsset(canvas, t, back, r)
        else { paint.color = 0x66888888; canvas.drawRoundRect(r, min(r.width(), r.height()), min(r.width(), r.height()), paint) }
        val progress = if (nowPlaying.durationMs > 0) (nowPlaying.positionMs.toFloat() / nowPlaying.durationMs).coerceIn(0f, 1f) else 0f
        val fillRect = if (vertical) RectF(r.left, r.bottom - r.height() * progress, r.right, r.bottom)
            else RectF(r.left, r.top, r.left + r.width() * progress, r.bottom)
        val fill = l.raw.optString("fill")
        if (fill.isNotBlank() && fill != "null") drawAsset(canvas, t, fill, fillRect)
        else { paint.color = Color.WHITE; canvas.drawRoundRect(fillRect, min(r.width(), r.height()), min(r.width(), r.height()), paint) }
        val thumb = l.raw.optJSONObject("thumb")
        if (thumb != null) {
            val tw = thumb.optInt("width", 12).toFloat()
            val th = thumb.optInt("height", 12).toFloat()
            val cx = if (vertical) r.centerX() else r.left + r.width() * progress
            val cy = if (vertical) r.bottom - r.height() * progress else r.centerY()
            drawAsset(canvas, t, thumb.optString("src"), RectF(cx-tw/2, cy-th/2, cx+tw/2, cy+th/2))
        }
    }

    private fun drawRating(canvas: Canvas, t: PlatterTheme, l: PlatterLayer, r: RectF) {
        val count = l.raw.optInt("rating", 0).coerceIn(0, 5)
        val vertical = l.raw.optString("direction") == "vertical"
        val spacing = l.raw.optInt("spacing", 0).toFloat()
        val cellW = if (vertical) r.width() else (r.width() - spacing * 4) / 5f
        val cellH = if (vertical) (r.height() - spacing * 4) / 5f else r.height()
        for (i in 0 until 5) {
            val x = if (vertical) r.left else r.left + i * (cellW + spacing)
            val y = if (vertical) r.top + i * (cellH + spacing) else r.top
            val path = l.raw.optString(if (i < count) "star" else "empty")
            if (path.isNotBlank() && path != "null") drawAsset(canvas, t, path, RectF(x, y, x+cellW, y+cellH))
            else {
                paint.color = if (i < count) 0xFFFFD76A.toInt() else 0xFF77717F.toInt()
                paint.textSize = cellH.coerceAtLeast(10f)
                canvas.drawText("★", x, y + cellH, paint)
            }
        }
    }

    private fun drawAsset(canvas: Canvas, t: PlatterTheme, path: String, rect: RectF, round: Float = 0f) {
        if (path.isBlank() || path == "null" || rect.isEmpty) return
        val file = runCatching { PlatterThemeRuntime.safeAsset(t.folder, path) }.getOrNull() ?: return
        if (!file.isFile || file.length() > 12L * 1024 * 1024) return
        if (file.extension.equals("svg", true)) {
            val svg = svgCache[file.absolutePath] ?: runCatching { file.inputStream().use { SVG.getFromInputStream(it) }.also { svgCache[file.absolutePath] = it } }.getOrNull() ?: return
            canvas.save()
            if (round > 0) {
                val clip = Path().apply { addRoundRect(rect, round, round, Path.Direction.CW) }
                canvas.clipPath(clip)
            }
            runCatching { svg.renderToCanvas(canvas, rect) }
            canvas.restore()
            return
        }
        val bitmap = bitmaps[file.absolutePath] ?: runCatching {
            BitmapFactory.decodeFile(file.absolutePath)?.also { bitmaps[file.absolutePath] = it }
        }.getOrNull() ?: return
        if (round > 0) {
            val save = canvas.save()
            val clip = Path().apply { addRoundRect(rect, round, round, Path.Direction.CW) }
            canvas.clipPath(clip)
            canvas.drawBitmap(bitmap, null, rect, paint)
            canvas.restoreToCount(save)
        } else canvas.drawBitmap(bitmap, null, rect, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val t = theme ?: return false
        val x = (event.x - offsetX) / scale
        val y = (event.y - offsetY) / scale
        if (event.action == MotionEvent.ACTION_DOWN) {
            activeSeek = t.layers.lastOrNull { it.type == "seekbar" && hit(it, x, y) }
            if (activeSeek != null) { seekAt(activeSeek!!, x, y); return true }
            pressedButton = t.layers.asReversed().firstOrNull { it.type == "button" && hit(it, x, y) }
            if (pressedButton != null) { invalidate(); return true }
            return false
        }
        if (event.action == MotionEvent.ACTION_MOVE && activeSeek != null) { seekAt(activeSeek!!, x, y); return true }
        if (event.action == MotionEvent.ACTION_UP) {
            val seek = activeSeek
            activeSeek = null
            if (seek != null) { seekAt(seek, x, y); return true }
            val layer = pressedButton
            pressedButton = null
            invalidate()
            if (layer == null || !hit(layer, x, y)) return true
            when (layer.action) {
                "previous" -> actionSink?.perform(PlatterAction.PREVIOUS)
                "next" -> actionSink?.perform(PlatterAction.NEXT)
                "play_pause" -> actionSink?.perform(PlatterAction.PLAY_PAUSE)
                "mute" -> actionSink?.perform(PlatterAction.MUTE)
                "quit" -> actionSink?.perform(PlatterAction.QUIT)
            }
            return true
        }
        return true
    }

    private fun hit(l: PlatterLayer, x: Float, y: Float) =
        x >= l.x && x <= l.x + l.width && y >= l.y && y <= l.y + l.height

    private fun seekAt(l: PlatterLayer, x: Float, y: Float) {
        if (nowPlaying.durationMs <= 0) return
        val r = RectF(l.x, l.y, l.x+l.width, l.y+l.height)
        val p = if (l.raw.optString("orientation") == "vertical") ((r.bottom-y)/r.height()).coerceIn(0f,1f)
            else ((x-r.left)/r.width()).coerceIn(0f,1f)
        actionSink?.perform(PlatterAction.SEEK, (p * nowPlaying.durationMs).toLong())
    }

    private fun parseColor(value: String?): Int = runCatching { Color.parseColor(value ?: "#ffffffff") }.getOrDefault(Color.WHITE)
    private fun formatTime(ms: Long): String = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)
}
