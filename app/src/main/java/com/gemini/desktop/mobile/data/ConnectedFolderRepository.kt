package com.gemini.desktop.mobile.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.gemini.desktop.mobile.model.GeminiAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Indexes only user-granted Storage Access Framework trees.
 * The app never scans shared storage or paths outside these explicit grants.
 */
class ConnectedFolderRepository(context: Context) {
    private val appContext = context.applicationContext
    private val contentResolver = appContext.contentResolver

    suspend fun listFiles(
        treeUris: List<String>,
        maxFiles: Int = MAX_FILES
    ): List<GeminiAttachment> = withContext(Dispatchers.IO) {
        val files = mutableListOf<GeminiAttachment>()
        val seenFiles = mutableSetOf<String>()
        val seenDirectories = mutableSetOf<String>()

        treeUris.forEach { rawUri ->
            if (files.size >= maxFiles) return@forEach
            val root = runCatching {
                DocumentFile.fromTreeUri(appContext, Uri.parse(rawUri))
            }.getOrNull() ?: return@forEach
            walk(root, 0, maxFiles, files, seenFiles, seenDirectories)
        }

        files.sortedBy { it.name.lowercase() }
    }

    private fun walk(
        directory: DocumentFile,
        depth: Int,
        maxFiles: Int,
        files: MutableList<GeminiAttachment>,
        seenFiles: MutableSet<String>,
        seenDirectories: MutableSet<String>
    ) {
        if (depth > MAX_DEPTH || files.size >= maxFiles) return
        if (!seenDirectories.add(directory.uri.toString())) return

        val children = runCatching { directory.listFiles().toList() }
            .getOrDefault(emptyList())
            .sortedBy { it.name.orEmpty().lowercase() }

        for (child in children) {
            if (files.size >= maxFiles) break
            when {
                child.isDirectory -> walk(
                    child,
                    depth + 1,
                    maxFiles,
                    files,
                    seenFiles,
                    seenDirectories
                )
                child.isFile -> {
                    val uri = child.uri
                    val uriText = uri.toString()
                    if (seenFiles.add(uriText)) {
                        files += GeminiAttachment(
                            id = UUID.randomUUID().toString(),
                            name = child.name?.takeIf { it.isNotBlank() } ?: "Arquivo",
                            mimeType = contentResolver.getType(uri) ?: "application/octet-stream",
                            uri = uriText,
                            sizeBytes = child.length().coerceAtLeast(0L)
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val MAX_DEPTH = 4
        const val MAX_FILES = 100
    }
}
