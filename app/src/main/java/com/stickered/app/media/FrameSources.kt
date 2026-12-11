package com.stickered.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Movie
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.Closeable

interface FrameSource : Closeable {
    val durationMs: Long
    val width: Int
    val height: Int
    fun frameAt(timeMs: Long): Bitmap?
}

object FrameSourceFactory {

    fun open(context: Context, uri: Uri, mimeType: String?): FrameSource {
        val name = uri.lastPathSegment?.lowercase().orEmpty()
        val isGif = mimeType == "image/gif" || name.endsWith(".gif")
        return if (isGif) GifFrameSource(context, uri) else VideoFrameSource(context, uri)
    }
}

class VideoFrameSource(context: Context, uri: Uri) : FrameSource {

    private val retriever = MediaMetadataRetriever()
    private val rotationDegrees: Int
    private val rawWidth: Int
    private val rawHeight: Int

    override val durationMs: Long
    override val width: Int
    override val height: Int

    init {
        retriever.setDataSource(context, uri)
        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
        rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull() ?: 0
        rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull() ?: 0
        rotationDegrees = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            ?.toIntOrNull() ?: 0
        val swapped = rotationDegrees == 90 || rotationDegrees == 270
        width = if (swapped) rawHeight else rawWidth
        height = if (swapped) rawWidth else rawHeight
    }

    override fun frameAt(timeMs: Long): Bitmap? {
        val clamped = timeMs.coerceIn(0L, durationMs)
        val bitmap = runCatching {
            retriever.getFrameAtTime(clamped * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
        }.getOrNull() ?: return null
        if (rotationDegrees == 0) return bitmap
        val rotated = runCatching { ImageOps.rotate(bitmap, rotationDegrees) }.getOrDefault(bitmap)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    override fun close() {
        runCatching { retriever.release() }
    }
}

@Suppress("DEPRECATION")
class GifFrameSource(context: Context, uri: Uri) : FrameSource {

    private val movie: Movie
    override val durationMs: Long
    override val width: Int
    override val height: Int

    init {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read the GIF")
        movie = Movie.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("Could not decode the GIF")
        durationMs = movie.duration().toLong().takeIf { it > 0L } ?: 2000L
        width = movie.width().coerceAtLeast(1)
        height = movie.height().coerceAtLeast(1)
    }

    override fun frameAt(timeMs: Long): Bitmap? {
        val time = (timeMs % durationMs).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        movie.setTime(time)
        movie.draw(canvas, 0f, 0f)
        return bitmap
    }

    override fun close() = Unit
}
