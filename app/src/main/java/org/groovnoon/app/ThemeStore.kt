package org.groovnoon.app

import android.content.Context
import org.json.JSONObject
import org.platter.runtime.PlatterThemeRuntime
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream

data class ImportedTheme(val id: String, val name: String, val author: String, val folder: File, val manifest: JSONObject)

object ThemeStore {
    private const val MAX_ARCHIVE_BYTES = 100L * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 12L * 1024 * 1024
    private const val MAX_ENTRIES = 4096
    private val idPattern = Regex("[a-z0-9][a-z0-9-]{0,79}")

    fun themes(context: Context): List<ImportedTheme> {
        val root = File(context.filesDir, "themes")
        return root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.mapNotNull { dir ->
            runCatching {
                val parsed = PlatterThemeRuntime.load(dir)
                val manifest = JSONObject(File(dir, "theme.json").readText(Charsets.UTF_8))
                ImportedTheme(parsed.id, parsed.name, parsed.author, dir, manifest)
            }.getOrNull()
        }?.sortedBy { it.name.lowercase() } ?: emptyList()
    }

    /**
     * Bounded streaming extraction into a private temporary directory, followed by per-theme
     * validation and atomic installation. The ZIP is never expanded into a giant in-memory map.
     */
    fun importZip(context: Context, input: InputStream): Int {
        val tempRoot = File(context.cacheDir, "theme-import-${UUID.randomUUID()}").apply { mkdirs() }
        val installedStages = mutableListOf<File>()
        try {
            val seen = HashSet<String>()
            var total = 0L
            var fileCount = 0
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.replace('\\\\', '/')
                    if (entry.isDirectory) {
                        require(isSafeRelativePath(name.trimEnd('/'))) { "Unsafe ZIP directory: $name" }
                        continue
                    }
                    require(isSafeRelativePath(name)) { "Unsafe path in ZIP: $name" }
                    require(seen.add(name)) { "Duplicate ZIP entry: $name" }
                    fileCount++
                    require(fileCount <= MAX_ENTRIES) { "ZIP contains too many files" }
                    val target = File(tempRoot, name)
                    require(target.canonicalPath.startsWith(tempRoot.canonicalPath + File.separator)) { "ZIP path escapes staging directory" }
                    target.parentFile?.mkdirs()
                    var count = 0L
                    target.outputStream().buffered().use { out ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            count += n
                            total += n
                            require(count <= MAX_ENTRY_BYTES) { "A ZIP entry is too large: $name" }
                            require(total <= MAX_ARCHIVE_BYTES) { "ZIP exceeds 100 MB uncompressed limit" }
                            out.write(buffer, 0, n)
                        }
                    }
                    zip.closeEntry()
                }
            }

            val manifests = tempRoot.walkTopDown().filter { it.isFile && it.name == "theme.json" }.toList()
            require(manifests.isNotEmpty()) { "No Platter theme.json was found in this ZIP." }
            val destinationRoot = File(context.filesDir, "themes").apply { mkdirs() }
            var imported = 0
            manifests.forEach { manifest ->
                val themeFolder = manifest.parentFile ?: error("Invalid theme folder")
                val parsed = PlatterThemeRuntime.load(themeFolder)
                require(idPattern.matches(parsed.id)) { "Invalid Platter theme id: ${parsed.id}" }
                val destination = File(destinationRoot, parsed.id)
                require(!destination.exists()) { "Theme '${parsed.id}' is already installed. Remove it before importing a replacement." }
                val stage = File(destinationRoot, ".${parsed.id}-${UUID.randomUUID()}-staging")
                check(themeFolder.copyRecursively(stage, overwrite = false)) { "Could not stage theme ${parsed.id}" }
                installedStages += stage
                // Validate the copied package too, before making it visible in the library.
                PlatterThemeRuntime.load(stage)
                check(stage.renameTo(destination)) { "Could not install theme ${parsed.id}" }
                installedStages.remove(stage)
                imported++
            }
            require(imported > 0) { "No valid Platter themes were imported." }
            return imported
        } finally {
            installedStages.forEach { it.deleteRecursively() }
            tempRoot.deleteRecursively()
        }
    }

    private fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.startsWith("\\\\")) return false
        if (path.contains(':') || path.any { it == '\\u0000' }) return false
        return path.split('/').all { it.isNotBlank() && it != "." && it != ".." }
    }

    fun selectedId(context: Context): String =
        context.getSharedPreferences("groove", Context.MODE_PRIVATE).getString("selected_theme", "") ?: ""

    fun select(context: Context, id: String) {
        context.getSharedPreferences("groove", Context.MODE_PRIVATE).edit().putString("selected_theme", id).apply()
    }
}
