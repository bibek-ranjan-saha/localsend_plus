package com.crazylabs.localsendplus.data.network

import java.io.File
import java.security.MessageDigest

fun sanitiseFileName(name: String): String {
    val base = name.substringAfterLast('/').substringAfterLast('\\')
    val cleaned = base.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_")
        .trim()
        .trimStart('.')
        .take(200)
    return cleaned.ifEmpty { "file" }
}

internal fun isInsideDirectory(dir: File, target: File): Boolean = runCatching {
    val dirCanonical = dir.canonicalPath.trimEnd(File.separatorChar) + File.separator
    target.canonicalPath.startsWith(dirCanonical)
}.getOrDefault(false)

internal fun constantTimeEquals(a: String?, b: String?): Boolean {
    if (a == null || b == null) return false
    return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}

internal fun uniqueDestination(dir: File, name: String): File {
    dir.mkdirs()
    val safe = sanitiseFileName(name)
    var candidate = File(dir, safe)
    if (!candidate.exists()) return candidate
    val dot = safe.lastIndexOf('.')
    val stem = if (dot > 0) safe.substring(0, dot) else safe
    val ext = if (dot > 0) safe.substring(dot) else ""
    var i = 1
    while (candidate.exists()) {
        candidate = File(dir, "$stem ($i)$ext")
        i++
    }
    return candidate
}
