package com.xfont.app.manager

import android.content.Context
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger

data class GoogleFontFamily(
    val family: String,
    val category: String,
    val styleCount: Int,
    val isVariable: Boolean,
    val popularity: Int
)

object GoogleFontsManager {

    private const val METADATA_URL = "https://fonts.google.com/metadata/fonts"
    private const val DOWNLOAD_LIST_URL = "https://fonts.google.com/download/list?family="
    private const val CSS2_URL = "https://fonts.googleapis.com/css2?family="
    private const val G_FONTS_FOLDER_NAME = "GFonts"
    private const val FULL_PREVIEW_CACHE_DIR = "gf_full_preview"

    @Volatile
    private var cachedCatalog: List<GoogleFontFamily>? = null

    private val previewFontCache = LruCache<String, FontFamily>(256)

    fun sanitizeFolderName(family: String): String {
        return family.trim().replace("[\\\\/:*?\"<>|]".toRegex(), "_")
    }

    fun getGFontsRootDir(fileManager: FontFileManager): File {
        return File(fileManager.getRootFontsDirectory(), G_FONTS_FOLDER_NAME)
    }

    fun getFamilyDir(fileManager: FontFileManager, family: String): File {
        return File(getGFontsRootDir(fileManager), sanitizeFolderName(family))
    }

    fun getFullPreviewCacheDir(context: Context, family: String): File {
        return File(File(context.cacheDir, FULL_PREVIEW_CACHE_DIR), sanitizeFolderName(family))
    }

    private fun collectFontFilesRecursive(dir: File, out: MutableList<File> = mutableListOf()): List<File> {
        if (!dir.exists() || !dir.isDirectory) return out
        dir.listFiles()?.forEach { file ->
            if (file.isDirectory) {
                collectFontFilesRecursive(file, out)
            } else {
                val lower = file.name.lowercase()
                if ((lower.endsWith(".ttf") || lower.endsWith(".otf")) && file.length() > 0L) {
                    out.add(file)
                }
            }
        }
        return out
    }

    private fun pickBestPreviewName(names: List<String>): String? {
        if (names.isEmpty()) return null
        return names.firstOrNull {
            val l = it.lowercase()
            !l.contains("italic") && l.contains("variablefont")
        } ?: names.firstOrNull {
            val l = it.lowercase()
            !l.contains("italic") && (l.endsWith("-regular.ttf") || l.endsWith("-regular.otf") || l.contains("regular"))
        } ?: names.firstOrNull {
            val l = it.lowercase()
            !l.contains("italic") && l.contains("400")
        } ?: names.firstOrNull {
            !it.lowercase().contains("italic")
        } ?: names.first()
    }

    private fun fetchFamilyFileRefs(family: String): List<Pair<String, String>> {
        val encodedFamily = URLEncoder.encode(family, "UTF-8")
        val refs = mutableListOf<Pair<String, String>>()

        // Primary: Google Fonts official download manifest
        try {
            val manifestText = httpGetText("$DOWNLOAD_LIST_URL$encodedFamily")
            if (manifestText != null) {
                val root = JSONObject(stripXssiPrefix(manifestText))
                val manifest = root.optJSONObject("manifest")
                val fileRefs = manifest?.optJSONArray("fileRefs")
                if (fileRefs != null) {
                    for (i in 0 until fileRefs.length()) {
                        val ref = fileRefs.optJSONObject(i) ?: continue
                        val filename = ref.optString("filename")
                        val url = ref.optString("url")
                        val lower = filename.lowercase()
                        if (url.isNotBlank() && (lower.endsWith(".ttf") || lower.endsWith(".otf"))) {
                            refs.add(filename to url)
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // Fallback: CSS2 API with TTF-compatible User-Agent
        if (refs.isEmpty()) {
            try {
                val css = httpGetText(
                    "$CSS2_URL$encodedFamily:wght@400",
                    userAgent = "Apache-HttpClient/4.5"
                )
                if (css != null) {
                    val regex = Regex("""url\((https://[^)]+\.(?:ttf|otf))\)""")
                    regex.findAll(css).forEachIndexed { idx, match ->
                        val url = match.groupValues[1]
                        val ext = if (url.lowercase().endsWith(".otf")) "otf" else "ttf"
                        val suffix = if (idx == 0) "" else "_$idx"
                        refs.add("${sanitizeFolderName(family)}$suffix.$ext" to url)
                    }
                }
            } catch (_: Exception) {}
        }

        return refs
    }

    /**
     * Returns a local font file for full-screen/popup preview:
     * 1. Uses an already-downloaded file in GFonts/<Family> if present.
     * 2. Uses a previously cached file from gf_full_preview/<Family> if present.
     * 3. Otherwise downloads only the Regular / 400 / Variable font into gf_full_preview/<Family>.
     */
    suspend fun fetchOrLoadFullPreviewFont(
        context: Context,
        fileManager: FontFileManager,
        family: String
    ): File? = withContext(Dispatchers.IO) {
        val installedFiles = collectFontFilesRecursive(getFamilyDir(fileManager, family))
        if (installedFiles.isNotEmpty()) {
            val bestName = pickBestPreviewName(installedFiles.map { it.name })
            return@withContext installedFiles.firstOrNull { it.name == bestName } ?: installedFiles.first()
        }

        val previewCacheDir = getFullPreviewCacheDir(context, family)
        val cachedFiles = collectFontFilesRecursive(previewCacheDir)
        if (cachedFiles.isNotEmpty()) {
            val bestName = pickBestPreviewName(cachedFiles.map { it.name })
            return@withContext cachedFiles.firstOrNull { it.name == bestName } ?: cachedFiles.first()
        }

        val refs = fetchFamilyFileRefs(family)
        if (refs.isEmpty()) return@withContext null

        val bestRel = pickBestPreviewName(refs.map { it.first }) ?: refs.first().first
        val chosen = refs.firstOrNull { it.first == bestRel } ?: refs.first()
        val cleanRel = chosen.first.replace("..", "").trimStart('/', '\\')
        val outFile = File(previewCacheDir, cleanRel)
        outFile.parentFile?.mkdirs()

        return@withContext if (downloadBinary(chosen.second, outFile)) outFile else null
    }

    private fun hasFontFilesRecursive(dir: File): Boolean {
        if (!dir.exists() || !dir.isDirectory) return false
        val files = dir.listFiles() ?: return false
        for (file in files) {
            if (file.isDirectory) {
                if (hasFontFilesRecursive(file)) return true
            } else {
                val lower = file.name.lowercase()
                if ((lower.endsWith(".ttf") || lower.endsWith(".otf")) && file.length() > 0L) {
                    return true
                }
            }
        }
        return false
    }

    fun getDownloadedFamilies(fileManager: FontFileManager): Set<String> {
        val gFontsDir = getGFontsRootDir(fileManager)
        if (!gFontsDir.exists() || !gFontsDir.isDirectory) return emptySet()
        val result = HashSet<String>()
        gFontsDir.listFiles()?.forEach { child ->
            if (child.isDirectory && hasFontFilesRecursive(child)) {
                result.add(child.name)
            }
        }
        return result
    }

    suspend fun fetchCatalog(forceRefresh: Boolean = false): List<GoogleFontFamily> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cachedCatalog?.let { return@withContext it }
        }

        val rawText = httpGetText(METADATA_URL) ?: return@withContext cachedCatalog ?: emptyList()
        val cleanJson = stripXssiPrefix(rawText)
        val root = JSONObject(cleanJson)
        val list = root.optJSONArray("familyMetadataList") ?: return@withContext emptyList()

        val parsed = ArrayList<GoogleFontFamily>(list.length())
        for (i in 0 until list.length()) {
            val obj = list.optJSONObject(i) ?: continue
            val family = obj.optString("family").trim()
            if (family.isEmpty()) continue
            val category = obj.optString("category", "Sans Serif")
            val fontsObj = obj.optJSONObject("fonts")
            val styleCount = fontsObj?.length() ?: 1
            val axesArray = obj.optJSONArray("axes")
            val isVariable = axesArray != null && axesArray.length() > 0
            val popularity = obj.optInt("popularity", i + 1)

            parsed.add(
                GoogleFontFamily(
                    family = family,
                    category = category,
                    styleCount = styleCount,
                    isVariable = isVariable,
                    popularity = popularity
                )
            )
        }

        parsed.sortBy { it.popularity }
        cachedCatalog = parsed
        return@withContext parsed
    }

    suspend fun downloadFamily(
        context: Context,
        fileManager: FontFileManager,
        family: String,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val gFontsRoot = getGFontsRootDir(fileManager)
        if (!gFontsRoot.exists()) gFontsRoot.mkdirs()

        val targetDir = getFamilyDir(fileManager, family)
        if (!targetDir.exists()) targetDir.mkdirs()

        val previewCacheDir = getFullPreviewCacheDir(context, family)
        val refs = fetchFamilyFileRefs(family)

        if (refs.isEmpty()) return@withContext false

        val total = refs.size
        val completed = AtomicInteger(0)
        val semaphore = Semaphore(4)
        val successCount = AtomicInteger(0)

        coroutineScope {
            refs.map { (relName, fileUrl) ->
                async {
                    semaphore.withPermit {
                        try {
                            val cleanRel = relName.replace("..", "").trimStart('/', '\\')
                            val outFile = File(targetDir, cleanRel)
                            outFile.parentFile?.mkdirs()

                            val cachedPreviewFile = File(previewCacheDir, cleanRel)
                            if (cachedPreviewFile.exists() && cachedPreviewFile.length() > 0L) {
                                // Reuse already-downloaded preview file and move it to the font's folder
                                cachedPreviewFile.copyTo(outFile, overwrite = true)
                                cachedPreviewFile.delete()
                                if (outFile.exists() && outFile.length() > 0L) {
                                    successCount.incrementAndGet()
                                }
                            } else if (downloadBinary(fileUrl, outFile)) {
                                successCount.incrementAndGet()
                            }
                        } catch (_: Exception) {
                        } finally {
                            val done = completed.incrementAndGet()
                            onProgress(done.toFloat() / total.toFloat())
                        }
                    }
                }
            }.awaitAll()
        }

        try {
            previewCacheDir.deleteRecursively()
        } catch (_: Exception) {}

        val ok = successCount.get() > 0 && hasFontFilesRecursive(targetDir)
        if (ok) {
            fileManager.invalidateCache(fileManager.getRootFontsDirectory())
            fileManager.invalidateCache(gFontsRoot)
            fileManager.invalidateCache(targetDir)
        }
        return@withContext ok
    }

    fun getCachedPreviewFontFamily(family: String): FontFamily? {
        return previewFontCache.get(family)
    }

    suspend fun loadPreviewFontFamily(context: Context, family: String): FontFamily? = withContext(Dispatchers.IO) {
        previewFontCache.get(family)?.let { return@withContext it }

        val previewDir = File(context.cacheDir, "gf_previews")
        if (!previewDir.exists()) previewDir.mkdirs()

        val cacheFile = File(previewDir, "${sanitizeFolderName(family).hashCode()}.ttf")
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            return@withContext try {
                val tf = Typeface.createFromFile(cacheFile)
                if (tf != null) {
                    val ff = FontFamily(tf)
                    previewFontCache.put(family, ff)
                    ff
                } else null
            } catch (_: Exception) {
                null
            }
        }

        return@withContext try {
            val encodedFamily = URLEncoder.encode(family, "UTF-8")
            val encodedText = URLEncoder.encode(family, "UTF-8")
            val css = httpGetText(
                "$CSS2_URL$encodedFamily&text=$encodedText",
                userAgent = "Apache-HttpClient/4.5"
            ) ?: return@withContext null

            val match = Regex("""url\((https://[^)]+\.(?:ttf|otf))\)""").find(css) ?: return@withContext null
            val fontUrl = match.groupValues[1]
            if (downloadBinary(fontUrl, cacheFile)) {
                val tf = Typeface.createFromFile(cacheFile)
                if (tf != null) {
                    val ff = FontFamily(tf)
                    previewFontCache.put(family, ff)
                    ff
                } else null
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun stripXssiPrefix(text: String): String {
        val trimmed = text.trimStart()
        return if (trimmed.startsWith(")]}'")) {
            trimmed.substringAfter('\n', trimmed.removePrefix(")]}'"))
        } else {
            trimmed
        }
    }

    private fun httpGetText(urlStr: String, userAgent: String = "xFont-Android/1.0"): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", userAgent)
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun downloadBinary(urlStr: String, destFile: File): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "xFont-Android/1.0")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                destFile.exists() && destFile.length() > 0L
            } else false
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }
}
