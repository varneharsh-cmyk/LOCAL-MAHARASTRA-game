package com.example

import com.example.model.ApkReleaseHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApkReleaseHelperTest {

  @Test
  fun normalizeValidApkUrl_acceptsHttpsHttpAndRejectsUnsafeSchemes() {
    assertEquals(
      "https://cdn.example.com/Local_Maharashtra.apk",
      ApkReleaseHelper.normalizeValidApkUrl("  https://cdn.example.com/Local_Maharashtra.apk  "),
    )
    assertEquals(
      "http://downloads.example.com/app.apk",
      ApkReleaseHelper.normalizeValidApkUrl("http://downloads.example.com/app.apk"),
    )
    assertEquals(
      "https://drive.usercontent.google.com/download?id=1AbCdEfG&export=download&confirm=t",
      ApkReleaseHelper.normalizeValidApkUrl("drive.google.com/file/d/1AbCdEfG/view?usp=sharing"),
    )
    assertEquals(
      "https://www.dropbox.com/s/xyz/app.apk?dl=1",
      ApkReleaseHelper.normalizeValidApkUrl("https://www.dropbox.com/s/xyz/app.apk?dl=0"),
    )
    assertEquals(
      "https://raw.githubusercontent.com/user/repo/main/Local_Maharashtra.apk",
      ApkReleaseHelper.normalizeValidApkUrl("https://github.com/user/repo/blob/main/Local_Maharashtra.apk"),
    )
    assertNull(ApkReleaseHelper.normalizeValidApkUrl(""))
    assertNull(ApkReleaseHelper.normalizeValidApkUrl("   "))
    assertNull(ApkReleaseHelper.normalizeValidApkUrl("javascript:alert(1)"))
    assertNull(ApkReleaseHelper.normalizeValidApkUrl("file:///sdcard/app.apk"))
    assertNull(ApkReleaseHelper.normalizeValidApkUrl("https://evil.example.com/a b.apk"))
  }

  @Test
  fun buildCacheBustedApkUrl_alwaysAppendsTimestampCacheBuster() {
    val ts = 1764774000123L
    assertEquals(
      "https://cdn.example.com/Local_Maharashtra.apk?t=1764774000123",
      ApkReleaseHelper.buildCacheBustedApkUrl(
        "https://cdn.example.com/Local_Maharashtra.apk",
        ts,
      ),
    )
    assertEquals(
      "https://cdn.example.com/dl?file=lm.apk&t=1764774000123",
      ApkReleaseHelper.buildCacheBustedApkUrl(
        "https://cdn.example.com/dl?file=lm.apk",
        ts,
      ),
    )
    assertEquals(
      "https://cdn.example.com/dl?t=1764774000123#latest",
      ApkReleaseHelper.buildCacheBustedApkUrl(
        "https://cdn.example.com/dl#latest",
        ts,
      ),
    )
    assertNull(ApkReleaseHelper.buildCacheBustedApkUrl("javascript:alert(1)", ts))
  }

  @Test
  fun formatVersionBadge_usesAdminVersionOrDefault() {
    assertEquals("Version: v3.0 - Latest", ApkReleaseHelper.formatVersionBadge("v3.0"))
    assertEquals("Version: v1.0 - Latest", ApkReleaseHelper.formatVersionBadge("   "))
  }
}
