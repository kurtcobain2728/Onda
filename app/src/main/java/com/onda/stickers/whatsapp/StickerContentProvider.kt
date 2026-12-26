package com.onda.stickers.whatsapp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.onda.stickers.OndaApplication
import com.onda.stickers.data.db.OndaRepository
import com.onda.stickers.data.db.TrayIconFactory
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.StickerPack
import com.onda.stickers.domain.canAddToWhatsApp
import java.io.File

/**
 * WhatsApp sticker pack ContentProvider.
 *
 * Column names and URI routes mirror the official WhatsApp sample:
 *  - content://<authority>/metadata
 *  - content://<authority>/metadata/<identifier>
 *  - content://<authority>/stickers/<identifier>
 *  - content://<authority>/stickers_asset/<identifier>/<file>
 *
 * Includes the optional `sticker_sound_file_name` column introduced for
 * WhatsApp sound stickers (.opus in Ogg, or .m4a/AAC).
 */
class StickerContentProvider : ContentProvider() {

    private var authority: String = ""
    private val matcher = UriMatcher(UriMatcher.NO_MATCH)

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        authority = ctx.packageName + AUTHORITY_SUFFIX
        matcher.addURI(authority, METADATA, METADATA_CODE)
        matcher.addURI(authority, "$METADATA/*", METADATA_SINGLE_CODE)
        matcher.addURI(authority, "$STICKERS/*", STICKERS_CODE)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val ctx = context ?: return null
        val repository = (ctx.applicationContext as OndaApplication).container.repository
        val packs = repository.loadPacksBlocking().filter { it.canAddToWhatsApp() }
        return when (matcher.match(uri)) {
            METADATA_CODE -> metadataCursor(ctx, repository, uri, packs)
            METADATA_SINGLE_CODE -> {
                val identifier = uri.lastPathSegment
                metadataCursor(ctx, repository, uri, packs.filter { it.id == identifier })
            }

            STICKERS_CODE -> {
                val identifier = uri.lastPathSegment
                stickersCursor(ctx, uri, packs.firstOrNull { it.id == identifier })
            }

            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val ctx = context ?: return null
        val segments = uri.pathSegments
        if (segments.size != 3 || segments[0] != STICKERS_ASSET) return null
        val identifier = segments[1]
        val fileName = segments[2]
        if (identifier.isEmpty() || fileName.isEmpty() || fileName.contains('/') || fileName.contains("..")) {
            return null
        }

        val repository = (ctx.applicationContext as OndaApplication).container.repository
        val pack = repository.loadPacksBlocking().firstOrNull { it.id == identifier } ?: return null
        val allowed = buildSet {
            add(TrayIconFactory.TRAY_ICON_FILE)
            pack.stickers.forEach { sticker ->
                sticker.artPath?.let { add(File(it).name) }
                sticker.soundPath?.let { add(File(it).name) }
            }
        }
        if (fileName !in allowed) return null

        val packDir = repository.packDir(identifier)
        val file = File(packDir, fileName)
        if (!file.isFile) return null
        val canonicalDir = runCatching { packDir.canonicalPath }.getOrNull() ?: return null
        val canonicalFile = runCatching { file.canonicalPath }.getOrNull() ?: return null
        if (!canonicalFile.startsWith(canonicalDir + File.separator)) return null

        return try {
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            AssetFileDescriptor(descriptor, 0L, AssetFileDescriptor.UNKNOWN_LENGTH)
        } catch (_: Exception) {
            null
        }
    }

    override fun getType(uri: Uri): String? {
        return when (matcher.match(uri)) {
            METADATA_CODE -> "vnd.android.cursor.dir/vnd.$authority.$METADATA"
            METADATA_SINGLE_CODE -> "vnd.android.cursor.item/vnd.$authority.$METADATA"
            STICKERS_CODE -> "vnd.android.cursor.dir/vnd.$authority.$STICKERS"
            else -> {
                val segments = uri.pathSegments
                if (segments.size == 3 && segments[0] == STICKERS_ASSET) {
                    when {
                        segments[2].endsWith(".webp") -> "image/webp"
                        segments[2].endsWith(".png") -> "image/png"
                        segments[2].endsWith(".m4a") -> "audio/mp4"
                        segments[2].endsWith(".opus") -> "audio/ogg"
                        else -> null
                    }
                } else {
                    null
                }
            }
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        throw UnsupportedOperationException("Not supported")
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        throw UnsupportedOperationException("Not supported")
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int {
        throw UnsupportedOperationException("Not supported")
    }

    private fun metadataCursor(
        ctx: android.content.Context,
        repository: OndaRepository,
        uri: Uri,
        packs: List<StickerPack>,
    ): Cursor {
        val cursor = MatrixCursor(
            arrayOf(
                STICKER_PACK_IDENTIFIER_IN_QUERY,
                STICKER_PACK_NAME_IN_QUERY,
                STICKER_PACK_PUBLISHER_IN_QUERY,
                STICKER_PACK_ICON_IN_QUERY,
                ANDROID_APP_DOWNLOAD_LINK_IN_QUERY,
                IOS_APP_DOWNLOAD_LINK_IN_QUERY,
                PUBLISHER_EMAIL,
                PUBLISHER_WEBSITE,
                PRIVACY_POLICY_WEBSITE,
                LICENSE_AGREEMENT_WEBSITE,
                IMAGE_DATA_VERSION,
                AVOID_CACHE,
                ANIMATED_STICKER_PACK,
            ),
        )
        packs.forEach { pack ->
            ensureTrayIcon(ctx, repository, pack)
            cursor.addRow(
                arrayOf<Any?>(
                    pack.id,
                    pack.name,
                    PUBLISHER,
                    TrayIconFactory.TRAY_ICON_FILE,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    pack.imageDataVersion.toString(),
                    0,
                    if (pack.kind == PackKind.ANIMATED) 1 else 0,
                ),
            )
        }
        cursor.setNotificationUri(ctx.contentResolver, uri)
        return cursor
    }

    private fun ensureTrayIcon(
        ctx: android.content.Context,
        repository: OndaRepository,
        pack: StickerPack,
    ) {
        val dir = repository.packDir(pack.id)
        val tray = File(dir, TrayIconFactory.TRAY_ICON_FILE)
        if (tray.isFile) return
        val cover = pack.stickers
            .firstOrNull { !it.artPath.isNullOrBlank() && File(it.artPath).isFile }
            ?.artPath
        TrayIconFactory.generate(dir, cover)
    }

    private fun stickersCursor(
        ctx: android.content.Context,
        uri: Uri,
        pack: StickerPack?,
    ): Cursor {
        val cursor = MatrixCursor(
            arrayOf(
                STICKER_FILE_NAME_IN_QUERY,
                STICKER_FILE_EMOJI_IN_QUERY,
                STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY,
                STICKER_SOUND_FILE_NAME_IN_QUERY,
            ),
        )
        pack?.stickers?.forEach { sticker ->
            val imageFileName = sticker.artPath?.let { File(it).name }
                ?: "${sticker.id}.webp"
            val emojis = sticker.emojis.take(3).ifEmpty { listOf("😀") }.joinToString(",")
            val soundFileName = sticker.soundPath
                ?.takeIf { sticker.hasSound && File(it).isFile }
                ?.let { File(it).name }
            cursor.addRow(
                arrayOf<Any?>(
                    imageFileName,
                    emojis,
                    sticker.accessibilityText ?: "",
                    soundFileName,
                ),
            )
        }
        cursor.setNotificationUri(ctx.contentResolver, uri)
        return cursor
    }

    companion object {
        const val AUTHORITY_SUFFIX = ".stickercontentprovider"
        const val PUBLISHER = "Onda"

        const val METADATA = "metadata"
        const val STICKERS = "stickers"
        const val STICKERS_ASSET = "stickers_asset"

        const val STICKER_PACK_IDENTIFIER_IN_QUERY = "sticker_pack_identifier"
        const val STICKER_PACK_NAME_IN_QUERY = "sticker_pack_name"
        const val STICKER_PACK_PUBLISHER_IN_QUERY = "sticker_pack_publisher"
        const val STICKER_PACK_ICON_IN_QUERY = "sticker_pack_icon"
        const val ANDROID_APP_DOWNLOAD_LINK_IN_QUERY = "android_play_store_link"
        const val IOS_APP_DOWNLOAD_LINK_IN_QUERY = "ios_app_download_link"
        const val PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        const val PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        const val PRIVACY_POLICY_WEBSITE = "sticker_pack_privacy_policy_website"
        const val LICENSE_AGREEMENT_WEBSITE = "sticker_pack_license_agreement_website"
        const val IMAGE_DATA_VERSION = "image_data_version"
        const val AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        const val ANIMATED_STICKER_PACK = "animated_sticker_pack"

        const val STICKER_FILE_NAME_IN_QUERY = "sticker_file_name"
        const val STICKER_FILE_EMOJI_IN_QUERY = "sticker_emoji"
        const val STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY = "sticker_accessibility_text"
        const val STICKER_SOUND_FILE_NAME_IN_QUERY = "sticker_sound_file_name"

        private const val METADATA_CODE = 1
        private const val METADATA_SINGLE_CODE = 2
        private const val STICKERS_CODE = 3
    }
}
