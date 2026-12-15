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
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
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
    val isImage: Boolean = false,
    val relativePath: String = filename
)

data class SkillInstallRequest(
    val url: String? = null,
    val name: String? = null,
    val description: String? = null,
    val rules: String? = null,
    val autoPlug: Boolean = true
)

sealed class ChatSegment {
    data class TextBlock(val text: String) : ChatSegment()
    data class FileBlock(val file: ExtractedFile) : ChatSegment()
    data class SkillInstallBlock(val request: SkillInstallRequest) : ChatSegment()
}

data class ParsedMessage(
    val segments: List<ChatSegment>,
    val files: List<ExtractedFile>
)

data class PickedAttachment(
    val displayName: String,
    val mimeType: String,
    val isImage: Boolean,
    val isBinaryFile: Boolean = false,
    val textContent: String? = null,
    val imageBase64: String? = null,
    val binaryBase64: String? = null,
    val sizeBytes: Long = 0L
)

sealed class AttachmentReadResult {
    data class Success(val attachment: PickedAttachment) : AttachmentReadResult()
    data class Error(val message: String) : AttachmentReadResult()
}

object ChatFileParser {

    private val CODE_FENCE_REGEX = Regex("```([a-zA-Z0-9_./+\\-:]*)[^\\n]*\\n([\\s\\S]*?)```")
    private val DATA_LINK_REGEX = Regex("(!?)\\[([^\\]]{1,120})]\\((data:([^;,\\s)]+)(?:;([^,\\s)]+))?,([^\\s)]+))\\)")

    private val LANG_TO_EXT = mapOf(
        "python" to "py", "py" to "py",
        "kotlin" to "kt", "kt" to "kt",
        "java" to "java",
        "javascript" to "js", "js" to "js",
        "jsx" to "jsx", "tsx" to "tsx",
        "typescript" to "ts", "ts" to "ts",
        "html" to "html", "xml" to "xml",
        "css" to "css", "scss" to "scss",
        "json" to "json",
        "markdown" to "md", "md" to "md",
        "txt" to "txt", "text" to "txt", "plaintext" to "txt",
        "csv" to "csv", "sql" to "sql",
        "bash" to "sh", "sh" to "sh", "shell" to "sh",
        "c" to "c", "cpp" to "cpp", "c++" to "cpp",
        "yaml" to "yml", "yml" to "yml",
        "toml" to "toml",
        "svg" to "svg",
        "gradle" to "gradle"
    )

    fun parse(rawContent: String): ParsedMessage {
        if (rawContent.isBlank()) return ParsedMessage(emptyList(), emptyList())

        data class SpanMatch(
            val start: Int,
            val end: Int,
            val file: ExtractedFile? = null,
            val skillRequest: SkillInstallRequest? = null
        )
        val matches = ArrayList<SpanMatch>()
        var fileCounter = 1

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
                            isImage = isImg,
                            relativePath = inferredName
                        )
                    )
                )
            }
        }

        CODE_FENCE_REGEX.findAll(rawContent).forEach { m ->
            val start = m.range.first
            val end = m.range.last + 1
            if (matches.any { start < it.end && end > it.start }) return@forEach

            val header = m.groupValues[1].trim()
            val body = m.groupValues[2].trimEnd()
            if (body.isBlank()) return@forEach

            if (header.equals("zenroute-skill-install", ignoreCase = true) ||
                header.equals("zenroute-skill", ignoreCase = true)
            ) {
                val parsedReq = parseSkillInstallJson(body)
                if (parsedReq != null) {
                    matches.add(SpanMatch(start = start, end = end, skillRequest = parsedReq))
                    return@forEach
                }
            }

            val (filename, relPath, ext) = resolveCodeBlockPath(header, body, fileCounter++)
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
                        isImage = false,
                        relativePath = relPath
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
            if (sp.skillRequest != null) {
                segments.add(ChatSegment.SkillInstallBlock(sp.skillRequest))
            } else if (sp.file != null) {
                segments.add(ChatSegment.FileBlock(sp.file))
                allFiles.add(sp.file)
            }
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

    private fun parseSkillInstallJson(body: String): SkillInstallRequest? {
        return runCatching {
            val obj = JSONObject(body.trim())
            val url = obj.optString("url", "").trim().takeIf { it.isNotBlank() }
            val name = obj.optString("name", "").trim().takeIf { it.isNotBlank() }
            val desc = obj.optString("description", "").trim().takeIf { it.isNotBlank() }
            val rules = obj.optString("rules", "").trim().takeIf { it.isNotBlank() }
            val autoPlug = obj.optBoolean("plug", true)
            if (url == null && (name == null || rules == null)) null
            else SkillInstallRequest(url = url, name = name, description = desc, rules = rules, autoPlug = autoPlug)
        }.getOrNull()
    }

    private fun decodeDataPayload(payload: String, isBase64: Boolean): ByteArray {
        return try {
            if (isBase64) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                val safe = payload.replace("+", "%2B")
                URLDecoder.decode(safe, "UTF-8").toByteArray(Charsets.UTF_8)
            }
        } catch (_: Exception) {
            payload.toByteArray(Charsets.UTF_8)
        }
    }

    private fun resolveCodeBlockPath(header: String, body: String, idx: Int): Triple<String, String, String> {
        if (header.contains(':')) {
            val langPart = header.substringBefore(':').lowercase()
            val pathPart = header.substringAfter(':').trim()
            val ext = pathPart.substringAfterLast('/', pathPart)
                .substringAfterLast('.', LANG_TO_EXT[langPart] ?: "txt").lowercase()
            val cleanRel = sanitizeRelativePath(pathPart, ext, "file_$idx.$ext")
            val baseName = cleanRel.substringAfterLast('/')
            return Triple(baseName, cleanRel, ext)
        }
        if (header.contains('.') && !header.startsWith(".")) {
            val ext = header.substringAfterLast('/', header).substringAfterLast('.').lowercase()
            val cleanRel = sanitizeRelativePath(header, ext, "file_$idx.$ext")
            val baseName = cleanRel.substringAfterLast('/')
            return Triple(baseName, cleanRel, ext)
        }
        val firstLine = body.lineSequence().firstOrNull()?.trim().orEmpty()
        val hintMatch = Regex(
            "(?:^#|^//|^<!--|^/\\*)\\s*(?:file:\\s*)?([a-zA-Z0-9_./\\-]+\\.[a-zA-Z0-9]{1,8})",
            RegexOption.IGNORE_CASE
        ).find(firstLine)
        val langExt = LANG_TO_EXT[header.lowercase()] ?: "txt"
        if (hintMatch != null) {
            val candidate = hintMatch.groupValues[1]
            val ext = candidate.substringAfterLast('/', candidate).substringAfterLast('.', langExt).lowercase()
            val cleanRel = sanitizeRelativePath(candidate, ext, "code_$idx.$ext")
            val baseName = cleanRel.substringAfterLast('/')
            return Triple(baseName, cleanRel, ext)
        }
        val fallback = "zenroute_file_$idx.$langExt"
        return Triple(fallback, fallback, langExt)
    }

    fun sanitizeRelativePath(raw: String, defaultExt: String, fallback: String): String {
        val normalized = raw.replace('\\', '/').trim().trimStart('/')
        val cleanSegments = normalized.split('/')
            .map { seg -> seg.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").trim('_') }
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .take(8)

        if (cleanSegments.isEmpty()) return fallback
        val last = cleanSegments.last()
        val fixedLast = if (last.contains('.')) last else "$last.$defaultExt"
        return (cleanSegments.dropLast(1) + fixedLast).joinToString("/")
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
        "css", "scss" -> "text/css"
        "js", "jsx", "ts", "tsx" -> "text/javascript"
        "json" -> "application/json"
        "csv" -> "text/csv"
        "xml", "svg" -> "application/xml"
        "zip" -> "application/zip"
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        else -> "text/plain"
    }

    private fun extFromMime(mime: String): String = when {
        mime.contains("png") -> "png"
        mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
        mime.contains("webp") -> "webp"
        mime.contains("gif") -> "gif"
        mime.contains("pdf") -> "pdf"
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

    const val MAX_ATTACHMENT_BYTES: Long = 52L * 1024L * 1024L
    private const val MAX_DECOMPRESSED_BYTES: Long = 20L * 1024L * 1024L
    private const val MAX_BINARY_BASE64_INPUT_BYTES: Long = 16L * 1024L * 1024L

    private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif")
    private val OFFICE_ZIP_EXTENSIONS = setOf("docx", "xlsx", "pptx")
    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "py", "kt", "kts", "java", "js", "jsx", "ts", "tsx",
        "html", "htm", "css", "scss", "xml", "json", "jsonl", "csv", "tsv", "sql",
        "yml", "yaml", "toml", "ini", "cfg", "conf", "properties", "pro", "gradle",
        "sh", "bash", "zsh", "bat", "ps1", "c", "h", "cpp", "hpp", "cc", "cs", "go",
        "rs", "rb", "php", "swift", "dart", "r", "lua", "pl", "tex", "log", "env",
        "gitignore", "dockerfile", "makefile", "svg", "rtf"
    )

    fun collectSessionProjectFiles(messages: List<SavedChatMessage>): List<ExtractedFile> {
        val latestByPath = LinkedHashMap<String, ExtractedFile>()
        messages.forEach { msg ->
            if (msg.role != "assistant" || msg.isLocalNotice || msg.meta == "Error") return@forEach
            if (msg.content.isBlank()) return@forEach
            val parsed = ChatFileParser.parse(msg.content)
            parsed.files.forEach { file ->
                val key = file.relativePath.ifBlank { file.filename }.lowercase()
                latestByPath[key] = file
            }
        }
        return latestByPath.values.toList()
    }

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
                var entryName = file.relativePath.ifBlank { file.filename }.trimStart('/')
                if (!usedNames.add(entryName.lowercase())) {
                    val dir = entryName.substringBeforeLast('/', "")
                    val leaf = entryName.substringAfterLast('/')
                    val base = leaf.substringBeforeLast('.')
                    val ext = leaf.substringAfterLast('.', "txt")
                    val dedupLeaf = "${base}_${index + 1}.$ext"
                    entryName = if (dir.isNotEmpty()) "$dir/$dedupLeaf" else dedupLeaf
                    usedNames.add(entryName.lowercase())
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

    fun readPickedAttachment(context: Context, uri: Uri): PickedAttachment? {
        return when (val res = readPickedAttachmentDetailed(context, uri)) {
            is AttachmentReadResult.Success -> res.attachment
            is AttachmentReadResult.Error -> null
        }
    }

    fun readPickedAttachmentDetailed(context: Context, uri: Uri): AttachmentReadResult {
        return try {
            val resolver = context.contentResolver
            var mime = resolver.getType(uri) ?: "application/octet-stream"
            var displayName = "attachment"
            var reportedSize = -1L

            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) reportedSize = c.getLong(sizeIdx)
                }
            }

            if (reportedSize > MAX_ATTACHMENT_BYTES) {
                return AttachmentReadResult.Error(
                    "File is ${formatBytes(reportedSize)} — max supported attachment size is 50 MB."
                )
            }

            val ext = displayName.substringAfterLast('.', "").lowercase()
            if (mime == "application/octet-stream" && ext.isNotBlank()) {
                mime = ChatFileParser.mimeFromExt(ext)
            }

            val rawBytes = resolver.openInputStream(uri)?.use { stream ->
                readStreamUpToLimit(stream, MAX_ATTACHMENT_BYTES)
            } ?: return AttachmentReadResult.Error("Could not open selected file.")

            val sizeLong = rawBytes.size.toLong()

            val isImage = mime.startsWith("image/") || ext in IMAGE_EXTENSIONS
            if (isImage) {
                val (finalBytes, finalMime) = prepareImageBytes(rawBytes, mime, ext)
                val b64 = Base64.encodeToString(finalBytes, Base64.NO_WRAP)
                return AttachmentReadResult.Success(
                    PickedAttachment(
                        displayName = displayName,
                        mimeType = finalMime,
                        isImage = true,
                        isBinaryFile = false,
                        imageBase64 = b64,
                        sizeBytes = sizeLong
                    )
                )
            }

            if (ext in OFFICE_ZIP_EXTENSIONS) {
                val extracted = extractOfficeText(rawBytes, displayName, ext)
                if (extracted.isNotBlank()) {
                    return AttachmentReadResult.Success(
                        PickedAttachment(
                            displayName = displayName,
                            mimeType = mime,
                            isImage = false,
                            isBinaryFile = false,
                            textContent = extracted,
                            sizeBytes = sizeLong
                        )
                    )
                }
            }

            if (mime == "application/zip" || ext == "zip") {
                val sb = StringBuilder()
                sb.append("[Attached ZIP archive: $displayName (${formatBytes(sizeLong)})]\n")
                var extractedBytes = 0L
                ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val remaining = (MAX_DECOMPRESSED_BYTES - extractedBytes).coerceAtLeast(0L)
                            if (remaining == 0L) {
                                sb.append("\n[Additional ZIP entries omitted after ${formatBytes(MAX_DECOMPRESSED_BYTES)} extracted text limit]\n")
                                break
                            }
                            val entryBytes = readStreamUpToLimit(zis, remaining)
                            extractedBytes += entryBytes.size
                            val entryExt = entry.name.substringAfterLast('.', "").lowercase()
                            if (entryExt in TEXT_EXTENSIONS || isLikelyUtf8Text(entryBytes)) {
                                sb.append("\n================================================\n")
                                sb.append("FILE: ${entry.name}\n")
                                sb.append("================================================\n")
                                sb.append(String(entryBytes, Charsets.UTF_8))
                                sb.append("\n")
                            } else {
                                sb.append("\n[Binary file inside ZIP: ${entry.name} (${formatBytes(entryBytes.size)})]\n")
                            }
                        }
                        entry = zis.nextEntry
                    }
                }
                return AttachmentReadResult.Success(
                    PickedAttachment(
                        displayName = displayName,
                        mimeType = "application/zip",
                        isImage = false,
                        isBinaryFile = false,
                        textContent = sb.toString(),
                        sizeBytes = sizeLong
                    )
                )
            }

            val isTextFile = mime.startsWith("text/") ||
                mime == "application/json" ||
                mime == "application/xml" ||
                mime == "application/javascript" ||
                ext in TEXT_EXTENSIONS ||
                isLikelyUtf8Text(rawBytes)

            if (isTextFile) {
                if (sizeLong > MAX_DECOMPRESSED_BYTES) {
                    return AttachmentReadResult.Error(
                        "Text file is ${formatBytes(sizeLong)} — max safe text attachment is ${formatBytes(MAX_DECOMPRESSED_BYTES)}."
                    )
                }
                val fullText = String(rawBytes, Charsets.UTF_8)
                val fenceLang = if (ext.isNotBlank() && ext.length <= 10) ext else ""
                val wrapped = "[Attached file: $displayName (${formatBytes(sizeLong)}, ${fullText.length} chars — COMPLETE FILE)]\n```$fenceLang\n$fullText\n```"
                return AttachmentReadResult.Success(
                    PickedAttachment(
                        displayName = displayName,
                        mimeType = if (mime == "application/octet-stream") "text/plain" else mime,
                        isImage = false,
                        isBinaryFile = false,
                        textContent = wrapped,
                        sizeBytes = sizeLong
                    )
                )
            }

            if (sizeLong > MAX_BINARY_BASE64_INPUT_BYTES) {
                return AttachmentReadResult.Error(
                    "Binary file is ${formatBytes(sizeLong)} — max safe Base64 upload on mobile is ${formatBytes(MAX_BINARY_BASE64_INPUT_BYTES)}."
                )
            }
            val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
            AttachmentReadResult.Success(
                PickedAttachment(
                    displayName = displayName,
                    mimeType = mime,
                    isImage = false,
                    isBinaryFile = true,
                    binaryBase64 = b64,
                    sizeBytes = sizeLong
                )
            )
        } catch (oom: OutOfMemoryError) {
            AttachmentReadResult.Error("Not enough free RAM on device to load this file.")
        } catch (e: Exception) {
            AttachmentReadResult.Error(e.message ?: "Could not read selected file.")
        }
    }

    private fun readStreamUpToLimit(stream: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("File exceeds the ${formatBytes(maxBytes)} processing limit.")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun prepareImageBytes(rawBytes: ByteArray, mime: String, ext: String): Pair<ByteArray, String> {
        val normalizedMime = when {
            mime == "image/png" || ext == "png" -> "image/png"
            mime == "image/webp" || ext == "webp" -> "image/webp"
            mime == "image/gif" || ext == "gif" -> "image/gif"
            else -> "image/jpeg"
        }
        if (rawBytes.size <= 6 * 1024 * 1024 && normalizedMime in setOf("image/png", "image/jpeg", "image/webp", "image/gif")) {
            return rawBytes to normalizedMime
        }

        val maxDim = 2048
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)

        var sampleSize = 1
        val srcMax = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        while (srcMax > 0 && (srcMax / (sampleSize * 2)) >= maxDim) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return rawBytes to normalizedMime

        val targetBmp = if (decoded.width > maxDim || decoded.height > maxDim) {
            val ratio = maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * ratio).toInt().coerceAtLeast(1),
                (decoded.height * ratio).toInt().coerceAtLeast(1),
                true
            )
            if (scaled !== decoded) decoded.recycle()
            scaled
        } else {
            decoded
        }

        return try {
            val out = ByteArrayOutputStream()
            val usePng = normalizedMime == "image/png" && targetBmp.width * targetBmp.height <= 2_500_000
            if (usePng) {
                targetBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray() to "image/png"
            } else {
                targetBmp.compress(Bitmap.CompressFormat.JPEG, 86, out)
                out.toByteArray() to "image/jpeg"
            }
        } finally {
            targetBmp.recycle()
        }
    }

    private fun extractOfficeText(rawBytes: ByteArray, displayName: String, ext: String): String {
        return runCatching {
            val sb = StringBuilder()
            sb.append("[Attached document: $displayName (${formatBytes(rawBytes.size)})]\n")
            var totalDecompressed = 0L
            ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val n = entry.name.lowercase()
                    val relevant = when (ext) {
                        "docx" -> n == "word/document.xml" || n.startsWith("word/header") || n.startsWith("word/footer")
                        "xlsx" -> n == "xl/sharedstrings.xml" || n.startsWith("xl/worksheets/sheet")
                        "pptx" -> n.startsWith("ppt/slides/slide") && n.endsWith(".xml")
                        else -> false
                    }
                    if (relevant) {
                        val remaining = (MAX_DECOMPRESSED_BYTES - totalDecompressed).coerceAtLeast(0L)
                        if (remaining == 0L) break
                        val xmlBytes = readStreamUpToLimit(zis, remaining)
                        totalDecompressed += xmlBytes.size
                        val xml = String(xmlBytes, Charsets.UTF_8)
                        val plain = xml
                            .replace(Regex("</(w:p|a:p|row|si|t)>"), "\n")
                            .replace(Regex("<[^>]+>"), " ")
                            .replace("&amp;", "&")
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace("&quot;", "\"")
                            .replace(Regex("[ \\t]+"), " ")
                            .replace(Regex("\\n{3,}"), "\n\n")
                            .trim()
                        if (plain.isNotEmpty()) {
                            sb.append("\n--- ${entry.name} ---\n").append(plain).append("\n")
                        }
                    }
                    entry = zis.nextEntry
                }
            }
            sb.toString().trim()
        }.getOrDefault("")
    }

    private fun isLikelyUtf8Text(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val sampleLen = minOf(bytes.size, 8192)
        var nonText = 0
        for (i in 0 until sampleLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false
            if (b < 0x09 || (b in 0x0E..0x1F && b != 0x1B)) nonText++
        }
        return (nonText.toFloat() / sampleLen.toFloat()) < 0.05f
    }

    fun formatBytes(bytes: Int): String = formatBytes(bytes.toLong())

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
