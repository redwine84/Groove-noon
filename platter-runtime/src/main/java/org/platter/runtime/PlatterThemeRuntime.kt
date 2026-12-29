package org.platter.runtime

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class PlatterTheme(
    val id: String, val name: String, val author: String,
    val canvasWidth: Float, val canvasHeight: Float, val folder: File,
    val layers: List<PlatterLayer>, val report: CompatibilityReport
)

data class PlatterLayer(
    val type: String, val x: Float, val y: Float, val width: Float, val height: Float,
    val source: String? = null, val binding: String? = null, val action: String? = null,
    val color: String? = null, val raw: JSONObject
)

data class CompatibilityReport(
    val supported: Set<String>, val partial: Set<String>,
    val unsupported: Set<String>, val warnings: List<String>
) {
    val isFullySupported get() = partial.isEmpty() && unsupported.isEmpty() && warnings.isEmpty()
}

enum class PlatterAction { PREVIOUS, NEXT, PLAY_PAUSE, SEEK, MUTE, QUIT }
interface PlatterActionSink { fun perform(action: PlatterAction, positionMs: Long? = null) }

data class PlatterNowPlaying(
    val title: String = "", val artist: String = "", val album: String = "",
    val genre: String = "", val track: String = "", val year: String = "",
    val player: String = "", val positionMs: Long = 0L, val durationMs: Long = 0L,
    val playing: Boolean = false
)

object PlatterThemeRuntime {
    private val safeId = Regex("[a-z0-9][a-z0-9-]{0,79}")
    private val knownTypes = setOf("image", "artwork", "text", "button", "seekbar", "rating")

    fun load(folder: File): PlatterTheme {
        val root = folder.canonicalFile
        require(root.isDirectory) { "Theme folder does not exist" }
        val manifest = File(root, "theme.json").canonicalFile
        require(manifest.path.startsWith(root.path + File.separator)) { "Manifest escapes theme folder" }
        require(manifest.isFile && manifest.length() <= 2L * 1024 * 1024) { "Missing or oversized theme.json" }
        val json = JSONObject(manifest.readText(Charsets.UTF_8))
        require(json.optString("format") == "platter-theme/0") { "Unsupported theme format" }
        require(json.has("name") && json.has("attribution") && json.has("layers")) { "Manifest is missing required Platter fields" }
        val id = json.optString("id")
        require(safeId.matches(id)) { "Invalid theme id" }
        val canvas = json.optJSONObject("canvas") ?: error("Missing canvas")
        val cw = canvas.optInt("width", 0).toFloat()
        val ch = canvas.optInt("height", 0).toFloat()
        require(cw in 1f..4096f && ch in 1f..4096f) { "Canvas dimensions must be between 1 and 4096" }
        val attribution = json.optJSONObject("attribution") ?: error("Missing attribution")
        require(attribution.has("author") && attribution.has("license") && attribution.has("distribution")) { "Incomplete attribution" }
        val rawLayers = json.optJSONArray("layers") ?: JSONArray()
        val layers = ArrayList<PlatterLayer>(rawLayers.length())
        val supported = linkedSetOf<String>()
        val partial = linkedSetOf<String>()
        val unsupported = linkedSetOf<String>()
        val warnings = mutableListOf<String>()
        for (i in 0 until rawLayers.length()) {
            val raw = rawLayers.optJSONObject(i)
            if (raw == null) { warnings += "Layer $i is not an object"; continue }
            val type = raw.optString("type", "unknown")
            if (!raw.has("x") || !raw.has("y")) { warnings += "Layer $i is missing x/y"; continue }
            val x = raw.optDouble("x", Double.NaN).toFloat()
            val y = raw.optDouble("y", Double.NaN).toFloat()
            val defaultTextSize = raw.optJSONObject("font")?.optDouble("size", 12.0) ?: 12.0
            val w = raw.optDouble("width", if (type == "text") (cw - x).toDouble() else 0.0).toFloat()
            val h = raw.optDouble("height", if (type == "text") defaultTextSize * 1.6 else 0.0).toFloat()
            if (!x.isFinite() || !y.isFinite() || !w.isFinite() || !h.isFinite() ||
                kotlin.math.abs(x) > 16384 || kotlin.math.abs(y) > 16384 || w < 0 || h < 0 || w > 8192 || h > 8192) {
                warnings += "Layer $i has invalid geometry"; continue
            }
            if (type in knownTypes) supported += type else unsupported += type
            val assetPaths = mutableListOf<String>()
            when (type) {
                "image" -> raw.optString("src").takeIf { it.isNotBlank() && it != "null" }?.let(assetPaths::add)
                "seekbar" -> listOf("back", "fill").forEach { raw.optString(it).takeIf { p -> p.isNotBlank() && p != "null" }?.let(assetPaths::add) }
                "rating" -> listOf("star", "empty", "hover").forEach { raw.optString(it).takeIf { p -> p.isNotBlank() && p != "null" }?.let(assetPaths::add) }
                "button" -> raw.optJSONObject("states")?.let { states ->
                    states.keys().forEach { key -> states.optJSONObject(key)?.let { state ->
                        listOf("normal", "hover", "pressed").forEach { field ->
                            state.optString(field).takeIf { p -> p.isNotBlank() && p != "null" }?.let(assetPaths::add)
                        }
                    } }
                }
            }
            raw.optString("mask").takeIf { it.isNotBlank() && it != "null" }?.let(assetPaths::add)
            assetPaths.forEach { path ->
                val asset = safeAsset(root, path)
                if (!asset.isFile) warnings += "Layer $i asset missing: $path"
                
            }
            if (raw.has("reflect")) partial += "reflection"
            if (raw.optString("visible") in setOf("playing", "stopped")) partial += "visibility state"
            if (type == "text" && raw.optJSONObject("overflow")?.optString("mode") == "scroll") partial += "scrolling text"
            if (type == "image" && raw.has("mask")) partial += "image masks"
            if (type == "button" && raw.optJSONObject("states")?.toString()?.contains("\"hover\"") == true) partial += "hover states"
            layers += PlatterLayer(type, x, y, w, h,
                raw.optString("src").takeIf { it.isNotBlank() && it != "null" },
                raw.optString("bind").takeIf { it.isNotBlank() },
                raw.optString("action").takeIf { it.isNotBlank() },
                raw.optString("color").takeIf { it.isNotBlank() }, raw)
        }
        return PlatterTheme(id, json.optString("name", id), attribution.optString("author", "Unknown"),
            cw, ch, root, layers, CompatibilityReport(supported, partial, unsupported, warnings))
    }

    fun safeAsset(folder: File, relativePath: String): File {
        require(relativePath.isNotBlank() && !relativePath.startsWith("/") && !relativePath.any { it.code == 0 })
        val root = folder.canonicalFile
        val candidate = File(root, relativePath).canonicalFile
        require(candidate.path.startsWith(root.path + File.separator)) { "Asset escapes theme folder: $relativePath" }
        return candidate
    }
}
