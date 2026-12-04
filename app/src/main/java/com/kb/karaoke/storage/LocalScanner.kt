package com.kb.karaoke.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.kb.karaoke.model.SongItem

/**
 * Recursively scans a user-selected directory (internal storage, SD card, or USB OTG)
 * via Android Storage Access Framework (SAF).
 */
object LocalScanner {

    fun scanTree(context: Context, treeUri: Uri): List<SongItem> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        val results = mutableListOf<SongItem>()
        val seenUris = HashSet<String>()
        walkDirectory(root, "", results, seenUris)
        return results.sortedBy { it.title.lowercase() }
    }

    private fun walkDirectory(
        dir: DocumentFile,
        relativePath: String,
        out: MutableList<SongItem>,
        seenUris: HashSet<String>
    ) {
        val children = dir.listFiles()
        for (child in children) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            if (child.isDirectory) {
                val nextPath = if (relativePath.isEmpty()) name else "$relativePath/$name"
                walkDirectory(child, nextPath, out, seenUris)
            } else if (child.isFile && SongItem.isSupportedFile(name)) {
                val uriStr = child.uri.toString()
                if (seenUris.add(uriStr)) {
                    out.add(
                        SongItem.fromFileName(
                            fileName = name,
                            uri = uriStr,
                            sourceType = SongItem.SourceType.LOCAL,
                            folderPath = relativePath
                        )
                    )
                }
            }
        }
    }
}
