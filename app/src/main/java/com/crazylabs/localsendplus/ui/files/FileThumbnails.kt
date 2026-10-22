package com.crazylabs.localsendplus.ui.files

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
import androidx.compose.foundation.layout.size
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

/**
 * What kind of preview a file can offer. Kept separate from the display so the
 * celebration and the file rows agree on which fallback icon to draw.
 */
fun filePreviewKind(file: File): FilePreviewKind =
    filePreviewKind(file.name, null)

fun filePreviewKind(fileName: String, mimeType: String?): FilePreviewKind {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    val fromExtension = when (ext) {
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif" -> FilePreviewKind.IMAGE
        "mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "ts", "mpeg", "mpg" -> FilePreviewKind.VIDEO
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "mid", "midi" -> FilePreviewKind.AUDIO
        "pdf" -> FilePreviewKind.PDF
        else -> null
    }
    if (fromExtension != null) return fromExtension
    return when {
        mimeType?.startsWith("image/") == true -> FilePreviewKind.IMAGE
        mimeType?.startsWith("video/") == true -> FilePreviewKind.VIDEO
        mimeType?.startsWith("audio/") == true -> FilePreviewKind.AUDIO
        mimeType == "application/pdf" -> FilePreviewKind.PDF
        else -> FilePreviewKind.OTHER
    }
}

fun fileFallbackIcon(file: File): AppIconKind = when (filePreviewKind(file)) {
    FilePreviewKind.IMAGE -> AppIconKind.IMAGE
    FilePreviewKind.VIDEO -> AppIconKind.VIDEO
    FilePreviewKind.AUDIO -> AppIconKind.MUSIC
    FilePreviewKind.PDF, FilePreviewKind.OTHER -> AppIconKind.FILE
}

/**
 * Small, shared thumbnail cache for the file browser and the completion
 * celebration.
 *
 * Decoding happens off the main thread, at most two files at a time. The cache
 * is deliberately tiny (12 MB) and stores already-downscaled bitmaps, so a
 * folder with thousands of photos never grows the heap with full-size images.
 */
object FileThumbnails {

    private const val MaxWidth = 256
    private const val MaxHeight = 192
    private const val CacheBytes = 12 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(CacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val permits = Semaphore(2)

    suspend fun load(
        file: File,
        knownSize: Long? = null,
        knownLastModified: Long? = null,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val size = knownSize ?: file.length()
        if (!file.isFile || size <= 0L) return@withContext null
        val kind = filePreviewKind(file)
        val modified = knownLastModified ?: file.lastModified()
        val key = "${file.absolutePath}|$modified|$size|${kind.name}"
        cache.get(key)?.let { return@withContext it }

        permits.withPermit {
            cache.get(key)?.let { return@withPermit it }
            val bitmap = runCatching { generate(file, kind) }.getOrNull()
            if (bitmap != null) cache.put(key, bitmap)
            bitmap
        }
    }

    private fun generate(file: File, kind: FilePreviewKind): Bitmap? = when (kind) {
        FilePreviewKind.IMAGE -> decodeImage(file)
        FilePreviewKind.VIDEO -> decodeVideoFrame(file)
        FilePreviewKind.AUDIO -> decodeAudioArt(file)
        FilePreviewKind.PDF -> decodePdfCover(file)
        FilePreviewKind.OTHER -> null
    }

    private fun decodeImage(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MaxWidth ||
            bounds.outHeight / (sample * 2) >= MaxHeight
        ) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null
        return scaleToFit(decoded, MaxWidth, MaxHeight)
    }

    private fun decodeVideoFrame(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            val timeMs = if (duration > 0L) min(1_000L, duration / 3L) else 0L
            val sourceWidth = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
                ?.coerceAtLeast(1)
            val sourceHeight = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
                ?.coerceAtLeast(1)
            val targetWidth = if (sourceWidth != null && sourceHeight != null) {
                (sourceWidth * min(
                    MaxWidth.toFloat() / sourceWidth,
                    MaxHeight.toFloat() / sourceHeight,
                )).roundToInt().coerceAtLeast(1)
            } else {
                MaxWidth
            }
            val targetHeight = if (sourceWidth != null && sourceHeight != null) {
                (sourceHeight * min(
                    MaxWidth.toFloat() / sourceWidth,
                    MaxHeight.toFloat() / sourceHeight,
                )).roundToInt().coerceAtLeast(1)
            } else {
                (MaxWidth * 9 / 16).coerceAtLeast(1)
            }
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeMs * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetWidth,
                    targetHeight,
                )
            } else {
                retriever.getFrameAtTime(
                    timeMs * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                )
            }
            frame?.let { scaleToFit(it, MaxWidth, MaxHeight) }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeAudioArt(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.embeddedPicture?.let(::decodePicture)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodePdfCover(file: File): Bitmap? {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return descriptor.use { pfd ->
            val renderer = PdfRenderer(pfd)
            try {
                if (renderer.pageCount <= 0) return@use null
                val page = renderer.openPage(0)
                try {
                    val scale = min(
                        MaxWidth.toFloat() / page.width.coerceAtLeast(1),
                        MaxHeight.toFloat() / page.height.coerceAtLeast(1),
                    )
                    val width = (page.width * scale).roundToInt().coerceAtLeast(1)
                    val height = (page.height * scale).roundToInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                } finally {
                    runCatching { page.close() }
                }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { renderer.close() }
            }
        }
    }

    private fun decodePicture(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MaxWidth ||
            bounds.outHeight / (sample * 2) >= MaxHeight
        ) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        return scaleToFit(decoded, MaxWidth, MaxHeight)
    }

    private fun scaleToFit(source: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        val ratio = min(
            maxWidth.toFloat() / source.width.coerceAtLeast(1),
            maxHeight.toFloat() / source.height.coerceAtLeast(1),
        ).coerceAtMost(1f)
        if (ratio >= 1f) return source
        val width = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }
}

/**
 * A media thumbnail with a type icon fallback. Non-media files use the same
 * icon path, so a row is never blank while a preview is unavailable.
 */
@Composable
fun FileThumbnail(
    file: File,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    knownSize: Long? = null,
    knownLastModified: Long? = null,
) {
    val colors = AppTheme.colors
    val size = knownSize ?: file.length()
    val lastModified = knownLastModified ?: file.lastModified()
    var image by remember(file.absolutePath, lastModified, size) {
        mutableStateOf<ImageBitmap?>(null)
    }
    LaunchedEffect(file.absolutePath, lastModified, size) {
        image = FileThumbnails.load(file, size, lastModified)?.asImageBitmap()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(colors.surface),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AppIcon(
                kind = fileFallbackIcon(file),
                tint = colors.textSecondary,
                size = 22.dp,
            )
        }
    }
}
