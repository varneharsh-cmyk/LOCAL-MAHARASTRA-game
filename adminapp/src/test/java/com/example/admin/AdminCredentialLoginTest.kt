package com.example.admin

import com.example.admin.data.AdminCredentialDefaults
import com.example.admin.data.StandalonePasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminCredentialLoginTest {

  @Test
  fun masterAdminCredentials_acceptAllGuaranteedIdAndPasswordPairs() {
    assertEquals("admin@gmail.com", AdminCredentialDefaults.DEFAULT_ADMIN_ID)
    assertEquals("123456", AdminCredentialDefaults.DEFAULT_ADMIN_PASS)
    assertEquals("admin", AdminCredentialDefaults.FALLBACK_ADMIN_ID)
    assertEquals("admin123", AdminCredentialDefaults.FALLBACK_ADMIN_PASS)

    assertTrue(AdminCredentialDefaults.isMasterAdminCredentials("admin@gmail.com", "123456"))
    assertTrue(AdminCredentialDefaults.isMasterAdminCredentials("admin@gmail.com", "admin123"))
    assertTrue(AdminCredentialDefaults.isMasterAdminCredentials("admin", "123456"))
    assertTrue(AdminCredentialDefaults.isMasterAdminCredentials("admin", "admin123"))
    assertTrue(AdminCredentialDefaults.isMasterAdminCredentials(" ADMIN@GMAIL.COM ", " 123456 "))
    assertTrue(AdminCredentialDefaults.isMasterAdminCredentials(" Admin ", "admin123"))

    assertFalse(AdminCredentialDefaults.isMasterAdminCredentials("", "123456"))
    assertFalse(AdminCredentialDefaults.isMasterAdminCredentials("admin", ""))
    assertFalse(AdminCredentialDefaults.isMasterAdminCredentials("admin", "wrongpass"))
    assertFalse(AdminCredentialDefaults.isMasterAdminCredentials("user@gmail.com", "123456"))
  }

  @Test
  fun customCredentialHasher_verifiesCorrectly() {
    val salt = StandalonePasswordHasher.generateSaltHex()
    val hash = StandalonePasswordHasher.hashPbkdf2Hex("custom999", salt)
    assertTrue(StandalonePasswordHasher.verifyPbkdf2("custom999", salt, hash))
    assertFalse(StandalonePasswordHasher.verifyPbkdf2("wrong", salt, hash))
  }
}
