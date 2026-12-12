package com.crazylabs.localsendplus.ui.files

import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.webkit.MimeTypeMap
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

internal data class FileDetails(
    val size: Long,
    val typeLabel: String,
    val modifiedLabel: String,
    val path: String,
    val media: MediaDetails?,
)

internal data class MediaDetails(
    val durationMs: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val bitrate: Int? = null,
    val audioChannels: Int? = null,
    val sampleRate: Int? = null,
    val frameRate: Float? = null,
)

internal fun readFileDetails(file: File): FileDetails {
    val extension = file.extension.lowercase(Locale.US)
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    val typeLabel = when {
        mime != null && extension.isNotBlank() -> "$mime · ${extension.uppercase(Locale.US)}"
        mime != null -> mime
        extension.isNotBlank() -> extension.uppercase(Locale.US)
        else -> "Unknown"
    }
    val modified = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(file.lastModified()))
    return FileDetails(
        size = file.length(),
        typeLabel = typeLabel,
        modifiedLabel = modified,
        path = file.absolutePath,
        media = when (extension) {
            in MediaVideoExtensions, in MediaAudioExtensions -> readMediaDetails(file)
            in MediaImageExtensions -> readImageDetails(file)
            else -> null
        },
    )
}

private fun readImageDetails(file: File): MediaDetails? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else MediaDetails(width = bounds.outWidth, height = bounds.outHeight)
}.getOrNull()

private fun readMediaDetails(file: File): MediaDetails {
    var durationMs: Long? = null; var width: Int? = null; var height: Int? = null
    var rotation: Int? = null; var bitrate: Int? = null; var videoCodec: String? = null
    var audioCodec: String? = null; var audioChannels: Int? = null; var sampleRate: Int? = null; var frameRate: Float? = null

    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
        width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
        height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
        rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
    } catch (_: Exception) { } finally { runCatching { retriever.release() } }

    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(file.absolutePath)
        for (index in 0 until extractor.trackCount) {
            val format = runCatching { extractor.getTrackFormat(index) }.getOrNull() ?: continue
            val trackMime = format.stringOrNull(MediaFormat.KEY_MIME) ?: continue
            val trackDuration = format.longOrNull(MediaFormat.KEY_DURATION)
            if (durationMs == null && trackDuration != null && trackDuration > 0) durationMs = trackDuration / 1_000L
            if (trackMime.startsWith("video/") && videoCodec == null) {
                videoCodec = friendlyCodec(trackMime)
                width = width ?: format.intOrNull(MediaFormat.KEY_WIDTH)
                height = height ?: format.intOrNull(MediaFormat.KEY_HEIGHT)
                bitrate = bitrate ?: format.intOrNull(MediaFormat.KEY_BIT_RATE)
                frameRate = format.floatOrNull(MediaFormat.KEY_FRAME_RATE)
            } else if (trackMime.startsWith("audio/") && audioCodec == null) {
                audioCodec = friendlyCodec(trackMime)
                audioChannels = format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT)
                sampleRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE)
                bitrate = bitrate ?: format.intOrNull(MediaFormat.KEY_BIT_RATE)
            }
        }
    } catch (_: Exception) { } finally { runCatching { extractor.release() } }

    if (rotation == 90 || rotation == 270) { val old = width; width = height; height = old }
    return MediaDetails(durationMs, width, height, videoCodec, audioCodec, bitrate, audioChannels, sampleRate, frameRate)
}

private fun MediaFormat.stringOrNull(k: String) = if (containsKey(k)) runCatching { getString(k) }.getOrNull() else null
private fun MediaFormat.intOrNull(k: String) = if (containsKey(k)) runCatching { getInteger(k) }.getOrNull() else null
private fun MediaFormat.longOrNull(k: String) = if (containsKey(k)) runCatching { getLong(k) }.getOrNull() else null
private fun MediaFormat.floatOrNull(k: String) = if (containsKey(k)) runCatching { getFloat(k) }.getOrNull() else null

private fun friendlyCodec(mime: String): String = when (mime.lowercase(Locale.US)) {
    "video/avc" -> "H.264 (AVC)"
    "video/hevc" -> "H.265 (HEVC)"
    "video/x-vnd.on2.vp8" -> "VP8"
    "video/x-vnd.on2.vp9" -> "VP9"
    "video/av01" -> "AV1"
    "video/mp4v-es" -> "MPEG-4"
    "video/3gpp" -> "H.263"
    "audio/mp4a-latm" -> "AAC"
    "audio/mpeg" -> "MP3"
    "audio/flac" -> "FLAC"
    "audio/opus" -> "Opus"
    "audio/vorbis" -> "Vorbis"
    "audio/ac3" -> "Dolby AC-3"
    "audio/eac3" -> "Dolby E-AC-3"
    "audio/x-ms-wma" -> "WMA"
    else -> mime.substringAfter('/').uppercase(Locale.US)
}

internal fun formatBitrate(bps: Int): String = when {
    bps >= 1_000_000 -> String.format(Locale.getDefault(), "%.1f Mbps", bps / 1_000_000f)
    bps >= 1_000 -> String.format(Locale.getDefault(), "%.0f kbps", bps / 1_000f)
    else -> "$bps bps"
}
