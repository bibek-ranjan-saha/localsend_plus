package com.crazylabs.localsendplus.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * LocalSend v2 protocol DTOs.
 *
 * Wire-compatible with the official LocalSend apps on every platform
 * (Android, iOS, Windows, macOS, Linux, web). Field names match the
 * protocol exactly; nothing here is app-specific.
 *
 * Uses Moshi codegen (no kotlin-reflect) to stay lightweight on old TVs.
 */

/** Announcement / device info exchanged over multicast UDP and `/info`. */
@JsonClass(generateAdapter = true)
data class DeviceInfo(
    @Json(name = "alias") val alias: String,
    @Json(name = "version") val version: String = PROTOCOL_VERSION,
    @Json(name = "deviceModel") val deviceModel: String? = null,
    @Json(name = "deviceType") val deviceType: String = "tv",
    @Json(name = "fingerprint") val fingerprint: String,
    @Json(name = "port") val port: Int = DEFAULT_PORT,
    @Json(name = "protocol") val protocol: String = "http",
    @Json(name = "download") val download: Boolean = true,
    /** Only present on multicast announcements. Omitted everywhere else. */
    @Json(name = "announce") val announce: Boolean? = null,
) {
    companion object {
        const val DEFAULT_PORT = 53317
        const val PROTOCOL_VERSION = "2.1"
    }
}

/** A file offered in a prepare-upload request. */
@JsonClass(generateAdapter = true)
data class FileMetadata(
    @Json(name = "id") val id: String,
    @Json(name = "fileName") val fileName: String,
    @Json(name = "size") val size: Long,
    @Json(name = "fileType") val fileType: String = "application/octet-stream",
    @Json(name = "sha256") val sha256: String? = null,
    @Json(name = "preview") val preview: String? = null,
)

@JsonClass(generateAdapter = true)
data class PrepareUploadRequest(
    @Json(name = "info") val info: DeviceInfo,
    @Json(name = "files") val files: Map<String, FileMetadata>,
)

@JsonClass(generateAdapter = true)
data class PrepareUploadResponse(
    @Json(name = "sessionId") val sessionId: String,
    @Json(name = "files") val files: Map<String, String>,
)

/** A device discovered on the LAN. Not part of the wire protocol. */
data class Peer(
    val info: DeviceInfo,
    val ip: String,
    val lastSeen: Long = System.currentTimeMillis(),
) {
    val id: String get() = info.fingerprint
}
