package com.crazylabs.localsendplus.ui.files

import java.io.File
import kotlin.math.abs

internal val MediaImageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
internal val MediaVideoExtensions = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "ts", "mpeg", "mpg")
internal val MediaAudioExtensions = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus", "wma", "amr", "mka", "mid", "midi")
internal val MediaDocumentExtensions = setOf("pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip", "csv", "rtf", "epub", "apk")
internal val PartialTransferExtensions = setOf("tmp", "part", "temp", "download")

internal enum class MediaKind { IMAGE, VIDEO, AUDIO }

internal fun mediaKindOrNull(name: String): MediaKind? {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        in MediaImageExtensions -> MediaKind.IMAGE
        in MediaVideoExtensions -> MediaKind.VIDEO
        in MediaAudioExtensions -> MediaKind.AUDIO
        else -> null
    }
}

internal fun mediaKind(file: File): MediaKind = mediaKindOrNull(file.name) ?: MediaKind.AUDIO

internal fun isSupportedMediaFile(file: File): Boolean = mediaKindOrNull(file.name) != null

internal fun isVideoFile(file: File): Boolean =
    file.extension.lowercase() in MediaVideoExtensions

internal fun formatPlaybackTime(ms: Long): String {
    val s = ms.coerceAtLeast(0L) / 1_000L
    val h = s / 3_600
    val m = (s % 3_600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

internal fun formatSeekDelta(deltaMs: Long): String {
    val sign = if (deltaMs < 0) "\u2212" else "+"
    val s = abs(deltaMs) / 1_000L
    return if (s / 60 > 0) "%s%d:%02d".format(sign, s / 60, s % 60) else "%s%ds".format(sign, s)
}
