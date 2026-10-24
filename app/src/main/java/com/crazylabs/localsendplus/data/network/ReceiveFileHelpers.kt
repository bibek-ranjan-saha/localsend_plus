package com.crazylabs.localsendplus.data.network

import android.util.Log
import java.io.File
import java.security.MessageDigest

private const val FILE_HELPER_TAG = "LocalSendHttpServer"

internal fun sanitiseFileName(name: String): String {
    val base = name.substringAfterLast('/').substringAfterLast('\\')
    val cleaned = base.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_").trim()
    return cleaned.ifEmpty { "file" }
}

/** Avoids overwriting an existing file by appending " (1)", " (2)" … */
internal fun uniqueDestination(dir: File, name: String): File {
    var candidate = File(dir, name)
    if (!candidate.exists()) return candidate
    val dot = name.lastIndexOf('.')
    val stem = if (dot > 0) name.substring(0, dot) else name
    val ext = if (dot > 0) name.substring(dot) else ""
    var i = 1
    while (candidate.exists()) {
        candidate = File(dir, "$stem ($i)$ext")
        i++
    }
    return candidate
}

internal fun verifySha256(file: File, expected: String): Boolean = try {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { ins ->
        val buf = ByteArray(64 * 1024)
        var n: Int
        while (ins.read(buf).also { n = it } != -1) digest.update(buf, 0, n)
    }
    digest.digest().joinToString("") { "%02x".format(it) }.equals(expected, ignoreCase = true)
} catch (e: Exception) {
    Log.w(FILE_HELPER_TAG, "sha256 check failed", e)
    false
}
