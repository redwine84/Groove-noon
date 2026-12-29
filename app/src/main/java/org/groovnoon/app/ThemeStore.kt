package org.groovnoon.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

data class ImportedTheme(val id: String, val name: String, val author: String, val folder: File, val manifest: JSONObject)

object ThemeStore {
    private const val MAX_ARCHIVE_BYTES = 100L * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 12L * 1024 * 1024
    private val idPattern = Regex("[A-Za-z0-9._-]{1,80}")

    fun themes(context: Context): List<ImportedTheme> {
        val root = File(context.filesDir, "themes")
        return root.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
            runCatching {
                val manifest = JSONObject(File(dir, "theme.json").readText())
                if (manifest.optString("format") != "platter-theme/0") return@runCatching null
                val canvas = manifest.optJSONObject("canvas") ?: return@runCatching null
                if (canvas.optDouble("width", 0.0) <= 0 || canvas.optDouble("height", 0.0) <= 0) return@runCatching null
                ImportedTheme(dir.name, manifest.optString("name", dir.name),
                    manifest.optJSONObject("attribution")?.optString("author", "Unknown author") ?: "Unknown author",
                    dir, manifest)
            }.getOrNull()
        }?.sortedBy { it.name.lowercase() } ?: emptyList()
    }

    fun importZip(context: Context, input: java.io.InputStream): Int {
        val entries = linkedMapOf<String, ByteArray>()
        var total = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name.replace('\\\\', '/')
                if (name.startsWith("/") || name.split('/').any { it == ".." || it.isEmpty() }) {
                    throw IllegalArgumentException("Unsafe path in ZIP: $name")
                }
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var count = 0L
                while (true) {
                    val n = zip.read(buffer)
                    if (n < 0) break
                    count += n
                    total += n
                    require(count <= MAX_ENTRY_BYTES) { "A ZIP entry is too large: $name" }
                    require(total <= MAX_ARCHIVE_BYTES) { "ZIP exceeds 100 MB uncompressed limit" }
                    out.write(buffer, 0, n)
                }
                entries[name] = out.toByteArray()
            }
        }
        val manifests = entries.keys.filter { it.substringAfterLast('/') == "theme.json" }
        require(manifests.isNotEmpty()) { "No Platter theme.json was found in this ZIP." }
        val root = File(context.filesDir, "themes").apply { mkdirs() }
        var imported = 0
        manifests.forEach { manifestPath ->
            val json = JSONObject(entries.getValue(manifestPath).toString(Charsets.UTF_8))
            require(json.optString("format") == "platter-theme/0") {
                "Unsupported theme format in $manifestPath"
            }
            val canvas = json.optJSONObject("canvas")
            require(canvas != null && canvas.optDouble("width", 0.0) in 1.0..4096.0 &&
                canvas.optDouble("height", 0.0) in 1.0..4096.0) { "Invalid theme canvas in $manifestPath" }
            val rawId = json.optString("id").ifBlank { manifestPath.substringBeforeLast('/').substringAfterLast('/') }
            val id = rawId.takeIf { idPattern.matches(it) } ?: "theme-" + rawId.hashCode().toUInt().toString(16)
            val prefix = manifestPath.substringBeforeLast('/', "")
            val destination = File(root, id)
            val stage = File(root, ".$id-importing")
            stage.deleteRecursively()
            stage.mkdirs()
            entries.filterKeys { path ->
                prefix.isEmpty() || path.startsWith("$prefix/")
            }.forEach { (path, bytes) ->
                val relative = if (prefix.isEmpty()) path else path.removePrefix("$prefix/")
                if (relative.isBlank() || relative.startsWith("../")) return@forEach
                val target = File(stage, relative)
                require(target.canonicalPath.startsWith(stage.canonicalPath + File.separator)) { "Unsafe theme asset path" }
                target.parentFile?.mkdirs()
                target.writeBytes(bytes)
            }
            require(File(stage, "theme.json").isFile) { "Theme manifest missing after extraction" }
            destination.deleteRecursively()
            check(stage.renameTo(destination)) { "Could not install theme $id" }
            imported++
        }
        return imported
    }

    fun selectedId(context: Context): String =
        context.getSharedPreferences("groove", Context.MODE_PRIVATE).getString("selected_theme", "") ?: ""

    fun select(context: Context, id: String) {
        context.getSharedPreferences("groove", Context.MODE_PRIVATE).edit().putString("selected_theme", id).apply()
    }
}
