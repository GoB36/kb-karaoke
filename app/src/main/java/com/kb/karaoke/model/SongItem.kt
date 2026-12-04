package com.kb.karaoke.model

import org.json.JSONObject

/**
 * Represents a karaoke media item from either local storage (SAF/file) or a WebDAV/HTTP NAS.
 */
data class SongItem(
    val id: String,
    val title: String,
    val artist: String,
    val fileName: String,
    val uri: String,
    val sourceType: SourceType,
    val folderPath: String = ""
) {
    enum class SourceType {
        LOCAL,
        WEBDAV
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("artist", artist)
        put("fileName", fileName)
        put("uri", uri)
        put("sourceType", sourceType.name)
        put("folderPath", folderPath)
    }

    companion object {
        val SUPPORTED_EXTENSIONS = setOf(
            "mp4", "mkv", "avi", "mov", "mpg", "mpeg",
            "dat", "vob", "webm", "ts", "flv", "m4v",
            "mp3", "m4a", "wav", "flac", "aac"
        )

        fun isSupportedFile(name: String): Boolean {
            val dot = name.lastIndexOf('.')
            if (dot < 0 || dot == name.length - 1) return false
            return name.substring(dot + 1).lowercase() in SUPPORTED_EXTENSIONS
        }

        fun fromFileName(
            fileName: String,
            uri: String,
            sourceType: SourceType,
            folderPath: String = ""
        ): SongItem {
            val baseName = fileName.substringBeforeLast('.').trim()
            val (title, artist) = parseTitleAndArtist(baseName)
            return SongItem(
                id = "${sourceType.name}:$uri",
                title = title.ifBlank { fileName },
                artist = artist,
                fileName = fileName,
                uri = uri,
                sourceType = sourceType,
                folderPath = folderPath
            )
        }

        private fun parseTitleAndArtist(baseName: String): Pair<String, String> {
            val separators = listOf(" - ", " – ", " — ", "_")
            for (sep in separators) {
                val idx = baseName.indexOf(sep)
                if (idx > 0 && idx + sep.length < baseName.length) {
                    val left = baseName.substring(0, idx).trim()
                    val right = baseName.substring(idx + sep.length).trim()
                    return left to right
                }
            }
            return baseName to ""
        }

        fun fromJson(obj: JSONObject): SongItem? {
            val uri = obj.optString("uri", "")
            val fileName = obj.optString("fileName", "")
            if (uri.isBlank() || fileName.isBlank()) return null
            val typeStr = obj.optString("sourceType", SourceType.LOCAL.name)
            val type = runCatching { SourceType.valueOf(typeStr) }.getOrDefault(SourceType.LOCAL)
            return SongItem(
                id = obj.optString("id", "$type:$uri"),
                title = obj.optString("title", fileName),
                artist = obj.optString("artist", ""),
                fileName = fileName,
                uri = uri,
                sourceType = type,
                folderPath = obj.optString("folderPath", "")
            )
        }
    }
}
