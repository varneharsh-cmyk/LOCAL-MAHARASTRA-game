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
    assertEquals("admin", AdminAuthDefaults.DEFAULT_ADMIN_ID)
    assertEquals("admin123", AdminAuthDefaults.DEFAULT_ADMIN_PASS)
    assertEquals("active", AdminAuthDefaults.SESSION_ACTIVE)
  }

  @Test
  fun passwordHasher_usesUniqueSaltAndVerifiesCorrectPassword() {
    val salt1 = AdminPasswordHasher.generateSaltHex()
    val salt2 = AdminPasswordHasher.generateSaltHex()
    assertNotEquals(salt1, salt2)

    val hash1 = AdminPasswordHasher.hashPasswordHex("admin123", salt1)
    val hash2 = AdminPasswordHasher.hashPasswordHex("admin123", salt2)
    assertNotEquals(hash1, hash2)

    assertTrue(AdminPasswordHasher.verifyPassword("admin123", salt1, hash1))
    assertFalse(AdminPasswordHasher.verifyPassword("wrong", salt1, hash1))
    assertFalse(AdminPasswordHasher.verifyPassword("", salt1, hash1))
    assertFalse(AdminPasswordHasher.verifyPassword("admin123", "", hash1))
  }
}
