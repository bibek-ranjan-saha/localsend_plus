package com.crazylabs.localsendplus.data.transfer

import android.os.StatFs
import java.io.File

internal fun checkFilesReadablePreflight(files: List<File>): String? {
    val missing = files.filter { !it.exists() || !it.isFile || !it.canRead() }
    if (missing.isEmpty()) return null
    val names = missing.take(3).joinToString(", ") { it.name }
    val suffix = if (missing.size > 3) " and ${missing.size - 3} more" else ""
    return "Cannot read: $names$suffix"
}

internal fun checkSenderStoragePreflight(files: List<File>): String? {
    val dir = files.firstOrNull()?.parentFile ?: return null
    return try {
        val stat = StatFs(dir.absolutePath)
        val available = stat.availableBlocksLong * stat.blockSizeLong
        val needed = files.sumOf { if (it.isFile) it.length() else 0L }
        if (needed > 0L && available < needed / 2) "Low storage on this device. Free up space and try again." else null
    } catch (_: Exception) {
        null
    }
}

internal fun availableStorageBytes(directory: File): Long? = runCatching {
    var probe: File? = directory
    while (probe != null && !probe.exists()) probe = probe.parentFile
    val target = probe ?: return@runCatching null
    StatFs(target.absolutePath).availableBytes
}.getOrNull()
