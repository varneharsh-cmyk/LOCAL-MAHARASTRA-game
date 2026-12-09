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

  @Test
  fun `default PlayerSession starts logged out and rejects empty credentials`() {
    val emptySession = com.example.data.PlayerSession()
    assertFalse(emptySession.isLoggedIn)
    assertEquals(0L, emptySession.initialBalance)
    assertEquals(0L, emptySession.initialWinningCoins)
    assertFalse(PlayerAuthRules.verifyPassword("", "hash", "salt", "pass123"))
    assertTrue(PlayerAuthRules.MISSING_FIELDS_MSG.isNotBlank())
  }

  @Test
  fun `RouletteUiState strictly defaults coins and winningCoins to 0 and ignores stale caches`() {
    val loadingState =
      com.example.viewmodel.RouletteUiState(
        profileWalletBalance = 999L,
        activePlayerId = "p1",
        lmPlayers = listOf(com.example.data.LmPlayer(id = "p1", username = "Rahul", balance = 500L)),
        rtdbSyncedLiveBalance = null,
        rtdbSyncedWinningCoins = null,
      )
    assertEquals(0L, loadingState.cloudWalletBalance)
    assertEquals(0L, loadingState.walletBalance)
    assertEquals(0L, loadingState.winningCoins)

    val negativeClamped =
      com.example.viewmodel.RouletteUiState(
        rtdbSyncedLiveBalance = -250L,
        rtdbSyncedWinningCoins = -100L,
      )
    assertEquals(0L, negativeClamped.cloudWalletBalance)
    assertEquals(0L, negativeClamped.walletBalance)
    assertEquals(0L, negativeClamped.winningCoins)

    val liveSynced =
      com.example.viewmodel.RouletteUiState(
        rtdbSyncedLiveBalance = 750L,
        rtdbSyncedWinningCoins = 350L,
      )
    assertEquals(750L, liveSynced.cloudWalletBalance)
    assertEquals(750L, liveSynced.walletBalance)
    assertEquals(350L, liveSynced.winningCoins)
  }
}
