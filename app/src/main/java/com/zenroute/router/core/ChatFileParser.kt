package com.zenroute.router.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLDecoder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ExtractedFile(
    val filename: String,
    val extension: String,
    val mimeType: String,
    val bytes: ByteArray,
    val textPreview: String?,
    val isImage: Boolean = false
)

sealed class ChatSegment {
    data class TextBlock(val text: String) : ChatSegment()
    data class FileBlock(val file: ExtractedFile) : ChatSegment()
}

data class ParsedMessage(
    val segments: List<ChatSegment>,
    val files: List<ExtractedFile>
)

data class PickedAttachment(
    val displayName: String,
    val mimeType: String,
    val isImage: Boolean,
    val textContent: String? = null,
    val imageBase64: String? = null,
    val sizeBytes: Int = 0
)

object ChatFileParser {

    // Matches fenced code blocks like ```python:basic_classes.py\n...\n``` or ```python\n...\n```
    private val CODE_FENCE_REGEX = Regex("```([a-zA-Z0-9_./+\\-:]*)\\s*\\n([\\s\\S]*?)```")

    // Matches Markdown data: links like [Download foo.txt](data:text/plain;charset=utf-8,...) or images ![img](data:image/png;base64,...)
    private val DATA_LINK_REGEX = Regex("(!?)\\[([^\\]]{1,120})]\\((data:([^;,\\s)]+)(?:;([^,\\s)]+))?,([^\\s)]+))\\)")

    private val LANG_TO_EXT = mapOf(
        "python" to "py", "py" to "py",
        "kotlin" to "kt", "kt" to "kt",
        "java" to "java",
        "javascript" to "js", "js" to "js",
        "typescript" to "ts", "ts" to "ts",
        "html" to "html", "xml" to "xml",
        "css" to "css", "json" to "json",
        "markdown" to "md", "md" to "md",
        "txt" to "txt", "text" to "txt", "plaintext" to "txt",
        "csv" to "csv", "sql" to "sql",
        "bash" to "sh", "sh" to "sh", "shell" to "sh",
        "c" to "c", "cpp" to "cpp", "c++" to "cpp",
        "yaml" to "yml", "yml" to "yml",
        "gradle" to "gradle"
    )

    fun parse(rawContent: String): ParsedMessage {
        if (rawContent.isBlank()) return ParsedMessage(emptyList(), emptyList())

        data class SpanMatch(val start: Int, val end: Int, val file: ExtractedFile)
        val matches = ArrayList<SpanMatch>()
        var fileCounter = 1

        // 1. Extract data: URL links & inline Base64 images (cleans ugly %20%63... dumps!)
        DATA_LINK_REGEX.findAll(rawContent).forEach { m ->
            val isBang = m.groupValues[1] == "!"
            val label = m.groupValues[2].trim()
            val mime = m.groupValues[4].trim().lowercase().ifBlank { "text/plain" }
            val meta = m.groupValues[5].trim().lowercase()
            val payload = m.groupValues[6]

            val bytes = decodeDataPayload(payload, meta.contains("base64"))
            if (bytes.isNotEmpty()) {
                val isImg = isBang || mime.startsWith("image/")
                val ext = extFromMime(mime)
                val inferredName = sanitizeFilename(
                    label.removePrefix("Download ").removePrefix("download ").trim(),
                    defaultExt = ext,
                    fallback = "file_${fileCounter++}.$ext"
                )
                val preview = if (isImg) null else String(bytes, Charsets.UTF_8)
                matches.add(
                    SpanMatch(
                        start = m.range.first,
                        end = m.range.last + 1,
                        file = ExtractedFile(
                            filename = inferredName,
                            extension = inferredName.substringAfterLast('.', ext),
                            mimeType = mime,
                            bytes = bytes,
                            textPreview = preview,
                            isImage = isImg
                        )
                    )
                )
            }
        }

        // 2. Extract fenced code blocks (only when not overlapping a data: match)
        CODE_FENCE_REGEX.findAll(rawContent).forEach { m ->
            val start = m.range.first
            val end = m.range.last + 1
            if (matches.any { start < it.end && end > it.start }) return@forEach

            val header = m.groupValues[1].trim()
            val body = m.groupValues[2].trimEnd()
            if (body.isBlank()) return@forEach

            val (filename, ext) = resolveCodeBlockFilename(header, body, fileCounter++)
            val mime = mimeFromExt(ext)
            matches.add(
                SpanMatch(
                    start = start,
                    end = end,
                    file = ExtractedFile(
                        filename = filename,
                        extension = ext,
                        mimeType = mime,
                        bytes = body.toByteArray(Charsets.UTF_8),
                        textPreview = body,
                        isImage = false
                    )
                )
            )
        }

        matches.sortBy { it.start }

        val segments = ArrayList<ChatSegment>()
        val allFiles = ArrayList<ExtractedFile>()
        var cursor = 0
        for (sp in matches) {
            if (sp.start > cursor) {
                val txt = rawContent.substring(cursor, sp.start).trim()
                if (txt.isNotEmpty()) segments.add(ChatSegment.TextBlock(txt))
            }
            segments.add(ChatSegment.FileBlock(sp.file))
            allFiles.add(sp.file)
            cursor = sp.end
        }
        if (cursor < rawContent.length) {
            val tail = rawContent.substring(cursor).trim()
            if (tail.isNotEmpty()) segments.add(ChatSegment.TextBlock(tail))
        }
        if (segments.isEmpty()) {
            segments.add(ChatSegment.TextBlock(rawContent))
        }
        return ParsedMessage(segments, allFiles)
    }

    private fun decodeDataPayload(payload: String, isBase64: Boolean): ByteArray {
        return try {
            if (isBase64) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                // Replace literal + safely so URLDecoder doesn't corrupt code like a+b
                val safe = payload.replace("+", "%2B")
                URLDecoder.decode(safe, "UTF-8").toByteArray(Charsets.UTF_8)
            }
        } catch (_: Exception) {
            payload.toByteArray(Charsets.UTF_8)
        }
    }

    private fun resolveCodeBlockFilename(header: String, body: String, idx: Int): Pair<String, String> {
        // Format: python:my_script.py or my_script.py
        if (header.contains(':')) {
            val langPart = header.substringBefore(':').lowercase()
            val namePart = header.substringAfter(':').trim()
            val ext = namePart.substringAfterLast('.', LANG_TO_EXT[langPart] ?: "txt").lowercase()
            val clean = sanitizeFilename(namePart, ext, "file_$idx.$ext")
            return clean to ext
        }
        if (header.contains('.') && !header.startsWith(".")) {
            val ext = header.substringAfterLast('.').lowercase()
            val clean = sanitizeFilename(header, ext, "file_$idx.$ext")
            return clean to ext
        }
        // Check first comment line for a filename hint like `# basic_python_classes.py`
        val firstLine = body.lineSequence().firstOrNull()?.trim().orEmpty()
        val hintMatch = Regex("(?:^#|^//|^<!--)\\s*([a-zA-Z0-9_\\-]+\\.[a-zA-Z0-9]{1,6})").find(firstLine)
        val langExt = LANG_TO_EXT[header.lowercase()] ?: "txt"
        if (hintMatch != null) {
            val candidate = hintMatch.groupValues[1]
            val ext = candidate.substringAfterLast('.', langExt).lowercase()
            return sanitizeFilename(candidate, ext, "code_$idx.$ext") to ext
        }
        return "zenroute_file_$idx.$langExt" to langExt
    }

    fun sanitizeFilename(raw: String, defaultExt: String, fallback: String): String {
        val stripped = raw.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._\\-]"), "_").trim('_')
        if (stripped.isBlank()) return fallback
        return if (stripped.contains('.')) stripped else "$stripped.$defaultExt"
    }

    fun mimeFromExt(ext: String): String = when (ext.lowercase()) {
        "py" -> "text/x-python"
        "md" -> "text/markdown"
        "html", "htm" -> "text/html"
        "json" -> "application/json"
        "csv" -> "text/csv"
        "xml" -> "application/xml"
        "zip" -> "application/zip"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        else -> "text/plain"
    }

    private fun extFromMime(mime: String): String = when {
        mime.contains("png") -> "png"
        mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
        mime.contains("webp") -> "webp"
        mime.contains("zip") -> "zip"
        mime.contains("markdown") -> "md"
        mime.contains("json") -> "json"
        mime.contains("html") -> "html"
        mime.contains("csv") -> "csv"
        mime.contains("python") -> "py"
        else -> "txt"
    }
}

object FileExportHelper {

    /**
     * Saves bytes directly into public Downloads/ZenRoute/ using MediaStore on Android 10+
     * (no storage permission prompt needed!).
     */
    fun saveToDownloads(
        context: Context,
        filename: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<String> = runCatching {
        val safeName = ChatFileParser.sanitizeFilename(filename, "txt", "zenroute_export.txt")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ZenRoute")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create Downloads entry")
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Could not open Downloads stream")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Downloads/ZenRoute/$safeName"
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                "ZenRoute"
            )
            dir.mkdirs()
            val outFile = File(dir, safeName)
            outFile.writeBytes(bytes)
            outFile.absolutePath
        }
    }

    fun bundleAsZip(files: List<ExtractedFile>): ByteArray {
        val baos = ByteArrayOutputStream()
        val usedNames = HashSet<String>()
        ZipOutputStream(baos).use { zos ->
            files.forEachIndexed { index, file ->
                var entryName = file.filename
                if (!usedNames.add(entryName)) {
                    val base = entryName.substringBeforeLast('.')
                    val ext = entryName.substringAfterLast('.', "txt")
                    entryName = "${base}_${index + 1}.$ext"
                    usedNames.add(entryName)
                }
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(file.bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    fun shareFile(context: Context, filename: String, mimeType: String, bytes: ByteArray) {
        runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = ChatFileParser.sanitizeFilename(filename, "txt", "zenroute_share.txt")
            val file = File(dir, safeName)
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share $safeName"))
        }
    }

    /**
     * Reads a user-picked file (.txt, .md, .py, .java, .kt, .json, .csv, .zip, or image) to attach to chat.
     */
    fun readPickedAttachment(context: Context, uri: Uri): PickedAttachment? {
        return runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: "application/octet-stream"
            var displayName = "attachment"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = c.getString(idx) ?: displayName
                }
            }

            val lowerName = displayName.lowercase()
            val isImage = mime.startsWith("image/") ||
                lowerName.endsWith(".png") || lowerName.endsWith(".jpg") ||
                lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp")

            if (isImage) {
                val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
                // Downscale huge photos to max 1024px JPEG so free APIs accept them fast
                val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                val encodedBytes = if (bmp != null) {
                    val maxDim = 1024
                    val scaled = if (bmp.width > maxDim || bmp.height > maxDim) {
                        val ratio = maxDim.toFloat() / maxOf(bmp.width, bmp.height).toFloat()
                        Bitmap.createScaledBitmap(
                            bmp,
                            (bmp.width * ratio).toInt().coerceAtLeast(1),
                            (bmp.height * ratio).toInt().coerceAtLeast(1),
                            true
                        )
                    } else bmp
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    out.toByteArray()
                } else rawBytes
                val b64 = Base64.encodeToString(encodedBytes, Base64.NO_WRAP)
                return PickedAttachment(
                    displayName = displayName,
                    mimeType = "image/jpeg",
                    isImage = true,
                    imageBase64 = b64,
                    sizeBytes = encodedBytes.size
                )
            }

            if (mime == "application/zip" || lowerName.endsWith(".zip")) {
                val sb = StringBuilder()
                sb.append("[Attached ZIP archive: $displayName]\n")
                var totalChars = 0
                resolver.openInputStream(uri)?.use { stream ->
                    ZipInputStream(stream).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null && totalChars < 24_000) {
                            if (!entry.isDirectory) {
                                val text = zis.readBytes().toString(Charsets.UTF_8)
                                val slice = text.take((24_000 - totalChars).coerceAtLeast(0))
                                sb.append("\n--- ${entry.name} ---\n").append(slice).append("\n")
                                totalChars += slice.length
                            }
                            entry = zis.nextEntry
                        }
                    }
                }
                val content = sb.toString()
                return PickedAttachment(
                    displayName = displayName,
                    mimeType = "application/zip",
                    isImage = false,
                    textContent = content,
                    sizeBytes = content.length
                )
            }

            // Plain text / code / markdown / json / csv / xml
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val text = String(bytes, Charsets.UTF_8).take(28_000)
            PickedAttachment(
                displayName = displayName,
                mimeType = mime,
                isImage = false,
                textContent = "[Attached file: $displayName]\n```\n$text\n```",
                sizeBytes = bytes.size
            )
        }.getOrNull()
    }

    fun formatBytes(bytes: Int): String = formatBytes(bytes.toLong())

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
