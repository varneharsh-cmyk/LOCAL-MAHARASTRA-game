package com.example.model

data class AppReleaseInfo(
  val latestApkUrl: String = "",
  val appVersion: String = DEFAULT_APP_VERSION,
) {
  companion object {
    const val DEFAULT_APP_VERSION = "v1.0"
  }
}

object ApkReleaseHelper {
  const val DEFAULT_APP_VERSION = AppReleaseInfo.DEFAULT_APP_VERSION

  fun normalizeVersion(rawVersion: String): String {
    val trimmed = rawVersion.trim().take(32)
    return trimmed.ifEmpty { DEFAULT_APP_VERSION }
  }

  fun normalizeValidApkUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty() || trimmed.length > 512) return null
    if (trimmed.any { it.isWhitespace() || it.code < 32 }) return null
    val lower = trimmed.lowercase()
    if (!lower.startsWith("https://") && !lower.startsWith("http://")) return null
    val afterScheme = trimmed.substringAfter("://")
    if (afterScheme.isEmpty() || afterScheme.startsWith("/")) return null
    return trimmed
  }

  /**
   * Appends a dynamic timestamp cache-buster (?t=<epochMs> or &t=<epochMs>)
   * to the Admin-configured APK URL so phones never download a stale cached APK.
   */
  fun buildCacheBustedApkUrl(rawUrl: String, epochMs: Long = System.currentTimeMillis()): String? {
    val cleanUrl = normalizeValidApkUrl(rawUrl) ?: return null
    val hashIndex = cleanUrl.indexOf('#')
    val basePart = if (hashIndex >= 0) cleanUrl.substring(0, hashIndex) else cleanUrl
    val fragmentPart = if (hashIndex >= 0) cleanUrl.substring(hashIndex) else ""
    val separator =
      when {
        basePart.endsWith("?") || basePart.endsWith("&") -> ""
        basePart.contains('?') -> "&"
        else -> "?"
      }
    return "${basePart}${separator}t=${epochMs}${fragmentPart}"
  }

  fun formatVersionBadge(appVersion: String): String {
    val safeVersion = normalizeVersion(appVersion)
    return "Version: $safeVersion - Latest"
  }
}
