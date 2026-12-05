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
    var trimmed = rawUrl.trim().trim('"', '\'')
    if (trimmed.isEmpty() || trimmed.length > 512) return null
    if (trimmed.any { it.isWhitespace() || it.code < 32 }) return null
    val lower = trimmed.lowercase()
    if (
      lower.startsWith("javascript:") ||
        lower.startsWith("data:") ||
        lower.startsWith("vbscript:") ||
        lower.startsWith("file:")
    ) {
      return null
    }
    if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
      if (Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+([/?#].*)?$").matches(trimmed)) {
        trimmed = "https://$trimmed"
      } else {
        return null
      }
    }
    val afterScheme = trimmed.substringAfter("://")
    if (afterScheme.isEmpty() || afterScheme.startsWith("/") || !afterScheme.contains(".")) return null

    val driveFileId =
      Regex("drive\\.google\\.com/file/d/([^/?#]+)", RegexOption.IGNORE_CASE)
        .find(trimmed)
        ?.groupValues
        ?.getOrNull(1)
        ?: Regex("drive\\.google\\.com/(?:open|uc)\\?(?:[^#]*&)?id=([^&#]+)", RegexOption.IGNORE_CASE)
          .find(trimmed)
          ?.groupValues
          ?.getOrNull(1)
    if (!driveFileId.isNullOrBlank()) {
      return "https://drive.usercontent.google.com/download?id=$driveFileId&export=download&confirm=t"
    }
    if (Regex("^https?://(www\\.)?dropbox\\.com/", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) {
      var updated = trimmed.replace(Regex("([?&])dl=0(&|$)", RegexOption.IGNORE_CASE), "$1dl=1$2")
      if (!Regex("[?&]dl=1", RegexOption.IGNORE_CASE).containsMatchIn(updated)) {
        updated += if (updated.contains("?")) "&dl=1" else "?dl=1"
      }
      return updated
    }
    val ghBlob =
      Regex("^https?://github\\.com/([^/]+)/([^/]+)/blob/(.+)$", RegexOption.IGNORE_CASE)
        .find(trimmed)
    if (ghBlob != null) {
      val (owner, repo, rest) = ghBlob.destructured
      return "https://raw.githubusercontent.com/$owner/$repo/$rest"
    }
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
