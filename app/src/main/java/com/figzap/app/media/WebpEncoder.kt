package com.figzap.app.media

import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream

/**
 * Gera WebP estático (via Bitmap.compress) e WebP animado montando o
 * container RIFF à mão: VP8X + ANIM + um ANMF por quadro.
 */
object WebpEncoder {

    @Suppress("DEPRECATION")
    fun encodeStatic(bmp: Bitmap, quality: Int): ByteArray {
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY
        else Bitmap.CompressFormat.WEBP
        val out = ByteArrayOutputStream()
        bmp.compress(format, quality.coerceIn(1, 100), out)
        return out.toByteArray()
    }

    /** Estático com no máximo [maxBytes]. */
    fun encodeStaticUnder(bmp: Bitmap, maxBytes: Int): ByteArray {
        var q = 92
        while (true) {
            val data = encodeStatic(bmp, q)
            if (data.size <= maxBytes || q <= 10) return data
            q -= 8
        }
    }

    /** Animado: todos os quadros com o mesmo tamanho e a mesma duração. */
    fun encodeAnimated(frames: List<Bitmap>, frameMs: Int, quality: Int): ByteArray {
        require(frames.isNotEmpty())
        val w = frames[0].width
        val h = frames[0].height
        val body = ByteArrayOutputStream()

        val vp8x = ByteArray(10)
        vp8x[0] = 0x12 // alpha + animação
        put24(vp8x, 4, w - 1)
        put24(vp8x, 7, h - 1)
        writeChunk(body, "VP8X", vp8x)

        // cor de fundo transparente (4 bytes) + loop infinito (2 bytes)
        writeChunk(body, "ANIM", ByteArray(6))

        for (f in frames) {
            val img = imageChunks(encodeStatic(f, quality))
            val anmf = ByteArray(16 + img.size)
            put24(anmf, 0, 0)
            put24(anmf, 3, 0)
            put24(anmf, 6, w - 1)
            put24(anmf, 9, h - 1)
            put24(anmf, 12, frameMs.coerceAtLeast(10))
            anmf[15] = 0x02 // não mistura com o quadro anterior, sem descarte
            System.arraycopy(img, 0, anmf, 16, img.size)
            writeChunk(body, "ANMF", anmf)
        }

        val payload = body.toByteArray()
        val out = ByteArrayOutputStream(payload.size + 12)
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.write(le32(4 + payload.size))
        out.write("WEBP".toByteArray(Charsets.US_ASCII))
        out.write(payload)
        return out.toByteArray()
    }

    /** Tira só os chunks de imagem (ALPH / VP8 / VP8L) de um WebP estático. */
    private fun imageChunks(webp: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var pos = 12
        while (pos + 8 <= webp.size) {
            val tag = String(webp, pos, 4, Charsets.US_ASCII)
            val size = readLe32(webp, pos + 4)
            if (size < 0 || pos + 8 + size > webp.size) break
            if (tag == "ALPH" || tag == "VP8 " || tag == "VP8L") {
                out.write(webp, pos, 8 + size)
                if (size % 2 == 1) out.write(0)
            }
            pos += 8 + size + (size and 1)
        }
        return out.toByteArray()
    }

    private fun writeChunk(out: ByteArrayOutputStream, tag: String, data: ByteArray) {
        out.write(tag.toByteArray(Charsets.US_ASCII))
        out.write(le32(data.size))
        out.write(data)
        if (data.size % 2 == 1) out.write(0)
    }

    private fun put24(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v shr 8) and 0xFF).toByte()
        b[off + 2] = ((v shr 16) and 0xFF).toByte()
    }

    private fun le32(v: Int) = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v shr 8) and 0xFF).toByte(),
        ((v shr 16) and 0xFF).toByte(),
        ((v shr 24) and 0xFF).toByte(),
    )

    private fun readLe32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)
}
