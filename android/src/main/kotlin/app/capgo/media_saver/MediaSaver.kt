package app.capgo.media_saver

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.MimeTypeMap
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID

enum class MediaKind(val defaultMimeType: String, val defaultExtension: String) {
    PHOTO("image/jpeg", "jpg"),
    VIDEO("video/mp4", "mp4"),
    GIF("image/gif", "gif"),
}

data class SavedMediaInfo(
    val identifier: String,
    val uri: String,
    val filePath: String,
)

data class MediaAlbumInfo(
    val identifier: String,
    val name: String,
)

class MediaSaver {

    companion object {
        const val PLUGIN_VERSION = "9.0.0"
        private const val PREFS_NAME = "capgo_media_saver_albums"
        private const val PREFS_KEY_ALBUMS = "created_albums"
    }

    fun getPluginVersion(): String {
        return PLUGIN_VERSION
    }

    fun saveMedia(
        context: Context,
        kind: MediaKind,
        rawPath: String,
        albumIdentifier: String?,
        fileName: String?,
    ): SavedMediaInfo {
        val trimmedPath = rawPath.trim()
        require(trimmedPath.isNotEmpty()) { "Media path is required." }

        val source = resolveInputSource(context, trimmedPath, kind)
        val effectiveMime = if (kind == MediaKind.GIF) "image/gif" else source.mimeType
        val effectiveExt = if (kind == MediaKind.GIF) "gif" else source.extension
        val displayName = resolveDisplayName(fileName, source.suggestedName, effectiveExt)

        source.openStream().use { input ->
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveWithScopedStorage(
                    context = context,
                    kind = kind,
                    input = input,
                    displayName = displayName,
                    mimeType = effectiveMime,
                    albumIdentifier = albumIdentifier,
                )
            } else {
                saveLegacy(
                    context = context,
                    kind = kind,
                    input = input,
                    displayName = displayName,
                    mimeType = effectiveMime,
                    albumIdentifier = albumIdentifier,
                )
            }
        }
    }

    fun getAlbums(context: Context): List<MediaAlbumInfo> {
        val albumsById = LinkedHashMap<String, MediaAlbumInfo>()

        // Include albums created via createAlbum() even before they contain media.
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedNames = prefs.getStringSet(PREFS_KEY_ALBUMS, emptySet()).orEmpty()
        for (name in savedNames) {
            val sanitized = sanitizeAlbumSegment(name)
            if (sanitized.isNotEmpty()) {
                val id = "${Environment.DIRECTORY_PICTURES}/$sanitized"
                albumsById[id] = MediaAlbumInfo(identifier = id, name = sanitized)
            }
        }

        queryAlbumsFromCollection(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, albumsById)
        queryAlbumsFromCollection(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, albumsById)

        return albumsById.values.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    fun createAlbum(context: Context, name: String): MediaAlbumInfo {
        val sanitized = sanitizeAlbumSegment(name)
        require(sanitized.isNotEmpty()) { "Album name is required." }

        val identifier = "${Environment.DIRECTORY_PICTURES}/$sanitized"

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = LinkedHashSet(prefs.getStringSet(PREFS_KEY_ALBUMS, emptySet()).orEmpty())
        updated.add(sanitized)
        prefs.edit().putStringSet(PREFS_KEY_ALBUMS, updated).apply()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val albumDir = File(picturesDir, sanitized)
            if (!albumDir.exists()) {
                albumDir.mkdirs()
            }
        }

        return MediaAlbumInfo(identifier = identifier, name = sanitized)
    }

    fun buildRelativePath(kind: MediaKind, albumIdentifier: String?): String {
        val defaultRoot = when (kind) {
            MediaKind.VIDEO -> Environment.DIRECTORY_MOVIES
            MediaKind.PHOTO, MediaKind.GIF -> Environment.DIRECTORY_PICTURES
        }

        val trimmed = albumIdentifier?.trim().orEmpty().trim('/')
        if (trimmed.isEmpty()) {
            return "$defaultRoot/"
        }

        val normalized = trimmed.replace('\\', '/')
        val segments = normalized.split('/').mapNotNull { segment ->
            val clean = sanitizeAlbumSegment(segment)
            clean.ifEmpty { null }
        }
        if (segments.isEmpty()) {
            return "$defaultRoot/"
        }

        val first = segments.first()
        val subPath = when {
            first.equals(Environment.DIRECTORY_DCIM, ignoreCase = true) -> {
                val tail = segments.drop(1)
                if (tail.isEmpty()) Environment.DIRECTORY_DCIM else "${Environment.DIRECTORY_DCIM}/${tail.joinToString("/")}"
            }
            first.equals(Environment.DIRECTORY_PICTURES, ignoreCase = true) ||
                first.equals(Environment.DIRECTORY_MOVIES, ignoreCase = true) -> {
                val tail = segments.drop(1)
                if (tail.isEmpty()) defaultRoot else "$defaultRoot/${tail.joinToString("/")}"
            }
            else -> "$defaultRoot/${segments.joinToString("/")}"
        }

        return "$subPath/"
    }

    fun sanitizeAlbumSegment(raw: String): String {
        return raw.trim()
            .replace("..", "")
            .replace("/", "_")
            .replace("\\", "_")
            .trim('_', '.', ' ')
    }

    fun resolveDisplayName(requestedName: String?, suggestedName: String?, extension: String): String {
        val candidate = requestedName?.trim().takeUnless { it.isNullOrEmpty() }
            ?: suggestedName?.trim().takeUnless { it.isNullOrEmpty() }

        if (candidate != null) {
            val safe = candidate
                .replace("/", "_")
                .replace("\\", "_")
                .replace("..", "_")
            return if (safe.contains('.')) safe else "$safe.$extension"
        }

        return "media-${UUID.randomUUID().toString().lowercase(Locale.ROOT)}.$extension"
    }

    fun parseDataUrl(rawPath: String, fallbackMime: String, fallbackExt: String): DecodedPayload? {
        if (!rawPath.startsWith("data:")) {
            return null
        }
        val commaIndex = rawPath.indexOf(',')
        if (commaIndex == -1) {
            throw IllegalArgumentException("Invalid data URL.")
        }
        val header = rawPath.substring(5, commaIndex)
        val mime = header.substringBefore(';').trim().lowercase(Locale.ROOT).ifEmpty { fallbackMime }
        val base64Part = rawPath.substring(commaIndex + 1).replace("\\s+".toRegex(), "")
        val bytes = decodeBase64Bytes(base64Part)
        val ext = extensionForMimeType(mime) ?: sniffExtension(bytes) ?: fallbackExt
        val resolvedMime = mimeTypeForExtension(ext) ?: mime
        return DecodedPayload(bytes = bytes, mimeType = resolvedMime, extension = ext)
    }

    fun sniffExtension(bytes: ByteArray): String? {
        if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xFF &&
            (bytes[1].toInt() and 0xFF) == 0xD8 &&
            (bytes[2].toInt() and 0xFF) == 0xFF
        ) {
            return "jpg"
        }
        if (bytes.size >= 4 &&
            (bytes[0].toInt() and 0xFF) == 0x89 &&
            bytes[1].toInt() == 0x50 &&
            bytes[2].toInt() == 0x4E &&
            bytes[3].toInt() == 0x47
        ) {
            return "png"
        }
        if (bytes.size >= 4 &&
            bytes[0].toInt() == 0x47 &&
            bytes[1].toInt() == 0x49 &&
            bytes[2].toInt() == 0x46 &&
            bytes[3].toInt() == 0x38
        ) {
            return "gif"
        }
        if (bytes.size >= 12 &&
            bytes[0].toInt() == 0x52 && bytes[1].toInt() == 0x49 &&
            bytes[2].toInt() == 0x46 && bytes[3].toInt() == 0x46 &&
            bytes[8].toInt() == 0x57 && bytes[9].toInt() == 0x45 &&
            bytes[10].toInt() == 0x42 && bytes[11].toInt() == 0x50
        ) {
            return "webp"
        }
        if (bytes.size >= 8 &&
            bytes[4].toInt() == 0x66 && bytes[5].toInt() == 0x74 &&
            bytes[6].toInt() == 0x79 && bytes[7].toInt() == 0x70
        ) {
            return "mp4"
        }
        return null
    }

    data class DecodedPayload(
        val bytes: ByteArray,
        val mimeType: String,
        val extension: String,
    )

    private data class ResolvedInput(
        val mimeType: String,
        val extension: String,
        val suggestedName: String?,
        val openStream: () -> InputStream,
    )

    private fun resolveInputSource(context: Context, rawPath: String, kind: MediaKind): ResolvedInput {
        if (rawPath.startsWith("data:")) {
            val decoded = parseDataUrl(rawPath, kind.defaultMimeType, kind.defaultExtension)
                ?: throw IllegalArgumentException("Invalid data URL.")
            return ResolvedInput(
                mimeType = decoded.mimeType,
                extension = decoded.extension,
                suggestedName = null,
                openStream = { ByteArrayInputStream(decoded.bytes) },
            )
        }

        if (rawPath.startsWith("content://")) {
            val contentUri = Uri.parse(rawPath)
            val resolvedMime = context.contentResolver.getType(contentUri) ?: kind.defaultMimeType
            val ext = extensionForMimeType(resolvedMime) ?: kind.defaultExtension
            return ResolvedInput(
                mimeType = resolvedMime,
                extension = ext,
                suggestedName = null,
                openStream = {
                    context.contentResolver.openInputStream(contentUri)
                        ?: throw IllegalArgumentException("Unable to open content URI: $rawPath")
                },
            )
        }

        if (rawPath.startsWith("file://") || rawPath.startsWith("/")) {
            val filePath = if (rawPath.startsWith("file://")) {
                Uri.parse(rawPath).path ?: rawPath.removePrefix("file://")
            } else {
                rawPath
            }
            val file = File(filePath)
            if (!file.exists() || !file.isFile) {
                throw IllegalArgumentException("Media file not found at path: $filePath")
            }
            val ext = file.extension.lowercase(Locale.ROOT).ifEmpty { kind.defaultExtension }
            val mime = mimeTypeForExtension(ext) ?: kind.defaultMimeType
            return ResolvedInput(
                mimeType = mime,
                extension = ext,
                suggestedName = file.name,
                openStream = { FileInputStream(file) },
            )
        }

        // Plain base64 payload
        val bytes = decodeBase64Bytes(rawPath.replace("\\s+".toRegex(), ""))
        val ext = sniffExtension(bytes) ?: kind.defaultExtension
        val mime = mimeTypeForExtension(ext) ?: kind.defaultMimeType
        return ResolvedInput(
            mimeType = mime,
            extension = ext,
            suggestedName = null,
            openStream = { ByteArrayInputStream(bytes) },
        )
    }

    private fun decodeBase64Bytes(encoded: String): ByteArray {
        val bytes = try {
            Base64.decode(encoded, Base64.DEFAULT)
        } catch (ex: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid base64 media payload.", ex)
        }
        if (bytes.isEmpty()) {
            throw IllegalArgumentException("Decoded base64 media payload is empty.")
        }
        return bytes
    }

    private fun saveWithScopedStorage(
        context: Context,
        kind: MediaKind,
        input: InputStream,
        displayName: String,
        mimeType: String,
        albumIdentifier: String?,
    ): SavedMediaInfo {
        val collectionUri = when (kind) {
            MediaKind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            MediaKind.PHOTO, MediaKind.GIF -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val relativePath = buildRelativePath(kind, albumIdentifier)

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val itemUri = resolver.insert(collectionUri, values)
            ?: throw IllegalStateException("Failed to create MediaStore entry.")

        try {
            resolver.openOutputStream(itemUri)?.use { output ->
                input.copyTo(output)
                output.flush()
            } ?: throw IllegalStateException("Failed to open MediaStore output stream.")

            val publishValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(itemUri, publishValues, null, null)
        } catch (ex: Exception) {
            resolver.delete(itemUri, null, null)
            throw ex
        }

        val uriString = itemUri.toString()
        val id = itemUri.lastPathSegment ?: uriString
        return SavedMediaInfo(identifier = id, uri = uriString, filePath = uriString)
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(
        context: Context,
        kind: MediaKind,
        input: InputStream,
        displayName: String,
        mimeType: String,
        albumIdentifier: String?,
    ): SavedMediaInfo {
        val baseDirType = when (kind) {
            MediaKind.VIDEO -> Environment.DIRECTORY_MOVIES
            MediaKind.PHOTO, MediaKind.GIF -> Environment.DIRECTORY_PICTURES
        }
        val rootDir = Environment.getExternalStoragePublicDirectory(baseDirType)
        val albumSub = albumIdentifier?.trim()?.trim('/')
            ?.removePrefix("${Environment.DIRECTORY_PICTURES}/")
            ?.removePrefix("${Environment.DIRECTORY_MOVIES}/")
            ?.let { sanitizeAlbumSegment(it) }
            .orEmpty()

        val targetDir = if (albumSub.isNotEmpty()) File(rootDir, albumSub) else rootDir
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }

        val outFile = File(targetDir, displayName)
        FileOutputStream(outFile).use { output ->
            input.copyTo(output)
            output.flush()
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(outFile.absolutePath),
            arrayOf(mimeType),
            null,
        )

        val uri = Uri.fromFile(outFile).toString()
        return SavedMediaInfo(
            identifier = outFile.name,
            uri = uri,
            filePath = outFile.absolutePath,
        )
    }

    private fun queryAlbumsFromCollection(
        context: Context,
        collectionUri: Uri,
        albumsById: MutableMap<String, MediaAlbumInfo>,
    ) {
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(
                MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                MediaStore.MediaColumns.RELATIVE_PATH,
            )
        } else {
            arrayOf(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
        }

        try {
            context.contentResolver.query(collectionUri, projection, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val relPathIndex = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val bucketName = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                    val relPath = if (relPathIndex >= 0) cursor.getString(relPathIndex)?.trimEnd('/') else null
                    val name = bucketName?.trim().orEmpty()
                    if (name.isEmpty()) continue

                    val identifier = relPath?.takeIf { it.isNotEmpty() } ?: name
                    if (!albumsById.containsKey(identifier)) {
                        albumsById[identifier] = MediaAlbumInfo(identifier = identifier, name = name)
                    }
                }
            }
        } catch (_: SecurityException) {
            // Host app may not have READ_MEDIA_* permissions; return app-owned/created albums only.
        }
    }

    private fun extensionForMimeType(mimeType: String): String? {
        return when (mimeType.lowercase(Locale.ROOT)) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "image/heic" -> "heic"
            "image/heif" -> "heif"
            "video/mp4" -> "mp4"
            "video/quicktime" -> "mov"
            "video/webm" -> "webm"
            "video/x-matroska" -> "mkv"
            "video/3gpp" -> "3gp"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        }
    }

    private fun mimeTypeForExtension(extension: String): String? {
        return when (extension.lowercase(Locale.ROOT)) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "3gp" -> "video/3gpp"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase(Locale.ROOT))
        }
    }
}
