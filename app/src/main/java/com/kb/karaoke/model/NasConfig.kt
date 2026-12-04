package com.kb.karaoke.model

import org.json.JSONObject

/**
 * Connection settings for a WebDAV / HTTP NAS karaoke library.
 */
data class NasConfig(
    val baseUrl: String = "",
    val username: String = "",
    val password: String = "",
    val rootPath: String = ""
) {
    fun isConfigured(): Boolean = baseUrl.isNotBlank()

    fun normalizedScanUrl(): String {
        val base = baseUrl.trim().trimEnd('/')
        val sub = rootPath.trim().trim('/')
        return if (sub.isEmpty()) "$base/" else "$base/$sub/"
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("baseUrl", baseUrl)
        put("username", username)
        put("password", password)
        put("rootPath", rootPath)
    }

    companion object {
        fun fromJson(obj: JSONObject?): NasConfig {
            if (obj == null) return NasConfig()
            return NasConfig(
                baseUrl = obj.optString("baseUrl", ""),
                username = obj.optString("username", ""),
                password = obj.optString("password", ""),
                rootPath = obj.optString("rootPath", "")
            )
        }
    }
}
