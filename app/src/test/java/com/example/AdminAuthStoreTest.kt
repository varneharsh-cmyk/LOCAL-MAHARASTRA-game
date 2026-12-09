package com.example

import com.example.data.AdminAuthDefaults
import com.example.data.AdminPasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminAuthStoreTest {

  @Test
  fun defaultAdminCredentials_matchExpectedValues() {
    assertEquals("admin@gmail.com", AdminAuthDefaults.DEFAULT_ADMIN_ID)
    assertEquals("123456", AdminAuthDefaults.DEFAULT_ADMIN_PASS)
    assertEquals("admin", AdminAuthDefaults.FALLBACK_ADMIN_ID)
    assertEquals("admin123", AdminAuthDefaults.FALLBACK_ADMIN_PASS)
    assertEquals("active", AdminAuthDefaults.SESSION_ACTIVE)
    assertTrue(com.example.data.AdminSessionState().isUnlocked)
  }

  @Test
  fun masterAdminLoginCheck_acceptsAllAllowedCombinationsImmediately() {
    assertTrue(AdminAuthDefaults.isMasterAdminCredentials("admin@gmail.com", "123456"))
    assertTrue(AdminAuthDefaults.isMasterAdminCredentials("admin@gmail.com", "admin123"))
    assertTrue(AdminAuthDefaults.isMasterAdminCredentials("admin", "123456"))
    assertTrue(AdminAuthDefaults.isMasterAdminCredentials("admin", "admin123"))
    assertTrue(AdminAuthDefaults.isMasterAdminCredentials("  ADMIN@GMAIL.COM ", " 123456 "))
    assertFalse(AdminAuthDefaults.isMasterAdminCredentials("admin@gmail.com", "wrong"))
    assertFalse(AdminAuthDefaults.isMasterAdminCredentials("other@gmail.com", "123456"))
    assertFalse(AdminAuthDefaults.isMasterAdminCredentials("", ""))
  }

  @Test
  fun passwordHasher_usesUniqueSaltAndVerifiesCorrectPassword() {
    val salt1 = AdminPasswordHasher.generateSaltHex()
    val salt2 = AdminPasswordHasher.generateSaltHex()
    assertNotEquals(salt1, salt2)

    val hash1 = AdminPasswordHasher.hashPasswordHex("123456", salt1)
    val hash2 = AdminPasswordHasher.hashPasswordHex("123456", salt2)
    assertNotEquals(hash1, hash2)

    assertTrue(AdminPasswordHasher.verifyPassword("123456", salt1, hash1))
    assertFalse(AdminPasswordHasher.verifyPassword("wrong", salt1, hash1))
    assertFalse(AdminPasswordHasher.verifyPassword("", salt1, hash1))
    assertFalse(AdminPasswordHasher.verifyPassword("123456", "", hash1))
  }
}
