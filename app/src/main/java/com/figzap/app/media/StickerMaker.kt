package com.figzap.app.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri

data class StickerOptions(
    val startMs: Long,
    val lengthMs: Long,
    val fps: Int,
    val fit: Fit,
)

class StickerResult(val webp: ByteArray, val thumb: Bitmap)

/** Monta o .webp final respeitando os limites do WhatsApp. */
object StickerMaker {
    private const val STATIC_MAX = 99_000      // limite do WhatsApp: 100 KB
    private const val ANIMATED_MAX = 490_000   // limite do WhatsApp: 500 KB

    fun make(
        ctx: Context,
        uri: Uri,
        info: MediaInfo,
        opt: StickerOptions,
        animated: Boolean,
        onProgress: (Float) -> Unit,
    ): StickerResult {
        if (!animated) {
            // Pacote estático: usa um quadro só (o do ponto de início).
            val frame = MediaFrames.extract(ctx, uri, info, opt.startMs, 1, 1, opt.fit) {}.first()
            onProgress(0.9f)
            val webp = WebpEncoder.encodeStaticUnder(frame, STATIC_MAX)
            onProgress(1f)
            return StickerResult(webp, thumbOf(frame))
        }

        // Extração = 70% da barra, codificação = 30%.
        var frames = MediaFrames.extract(ctx, uri, info, opt.startMs, opt.lengthMs, opt.fps, opt.fit) {
            onProgress(it * 0.7f)
        }
        var frameMs = 1000 / opt.fps
        if (frames.size == 1) {
            // Imagem parada num pacote animado: dois quadros iguais.
            frames = listOf(frames[0], frames[0])
            frameMs = 1000
        }

        var step = 1
        var quality = 70
        while (true) {
            val selected = frames.filterIndexed { i, _ -> i % step == 0 }
            if (selected.size < 2) error("Não coube em 500 KB. Tente um trecho mais curto.")
            val data = WebpEncoder.encodeAnimated(selected, frameMs * step, quality)
            onProgress(0.7f + 0.3f * (1f - quality / 100f))
            if (data.size <= ANIMATED_MAX) {
                onProgress(1f)
                return StickerResult(data, thumbOf(frames[0]))
            }
            if (quality > 30) quality -= 20 else {
                step += 1
                quality = 60
            }
        }
    }

    private fun thumbOf(frame: Bitmap): Bitmap = Bitmap.createScaledBitmap(frame, 256, 256, true)
}
