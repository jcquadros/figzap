package com.figzap.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class Kind { IMAGE, GIF, VIDEO }
enum class Fit { CROP, FIT }

data class MediaInfo(val kind: Kind, val durationMs: Long, val hasAudio: Boolean)

/** Lê imagens, GIFs e vídeos e devolve quadros quadrados 512x512. */
object MediaFrames {
    const val SIZE = 512
    const val MAX_FRAMES = 80

    fun probe(ctx: Context, uri: Uri): MediaInfo {
        val type = ctx.contentResolver.getType(uri) ?: ""
        return when {
            type.startsWith("video") -> {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(ctx, uri)
                    val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    val a = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                    MediaInfo(Kind.VIDEO, d, a)
                } finally {
                    r.release()
                }
            }
            type == "image/gif" -> {
                val m = loadMovie(ctx, uri)
                val d = m?.duration()?.toLong() ?: 0L
                if (m != null && d > 0 && m.width() > 0) MediaInfo(Kind.GIF, d, false)
                else MediaInfo(Kind.IMAGE, 0L, false)
            }
            else -> MediaInfo(Kind.IMAGE, 0L, false)
        }
    }

    @Suppress("DEPRECATION")
    private fun loadMovie(ctx: Context, uri: Uri): Movie? {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        return Movie.decodeByteArray(bytes, 0, bytes.size)
    }

    fun loadImage(ctx: Context, uri: Uri): Bitmap {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        return ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val biggest = max(info.size.width, info.size.height)
            if (biggest > 1600) decoder.setTargetSampleSize(ceil(biggest / 1600.0).toInt())
        }
    }

    fun videoFrame(ctx: Context, uri: Uri, atMs: Long): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            r.getScaledFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 720, 720)
        } catch (e: Exception) {
            null
        } finally {
            r.release()
        }
    }

    /** Ajusta qualquer bitmap num quadrado 512x512 transparente. */
    fun toSquare(src: Bitmap, fit: Fit, size: Int = SIZE): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        out.eraseColor(Color.TRANSPARENT)
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        if (w <= 0f || h <= 0f) return out
        val scale = if (fit == Fit.CROP) max(size / w, size / h) else min(size / w, size / h)
        val dw = w * scale
        val dh = h * scale
        val left = (size - dw) / 2f
        val top = (size - dh) / 2f
        Canvas(out).drawBitmap(
            src, null, RectF(left, top, left + dw, top + dh),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
        )
        return out
    }

    /**
     * Extrai quadros a partir de [startMs] por [lengthMs] em [fps].
     * Para imagem estática devolve um quadro só.
     */
    @Suppress("DEPRECATION")
    fun extract(
        ctx: Context,
        uri: Uri,
        info: MediaInfo,
        startMs: Long,
        lengthMs: Long,
        fps: Int,
        fit: Fit,
        onProgress: (Float) -> Unit,
    ): List<Bitmap> {
        val stepMs = 1000.0 / fps
        val count = (lengthMs / stepMs).toInt().coerceIn(1, MAX_FRAMES)
        val frames = ArrayList<Bitmap>(count)

        when (info.kind) {
            Kind.IMAGE -> {
                val img = loadImage(ctx, uri)
                frames += toSquare(img, fit)
                onProgress(1f)
            }

            Kind.GIF -> {
                val m = loadMovie(ctx, uri) ?: error("Não consegui ler o GIF")
                val dur = max(1, m.duration())
                val buf = Bitmap.createBitmap(max(1, m.width()), max(1, m.height()), Bitmap.Config.ARGB_8888)
                val canvas = Canvas(buf)
                for (i in 0 until count) {
                    val t = ((startMs + i * stepMs).toLong() % dur).toInt()
                    buf.eraseColor(Color.TRANSPARENT)
                    m.setTime(t)
                    m.draw(canvas, 0f, 0f)
                    frames += toSquare(buf, fit)
                    onProgress((i + 1f) / count)
                }
                buf.recycle()
            }

            Kind.VIDEO -> {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(ctx, uri)
                    for (i in 0 until count) {
                        val us = ((startMs + i * stepMs) * 1000).toLong()
                        val f = r.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, 720, 720)
                        if (f != null) {
                            frames += toSquare(f, fit)
                            f.recycle()
                        } else if (frames.isNotEmpty()) {
                            frames += frames.last()
                        }
                        onProgress((i + 1f) / count)
                    }
                } finally {
                    r.release()
                }
                if (frames.isEmpty()) error("Não consegui ler os quadros do vídeo")
            }
        }
        return frames
    }
}
