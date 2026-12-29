package org.platter.runtime

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Parsed, validated representation of the public platter-theme/0 manifest format. */
data class PlatterTheme(
    val id: String,
    val name: String,
    val author: String,
    val canvasWidth: Float,
    val canvasHeight: Float,
    val folder: File,
    val layers: List<PlatterLayer>,
    val report: CompatibilityReport
)

data class PlatterLayer(
    val type: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val source: String? = null,
    val binding: String? = null,
    val action: String? = null,
    val color: String? = null,
    val raw: JSONObject
)

data class CompatibilityReport(
    val supported: Set<String>,
    val partial: Set<String>,
    val unsupported: Set<String>,
    val warnings: List<String>
) {
    val isFullySupported: Boolean get() = partial.isEmpty() && unsupported.isEmpty() && warnings.isEmpty()
}

enum class PlatterAction { PREVIOUS, NEXT, PLAY_PAUSE, SEEK }

interface PlatterActionSink {
    fun perform(action: PlatterAction, positionMs: Long? = null)
}

data class PlatterNowPlaying(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playing: Boolean = false
)

/**
 * Compatibility interpreter. It never evaluates upstream JavaScript or executes code from a theme.
 * Theme assets are resolved only beneath the selected theme directory.
 */
object PlatterThemeRuntime {
    private val safeId = Regex("[A-Za-z0-9._-]{1,80}")
    private val knownTypes = setOf("image", "artwork", "text", "button", "seekbar", "rating")

    fun load(folder: File): PlatterTheme {
        val root = folder.canonicalFile
        require(root.isDirectory) { "Theme folder does not exist" }
        val manifestFile = File(root, "theme.json").canonicalFile
        require(manifestFile.path.startsWith(root.path + File.separator)) { "Manifest path escapes theme folder" }
        require(manifestFile.isFile && manifestFile.length() <= 2L * 1024 * 1024) { "Missing or oversized theme.json" }
        val json = JSONObject(manifestFile.readText(Charsets.UTF_8))
        require(json.optString("format") == "platter-theme/0") { "Unsupported theme format" }
        val id = json.optString("id")
        require(safeId.matches(id)) { "Invalid theme id" }
        val canvas = json.optJSONObject("canvas") ?: error("Missing canvas")
        val cw = canvas.optDouble("width", 0.0).toFloat()
        val ch = canvas.optDouble("height", 0.0).toFloat()
        require(cw in 1f..4096f && ch in 1f..4096f) { "Canvas dimensions must be between 1 and 4096" }
        val author = json.optJSONObject("attribution")?.optString("author").orEmpty().ifBlank { "Unknown author" }
        val rawLayers = json.optJSONArray("layers") ?: JSONArray()
        val layers = ArrayList<PlatterLayer>(rawLayers.length())
        val supported = linkedSetOf<String>()
        val partial = linkedSetOf<String>()
        val unsupported = linkedSetOf<String>()
        val warnings = mutableListOf<String>()
        for (i in 0 until rawLayers.length()) {
            val raw = rawLayers.optJSONObject(i)
            if (raw == null) {
                warnings += "Layer $i is not an object"
                continue
            }
            val type = raw.optString("type", "unknown")
            val x = raw.optDouble("x", 0.0).toFloat()
            val y = raw.optDouble("y", 0.0).toFloat()
            val w = raw.optDouble("width", 0.0).toFloat()
            val h = raw.optDouble("height", 0.0).toFloat()
            if (!x.isFinite() || !y.isFinite() || !w.isFinite() || !h.isFinite() ||
                kotlin.math.abs(x) > 16384 || kotlin.math.abs(y) > 16384 ||
                w < 0 || h < 0 || w > 8192 || h > 8192) {
                warnings += "Layer $i has invalid geometry"; continue
            }
            if (type in knownTypes) supported += type else unsupported += type
            if (type == "image" && raw.optString("src").endsWith(".svg", true)) {
                partial += "SVG image"; warnings += "Layer $i uses SVG; Android Canvas SVG rendering is not enabled yet"
            }
            if (type == "button") {
                val states = raw.optJSONObject("states")
                if (states != null && states.keys().asSequence().any { state ->
                    val obj = states.optJSONObject(state)
                    obj != null && listOf("normal", "hover", "pressed").any { key ->
                        val path = obj.optString(key)
                        path.isNotBlank() && path != "null" && path.endsWith(".svg", true)
                    }
                }) partial += "SVG button states"
            }
            val src = when (type) {
                "image" -> raw.optString("src").takeIf { it.isNotBlank() && it != "null" }
                "seekbar" -> raw.optString("back").takeIf { it.isNotBlank() && it != "null" }
                else -> null
            }
            if (src != null) safeAsset(root, src)
            layers += PlatterLayer(type, x, y, w, h, src, raw.optString("bind").takeIf { it.isNotBlank() },
                raw.optString("action").takeIf { it.isNotBlank() }, raw.optString("color").takeIf { it.isNotBlank() }, raw)
        }
        return PlatterTheme(id, json.optString("name", id), author, cw, ch, root, layers,
            CompatibilityReport(supported, partial, unsupported, warnings))
    }

    fun safeAsset(folder: File, relativePath: String): File {
        require(relativePath.isNotBlank() && !relativePath.startsWith("/") && '\\u0000' !in relativePath)
        val candidate = File(folder, relativePath).canonicalFile
        require(candidate.path.startsWith(folder.canonicalPath + File.separator)) { "Theme asset escapes theme folder: $relativePath" }
        return candidate
    }
}
