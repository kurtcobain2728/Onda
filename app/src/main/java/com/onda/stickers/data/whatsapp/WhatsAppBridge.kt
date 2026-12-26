package com.onda.stickers.data.whatsapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.onda.stickers.domain.StickerPack
import com.onda.stickers.whatsapp.StickerContentProvider

sealed interface AddPlan {
    data class Launch(val intent: Intent) : AddPlan
    data object AlreadyAdded : AddPlan
    data object MissingWhatsApp : AddPlan
    data object UpdateWhatsAppRequired : AddPlan
}

/**
 * Pure decision rules for choosing the WhatsApp app to send a pack to.
 * Mirrors WhatsApp's official sample flow (consumer vs Business, whitelist,
 * chooser) and adds the minimum version for sticker sounds.
 */
object WhatsAppPolicy {
    const val CONSUMER_PACKAGE = "com.whatsapp"
    const val SMB_PACKAGE = "com.whatsapp.w4b"
    const val MIN_SOUND_VERSION = "2.26.48.10"

    enum class Decision {
        MISSING_WHATSAPP,
        UPDATE_WHATSAPP_REQUIRED,
        ALREADY_ADDED,
        LAUNCH_CONSUMER,
        LAUNCH_SMB,
        LAUNCH_CHOOSER,
    }

    /** Dotted numeric comparison: "2.26.48.10" >= "2.26.48.9", "2.26.48.10.1" >= "2.26.48.10". */
    fun isVersionAtLeast(installed: String?, minimum: String): Boolean {
        val have = versionParts(installed) ?: return false
        val need = versionParts(minimum) ?: return false
        val length = maxOf(have.size, need.size)
        for (index in 0 until length) {
            val a = have.getOrElse(index) { 0 }
            val b = need.getOrElse(index) { 0 }
            if (a != b) return a > b
        }
        return true
    }

    fun decide(
        consumerInstalled: Boolean,
        smbInstalled: Boolean,
        consumerSupportsSound: Boolean,
        smbSupportsSound: Boolean,
        consumerWhitelisted: Boolean,
        smbWhitelisted: Boolean,
        needsSound: Boolean,
    ): Decision {
        if (!consumerInstalled && !smbInstalled) return Decision.MISSING_WHATSAPP
        val consumerUsable = consumerInstalled && (!needsSound || consumerSupportsSound)
        val smbUsable = smbInstalled && (!needsSound || smbSupportsSound)
        if (!consumerUsable && !smbUsable) return Decision.UPDATE_WHATSAPP_REQUIRED

        return when {
            consumerUsable && smbUsable -> when {
                !consumerWhitelisted && !smbWhitelisted -> Decision.LAUNCH_CHOOSER
                !consumerWhitelisted -> Decision.LAUNCH_CONSUMER
                !smbWhitelisted -> Decision.LAUNCH_SMB
                else -> Decision.ALREADY_ADDED
            }

            consumerUsable -> if (consumerWhitelisted) Decision.ALREADY_ADDED else Decision.LAUNCH_CONSUMER
            else -> if (smbWhitelisted) Decision.ALREADY_ADDED else Decision.LAUNCH_SMB
        }
    }

    private fun versionParts(version: String?): List<Int>? {
        if (version.isNullOrBlank()) return null
        val parts = Regex("\\d+").findAll(version).map { it.value.toIntOrNull() ?: 0 }.toList()
        return parts.takeIf { it.isNotEmpty() }
    }
}

/**
 * Kotlin port of the official WhatsApp sample whitelist check: asks the
 * WhatsApp consumer/Business apps whether this pack identifier is already added.
 */
object WhitelistCheck {
    private const val CONTENT_PROVIDER = ".provider.sticker_whitelist_check"
    private const val QUERY_PATH = "is_whitelisted"
    private const val QUERY_RESULT_COLUMN_NAME = "result"
    private const val AUTHORITY_QUERY_PARAM = "authority"
    private const val IDENTIFIER_QUERY_PARAM = "identifier"

    fun isWhitelisted(context: Context, ownAuthority: String, identifier: String): Boolean =
        isWhitelistedIn(context, ownAuthority, identifier, WhatsAppPolicy.CONSUMER_PACKAGE) &&
            isWhitelistedIn(context, ownAuthority, identifier, WhatsAppPolicy.SMB_PACKAGE)

    /** Not-installed apps count as whitelisted so they never block the installed one. */
    fun isWhitelistedIn(
        context: Context,
        ownAuthority: String,
        identifier: String,
        whatsappPackage: String,
    ): Boolean {
        val appContext = context.applicationContext
        if (!isPackageInstalled(appContext, whatsappPackage)) return true
        val providerAuthority = whatsappPackage + CONTENT_PROVIDER
        val providerInfo = runCatching {
            appContext.packageManager.resolveContentProvider(providerAuthority, PackageManager.GET_META_DATA)
        }.getOrNull() ?: return false
        val queryUri = Uri.Builder()
            .scheme("content")
            .authority(providerAuthority)
            .appendPath(QUERY_PATH)
            .appendQueryParameter(AUTHORITY_QUERY_PARAM, ownAuthority)
            .appendQueryParameter(IDENTIFIER_QUERY_PARAM, identifier)
            .build()
        return runCatching {
            appContext.contentResolver.query(queryUri, null, null, null, null)?.use { cursor ->
                cursor.moveToFirst() &&
                    cursor.getInt(cursor.getColumnIndexOrThrow(QUERY_RESULT_COLUMN_NAME)) == 1
            } ?: false
        }.getOrDefault(false)
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean = runCatching {
        context.packageManager.getApplicationInfo(packageName, 0).enabled
    }.getOrDefault(false)
}

class WhatsAppBridge(context: Context) {
    private val appContext = context.applicationContext
    private val ownAuthority: String
        get() = appContext.packageName + StickerContentProvider.AUTHORITY_SUFFIX

    fun plan(pack: StickerPack): AddPlan {
        val needsSound = pack.stickers.any { it.hasSound && !it.soundPath.isNullOrBlank() }
        val consumerInstalled = WhitelistCheck.isPackageInstalled(appContext, WhatsAppPolicy.CONSUMER_PACKAGE)
        val smbInstalled = WhitelistCheck.isPackageInstalled(appContext, WhatsAppPolicy.SMB_PACKAGE)
        val consumerSupportsSound = WhatsAppPolicy.isVersionAtLeast(
            versionName(WhatsAppPolicy.CONSUMER_PACKAGE),
            WhatsAppPolicy.MIN_SOUND_VERSION,
        )
        val smbSupportsSound = WhatsAppPolicy.isVersionAtLeast(
            versionName(WhatsAppPolicy.SMB_PACKAGE),
            WhatsAppPolicy.MIN_SOUND_VERSION,
        )
        val consumerWhitelisted = if (consumerInstalled) {
            WhitelistCheck.isWhitelistedIn(
                appContext,
                ownAuthority,
                pack.id,
                WhatsAppPolicy.CONSUMER_PACKAGE,
            )
        } else {
            true
        }
        val smbWhitelisted = if (smbInstalled) {
            WhitelistCheck.isWhitelistedIn(
                appContext,
                ownAuthority,
                pack.id,
                WhatsAppPolicy.SMB_PACKAGE,
            )
        } else {
            true
        }

        val decision = WhatsAppPolicy.decide(
            consumerInstalled = consumerInstalled,
            smbInstalled = smbInstalled,
            consumerSupportsSound = consumerSupportsSound,
            smbSupportsSound = smbSupportsSound,
            consumerWhitelisted = consumerWhitelisted,
            smbWhitelisted = smbWhitelisted,
            needsSound = needsSound,
        )
        return when (decision) {
            WhatsAppPolicy.Decision.MISSING_WHATSAPP -> AddPlan.MissingWhatsApp
            WhatsAppPolicy.Decision.UPDATE_WHATSAPP_REQUIRED -> AddPlan.UpdateWhatsAppRequired
            WhatsAppPolicy.Decision.ALREADY_ADDED -> AddPlan.AlreadyAdded
            WhatsAppPolicy.Decision.LAUNCH_CONSUMER ->
                AddPlan.Launch(buildIntent(pack, WhatsAppPolicy.CONSUMER_PACKAGE))
            WhatsAppPolicy.Decision.LAUNCH_SMB ->
                AddPlan.Launch(buildIntent(pack, WhatsAppPolicy.SMB_PACKAGE))
            WhatsAppPolicy.Decision.LAUNCH_CHOOSER ->
                AddPlan.Launch(Intent.createChooser(buildIntent(pack, null), null))
        }
    }

    fun buildIntent(pack: StickerPack, packageName: String?): Intent {
        val intent = Intent(ACTION_ENABLE_STICKER_PACK)
            .putExtra(EXTRA_STICKER_PACK_ID, pack.id)
            .putExtra(EXTRA_STICKER_PACK_AUTHORITY, ownAuthority)
            .putExtra(EXTRA_STICKER_PACK_NAME, pack.name)
        if (packageName != null) intent.setPackage(packageName)
        return intent
    }

    private fun versionName(packageName: String): String? = runCatching {
        appContext.packageManager.getPackageInfo(packageName, 0).versionName
    }.getOrNull()

    companion object {
        const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
        const val EXTRA_STICKER_PACK_ID = "sticker_pack_id"
        const val EXTRA_STICKER_PACK_AUTHORITY = "sticker_pack_authority"
        const val EXTRA_STICKER_PACK_NAME = "sticker_pack_name"
        const val EXTRA_VALIDATION_ERROR = "validation_error"
    }
}
