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
  fun topBetNumbersRanksCurrentRoundPendingDescendingLimit5() {
    val bets =
      listOf(
        AdminRoundBet("1", "p1", "A", 7, 200L, 4L, status = "PENDING"),
        AdminRoundBet("2", "p2", "B", 7, 300L, 4L, status = "PENDING"),
        AdminRoundBet("2b", "p1", "A", 7, 100L, 4L, status = "PENDING"), // duplicate user_id p1
        AdminRoundBet("3", "p1", "A", 17, 500L, 4L, status = "PENDING"),
        AdminRoundBet("4", "p3", "C", 0, 400L, 4L, status = "PENDING"),
        AdminRoundBet("5", "p4", "D", 12, 300L, 4L, status = "PENDING"),
        AdminRoundBet("6", "p5", "E", 25, 200L, 4L, status = "PENDING"),
        AdminRoundBet("7", "p6", "F", 33, 50L, 4L, status = "PENDING"), // 6th rank -> excluded by LIMIT 5
        AdminRoundBet("8", "p7", "G", 22, 999L, 3L, status = "PENDING"), // wrong round_id -> excluded
        AdminRoundBet("9", "p8", "H", 19, 999L, 4L, status = "SETTLED"), // non-PENDING -> excluded
      )
    val top = AdminDomainRules.computeTopBetNumbers(bets, currentRoundNumber = 4L)
    assertEquals(5, top.size)
    assertEquals(7, top[0].number)
    assertEquals(600L, top[0].totalAmount)
    assertEquals(2, top[0].bettorCount) // distinct users: p1, p2
    assertEquals(17, top[1].number)
    assertEquals(0, top[2].number)
    assertEquals(12, top[3].number)
    assertEquals(25, top[4].number)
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

  @Test
  fun autoExcludedNumbersTracksDistinctPendingCurrentRoundBets() {
    val bets =
      listOf(
        AdminRoundBet("1", "p1", "A", 3, 100L, 9L, status = "PENDING"),
        AdminRoundBet("2", "p2", "B", 11, 200L, 9L, status = "PENDING"),
        AdminRoundBet("3", "p3", "C", 24, 300L, 9L, status = "PENDING"),
        AdminRoundBet("4", "p4", "D", 32, 400L, 9L, status = "PENDING"),
        AdminRoundBet("5", "p5", "E", 11, 50L, 9L, status = "PENDING"), // duplicate number
        AdminRoundBet("6", "p6", "F", 5, 500L, 8L, status = "PENDING"), // wrong round
        AdminRoundBet("7", "p7", "G", 19, 500L, 9L, status = "SETTLED"), // settled
      )
    assertEquals(listOf(3, 11, 24, 32), AdminDomainRules.computeAutoExcludedNumbers(bets, 9L))
  }

  @Test
  fun activeSessionHistoryTracksLoggedInUsersUntilLogout() {
    val now = 1_700_000_050_000L
    val players =
      listOf(
        com.example.admin.data.AdminPlayer(
          id = "p_live",
          username = "Rahul",
          userId = "p_live",
          lastActiveMs = now - 3_000L,
          currentSessionId = "sess_rahul_1",
          loginTimestampMs = now - 120_000L,
          isLoggedIn = true,
        ),
        com.example.admin.data.AdminPlayer(
          id = "p_logged_out",
          username = "Amit",
          userId = "p_logged_out",
          lastActiveMs = 0L,
          currentSessionId = "",
          loginTimestampMs = 0L,
          isLoggedIn = false,
        ),
      )
    val sessionBets =
      listOf(
        com.example.admin.data.AdminSessionBet(
          betId = "r5_num_17",
          sessionId = "sess_rahul_1",
          playerId = "p_live",
          playerName = "Rahul",
          roundNumber = 5L,
          selectedLabel = "#17",
          selectedNumber = 17,
          betAmount = 100L,
          status = "WON",
          winAmount = 3500L,
          placedAtMs = now - 60_000L,
        ),
        com.example.admin.data.AdminSessionBet(
          betId = "r6_num_7",
          sessionId = "sess_rahul_1",
          playerId = "p_live",
          playerName = "Rahul",
          roundNumber = 6L,
          selectedLabel = "#7",
          selectedNumber = 7,
          betAmount = 50L,
          status = "LIVE / PENDING",
          winAmount = 0L,
          placedAtMs = now - 2_000L,
        ),
        com.example.admin.data.AdminSessionBet(
          betId = "r5_num_9",
          sessionId = "sess_amit_old",
          playerId = "p_logged_out",
          playerName = "Amit",
          roundNumber = 5L,
          selectedLabel = "#9",
          selectedNumber = 9,
          betAmount = 500L,
          status = "LOST",
          winAmount = 0L,
          placedAtMs = now - 80_000L,
        ),
      )

    val histories = AdminDomainRules.computeActiveSessionHistories(players, sessionBets, now)
    assertEquals(1, histories.size)
    val rahul = histories.first()
    assertEquals("p_live", rahul.playerId)
    assertEquals("sess_rahul_1", rahul.sessionId)
    assertTrue(rahul.isLive)
    assertEquals(150L, rahul.totalBet)
    assertEquals(3500L, rahul.totalWon)
    assertEquals(1, rahul.pendingCount)
    assertEquals(1, rahul.settledCount)
    assertEquals(3350L, rahul.netProfitLoss)
    // Pending bet sorts before settled past round bet
    assertEquals("r6_num_7", rahul.bets.first().betId)
  }

  @Test
  fun createUserDomainHelpers_validateDuplicatesReferralAndHashConsistency() {
    val existing =
      listOf(
        com.example.admin.data.AdminPlayer(
          id = "rahul_99",
          username = "Rahul 99",
          userId = "rahul_99",
          name = "Rahul 99",
        )
      )
    assertTrue(AdminDomainRules.hasDuplicatePlayer(existing, "rahul 99", "rahul_99"))
    assertTrue(AdminDomainRules.hasDuplicatePlayer(existing, "RAHUL 99", "rahul_99"))
    assertFalse(AdminDomainRules.hasDuplicatePlayer(existing, "Amit 01", "amit_01"))

    val code = AdminDomainRules.generateReferralCode("rahul_99", suffixOverride = "4829")
    assertEquals("LM-RAHUL94829", code)

    val iso = AdminDomainRules.formatIsoTimestamp(1_700_000_000_000L)
    assertTrue(iso.endsWith("Z"))
    assertTrue(iso.contains("2023-11-14"))

    val hash1 = StandalonePasswordHasher.hashSha256Hex("secret123", "salt-abc")
    val hash2 = StandalonePasswordHasher.hashSha256Hex("secret123", "salt-abc")
    assertEquals(64, hash1.length)
    assertEquals(hash1, hash2)
  }

  @Test
  fun computeDashboardAnalytics_calculatesLiveOnlineRoundCollectedAndDailyProfitLoss() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val now = 1_700_050_000_000L // 2023-11-15 in UTC
    val yesterday = now - 86_400_000L

    val players =
      listOf(
        com.example.admin.data.AdminPlayer(id = "u1", username = "User1", lastActiveMs = now - 5_000L),
        com.example.admin.data.AdminPlayer(id = "u2", username = "User2", lastActiveMs = now - 20_000L),
        com.example.admin.data.AdminPlayer(id = "u3", username = "User3", lastActiveMs = now - 90_000L),
      )
    val roundBets =
      listOf(
        AdminRoundBet("b1", "u1", "A", 7, 300L, 12L, status = "PENDING"),
        AdminRoundBet("b2", "u2", "B", 18, 200L, 12L, status = "PENDING"),
        AdminRoundBet("b3", "u3", "C", 3, 999L, 11L, status = "PENDING"),
      )
    val sessionBets =
      listOf(
        com.example.admin.data.AdminSessionBet(
          betId = "r12_num_7",
          sessionId = "s1",
          playerId = "u1",
          playerName = "A",
          roundNumber = 12L,
          selectedLabel = "#7",
          betAmount = 300L,
          status = "LIVE / PENDING",
        ),
        com.example.admin.data.AdminSessionBet(
          betId = "r12_out_red",
          sessionId = "s2",
          playerId = "u2",
          playerName = "B",
          roundNumber = 12L,
          selectedLabel = "RED",
          betAmount = 450L,
          status = "LIVE / PENDING",
        ),
      )
    val spins =
      listOf(
        com.example.admin.data.AdminSpinRecord(
          id = "sp1",
          roundNumber = 10L,
          winningNumber = 7,
          playerName = "A",
          totalBet = 2000L,
          payoutWon = 700L,
          createdAtMs = now - 10_000L,
        ),
        com.example.admin.data.AdminSpinRecord(
          id = "sp2",
          roundNumber = 11L,
          winningNumber = 12,
          playerName = "B",
          totalBet = 1500L,
          payoutWon = 500L,
          createdAtMs = now - 5_000L,
        ),
        com.example.admin.data.AdminSpinRecord(
          id = "sp_old",
          roundNumber = 9L,
          winningNumber = 0,
          playerName = "C",
          totalBet = 9999L,
          payoutWon = 9999L,
          createdAtMs = yesterday, // Previous UTC day -> excluded from today's totals
        ),
      )

    val summary =
      AdminDomainRules.computeDashboardAnalytics(
        players = players,
        roundBets = roundBets,
        sessionBets = sessionBets,
        recentSpins = spins,
        currentRoundNumber = 12L,
        nowMs = now,
        timeZone = utc,
      )

    assertEquals(2, summary.onlineUsersCount)
    assertEquals(750L, summary.currentRoundCollectedCoins) // max(500 roundBets, 750 sessionBets)
    assertEquals(1200L, summary.totalPaidOutTodayCoins)
    assertEquals(3500L, summary.totalCollectedTodayCoins)
    assertEquals(2300L, summary.netProfitLossTodayCoins)
  }

  @Test
  fun validateUpiIdAndNormalizeUrls_acceptValidInputsAndRejectInvalid() {
    assertEquals("merchant@okaxis", AdminDomainRules.validateUpiId("  merchant@okaxis  "))
    assertEquals("", AdminDomainRules.validateUpiId("   "))
    assertEquals(null, AdminDomainRules.validateUpiId("not-a-upi-id"))
    assertEquals(null, AdminDomainRules.validateUpiId("bad upi@okicici"))

    assertEquals(
      "https://example.com/qr.png",
      AdminDomainRules.normalizeWebOrApkUrl("example.com/qr.png", allowRelativeApk = false),
    )
    assertEquals(
      "https://drive.usercontent.google.com/download?id=abc123&export=download&confirm=t",
      AdminDomainRules.normalizeWebOrApkUrl("https://drive.google.com/file/d/abc123/view", allowRelativeApk = true),
    )
    assertEquals(null, AdminDomainRules.normalizeWebOrApkUrl("javascript:alert(1)", allowRelativeApk = false))
    assertEquals(null, AdminDomainRules.normalizeWebOrApkUrl("https://bad host/qr.png", allowRelativeApk = false))
  }

  @Test
  fun removePlayerById_deletesOnlyMatchingUser() {
    val players =
      listOf(
        com.example.admin.data.AdminPlayer(id = "rahul_99", username = "Rahul99"),
        com.example.admin.data.AdminPlayer(id = "amit_01", username = "Amit01"),
      )
    val remaining = AdminDomainRules.removePlayerById(players, "rahul_99")
    assertEquals(1, remaining.size)
    assertEquals("amit_01", remaining.first().id)
  }
}
