package com.example

import com.example.model.ReferralInviteHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferralInviteHelperTest {
  @Test
  fun deriveReferralCode_usesServerCodeOrPlayerOrUidFallback() {
    assertEquals(
      "VIP9999",
      ReferralInviteHelper.deriveReferralCode(" vip9999 ", "p1", "Rahul", "uid123456"),
    )
    assertEquals(
      "LM-RAHUL99",
      ReferralInviteHelper.deriveReferralCode(null, "rahul_99", "Rahul Patil", "uid123456"),
    )
    assertEquals(
      "LM-UID12345",
      ReferralInviteHelper.deriveReferralCode("", null, null, "uid123456789"),
    )
  }

  @Test
  fun buildPayload_formatsDynamicMessageAndNormalizesApkUrl() {
    val payload =
      ReferralInviteHelper.buildPayload(
        referralCode = "LM-RAHUL99",
        rawApkLink = "drive.google.com/file/d/ABC123/view?usp=sharing",
      )
    assertEquals(
      "https://drive.usercontent.google.com/download?id=ABC123&export=download&confirm=t",
      payload.apkLink,
    )
    assertEquals(
      "Play with me and earn rewards! Use my referral code: LM-RAHUL99 and download the app here: https://drive.usercontent.google.com/download?id=ABC123&export=download&confirm=t",
      payload.message,
    )
  }

  @Test
  fun socialDeepLinksAndFallbacks_encodeParametersCleanly() {
    val msg = "Play with me and earn rewards! Use my referral code: LM-RAHUL99 and download the app here: https://cdn.example.com/app.apk"
    val link = "https://cdn.example.com/app.apk"

    val waDeep = ReferralInviteHelper.buildWhatsAppDeepLink(msg)
    val waWeb = ReferralInviteHelper.buildWhatsAppWebFallbackUrl(msg)
    assertTrue(waDeep.startsWith("whatsapp://send?text="))
    assertTrue(waWeb.startsWith("https://api.whatsapp.com/send?text="))

    val tgDeep = ReferralInviteHelper.buildTelegramDeepLink(link, msg)
    val tgWeb = ReferralInviteHelper.buildTelegramWebFallbackUrl(link, msg)
    assertTrue(tgDeep.startsWith("tg://msg_url?url="))
    assertTrue(tgWeb.startsWith("https://t.me/share/url?url="))

    val fbUrl = ReferralInviteHelper.buildFacebookShareUrl(link, msg)
    assertTrue(fbUrl.startsWith("https://www.facebook.com/sharer/sharer.php?u="))
    assertTrue(fbUrl.contains("&quote="))
  }
}
