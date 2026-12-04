package com.example.model

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

enum class TileColor {
  EMERALD,
  RED,
  SLATE,
}

enum class ParityType {
  ZERO,
  EVEN,
  ODD,
}

enum class RangeGroup(val min: Int, val max: Int) {
  PART_1(1, 12),
  PART_2(13, 24),
  PART_3(25, 36);

  operator fun contains(number: Int): Boolean = number in min..max
}

data class PayoutBreakdown(
  val numberWin: Long = 0L,
  val parityWin: Long = 0L,
  val rangeWin: Long = 0L,
  val colorWin: Long = 0L,
) {
  val totalWin: Long
    get() = numberWin + parityWin + rangeWin + colorWin
}

data class NumberBetAggregate(
  val number: Int,
  val totalBet: Long,
)

data class LiveRoundAnalytics(
  val top3HighestBetNumbers: List<NumberBetAggregate> = emptyList(),
  val zeroBetSafeNumbers: List<Int> = (0..36).toList(),
  val lowestBetNumbers: List<NumberBetAggregate> = emptyList(),
  val totalRoundStake: Long = 0L,
)

data class HotNumberStat(
  val number: Int,
  val count: Int,
)

data class PastResultsStats(
  val totalSpins: Int = 0,
  val redCount: Int = 0,
  val blackCount: Int = 0,
  val greenCount: Int = 0,
  val evenCount: Int = 0,
  val oddCount: Int = 0,
  val redPercent: Int = 0,
  val blackPercent: Int = 0,
  val greenPercent: Int = 0,
  val evenPercent: Int = 0,
  val oddPercent: Int = 0,
  val hotNumbers: List<HotNumberStat> = emptyList(),
  val coldNumbers: List<Int> = emptyList(),
)

data class UserStatusCounts(
  val totalCreatedIds: Int = 0,
  val liveOnlineUsers: Int = 0,
  val offlineUsers: Int = 0,
)

object RouletteRules {
  const val STARTING_BALANCE = 0L
  const val DEFAULT_ROUND_DURATION_SECONDS = 30
  const val BETTING_LOCK_THRESHOLD_SECONDS = 5
  const val RESULT_BANNER_HOLD_SECONDS = 4
  const val LIVE_ONLINE_WINDOW_MS = 25_000L
  const val LIVE_STATUS_EVALUATION_INTERVAL_MS = 5_000L
  const val PLAYER_HEARTBEAT_INTERVAL_MS = 10_000L
  const val SINGLE_NUMBER_MULTIPLIER = 35L
  const val EVEN_ODD_MULTIPLIER = 2L
  const val RANGE_GROUP_MULTIPLIER = 2L
  const val COLOR_MULTIPLIER = 2L
  const val MAX_HISTORY_SIZE = 20
  const val POCKET_COUNT = 37

  val RED_NUMBERS: Set<Int> =
    setOf(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)

  val CHIP_DENOMINATIONS = listOf(2L, 10L, 20L, 50L, 100L, 500L)

  // Pockets ordered sequentially 0..36 with standard European RED/BLACK color coding
  val WHEEL_NUMBERS: List<Int> = (0..36).toList()

  private val indianFormatter: NumberFormat by lazy {
    NumberFormat.getNumberInstance(Locale("en", "IN"))
  }

  fun tileColorFor(number: Int): TileColor =
    when {
      number == 0 -> TileColor.EMERALD
      number in RED_NUMBERS -> TileColor.RED
      else -> TileColor.SLATE
    }

  fun parityFor(number: Int): ParityType =
    when {
      number == 0 -> ParityType.ZERO
      number % 2 == 0 -> ParityType.EVEN
      else -> ParityType.ODD
    }

  fun rangeGroupFor(number: Int): RangeGroup? =
    RangeGroup.entries.firstOrNull { number in it }

  /**
   * Single Number (0–36) pays 35x the bet amount.
   * Even or Odd pays 2x total return (1:1 profit; 0 does not count as Even or Odd).
   * Range Groups (1–12, 13–24, 25–36) pay 2x total return (1:1 profit; 0 loses).
   * RED or BLACK pays 2x total return (1:1 profit; 0 Green does not count as Red or Black).
   */
  fun calculateBreakdownForOutcome(
    winningNumber: Int,
    numberBets: Map<Int, Long>,
    evenBet: Long,
    oddBet: Long,
    rangeBets: Map<RangeGroup, Long> = emptyMap(),
    redBet: Long = 0L,
    blackBet: Long = 0L,
  ): PayoutBreakdown {
    val numberWin = (numberBets[winningNumber] ?: 0L) * SINGLE_NUMBER_MULTIPLIER
    val parityWin =
      when (parityFor(winningNumber)) {
        ParityType.EVEN -> evenBet * EVEN_ODD_MULTIPLIER
        ParityType.ODD -> oddBet * EVEN_ODD_MULTIPLIER
        ParityType.ZERO -> 0L
      }
    val winningRange = rangeGroupFor(winningNumber)
    val rangeWin =
      if (winningRange != null) {
        (rangeBets[winningRange] ?: 0L) * RANGE_GROUP_MULTIPLIER
      } else {
        0L
      }
    val colorWin =
      when (tileColorFor(winningNumber)) {
        TileColor.RED -> redBet * COLOR_MULTIPLIER
        TileColor.SLATE -> blackBet * COLOR_MULTIPLIER
        TileColor.EMERALD -> 0L
      }
    return PayoutBreakdown(
      numberWin = numberWin,
      parityWin = parityWin,
      rangeWin = rangeWin,
      colorWin = colorWin,
    )
  }

  fun calculatePayoutForOutcome(
    winningNumber: Int,
    numberBets: Map<Int, Long>,
    evenBet: Long,
    oddBet: Long,
    rangeBets: Map<RangeGroup, Long> = emptyMap(),
    redBet: Long = 0L,
    blackBet: Long = 0L,
  ): Long =
    calculateBreakdownForOutcome(
      winningNumber = winningNumber,
      numberBets = numberBets,
      evenBet = evenBet,
      oddBet = oddBet,
      rangeBets = rangeBets,
      redBet = redBet,
      blackBet = blackBet,
    ).totalWin

  /**
   * Computes the exact maximum payout possible across all 37 outcomes (0..36) for the current
   * combination of single-number, Even/Odd, 3-part Range (1–12, 13–24, 25–36), and RED/BLACK bets.
   */
  fun calculatePotentialMaxWin(
    numberBets: Map<Int, Long>,
    evenBet: Long,
    oddBet: Long,
    rangeBets: Map<RangeGroup, Long> = emptyMap(),
    redBet: Long = 0L,
    blackBet: Long = 0L,
  ): Long {
    var maxWin = 0L
    for (n in 0..36) {
      val payout =
        calculatePayoutForOutcome(n, numberBets, evenBet, oddBet, rangeBets, redBet, blackBet)
      if (payout > maxWin) {
        maxWin = payout
      }
    }
    return maxWin
  }

  fun computeLiveRoundAnalytics(aggregatedBets: Map<Int, Long>): LiveRoundAnalytics {
    val positiveEntries =
      (0..36)
        .mapNotNull { number ->
          val amount = aggregatedBets[number] ?: 0L
          if (amount > 0L) NumberBetAggregate(number, amount) else null
        }
    val top3 =
      positiveEntries
        .sortedWith(compareByDescending<NumberBetAggregate> { it.totalBet }.thenBy { it.number })
        .take(3)
    val zeroSafe = (0..36).filter { (aggregatedBets[it] ?: 0L) <= 0L }
    val lowest =
      positiveEntries
        .sortedWith(compareBy<NumberBetAggregate> { it.totalBet }.thenBy { it.number })
        .take(6)
    val totalStake = positiveEntries.sumOf { it.totalBet }
    return LiveRoundAnalytics(
      top3HighestBetNumbers = top3,
      zeroBetSafeNumbers = zeroSafe,
      lowestBetNumbers = lowest,
      totalRoundStake = totalStake,
    )
  }

  fun computePastResultsStats(history: List<Int>): PastResultsStats {
    val recent = history.filter { it in 0..36 }.take(MAX_HISTORY_SIZE)
    if (recent.isEmpty()) return PastResultsStats()

    val total = recent.size
    val redCount = recent.count { tileColorFor(it) == TileColor.RED }
    val blackCount = recent.count { tileColorFor(it) == TileColor.SLATE }
    val greenCount = recent.count { tileColorFor(it) == TileColor.EMERALD }

    val evenCount = recent.count { parityFor(it) == ParityType.EVEN }
    val oddCount = recent.count { parityFor(it) == ParityType.ODD }
    val parityTotal = (evenCount + oddCount).coerceAtLeast(1)

    val redPct = ((redCount * 100.0) / total).roundToInt().coerceIn(0, 100)
    val blackPct = ((blackCount * 100.0) / total).roundToInt().coerceIn(0, 100)
    val greenPct = (100 - redPct - blackPct).coerceIn(0, 100)

    val evenPct = if (evenCount + oddCount == 0) 0 else ((evenCount * 100.0) / parityTotal).roundToInt().coerceIn(0, 100)
    val oddPct = if (evenCount + oddCount == 0) 0 else (100 - evenPct).coerceIn(0, 100)

    val countsByNumber = recent.groupingBy { it }.eachCount()
    val hotNumbers =
      countsByNumber.entries
        .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
        .take(4)
        .map { HotNumberStat(it.key, it.value) }

    val coldNumbers =
      (0..36)
        .filter { !countsByNumber.containsKey(it) }
        .take(6)

    return PastResultsStats(
      totalSpins = total,
      redCount = redCount,
      blackCount = blackCount,
      greenCount = greenCount,
      evenCount = evenCount,
      oddCount = oddCount,
      redPercent = redPct,
      blackPercent = blackPct,
      greenPercent = greenPct,
      evenPercent = evenPct,
      oddPercent = oddPct,
      hotNumbers = hotNumbers,
      coldNumbers = coldNumbers,
    )
  }

  fun formatBetSummary(
    numberBets: Map<Int, Long>,
    evenBet: Long,
    oddBet: Long,
    rangeBets: Map<RangeGroup, Long>,
    redBet: Long = 0L,
    blackBet: Long = 0L,
  ): String {
    val parts = buildList {
      numberBets.entries
        .filter { it.key in 0..36 && it.value > 0L }
        .sortedBy { it.key }
        .forEach { (num, amt) -> add("#$num ${formatRupees(amt)}") }
      if (evenBet > 0L) add("Even ${formatRupees(evenBet)}")
      if (oddBet > 0L) add("Odd ${formatRupees(oddBet)}")
      if (redBet > 0L) add("RED ${formatRupees(redBet)}")
      if (blackBet > 0L) add("BLACK ${formatRupees(blackBet)}")
      rangeBets.entries
        .filter { it.value > 0L }
        .sortedBy { it.key.ordinal }
        .forEach { (group, amt) ->
          val label =
            when (group) {
              RangeGroup.PART_1 -> "1-12"
              RangeGroup.PART_2 -> "13-24"
              RangeGroup.PART_3 -> "25-36"
            }
          add("$label ${formatRupees(amt)}")
        }
    }
    if (parts.isEmpty()) return "No Bets (Auto Watch)"
    return parts.joinToString(" • ").take(235)
  }

  fun isPlayerLive(lastActiveEpochMs: Long?, nowEpochMs: Long): Boolean {
    if (lastActiveEpochMs == null || lastActiveEpochMs <= 0L) return false
    return (nowEpochMs - lastActiveEpochMs) <= LIVE_ONLINE_WINDOW_MS
  }

  fun computeUserStatusCounts(
    lastActiveTimesMs: List<Long?>,
    nowEpochMs: Long,
  ): UserStatusCounts {
    val total = lastActiveTimesMs.size
    val live = lastActiveTimesMs.count { isPlayerLive(it, nowEpochMs) }
    val offline = (total - live).coerceAtLeast(0)
    return UserStatusCounts(
      totalCreatedIds = total,
      liveOnlineUsers = live,
      offlineUsers = offline,
    )
  }

  fun formatLastSeenRelative(lastActiveEpochMs: Long?, nowEpochMs: Long): String {
    if (lastActiveEpochMs == null || lastActiveEpochMs <= 0L) return ""
    val diffSec = ((nowEpochMs - lastActiveEpochMs) / 1000L).coerceAtLeast(0L)
    return when {
      diffSec < 60L -> "${diffSec}s ago"
      diffSec < 3600L -> "${diffSec / 60L}m ago"
      diffSec < 86400L -> "${diffSec / 3600L}h ago"
      else -> "${diffSec / 86400L}d ago"
    }
  }

  fun formatRupees(amount: Long): String = "₹${indianFormatter.format(amount)}"
}
