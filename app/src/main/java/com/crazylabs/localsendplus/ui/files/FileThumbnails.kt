package com.crazylabs.localsendplus.ui.files

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

enum class FilePreviewKind { IMAGE, VIDEO, AUDIO, PDF, OTHER }

fun filePreviewKind(file: File): FilePreviewKind = filePreviewKind(file.name, null)

fun filePreviewKind(fileName: String, mimeType: String?): FilePreviewKind {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
        ext in MediaImageExtensions || mimeType?.startsWith("image/") == true -> FilePreviewKind.IMAGE
        ext in MediaVideoExtensions || mimeType?.startsWith("video/") == true -> FilePreviewKind.VIDEO
        ext in MediaAudioExtensions || mimeType?.startsWith("audio/") == true -> FilePreviewKind.AUDIO
        ext == "pdf" || mimeType == "application/pdf" -> FilePreviewKind.PDF
        else -> FilePreviewKind.OTHER
    }
}

fun fileFallbackIcon(file: File): AppIconKind = fileFallbackIcon(file.name, null)

internal fun fileFallbackIcon(fileName: String, mimeType: String?): AppIconKind = when (filePreviewKind(fileName, mimeType)) {
    FilePreviewKind.IMAGE -> AppIconKind.IMAGE
    FilePreviewKind.VIDEO -> AppIconKind.VIDEO
    FilePreviewKind.AUDIO -> AppIconKind.MUSIC
    FilePreviewKind.PDF, FilePreviewKind.OTHER -> AppIconKind.FILE
}

object FileThumbnails {
    private const val MaxWidth = 256
    private const val MaxHeight = 192
    private val CacheBytes = minOf(
        6 * 1024 * 1024,
        (Runtime.getRuntime().maxMemory() / 16L).toInt().coerceAtLeast(2 * 1024 * 1024),
    )

    private val cache = object : LruCache<String, Bitmap>(CacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val permits = Semaphore(2)

    fun clear() = cache.evictAll()

    suspend fun load(file: File, knownSize: Long? = null, knownLastModified: Long? = null): Bitmap? = withContext(Dispatchers.IO) {
        val size = knownSize ?: file.length()
        if (!file.isFile || size <= 0L) return@withContext null
        val kind = filePreviewKind(file)
        val modified = knownLastModified ?: file.lastModified()
        val key = "${file.absolutePath}|$modified|$size|${kind.name}"
        cache.get(key)?.let { return@withContext it }

        permits.withPermit {
            cache.get(key)?.let { return@withPermit it }
            runCatching { generate(file, kind) }.getOrNull()?.also { cache.put(key, it) }
        }
    }

    private fun generate(file: File, kind: FilePreviewKind): Bitmap? = when (kind) {
        FilePreviewKind.IMAGE -> decodeSampled(null, file.absolutePath, opaque = file.extension.lowercase() in setOf("jpg", "jpeg"))
        FilePreviewKind.VIDEO -> decodeVideoFrame { setDataSource(file.absolutePath) }
        FilePreviewKind.AUDIO -> decodeAudioArt(file)
        FilePreviewKind.PDF -> decodePdfCover(file)
        FilePreviewKind.OTHER -> null
    }

    private fun decodeSampled(bytes: ByteArray?, path: String?, opaque: Boolean = true): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        else if (path != null) BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MaxWidth || bounds.outHeight / (sample * 2) >= MaxHeight) sample *= 2
        val config = if (opaque) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = config }
        val decoded = if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        else BitmapFactory.decodeFile(path, opts)
        return decoded?.let { scaleToFit(it) }
    }

    internal suspend fun loadVideo(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        permits.withPermit { decodeVideoFrame { setDataSource(context, uri) } }
    }

    private fun decodeVideoFrame(setSource: MediaMetadataRetriever.() -> Unit): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setSource()
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val timeMs = if (duration > 0L) min(1_000L, duration / 3L) else 0L
            val sw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.coerceAtLeast(1)
            val sh = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.coerceAtLeast(1)
            val ratio = if (sw != null && sh != null) min(MaxWidth.toFloat() / sw, MaxHeight.toFloat() / sh) else 1f
            val tw = if (sw != null) (sw * ratio).roundToInt().coerceAtLeast(1) else MaxWidth
            val th = if (sh != null) (sh * ratio).roundToInt().coerceAtLeast(1) else (MaxWidth * 9 / 16).coerceAtLeast(1)
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(timeMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, tw, th)
            } else {
                retriever.getFrameAtTime(timeMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            frame?.let { scaleToFit(it) }
        } catch (_: Exception) { null }
        finally { runCatching { retriever.release() } }
    }

    private fun decodeAudioArt(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.embeddedPicture?.let { decodeSampled(it, null) }
        } catch (_: Exception) { null }
        finally { runCatching { retriever.release() } }
    }

    private fun decodePdfCover(file: File): Bitmap? = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
        val renderer = PdfRenderer(pfd)
        try {
            if (renderer.pageCount <= 0) return@use null
            renderer.openPage(0).let { page ->
                try {
                    val scale = min(MaxWidth.toFloat() / page.width.coerceAtLeast(1), MaxHeight.toFloat() / page.height.coerceAtLeast(1))
                    val bmp = Bitmap.createBitmap((page.width * scale).roundToInt().coerceAtLeast(1), (page.height * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                } finally { runCatching { page.close() } }
            }
        } catch (_: Exception) { null }
        finally { runCatching { renderer.close() } }
    }

    private fun scaleToFit(source: Bitmap): Bitmap {
        val ratio = min(MaxWidth.toFloat() / source.width.coerceAtLeast(1), MaxHeight.toFloat() / source.height.coerceAtLeast(1)).coerceAtMost(1f)
        if (ratio >= 1f) return source
        val scaled = Bitmap.createScaledBitmap(source, (source.width * ratio).roundToInt().coerceAtLeast(1), (source.height * ratio).roundToInt().coerceAtLeast(1), true)
        if (scaled !== source) source.recycle()
        return scaled
    }
}

@Composable
fun FileThumbnail(
    file: File,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    knownSize: Long? = null,
    knownLastModified: Long? = null,
) {
    val colors = AppTheme.colors
    var image by remember(file.absolutePath, knownLastModified, knownSize) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file.absolutePath, knownLastModified, knownSize) {
        image = FileThumbnails.load(file, knownSize, knownLastModified)?.asImageBitmap()
    }
    Box(
        modifier = modifier.clip(RoundedCornerShape(cornerRadius)).background(colors.surface),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            AppIcon(kind = fileFallbackIcon(file), tint = colors.textSecondary, size = 22.dp)
        }
    }
}
