package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import com.crazylabs.localsendplus.ui.components.isTelevisionContext
import com.squareup.moshi.JsonClass

/** Ensures Finder wireless storage remains strictly mobile-only and never runs on Android TV. */
object FinderStorageGate {
    fun isMobileSupported(context: Context): Boolean = !isTelevisionContext(context)
}

@JsonClass(generateAdapter = true)
data class FinderDeviceCapabilitiesDto(
    val canBrowse: Boolean = true,
    val canDownload: Boolean = true,
    val canUpload: Boolean = true,
    val canCreateFolder: Boolean = true,
    val canRename: Boolean = true,
    val canMove: Boolean = true,
    val canDelete: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class FinderInfoDto(
    val deviceId: String,
    val alias: String,
    val deviceModel: String,
    val protocolVersion: Int = 1,
    val certSha256: String,
    val capabilities: FinderDeviceCapabilitiesDto = FinderDeviceCapabilitiesDto(),
    val hasFullStorageAccess: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class FinderPairStartRequestDto(
    val clientName: String,
)

@JsonClass(generateAdapter = true)
data class FinderPairStartResponseDto(
    val challengeId: String,
    val expiresAtEpochMs: Long,
)

@JsonClass(generateAdapter = true)
data class FinderPairConfirmRequestDto(
    val challengeId: String,
    val code: String,
    val clientName: String,
)

@JsonClass(generateAdapter = true)
data class FinderPairConfirmResponseDto(
    val token: String,
    val deviceId: String,
    val alias: String,
    val deviceModel: String,
    val certSha256: String,
)

@JsonClass(generateAdapter = true)
data class FinderItemDto(
    val id: String,
    val parentId: String,
    val name: String,
    val mimeType: String,
    val size: Long,
    val isDirectory: Boolean,
    val modifiedAtEpochMs: Long,
    val version: String,
    val canRead: Boolean = true,
    val canWrite: Boolean = true,
    val canRename: Boolean = true,
    val canDelete: Boolean = true,
    val canMove: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class FinderListResponseDto(
    val items: List<FinderItemDto>,
    val nextPageToken: String? = null,
)

@JsonClass(generateAdapter = true)
data class FinderCreateFolderRequestDto(
    val parentId: String,
    val name: String,
)

@JsonClass(generateAdapter = true)
data class FinderModifyItemRequestDto(
    val newName: String? = null,
    val newParentId: String? = null,
)

@JsonClass(generateAdapter = true)
data class FinderErrorDto(
    val error: String,
    val code: String,
)
