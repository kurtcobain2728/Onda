package com.onda.stickers.data.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

object MediaFiles {
    /** Best-effort human name for a content URI (e.g. "mi_audio.mp3"). */
    fun displayName(context: Context, uri: Uri): String? {
        val queried = runCatching {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }
}
