package com.stickered.app.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.stickered.app.data.PackStore
import com.stickered.app.data.StickerPack
import com.stickered.app.data.TRAY_FILE_NAME
import java.io.File

/**
 * Implements the exact WhatsApp/stickers ContentProvider contract, but serves packs from
 * filesDir instead of bundled assets.
 */
class StickerContentProvider : ContentProvider() {

    private lateinit var store: PackStore
    private lateinit var authority: String
    private val matcher = android.content.UriMatcher(android.content.UriMatcher.NO_MATCH)

    override fun onCreate(): Boolean {
        val context = context ?: return false
        store = PackStore.get(context)
        authority = "${context.packageName}.stickercontentprovider"
        matcher.addURI(authority, "metadata", METADATA_CODE)
        matcher.addURI(authority, "metadata/*", METADATA_SINGLE_CODE)
        matcher.addURI(authority, "stickers/*", STICKERS_CODE)
        matcher.addURI(authority, "stickers_asset/*/*", ASSET_CODE)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val packs = store.currentPacks()
        return when (matcher.match(uri)) {
            METADATA_CODE -> metadataCursor(uri, packs)
            METADATA_SINGLE_CODE -> {
                val id = uri.lastPathSegment
                metadataCursor(uri, packs.filter { it.identifier == id })
            }
            STICKERS_CODE -> stickersCursor(uri, packs.firstOrNull { it.identifier == uri.lastPathSegment })
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != ASSET_CODE) return null
        val file = resolveAsset(uri) ?: return null
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(descriptor, 0, file.length())
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (matcher.match(uri) != ASSET_CODE) return null
        val file = resolveAsset(uri) ?: return null
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = when (matcher.match(uri)) {
        METADATA_CODE -> "vnd.android.cursor.dir/vnd.$authority.metadata"
        METADATA_SINGLE_CODE -> "vnd.android.cursor.item/vnd.$authority.metadata"
        STICKERS_CODE -> "vnd.android.cursor.dir/vnd.$authority.stickers"
        ASSET_CODE -> "image/webp"
        else -> throw IllegalArgumentException("Unknown URI: $uri")
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Not supported")

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Not supported")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("Not supported")

    private fun metadataCursor(uri: Uri, packs: List<StickerPack>): Cursor {
        val cursor = MatrixCursor(METADATA_COLUMNS)
        for (pack in packs) {
            cursor.newRow()
                .add(pack.identifier)
                .add(pack.name)
                .add(pack.publisher)
                .add(pack.trayFileName ?: TRAY_FILE_NAME)
                .add(null) // android_play_store_link
                .add(null) // ios_app_download_link
                .add(null) // publisher email
                .add(null) // publisher website
                .add(null) // privacy policy
                .add(null) // license agreement
                .add(pack.imageDataVersion.toString())
                .add(if (pack.avoidCache) 1 else 0)
                .add(if (pack.isAnimated) 1 else 0)
        }
        cursor.setNotificationUri(context!!.contentResolver, uri)
        return cursor
    }

    private fun stickersCursor(uri: Uri, pack: StickerPack?): Cursor {
        val cursor = MatrixCursor(STICKER_COLUMNS)
        pack?.stickers?.forEach { sticker ->
            cursor.addRow(
                arrayOf(
                    sticker.fileName,
                    sticker.emojis.joinToString(","),
                    sticker.accessibilityText,
                    sticker.soundFileName,
                ),
            )
        }
        cursor.setNotificationUri(context!!.contentResolver, uri)
        return cursor
    }

    private fun resolveAsset(uri: Uri): File? {
        val segments = uri.pathSegments
        if (segments.size != 3) return null
        val packId = segments[1]
        val fileName = segments[2]
        if (packId.isBlank() || fileName.isBlank()) return null
        if (fileName.contains('/') || fileName.contains("..")) return null
        val pack = store.pack(packId) ?: return null

        val allowed = buildSet {
            add(pack.trayFileName ?: TRAY_FILE_NAME)
            pack.stickers.forEach { sticker ->
                add(sticker.fileName)
                sticker.soundFileName?.let { add(it) }
            }
        }
        if (fileName !in allowed) return null
        val file = File(store.packDir(packId), fileName)
        if (!file.exists() || !file.isFile) return null
        // Ensure the resolved path stays inside the pack folder.
        if (!file.canonicalPath.startsWith(store.packDir(packId).canonicalPath + File.separator)) return null
        return file
    }

    companion object {
        private const val METADATA_CODE = 1
        private const val METADATA_SINGLE_CODE = 2
        private const val STICKERS_CODE = 3
        private const val ASSET_CODE = 4

        // These exact strings are part of the WhatsApp contract.
        val METADATA_COLUMNS = arrayOf(
            "sticker_pack_identifier",
            "sticker_pack_name",
            "sticker_pack_publisher",
            "sticker_pack_icon",
            "android_play_store_link",
            "ios_app_download_link",
            "sticker_pack_publisher_email",
            "sticker_pack_publisher_website",
            "sticker_pack_privacy_policy_website",
            "sticker_pack_license_agreement_website",
            "image_data_version",
            "whatsapp_will_not_cache_stickers",
            "animated_sticker_pack",
        )

        val STICKER_COLUMNS = arrayOf(
            "sticker_file_name",
            "sticker_emoji",
            "sticker_accessibility_text",
            "sticker_sound_file_name",
        )

        fun authorityFor(packageName: String): String = "$packageName.stickercontentprovider"
    }
}
