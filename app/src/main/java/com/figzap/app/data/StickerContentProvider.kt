package com.figzap.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Provider no formato que o WhatsApp lê (mesmo contrato do sample oficial
 * WhatsApp/stickers). O WhatsApp consulta metadata, stickers e os arquivos.
 */
class StickerContentProvider : ContentProvider() {

    companion object {
        fun authority(ctx: Context) = ctx.packageName + ".stickercontentprovider"

        private const val METADATA = 1
        private const val METADATA_SINGLE = 2
        private const val STICKERS = 3
        private const val ASSET = 4
    }

    private lateinit var matcher: UriMatcher

    override fun onCreate(): Boolean {
        val a = authority(context!!)
        matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(a, "metadata", METADATA)
            addURI(a, "metadata/*", METADATA_SINGLE)
            addURI(a, "stickers/*", STICKERS)
            addURI(a, "stickers_asset/*/*", ASSET)
        }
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
        val cursor = when (matcher.match(uri)) {
            METADATA -> packsCursor(PackStore.list(ctx))
            METADATA_SINGLE -> packsCursor(listOfNotNull(uri.lastPathSegment?.let { PackStore.load(ctx, it) }))
            STICKERS -> stickersCursor(uri.lastPathSegment?.let { PackStore.load(ctx, it) })
            else -> throw IllegalArgumentException("URI desconhecida: $uri")
        }
        cursor.setNotificationUri(ctx.contentResolver, uri)
        return cursor
    }

    private fun packsCursor(packs: List<Pack>): MatrixCursor {
        val c = MatrixCursor(
            arrayOf(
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
        )
        packs.forEach { p ->
            c.addRow(
                arrayOf<Any>(
                    p.id,
                    p.name,
                    p.publisher,
                    PackStore.TRAY_FILE,
                    "",
                    "",
                    "",
                    "",
                    "",
                    "",
                    p.version.toString(),
                    0,
                    if (p.animated) 1 else 0,
                )
            )
        }
        return c
    }

    private fun stickersCursor(pack: Pack?): MatrixCursor {
        val c = MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text"))
        pack?.stickers?.forEach { s ->
            c.addRow(arrayOf<Any>(s.file, s.emojis.joinToString(","), "Figurinha"))
        }
        return c
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val ctx = context ?: return null
        if (matcher.match(uri) != ASSET) throw FileNotFoundException(uri.toString())
        val seg = uri.pathSegments
        val packId = seg[seg.size - 2]
        val name = seg[seg.size - 1]
        val dir = PackStore.dir(ctx, packId)
        val f = File(dir, name)
        if (!f.exists() || !f.canonicalPath.startsWith(dir.canonicalPath)) {
            throw FileNotFoundException(uri.toString())
        }
        return AssetFileDescriptor(
            ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY),
            0,
            f.length(),
        )
    }

    override fun getType(uri: Uri): String? {
        val a = authority(context!!)
        return when (matcher.match(uri)) {
            METADATA -> "vnd.android.cursor.dir/vnd.$a.metadata"
            METADATA_SINGLE -> "vnd.android.cursor.item/vnd.$a.metadata"
            STICKERS -> "vnd.android.cursor.dir/vnd.$a.stickers"
            ASSET -> if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "image/webp"
            else -> null
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException()
}
