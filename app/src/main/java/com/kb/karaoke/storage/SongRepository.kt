package com.kb.karaoke.storage

import android.content.Context
import com.kb.karaoke.model.NasConfig
import com.kb.karaoke.model.SongItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists the scanned song library and NAS configuration locally using SharedPreferences.
 * No trial, expiration, or remote license lock is ever stored or checked.
 */
class SongRepository(context: Context) {

    private val prefs = context.getSharedPreferences("kb_karaoke_prefs", Context.MODE_PRIVATE)

    fun saveSongs(songs: List<SongItem>) {
        val arr = JSONArray()
        songs.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_SONGS, arr.toString()).apply()
    }

    fun loadSongs(): List<SongItem> {
        val raw = prefs.getString(KEY_SONGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    SongItem.fromJson(arr.optJSONObject(i) ?: continue)?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveNasConfig(config: NasConfig) {
        prefs.edit().putString(KEY_NAS_CONFIG, config.toJson().toString()).apply()
    }

    fun loadNasConfig(): NasConfig {
        val raw = prefs.getString(KEY_NAS_CONFIG, null) ?: return NasConfig()
        return runCatching { NasConfig.fromJson(JSONObject(raw)) }.getOrDefault(NasConfig())
    }

    fun saveLocalTreeUri(uriString: String) {
        prefs.edit().putString(KEY_LOCAL_TREE_URI, uriString).apply()
    }

    fun loadLocalTreeUri(): String? = prefs.getString(KEY_LOCAL_TREE_URI, null)

    companion object {
        private const val KEY_SONGS = "songs_json"
        private const val KEY_NAS_CONFIG = "nas_config_json"
        private const val KEY_LOCAL_TREE_URI = "local_tree_uri"
    }
}
