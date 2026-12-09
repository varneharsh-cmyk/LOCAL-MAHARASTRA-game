package com.example

import com.example.model.ParityType
import com.example.model.RangeGroup
import com.example.model.RouletteRules
import com.example.model.TileColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouletteRulesTest {

  @Test
  fun singleNumberPayout_is35xBetAmount() {
    assertEquals(70L, RouletteRules.calculatePayoutForOutcome(7, mapOf(7 to 2L), 0L, 0L))
    assertEquals(350L, RouletteRules.calculatePayoutForOutcome(14, mapOf(14 to 10L), 0L, 0L))
    assertEquals(3500L, RouletteRules.calculatePayoutForOutcome(0, mapOf(0 to 100L), 0L, 0L))
  }

  @Test
  fun evenOddPayout_is2xTotalReturn_andZeroExcluded() {
    assertEquals(20L, RouletteRules.calculatePayoutForOutcome(2, emptyMap(), evenBet = 10L, oddBet = 0L))
    assertEquals(200L, RouletteRules.calculatePayoutForOutcome(35, emptyMap(), evenBet = 0L, oddBet = 100L))
    assertEquals(0L, RouletteRules.calculatePayoutForOutcome(0, emptyMap(), evenBet = 100L, oddBet = 100L))
  }

  @Test
  fun rangeBets_pay2xTotalReturn_andZeroLosesAllRanges() {
    val ranges = mapOf(RangeGroup.PART_1 to 10L, RangeGroup.PART_2 to 50L, RangeGroup.PART_3 to 100L)
    assertEquals(20L, RouletteRules.calculatePayoutForOutcome(1, emptyMap(), 0L, 0L, ranges))
    assertEquals(100L, RouletteRules.calculatePayoutForOutcome(18, emptyMap(), 0L, 0L, ranges))
    assertEquals(200L, RouletteRules.calculatePayoutForOutcome(36, emptyMap(), 0L, 0L, ranges))
    // 0 loses all three range bets
    assertEquals(0L, RouletteRules.calculatePayoutForOutcome(0, emptyMap(), 0L, 0L, ranges))
    assertNull(RouletteRules.rangeGroupFor(0))
  }

  @Test
  fun combinedNumberParityAndRangeBets_calculateExactBreakdownAndMaxWin() {
    val numberBets = mapOf(18 to 10L, 5 to 2L)
    val ranges = mapOf(RangeGroup.PART_2 to 100L)
    // If 18 lands: 10*35 (350) + Even 50*2 (100) + Part 2 100*2 (200) = 650
    val breakdown =
      RouletteRules.calculateBreakdownForOutcome(
        winningNumber = 18,
        numberBets = numberBets,
        evenBet = 50L,
        oddBet = 0L,
        rangeBets = ranges,
      )
    assertEquals(350L, breakdown.numberWin)
    assertEquals(100L, breakdown.parityWin)
    assertEquals(200L, breakdown.rangeWin)
    assertEquals(650L, breakdown.totalWin)

    val maxWin =
      RouletteRules.calculatePotentialMaxWin(
        numberBets = numberBets,
        evenBet = 50L,
        oddBet = 0L,
        rangeBets = ranges,
      )
    assertEquals(650L, maxWin)
  }

  @Test
  fun tileColors_matchStandardEuropeanRouletteRedBlackAndZero() {
    assertEquals(TileColor.EMERALD, RouletteRules.tileColorFor(0))
    // Standard European Red numbers
    val expectedRed = setOf(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)
    for (n in 1..36) {
      val expected = if (n in expectedRed) TileColor.RED else TileColor.SLATE
      assertEquals("Unexpected color for $n", expected, RouletteRules.tileColorFor(n))
    }
    assertEquals(ParityType.ZERO, RouletteRules.parityFor(0))
  }

  @Test
  fun redBlackBets_pay2xTotalReturn_andZeroLosesBoth() {
    // 1 is RED -> redBet 10 wins 20, blackBet loses
    assertEquals(
      20L,
      RouletteRules.calculatePayoutForOutcome(
        winningNumber = 1,
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 10L,
        blackBet = 100L,
      ),
    )
    // 22 is BLACK -> blackBet 100 wins 200
    assertEquals(
      200L,
      RouletteRules.calculatePayoutForOutcome(
        winningNumber = 22,
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 50L,
        blackBet = 100L,
      ),
    )
    // 0 (Green) loses both RED and BLACK
    assertEquals(
      0L,
      RouletteRules.calculatePayoutForOutcome(
        winningNumber = 0,
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 100L,
        blackBet = 100L,
      ),
    )
    // Combined breakdown + potentialMaxWin includes RED/BLACK
    val combinedBreakdown =
      RouletteRules.calculateBreakdownForOutcome(
        winningNumber = 18, // 18 is RED, EVEN, PART_2
        numberBets = mapOf(18 to 10L),
        evenBet = 50L,
        oddBet = 0L,
        rangeBets = mapOf(RangeGroup.PART_2 to 100L),
        redBet = 25L,
        blackBet = 0L,
      )
    assertEquals(50L, combinedBreakdown.colorWin)
    assertEquals(700L, combinedBreakdown.totalWin)
    assertEquals(
      700L,
      RouletteRules.calculatePotentialMaxWin(
        numberBets = mapOf(18 to 10L),
        evenBet = 50L,
        oddBet = 0L,
        rangeBets = mapOf(RangeGroup.PART_2 to 100L),
        redBet = 25L,
        blackBet = 0L,
      ),
    )
  }

  @Test
  fun startingBalance_isStrictlyZero() {
    assertEquals(0L, RouletteRules.STARTING_BALANCE)
  }

  @Test
  fun liveRoundAnalytics_ranksTop3AndComputesZeroBetSafeNumbers() {
    val aggregated =
      mapOf(
        17 to 4500L,
        8 to 2800L,
        24 to 1900L,
        3 to 500L,
        0 to 0L,
      )
    val analytics = RouletteRules.computeLiveRoundAnalytics(aggregated)
    assertEquals(3, analytics.top3HighestBetNumbers.size)
    assertEquals(17, analytics.top3HighestBetNumbers[0].number)
    assertEquals(4500L, analytics.top3HighestBetNumbers[0].totalBet)
    assertEquals(8, analytics.top3HighestBetNumbers[1].number)
    assertEquals(2800L, analytics.top3HighestBetNumbers[1].totalBet)
    assertEquals(24, analytics.top3HighestBetNumbers[2].number)
    assertEquals(1900L, analytics.top3HighestBetNumbers[2].totalBet)
    assertEquals(9700L, analytics.totalRoundStake)
    assertEquals(33, analytics.zeroBetSafeNumbers.size)
    assertEquals(true, analytics.zeroBetSafeNumbers.contains(0))
    assertEquals(false, analytics.zeroBetSafeNumbers.contains(17))
  }

  @Test
  fun pastResultsStats_computes20SpinColorEvenOddAndHotCold() {
    assertEquals(20, RouletteRules.MAX_HISTORY_SIZE)
    // 10 spins: 5 RED (1, 1, 3, 18, 36), 4 BLACK (2, 20, 22, 2), 1 GREEN (0)
    val sampleHistory = listOf(1, 1, 3, 18, 36, 2, 20, 22, 2, 0)
    val stats = RouletteRules.computePastResultsStats(sampleHistory)
    assertEquals(10, stats.totalSpins)
    assertEquals(5, stats.redCount)
    assertEquals(4, stats.blackCount)
    assertEquals(1, stats.greenCount)
    assertEquals(50, stats.redPercent)
    assertEquals(40, stats.blackPercent)
    assertEquals(10, stats.greenPercent)
    // Parity excludes 0: even = 18, 36, 2, 20, 22, 2 (6); odd = 1, 1, 3 (3)
    assertEquals(6, stats.evenCount)
    assertEquals(3, stats.oddCount)
    assertEquals(67, stats.evenPercent)
    assertEquals(33, stats.oddPercent)
    // Hot numbers: 1 (2x) and 2 (2x)
    assertEquals(2, stats.hotNumbers.first().count)
    assertEquals(true, stats.coldNumbers.none { it in sampleHistory })
  }

  @Test
  fun roundTimersAndBetSummary_matchConfiguredRules() {
    assertEquals(30, RouletteRules.DEFAULT_ROUND_DURATION_SECONDS)
    assertEquals(5, RouletteRules.BETTING_LOCK_THRESHOLD_SECONDS)
    assertEquals(4, RouletteRules.RESULT_BANNER_HOLD_SECONDS)
    assertEquals(
      "No Bets (Auto Watch)",
      RouletteRules.formatBetSummary(emptyMap(), 0L, 0L, emptyMap()),
    )
    val summary =
      RouletteRules.formatBetSummary(
        numberBets = mapOf(17 to 100L),
        evenBet = 50L,
        oddBet = 0L,
        rangeBets = mapOf(RangeGroup.PART_2 to 100L),
        redBet = 20L,
        blackBet = 0L,
      )
    assertEquals("#17 ₹100 • Even ₹50 • RED ₹20 • 13-24 ₹100", summary)
  }

  @Test
  fun liveUserStatusCounters_track25sWindowAndExactCounts() {
    assertEquals(25_000L, RouletteRules.LIVE_ONLINE_WINDOW_MS)
    assertEquals(5_000L, RouletteRules.LIVE_STATUS_EVALUATION_INTERVAL_MS)
    val now = 1_700_000_000_000L
    // Boundary: exactly 25_000ms ago is LIVE, 25_001ms ago is OFFLINE, null is OFFLINE
    assertEquals(true, RouletteRules.isPlayerLive(now - 25_000L, now))
    assertEquals(false, RouletteRules.isPlayerLive(now - 25_001L, now))
    assertEquals(false, RouletteRules.isPlayerLive(null, now))

    val counts =
      RouletteRules.computeUserStatusCounts(
        lastActiveTimesMs =
          listOf(
            now - 5_000L,  // live
            now - 25_000L, // live (inclusive boundary)
            now - 26_000L, // offline
            now - 90_000L, // offline
            null,          // offline
          ),
        nowEpochMs = now,
      )
    assertEquals(5, counts.totalCreatedIds)
    assertEquals(2, counts.liveOnlineUsers)
    assertEquals(3, counts.offlineUsers)
    assertEquals(counts.totalCreatedIds - counts.liveOnlineUsers, counts.offlineUsers)

    assertEquals("", RouletteRules.formatLastSeenRelative(null, now))
    assertEquals("45s ago", RouletteRules.formatLastSeenRelative(now - 45_000L, now))
    assertEquals("2m ago", RouletteRules.formatLastSeenRelative(now - 125_000L, now))
    assertEquals("3h ago", RouletteRules.formatLastSeenRelative(now - 10_800_000L, now))
  }

  @Test
  fun pickAutoWinningNumber_excludesUserFollowedNumbers_andRespectsAdminOverride() {
    val userFollowedExposures = mapOf(7 to 500L, 14 to 200L, 21 to 100L, 35 to 300L)
    val excluded = RouletteRules.computeAutoExcludedNumbers(userFollowedExposures)
    assertEquals(listOf(7, 14, 21, 35), excluded)

    // Pick across every index in remaining unbet pool — none of 7, 14, 21, 35 may ever be chosen
    val poolSize = 37 - excluded.size
    for (idx in 0 until poolSize) {
      val picked =
        RouletteRules.pickAutoWinningNumber(
          pendingNumberExposures = userFollowedExposures,
          forcedWinningNumber = null,
          randomIndex = { idx },
        )
      assertEquals(false, picked in excluded)
    }

    // Admin forced override bypasses the exclusion filter even if users bet on #14
    val forced =
      RouletteRules.pickAutoWinningNumber(
        pendingNumberExposures = userFollowedExposures,
        forcedWinningNumber = 14,
        randomIndex = { 0 },
      )
    assertEquals(14, forced)

    // When all 37 numbers have bets, pick strictly among the lowest-exposure numbers
    val fullBoardExposures =
      (0..36).associateWith { num -> if (num == 19 || num == 28) 10L else 500L }
    assertEquals(
      19,
      RouletteRules.pickAutoWinningNumber(fullBoardExposures, null) { 0 },
    )
    assertEquals(
      28,
      RouletteRules.pickAutoWinningNumber(fullBoardExposures, null) { 1 },
    )
  }

  @Test
  fun sessionBetHistory_tracksPendingAndSettlesWinsAndLosses() {
    val placedMap = mutableMapOf<String, Long>()
    val now = 1_700_000_000_000L
    val sessionId = RouletteRules.generateSessionId("rahul_99", now, "4321")
    val round1Pending =
      RouletteRules.buildPendingSessionBetsForRound(
        sessionId = sessionId,
        playerId = "rahul_99",
        playerName = "Rahul",
        roundNumber = 1L,
        numberBets = mapOf(17 to 100L, 8 to 50L),
        evenBet = 0L,
        oddBet = 40L,
        redBet = 0L,
        blackBet = 0L,
        rangeBets = emptyMap(),
        placedAtTimesMs = placedMap,
        nowEpochMs = now,
      )
    assertEquals(3, round1Pending.size)
    assertEquals(190L, RouletteRules.computeSessionBetTotals(round1Pending).totalBet)
    assertEquals(3, RouletteRules.computeSessionBetTotals(round1Pending).pendingCount)

    // Round 1 settles with #17 (ODD)
    val settledR1 =
      RouletteRules.settleSessionBetsForRound(
        existingSessionBets = round1Pending,
        roundNumber = 1L,
        winningNumber = 17,
        settledAtMs = now + 30_000L,
      )
    val totalsAfterR1 = RouletteRules.computeSessionBetTotals(settledR1)
    assertEquals(190L, totalsAfterR1.totalBet)
    assertEquals(3580L, totalsAfterR1.totalWon) // 100*35 + 40*2 = 3580
    assertEquals(0, totalsAfterR1.pendingCount)
    assertEquals(3, totalsAfterR1.settledCount)
    assertEquals(3390L, totalsAfterR1.netProfitLoss)

    // Place a Round 2 pending bet alongside settled Round 1 bets
    val r2PlacedMap = mutableMapOf<String, Long>()
    val round2Pending =
      RouletteRules.buildPendingSessionBetsForRound(
        sessionId = sessionId,
        playerId = "rahul_99",
        playerName = "Rahul",
        roundNumber = 2L,
        numberBets = mapOf(5 to 10L),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 0L,
        blackBet = 0L,
        rangeBets = emptyMap(),
        placedAtTimesMs = r2PlacedMap,
        nowEpochMs = now + 40_000L,
      )
    val combined = round2Pending + settledR1
    val totalsCombined = RouletteRules.computeSessionBetTotals(combined)
    assertEquals(200L, totalsCombined.totalBet)
    assertEquals(3580L, totalsCombined.totalWon)
    assertEquals(1, totalsCombined.pendingCount)
    assertEquals(3, totalsCombined.settledCount)
  }

  @Test
  fun quickChipDenominations_include1000AndLastRoundSnapshotTotals() {
    assertEquals(listOf(2L, 10L, 50L, 100L, 500L, 1000L), RouletteRules.CHIP_DENOMINATIONS)
    val snapshot =
      com.example.model.LastRoundBetSnapshot(
        numberBets = mapOf(7 to 100L, 18 to 50L),
        evenBet = 50L,
        redBet = 100L,
        rangeBets = mapOf(RangeGroup.PART_1 to 200L),
      )
    assertEquals(true, snapshot.isNotEmpty)
    assertEquals(500L, snapshot.totalStake)
    assertEquals(false, com.example.model.LastRoundBetSnapshot().isNotEmpty)
  }

  @Test
  fun validateBetPlacement_enforcesAntiCheatAndTimerLocks() {
    val ok =
      RouletteRules.validateBetPlacement(
        stakeToAdd = 100L,
        currentBalance = 500L,
        secondsRemaining = 12,
        isSpinning = false,
        isResultHold = false,
        isMaintenanceActive = false,
        isAccountBlocked = false,
        msSinceLastTap = 200L,
      )
    assertEquals(true, ok.isAllowed)
    assertNull(ok.rejection)

    assertEquals(
      com.example.model.BetValidationRejection.ACCOUNT_BLOCKED,
      RouletteRules.validateBetPlacement(100L, 500L, 12, false, false, false, true, 200L).rejection,
    )
    assertEquals(
      com.example.model.BetValidationRejection.MAINTENANCE_ACTIVE,
      RouletteRules.validateBetPlacement(100L, 500L, 12, false, false, true, false, 200L).rejection,
    )
    assertEquals(
      com.example.model.BetValidationRejection.ROUND_LOCKED_OR_SPINNING,
      RouletteRules.validateBetPlacement(100L, 500L, 5, false, false, false, false, 200L).rejection,
    )
    assertEquals(
      com.example.model.BetValidationRejection.ROUND_LOCKED_OR_SPINNING,
      RouletteRules.validateBetPlacement(100L, 500L, 20, true, false, false, false, 200L).rejection,
    )
    assertEquals(
      com.example.model.BetValidationRejection.DOUBLE_TAP_COOLDOWN,
      RouletteRules.validateBetPlacement(100L, 500L, 12, false, false, false, false, 40L).rejection,
    )
    assertEquals(
      com.example.model.BetValidationRejection.INSUFFICIENT_BALANCE,
      RouletteRules.validateBetPlacement(600L, 500L, 12, false, false, false, false, 200L).rejection,
    )
    assertEquals(
      com.example.model.BetValidationRejection.INVALID_AMOUNT,
      RouletteRules.validateBetPlacement(0L, 500L, 12, false, false, false, false, 200L).rejection,
    )
  }

  @Test
  fun winningColourForDigit_mapsAllZeroToNineDigitsCorrectly() {
    assertEquals("Red + Violet", RouletteRules.winningColourForDigit(0))
    assertEquals("Green", RouletteRules.winningColourForDigit(1))
    assertEquals("Red", RouletteRules.winningColourForDigit(2))
    assertEquals("Green", RouletteRules.winningColourForDigit(3))
    assertEquals("Red", RouletteRules.winningColourForDigit(4))
    assertEquals("Green + Violet", RouletteRules.winningColourForDigit(5))
    assertEquals("Red", RouletteRules.winningColourForDigit(6))
    assertEquals("Green", RouletteRules.winningColourForDigit(7))
    assertEquals("Red", RouletteRules.winningColourForDigit(8))
    assertEquals("Green", RouletteRules.winningColourForDigit(9))
  }
}
