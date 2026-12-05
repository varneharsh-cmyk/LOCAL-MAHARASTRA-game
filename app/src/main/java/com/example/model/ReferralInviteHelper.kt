package com.example.model

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class InviteSharePayload(
  val referralCode: String,
  val apkLink: String,
  val message: String,
)

object ReferralInviteHelper {
  const val RTDB_BASE_URL = "https://local-maharastra-default-rtdb.firebaseio.com"

  fun deriveReferralCode(
    explicitServerCode: String?,
    activePlayerId: String?,
    activePlayerName: String?,
    firebaseUserId: String,
  ): String {
    val cleanExplicit =
      explicitServerCode
        ?.trim()
        ?.uppercase(Locale.US)
        ?.replace(Regex("[^A-Z0-9_-]"), "")
        .orEmpty()
    if (cleanExplicit.length >= 4) return cleanExplicit.take(16)

    val seedSource =
      listOfNotNull(activePlayerId, activePlayerName, firebaseUserId)
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()

    val cleanSeed =
      seedSource
        .uppercase(Locale.US)
        .replace(Regex("[^A-Z0-9]"), "")
        .take(8)
        .ifEmpty { "PLAYER" }

    return "LM-$cleanSeed"
  }

  fun buildInviteMessage(referralCode: String, apkLink: String): String {
    val safeCode = referralCode.trim().ifEmpty { "LM-PLAYER" }
    val safeLink = apkLink.trim()
    return if (safeLink.isNotEmpty()) {
      "Play with me and earn rewards! Use my referral code: $safeCode and download the app here: $safeLink"
    } else {
      "Play with me and earn rewards! Use my referral code: $safeCode"
    }
  }

  fun buildPayload(
    referralCode: String,
    rawApkLink: String,
  ): InviteSharePayload {
    val validApkLink = ApkReleaseHelper.normalizeValidApkUrl(rawApkLink).orEmpty()
    val safeCode = referralCode.trim().ifEmpty { "LM-PLAYER" }
    return InviteSharePayload(
      referralCode = safeCode,
      apkLink = validApkLink,
      message = buildInviteMessage(safeCode, validApkLink),
    )
  }

  fun encodeUriParam(value: String): String =
    URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

  fun buildWhatsAppDeepLink(message: String): String =
    "whatsapp://send?text=${encodeUriParam(message)}"

  fun buildWhatsAppWebFallbackUrl(message: String): String =
    "https://api.whatsapp.com/send?text=${encodeUriParam(message)}"

  fun buildTelegramDeepLink(apkLink: String, message: String): String {
    val shareUrl = apkLink.trim().ifEmpty { "https://t.me" }
    return "tg://msg_url?url=${encodeUriParam(shareUrl)}&text=${encodeUriParam(message)}"
  }

  fun buildTelegramWebFallbackUrl(apkLink: String, message: String): String {
    val shareUrl = apkLink.trim().ifEmpty { "https://t.me" }
    return "https://t.me/share/url?url=${encodeUriParam(shareUrl)}&text=${encodeUriParam(message)}"
  }

  fun buildFacebookShareUrl(apkLink: String, message: String): String {
    val cleanUrl = apkLink.trim()
    return if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
      "https://www.facebook.com/sharer/sharer.php?u=${encodeUriParam(cleanUrl)}&quote=${encodeUriParam(message)}"
    } else {
      "https://www.facebook.com/sharer/sharer.php?quote=${encodeUriParam(message)}"
    }
  }
}
