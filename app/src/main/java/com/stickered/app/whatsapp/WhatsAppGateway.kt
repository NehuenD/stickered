package com.stickered.app.whatsapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.stickered.app.data.StickerPack

data class WhatsAppTarget(val packageName: String, val label: String)

/**
 * The WhatsApp handoff: an explicit Intent plus the ContentProvider authority.
 *
 * WhatsApp's AddThirdPartyStickerPackActivity refuses intents that do not come from
 * startActivityForResult() (it checks getCallingActivity() != null), so this class only
 * builds the Intent; the ActivityResult launcher in the UI performs the actual start.
 */
object WhatsAppGateway {

    const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
    const val EXTRA_PACK_ID = "sticker_pack_id"
    const val EXTRA_PACK_AUTHORITY = "sticker_pack_authority"
    const val EXTRA_PACK_NAME = "sticker_pack_name"

    const val RESULT_ADD_SUCCESSFUL = "add_successful"
    const val RESULT_ALREADY_ADDED = "already_added"
    const val RESULT_VALIDATION_ERROR = "validation_error"

    private const val WHATSAPP = "com.whatsapp"
    private const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"

    fun authority(context: Context): String = "${context.packageName}.stickercontentprovider"

    fun installedTargets(context: Context): List<WhatsAppTarget> = buildList {
        if (isInstalled(context, WHATSAPP)) add(WhatsAppTarget(WHATSAPP, "WhatsApp"))
        if (isInstalled(context, WHATSAPP_BUSINESS)) add(WhatsAppTarget(WHATSAPP_BUSINESS, "WhatsApp Business"))
    }

    fun isInstalled(context: Context, packageName: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(packageName, 0)
    }.isSuccess

    fun buildIntent(context: Context, pack: StickerPack): Intent =
        Intent(ACTION_ENABLE_STICKER_PACK).apply {
            putExtra(EXTRA_PACK_ID, pack.identifier)
            putExtra(EXTRA_PACK_AUTHORITY, authority(context))
            putExtra(EXTRA_PACK_NAME, pack.name)
        }

    /**
     * Queries WhatsApp's whitelist provider to check whether the pack really landed.
     * Returns null when WhatsApp is too old to expose the provider.
     */
    fun isWhitelisted(context: Context, packId: String, targetPackage: String): Boolean? {
        val providerAuthority = "$targetPackage.provider.sticker_whitelist_check"
        val provider = runCatching {
            context.packageManager.resolveContentProvider(providerAuthority, 0)
        }.getOrNull() ?: return null

        val uri = Uri.Builder()
            .scheme("content")
            .authority(providerAuthority)
            .appendPath("is_whitelisted")
            .appendQueryParameter("authority", authority(context))
            .appendQueryParameter("identifier", packId)
            .build()

        return runCatching {
            context.contentResolver.query(uri, arrayOf("result"), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getInt(cursor.getColumnIndexOrThrow("result")) == 1
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
