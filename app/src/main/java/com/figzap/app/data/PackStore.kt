package com.figzap.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class Sticker(
    val file: String,
    val thumb: String,
    val emojis: List<String>,
)

data class Pack(
    val id: String,
    val name: String,
    val publisher: String,
    val animated: Boolean,
    val version: Int,
    val created: Long,
    val stickers: List<Sticker>,
) {
    val isFull get() = stickers.size >= PackStore.MAX_STICKERS
}

/** Guarda os pacotes em filesDir/packs/<id>/ (pack.json + arquivos .webp/.png). */
object PackStore {
    const val MAX_STICKERS = 30
    const val MIN_STICKERS = 3
    const val TRAY_FILE = "tray.png"

    private fun root(ctx: Context) = File(ctx.filesDir, "packs").apply { mkdirs() }

    fun dir(ctx: Context, id: String) = File(root(ctx), id)

    @Synchronized
    fun list(ctx: Context): List<Pack> =
        root(ctx).listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { load(ctx, it.name) }
            ?.sortedBy { it.created }
            ?: emptyList()

    @Synchronized
    fun load(ctx: Context, id: String): Pack? {
        val f = File(dir(ctx, id), "pack.json")
        if (!f.exists()) return null
        return try {
            val o = JSONObject(f.readText())
            val arr = o.optJSONArray("stickers") ?: JSONArray()
            val stickers = (0 until arr.length()).map { i ->
                val s = arr.getJSONObject(i)
                val em = s.optJSONArray("emojis") ?: JSONArray()
                Sticker(
                    file = s.getString("file"),
                    thumb = s.getString("thumb"),
                    emojis = (0 until em.length()).map { em.getString(it) },
                )
            }
            Pack(
                id = o.getString("id"),
                name = o.getString("name"),
                publisher = o.optString("publisher", "FigZap"),
                animated = o.optBoolean("animated", false),
                version = o.optInt("version", 1),
                created = o.optLong("created", 0L),
                stickers = stickers,
            )
        } catch (e: Exception) {
            null
        }
    }

    @Synchronized
    private fun save(ctx: Context, p: Pack) {
        val d = dir(ctx, p.id).apply { mkdirs() }
        val o = JSONObject().apply {
            put("id", p.id)
            put("name", p.name)
            put("publisher", p.publisher)
            put("animated", p.animated)
            put("version", p.version)
            put("created", p.created)
            put("stickers", JSONArray().apply {
                p.stickers.forEach { s ->
                    put(JSONObject().apply {
                        put("file", s.file)
                        put("thumb", s.thumb)
                        put("emojis", JSONArray(s.emojis))
                    })
                }
            })
        }
        File(d, "pack.json").writeText(o.toString())
    }

    @Synchronized
    fun create(ctx: Context, name: String, animated: Boolean): Pack {
        val id = "p" + System.currentTimeMillis().toString(36)
        val p = Pack(
            id = id,
            name = name.trim().ifEmpty { "Minhas figurinhas" }.take(100),
            publisher = "FigZap",
            animated = animated,
            version = 1,
            created = System.currentTimeMillis(),
            stickers = emptyList(),
        )
        save(ctx, p)
        return p
    }

    @Synchronized
    fun addSticker(ctx: Context, packId: String, webp: ByteArray, thumb: Bitmap, emojis: List<String>): Pack {
        val p = load(ctx, packId) ?: error("Pacote não encontrado")
        require(!p.isFull) { "Esse pacote já tem 30 figurinhas" }
        val stamp = System.currentTimeMillis().toString(36)
        val d = dir(ctx, packId)
        val webpName = "s_$stamp.webp"
        val thumbName = "t_$stamp.png"
        File(d, webpName).writeBytes(webp)
        FileOutputStream(File(d, thumbName)).use { thumb.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val np = p.copy(version = p.version + 1, stickers = p.stickers + Sticker(webpName, thumbName, emojis))
        save(ctx, np)
        updateTray(ctx, np)
        return np
    }

    @Synchronized
    fun removeSticker(ctx: Context, packId: String, sticker: Sticker) {
        val p = load(ctx, packId) ?: return
        val d = dir(ctx, packId)
        File(d, sticker.file).delete()
        File(d, sticker.thumb).delete()
        val np = p.copy(version = p.version + 1, stickers = p.stickers.filterNot { it.file == sticker.file })
        save(ctx, np)
        updateTray(ctx, np)
    }

    @Synchronized
    fun rename(ctx: Context, packId: String, name: String) {
        val p = load(ctx, packId) ?: return
        save(ctx, p.copy(name = name.trim().ifEmpty { p.name }.take(100), version = p.version + 1))
    }

    @Synchronized
    fun delete(ctx: Context, packId: String) {
        dir(ctx, packId).deleteRecursively()
    }

    /** Ícone do pacote: PNG 96x96 gerado a partir da primeira figurinha. */
    private fun updateTray(ctx: Context, p: Pack) {
        val d = dir(ctx, p.id)
        val first = p.stickers.firstOrNull() ?: run { File(d, TRAY_FILE).delete(); return }
        val src = BitmapFactory.decodeFile(File(d, first.thumb).absolutePath) ?: return
        val tray = Bitmap.createScaledBitmap(src, 96, 96, true)
        FileOutputStream(File(d, TRAY_FILE)).use { tray.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
