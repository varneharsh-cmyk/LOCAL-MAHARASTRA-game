package com.example.admin

import com.example.admin.data.AdminDomainRules
import com.example.admin.data.AdminRoundBet
import com.example.admin.data.NumberColor
import com.example.admin.data.StandalonePasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminDomainRulesTest {
  @Test
  fun colorMappingMatchesRouletteRules() {
    assertEquals(NumberColor.GREEN, AdminDomainRules.getColor(0))
    assertEquals(NumberColor.RED, AdminDomainRules.getColor(1))
    assertEquals(NumberColor.BLACK, AdminDomainRules.getColor(2))
    assertEquals(NumberColor.RED, AdminDomainRules.getColor(36))
    assertEquals(NumberColor.BLACK, AdminDomainRules.getColor(35))
  }

  @Test
  fun liveThresholdEvaluates25SecondsCorrectly() {
    val now = 1_700_000_050_000L
    assertTrue(AdminDomainRules.isPlayerLive(now - 10_000L, now))
    assertTrue(AdminDomainRules.isPlayerLive(now - 25_000L, now))
    assertFalse(AdminDomainRules.isPlayerLive(now - 25_001L, now))
    assertFalse(AdminDomainRules.isPlayerLive(0L, now))
  }

  @Test
  fun topBetNumbersRanksCurrentRoundDescending() {
    val bets =
      listOf(
        AdminRoundBet("1", "p1", "A", 7, 200L, 4L),
        AdminRoundBet("2", "p2", "B", 7, 300L, 4L),
        AdminRoundBet("3", "p1", "A", 17, 450L, 4L),
        AdminRoundBet("4", "p3", "C", 0, 100L, 4L),
        AdminRoundBet("5", "p4", "D", 22, 999L, 3L),
      )
    val top = AdminDomainRules.computeTopBetNumbers(bets, currentRoundNumber = 4L)
    assertEquals(3, top.size)
    assertEquals(7, top[0].number)
    assertEquals(500L, top[0].totalAmount)
    assertEquals(2, top[0].bettorCount)
    assertEquals(17, top[1].number)
    assertEquals(0, top[2].number)
  }

  @Test
  fun defaultAdminCredentials_matchExpectedValues() {
    assertEquals("admin@gmail.com", com.example.admin.data.AdminCredentialDefaults.DEFAULT_ADMIN_ID)
    assertEquals("123456", com.example.admin.data.AdminCredentialDefaults.DEFAULT_ADMIN_PASS)
  }

  @Test
  fun pbkdf2PasswordVerificationSucceedsAndRejectsWrongPassword() {
    val salt = StandalonePasswordHasher.generateSaltHex()
    val hash = StandalonePasswordHasher.hashPbkdf2Hex("123456", salt)
    assertTrue(StandalonePasswordHasher.verifyPbkdf2("123456", salt, hash))
    assertFalse(StandalonePasswordHasher.verifyPbkdf2("wrongpass", salt, hash))
  }

  @Test
  fun liveBalanceAndSearchFilterWorkCorrectly() {
    assertEquals(700L, AdminDomainRules.computeLiveBalance(totalAddedBalance = 1000L, totalWithdrawn = 300L))
    assertEquals(950L, AdminDomainRules.computeLiveBalance(totalAddedBalance = 1000L, totalWithdrawn = 300L, gameNetDelta = 250L))
    assertEquals(0L, AdminDomainRules.computeLiveBalance(totalAddedBalance = 100L, totalWithdrawn = 300L))

    val now = 1_700_000_050_000L
    val players =
      listOf(
        com.example.admin.data.AdminPlayer(
          id = "rahul_99",
          username = "Rahul99",
          userId = "rahul_99",
          name = "Rahul Patil",
          lastActiveMs = now - 5_000L,
        ),
        com.example.admin.data.AdminPlayer(
          id = "amit_01",
          username = "Amit01",
          userId = "amit_01",
          name = "Amit Deshmukh",
          lastActiveMs = now - 60_000L,
        ),
      )

    val byName = AdminDomainRules.filterPlayers(players, com.example.admin.data.PlayerStatusFilter.ALL, "patil", now)
    assertEquals(1, byName.size)
    assertEquals("rahul_99", byName.first().id)

    val byId = AdminDomainRules.filterPlayers(players, com.example.admin.data.PlayerStatusFilter.OFFLINE_ONLY, "amit_01", now)
    assertEquals(1, byId.size)
    assertEquals("amit_01", byId.first().id)
  }
}
