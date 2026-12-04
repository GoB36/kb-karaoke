package com.kb.karaoke.network

import android.util.Xml
import com.kb.karaoke.model.NasConfig
import com.kb.karaoke.model.SongItem
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit

/**
 * Scans WebDAV directories (read-only PROPFIND) to build a karaoke song list from a NAS.
 */
class WebDavClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun scanLibrary(config: NasConfig, maxFolders: Int = 500): List<SongItem> {
        val startUrl = config.normalizedScanUrl()
        val startUri = URI(startUrl)
        val origin = "${startUri.scheme}://${startUri.authority}"
        val authHeader = if (config.username.isNotBlank() || config.password.isNotBlank()) {
            Credentials.basic(config.username, config.password)
        } else {
            null
        }

        val queue = ArrayDeque<String>()
        val visitedDirs = HashSet<String>()
        val seenFiles = HashSet<String>()
        val songs = mutableListOf<SongItem>()

        queue.add(startUrl)
        visitedDirs.add(normalizePathKey(startUri.rawPath))

        var scannedFolders = 0
        while (queue.isNotEmpty() && scannedFolders < maxFolders) {
            val currentUrl = queue.removeFirst()
            scannedFolders++
            val entries = propfindDepthOne(currentUrl, authHeader)
            val currentPathKey = normalizePathKey(URI(currentUrl).rawPath)

            for (entry in entries) {
                val resolvedUrl = resolveHref(origin, currentUrl, entry.href)
                val entryUri = runCatching { URI(resolvedUrl) }.getOrNull() ?: continue
                val entryPathKey = normalizePathKey(entryUri.rawPath)
                if (entryPathKey == currentPathKey) continue

                val decodedName = decodeSegment(
                    entryUri.rawPath.trimEnd('/').substringAfterLast('/')
                )
                if (decodedName.isBlank() || decodedName.startsWith(".")) continue

                if (entry.isCollection) {
                    val dirUrl = if (resolvedUrl.endsWith("/")) resolvedUrl else "$resolvedUrl/"
                    if (visitedDirs.add(entryPathKey)) {
                        queue.addLast(dirUrl)
                    }
                } else if (SongItem.isSupportedFile(decodedName)) {
                    if (seenFiles.add(resolvedUrl)) {
                        val folder = decodePath(
                            entryUri.rawPath.substringBeforeLast('/', "")
                        )
                        songs.add(
                            SongItem.fromFileName(
                                fileName = decodedName,
                                uri = resolvedUrl,
                                sourceType = SongItem.SourceType.WEBDAV,
                                folderPath = folder
                            )
                        )
                    }
                }
            }
        }

        return songs.sortedBy { it.title.lowercase() }
    }

    private data class DavEntry(val href: String, val isCollection: Boolean)

    private fun propfindDepthOne(url: String, authHeader: String?): List<DavEntry> {
        val body = PROPFIND_BODY.toRequestBody("application/xml; charset=utf-8".toMediaType())
        val reqBuilder = Request.Builder()
            .url(url)
            .method("PROPFIND", body)
            .header("Depth", "1")
        if (authHeader != null) {
            reqBuilder.header("Authorization", authHeader)
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 207) {
                throw IllegalStateException("WebDAV PROPFIND failed: HTTP ${resp.code}")
            }
            val xml = resp.body?.string().orEmpty()
            return parsePropfindXml(xml)
        }
    }

    private fun parsePropfindXml(xml: String): List<DavEntry> {
        if (xml.isBlank()) return emptyList()
        val entries = mutableListOf<DavEntry>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(StringReader(xml))

        var inResponse = false
        var currentHref = ""
        var isCollection = false
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name?.lowercase().orEmpty()
                    when (name) {
                        "response" -> {
                            inResponse = true
                            currentHref = ""
                            isCollection = false
                        }
                        "href" -> if (inResponse) {
                            currentHref = parser.nextText().trim()
                        }
                        "collection" -> if (inResponse) {
                            isCollection = true
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name?.equals("response", ignoreCase = true) == true && inResponse) {
                        if (currentHref.isNotBlank()) {
                            entries.add(DavEntry(currentHref, isCollection))
                        }
                        inResponse = false
                    }
                }
            }
            event = parser.next()
        }
        return entries
    }

    private fun resolveHref(origin: String, baseUrl: String, href: String): String {
        return when {
            href.startsWith("http://", ignoreCase = true) ||
                href.startsWith("https://", ignoreCase = true) -> href
            href.startsWith("/") -> "$origin$href"
            else -> runCatching { URI(baseUrl).resolve(href).toString() }.getOrDefault("$origin/$href")
        }
    }

    private fun normalizePathKey(rawPath: String?): String =
        (rawPath ?: "/").trimEnd('/').ifEmpty { "/" }

    private fun decodeSegment(segment: String): String =
        runCatching { URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)

    private fun decodePath(path: String): String =
        runCatching { URLDecoder.decode(path, "UTF-8") }.getOrDefault(path)

    companion object {
        private const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<D:propfind xmlns:D="DAV:">
  <D:prop>
    <D:resourcetype/>
    <D:getcontentlength/>
  </D:prop>
</D:propfind>"""
    }
}
