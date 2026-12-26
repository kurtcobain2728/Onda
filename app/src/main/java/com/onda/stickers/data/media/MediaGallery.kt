package com.onda.stickers.data.media

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import com.onda.stickers.domain.MediaItem
import com.onda.stickers.domain.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Pure helpers shared by the MediaStore gallery and its unit tests. */
object MediaMime {
    const val GIF = "image/gif"

    fun kindFor(mimeType: String?, isVideo: Boolean = false): MediaKind = when {
        isVideo -> MediaKind.VIDEO
        mimeType != null && mimeType.equals(GIF, ignoreCase = true) -> MediaKind.GIF
        else -> MediaKind.PHOTO
    }

    fun isGif(mimeType: String?): Boolean =
        mimeType != null && mimeType.equals(GIF, ignoreCase = true)

    fun defaultLabel(kind: MediaKind): String = when (kind) {
        MediaKind.PHOTO -> "Photo"
        MediaKind.VIDEO -> "Video"
        MediaKind.GIF -> "GIF"
    }

    /** 7_400 ms -> "0:07"; 65_000 ms -> "1:05"; unknown/empty -> null. */
    fun formatDuration(durationMs: Long?): String? {
        if (durationMs == null || durationMs <= 0L) return null
        val totalSeconds = (durationMs + 500L) / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

/** Power-of-two down-sampling for BitmapFactory on Android 8/9. */
object MediaSizing {
    fun sampleSizeFor(width: Int, height: Int, target: Int): Int {
        if (target <= 0 || width <= 0 || height <= 0) return 1
        var sample = 1
        while (width / sample > target * 2 || height / sample > target * 2) {
            sample *= 2
        }
        return sample
    }
}

/** Runtime permissions needed to read each kind of media from MediaStore. */
object GalleryPermissions {
    fun permissionsFor(kind: MediaKind, sdkInt: Int = Build.VERSION.SDK_INT): Array<String> = when {
        sdkInt >= Build.VERSION_CODES.TIRAMISU -> when (kind) {
            MediaKind.PHOTO, MediaKind.GIF -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
            MediaKind.VIDEO -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
        }
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /**
     * Android 14+ lets the user grant partial access ("Select photos and videos"):
     * READ_MEDIA_IMAGES/VIDEO stays denied while READ_MEDIA_VISUAL_USER_SELECTED is
     * granted and MediaStore returns only the selected items.
     */
    fun hasAccess(
        kind: MediaKind,
        sdkInt: Int = Build.VERSION.SDK_INT,
        isGranted: (String) -> Boolean,
    ): Boolean {
        val full = when {
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> when (kind) {
                MediaKind.PHOTO, MediaKind.GIF -> Manifest.permission.READ_MEDIA_IMAGES
                MediaKind.VIDEO -> Manifest.permission.READ_MEDIA_VIDEO
            }
            else -> Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (isGranted(full)) return true
        return sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    }
}

/**
 * Reads the device gallery through MediaStore:
 * - photos and GIFs from the Images collection,
 * - videos from the Videos collection.
 * No files are copied or uploaded; only metadata + content URIs are returned.
 */
class MediaStoreGallery(context: Context) {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    suspend fun load(kind: MediaKind, limit: Int = MAX_ITEMS): List<MediaItem> =
        withContext(Dispatchers.IO) {
            runCatching { query(kind, limit) }.getOrDefault(emptyList())
        }

    private fun query(kind: MediaKind, limit: Int): List<MediaItem> {
        val isVideo = kind == MediaKind.VIDEO
        val collection =
            if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.SIZE)
            if (isVideo) add(MediaStore.MediaColumns.DURATION)
        }.toTypedArray()

        val (selection, args) = when (kind) {
            MediaKind.GIF -> "${MediaStore.MediaColumns.MIME_TYPE} = ?" to arrayOf(MediaMime.GIF)
            MediaKind.PHOTO ->
                "(${MediaStore.MediaColumns.MIME_TYPE} IS NULL OR ${MediaStore.MediaColumns.MIME_TYPE} != ?)" to
                    arrayOf(MediaMime.GIF)
            MediaKind.VIDEO -> "" to null
        }
        val pendingClause =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.MediaColumns.IS_PENDING} = 0"
            } else {
                null
            }
        val fullSelection = listOfNotNull(selection.takeIf { it.isNotEmpty() }, pendingClause)
            .joinToString(" AND ")
            .ifEmpty { null }

        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.MediaColumns.DATE_ADDED} DESC")
            if (fullSelection != null) {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, fullSelection)
            }
            if (args != null) {
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            }
        }

        val items = ArrayList<MediaItem>()
        resolver.query(collection, projection, queryArgs, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val durationCol =
                if (isVideo) cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION) else -1

            while (cursor.moveToNext() && items.size < limit) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id).toString()
                val mimeType = if (cursor.isNull(mimeCol)) null else cursor.getString(mimeCol)
                val displayName = if (cursor.isNull(nameCol)) null else cursor.getString(nameCol)
                val durationMs =
                    if (durationCol >= 0 && !cursor.isNull(durationCol)) cursor.getLong(durationCol) else null
                val dateAdded = if (cursor.isNull(dateCol)) null else cursor.getLong(dateCol)
                val size = if (cursor.isNull(sizeCol)) null else cursor.getLong(sizeCol)

                items += MediaItem(
                    id = uri,
                    kind = MediaMime.kindFor(mimeType, isVideo = isVideo),
                    label = displayName?.takeIf { it.isNotBlank() } ?: MediaMime.defaultLabel(kind),
                    uri = uri,
                    durationMs = durationMs?.takeIf { it > 0L },
                    mimeType = mimeType,
                    dateAddedSeconds = dateAdded,
                    sizeBytes = size,
                )
            }
        }
        return items
    }

    companion object {
        const val MAX_ITEMS = 500
    }
}
