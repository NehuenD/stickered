package com.stickered.app.whatsapp

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.stickered.app.data.StickerPack

data class WhatsAppTarget(val packageName: String, val label: String)

sealed interface LaunchResult {
    data class Started(val targetLabel: String) : LaunchResult
    data object NoWhatsAppInstalled : LaunchResult
    data class Failed(val message: String) : LaunchResult
}

/**
 * The WhatsApp handoff: an explicit Intent plus the ContentProvider authority.
 * Pack bytes are pulled by WhatsApp through content://{authority}/stickers_asset/{pack}/{file}.
 */
object WhatsAppGateway {

    const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
    const val EXTRA_PACK_ID = "sticker_pack_id"
    const val EXTRA_PACK_AUTHORITY = "sticker_pack_authority"
    const val EXTRA_PACK_NAME = "sticker_pack_name"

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

    fun buildIntent(context: Context, pack: StickerPack): Intent = Intent(ACTION_ENABLE_STICKER_PACK).apply {
        putExtra(EXTRA_PACK_ID, pack.identifier)
        putExtra(EXTRA_PACK_AUTHORITY, authority(context))
        putExtra(EXTRA_PACK_NAME, pack.name)
    }

    /**
     * Sends the pack to a single target if one app is installed, or a chooser when both are.
     * [targetPackage] can force a specific app.
     */
    fun launch(context: Context, pack: StickerPack, targetPackage: String? = null): LaunchResult {
        val base = buildIntent(context, pack)
        val available = installedTargets(context)

        if (available.isEmpty()) return LaunchResult.NoWhatsAppInstalled

        val intent: Intent
        val label: String
        when {
            targetPackage != null -> {
                intent = Intent(base).setPackage(targetPackage)
                label = available.firstOrNull { it.packageName == targetPackage }?.label
                    ?: if (targetPackage == WHATSAPP_BUSINESS) "WhatsApp Business" else "WhatsApp"
            }
            available.size == 1 -> {
                intent = Intent(base).setPackage(available[0].packageName)
                label = available[0].label
            }
            else -> {
                intent = Intent.createChooser(base, "Add \u201C${pack.name}\u201D to WhatsApp")
                label = "WhatsApp"
            }
        }

        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            LaunchResult.Started(label)
        } catch (e: ActivityNotFoundException) {
            LaunchResult.Failed(e.message ?: "No activity found for WhatsApp handoff")
        } catch (e: SecurityException) {
            LaunchResult.Failed(e.message ?: "WhatsApp rejected the provider permission")
        }
    }

    fun canResolve(context: Context): Boolean =
        buildIntent(context, StickerPack("probe", "probe", "probe")).resolveActivity(context.packageManager) != null
}
