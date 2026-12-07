package com.example

import com.example.data.PlayerAuthRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerAuthRulesTest {

  @Test
  fun `derivePlayerId normalizes spaces and punctuation identically to Admin Panel`() {
    assertEquals("rahul_99", PlayerAuthRules.derivePlayerId("  Rahul 99! "))
    assertEquals("player-01", PlayerAuthRules.derivePlayerId("Player-01"))
    assertEquals("test_user", PlayerAuthRules.derivePlayerId("Test User"))
  }

  @Test
  fun `verifyPassword succeeds with admin SHA256 salt and hash`() {
    val salt = "0123456789abcdef0123456789abcdef"
    val hash = PlayerAuthRules.sha256Hex("secret123", salt)
    assertTrue(PlayerAuthRules.verifyPassword("secret123", hash, salt, ""))
    assertFalse(PlayerAuthRules.verifyPassword("wrongpass", hash, salt, ""))
    assertFalse(PlayerAuthRules.verifyPassword("", hash, salt, ""))
  }

  @Test
  fun `verifyPassword falls back to plain password when hash is absent`() {
    assertTrue(PlayerAuthRules.verifyPassword("pass1234", "", "", "pass1234"))
    assertFalse(PlayerAuthRules.verifyPassword("wrong", "", "", "pass1234"))
  }

  @Test
  fun `isFlagsBlocked detects blocked or inactive flags`() {
    assertFalse(
      PlayerAuthRules.isFlagsBlocked(
        isBlocked = false,
        hasIsActiveCamel = true,
        isActiveCamel = true,
        hasIsActiveSnake = true,
        isActiveSnake = true,
      )
    )
    assertTrue(
      PlayerAuthRules.isFlagsBlocked(
        isBlocked = true,
        hasIsActiveCamel = true,
        isActiveCamel = true,
        hasIsActiveSnake = true,
        isActiveSnake = true,
      )
    )
    assertTrue(
      PlayerAuthRules.isFlagsBlocked(
        isBlocked = false,
        hasIsActiveCamel = true,
        isActiveCamel = true,
        hasIsActiveSnake = true,
        isActiveSnake = false,
      )
    )
    assertTrue(
      PlayerAuthRules.isFlagsBlocked(
        isBlocked = false,
        hasIsActiveCamel = true,
        isActiveCamel = false,
        hasIsActiveSnake = false,
        isActiveSnake = true,
      )
    )
  }
}
