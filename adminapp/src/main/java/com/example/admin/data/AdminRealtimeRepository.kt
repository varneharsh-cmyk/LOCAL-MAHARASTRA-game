package com.example.admin.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class PlayerStatusFilter {
  ALL,
  LIVE_ONLY,
  OFFLINE_ONLY,
}

enum class NumberColor {
  GREEN,
  RED,
  BLACK,
}

enum class AdminRoundPhase {
  BETTING_OPEN,
  BETS_LOCKED,
  SPINNING,
  PAUSED,
}

data class AdminRoundCycleState(
  val roundNumber: Long,
  val bettingSecondsRemaining: Int,
  val spinSecondsRemaining: Int,
  val phase: AdminRoundPhase,
  val betDurationSeconds: Int,
  val spinDurationSeconds: Int = 8,
)

data class AdminGameSettings(
  val gameEnabled: Boolean = true,
  val maintenanceMode: Boolean = false,
  val maintenanceMessage: String = "",
  val roundDurationSeconds: Int = 30,
  val mode: String = "AUTO",
  val forcedWinningNumber: Int? = null,
  val lockedNumbers: List<Int> = emptyList(),
  val roundNumber: Long = 1L,
  val roundStartedAtMs: Long = System.currentTimeMillis(),
  val announcementText: String = "",
  val lastWinningNumber: Int? = null,
  val lastWinningRoundNumber: Long = 0L,
)

data class AdminAppRelease(
  val latestApkUrl: String = "",
  val appVersion: String = "v3.1",
)

data class AdminPaymentInfo(
  val upiId: String = "",
  val qrCodeUrl: String = "",
)

data class AdminPlayer(
  val id: String,
  val username: String,
  val userId: String = id,
  val name: String = username,
  val password: String = "",
  val passwordHash: String = "",
  val passwordSalt: String = "",
  val balance: Long = 0L,
  val liveBalance: Long = balance,
  val totalDeposited: Long = 0L,
  val totalAddedBalance: Long = totalDeposited,
  val totalWithdrawn: Long = 0L,
  val totalCoinsBet: Long = 0L,
  val settledCoinsBet: Long = totalCoinsBet,
  val totalWinningCoins: Long = 0L,
  val hasExplicitWinningCoins: Boolean = false,
  val lastSpinWinningCoins: Long? = null,
  val lastSpinRoundId: Long = 0L,
  val lastActiveMs: Long = 0L,
  val createdAtMs: Long = 0L,
  val updatedAtMs: Long = 0L,
  val currentSessionId: String = "",
  val loginTimestampMs: Long = 0L,
  val isLoggedIn: Boolean = false,
  val role: String = "user",
  val referralCode: String = "",
  val isActive: Boolean = true,
  val forceLogoutAtMs: Long = 0L,
  val createdAtIso: String = "",
)

data class AdminRoundBet(
  val id: String,
  val playerId: String,
  val playerName: String,
  val number: Int,
  val amount: Long,
  val roundNumber: Long,
  val status: String = "PENDING",
)

data class AdminLiveBet(
  val betId: String,
  val userId: String,
  val username: String,
  val target: String,
  val targetType: String,
  val selectedNumber: Int? = null,
  val amount: Long = 0L,
  val winAmount: Long = 0L,
  val roundId: Long = 1L,
  val timestampMs: Long = 0L,
  val status: String = "PENDING",
)

data class AdminSessionBet(
  val betId: String,
  val sessionId: String,
  val playerId: String,
  val playerName: String,
  val roundNumber: Long,
  val selectedLabel: String,
  val selectedNumber: Int? = null,
  val betType: String = "number",
  val betAmount: Long = 0L,
  val status: String = "LIVE / PENDING",
  val winAmount: Long = 0L,
  val winningNumber: Int? = null,
  val placedAtMs: Long = 0L,
  val settledAtMs: Long = 0L,
  val updatedAtMs: Long = 0L,
)

data class ActiveSessionSummary(
  val sessionId: String,
  val playerId: String,
  val playerName: String,
  val userId: String,
  val isLive: Boolean,
  val loginTimestampMs: Long,
  val totalBet: Long,
  val totalWon: Long,
  val pendingCount: Int,
  val settledCount: Int,
  val bets: List<AdminSessionBet>,
) {
  val netProfitLoss: Long
    get() = totalWon - totalBet
}

data class AdminSpinRecord(
  val id: String,
  val winningNumber: Int,
  val roundNumber: Long,
  val totalBet: Long,
  val payoutWon: Long,
  val playerName: String,
  val createdAtMs: Long,
)

data class NumberBetSummary(
  val number: Int,
  val totalAmount: Long,
  val bettorCount: Int,
)

data class UserStatusCounts(
  val totalIds: Int = 0,
  val liveOnline: Int = 0,
  val offline: Int = 0,
)

data class AdminAnalyticsSummary(
  val onlineUsersCount: Int = 0,
  val currentRoundCollectedCoins: Long = 0L,
  val allTimeTotalCoinsBet: Long = 0L,
  val totalPaidOutTodayCoins: Long = 0L,
  val totalCollectedTodayCoins: Long = 0L,
) {
  val netProfitLossTodayCoins: Long
    get() = totalCollectedTodayCoins - totalPaidOutTodayCoins
}

data class LatestColorResult(
  val periodId: Long = 1L,
  val winningNumber: Int = 0,
  val winningColour: String = "Red + Violet",
  val announcementTitle: String = "Official Winning Result",
  val timestampMs: Long = 0L,
)

data class AdminSnapshot(
  val settings: AdminGameSettings = AdminGameSettings(),
  val appRelease: AdminAppRelease = AdminAppRelease(),
  val paymentInfo: AdminPaymentInfo = AdminPaymentInfo(),
  val latestResult: LatestColorResult? = null,
  val players: List<AdminPlayer> = emptyList(),
  val roundBets: List<AdminRoundBet> = emptyList(),
  val liveBets: List<AdminLiveBet> = emptyList(),
  val betHistoryEntries: List<AdminLiveBet> = emptyList(),
  val sessionBets: List<AdminSessionBet> = emptyList(),
  val recentSpins: List<AdminSpinRecord> = emptyList(),
)

object AdminDomainRules {
  const val LIVE_THRESHOLD_MS = 25_000L
  const val SESSION_MAX_AGE_MS = 12L * 3600_000L
  private val RED_NUMBERS =
    setOf(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)
  private val indiaLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()

  fun getColor(number: Int): NumberColor =
    when {
      number == 0 -> NumberColor.GREEN
      number in RED_NUMBERS -> NumberColor.RED
      else -> NumberColor.BLACK
    }

  fun winningColourForDigit(number: Int): String =
    when (number) {
      0 -> "Red + Violet"
      5 -> "Green + Violet"
      1, 3, 7, 9 -> "Green"
      2, 4, 6, 8 -> "Red"
      else -> if (number % 2 == 0) "Red" else "Green"
    }

  fun formatRupees(amount: Long): String {
    val formatter = NumberFormat.getNumberInstance(indiaLocale)
    return if (amount < 0L) "-₹${formatter.format(-amount)}" else "₹${formatter.format(amount)}"
  }

  fun formatPts(amount: Long): String {
    val formatter = NumberFormat.getNumberInstance(indiaLocale)
    return if (amount < 0L) "-${formatter.format(-amount)} Pts" else "${formatter.format(amount)} Pts"
  }

  fun computeRoundCycleState(settings: AdminGameSettings, nowMs: Long): AdminRoundCycleState {
    val dur = settings.roundDurationSeconds.coerceIn(10, 300)
    val phase2Sec = 8
    val cycleSec = dur + phase2Sec
    val rawDiffMs = nowMs - settings.roundStartedAtMs
    val isPreNextCycle = rawDiffMs < 0L && -rawDiffMs <= phase2Sec * 1000L
    val elapsedSec = (rawDiffMs.coerceAtLeast(0L) / 1000L).toInt()
    val cyclesPassed = if (isPreNextCycle) 0 else elapsedSec / cycleSec
    val posInCycle = if (isPreNextCycle) dur else (elapsedSec % cycleSec)
    val effectiveRound = (settings.roundNumber + cyclesPassed).coerceAtLeast(1L)
    val isPhase2 = isPreNextCycle || posInCycle >= dur
    val bettingRemaining = if (isPhase2) 0 else (dur - posInCycle).coerceIn(1, dur)
    val spinRemaining =
      when {
        isPreNextCycle -> ((-rawDiffMs + 999L) / 1000L).toInt().coerceIn(1, phase2Sec)
        isPhase2 -> (cycleSec - posInCycle).coerceIn(1, phase2Sec)
        else -> 0
      }
    val phase =
      when {
        !settings.gameEnabled || settings.maintenanceMode -> AdminRoundPhase.PAUSED
        isPhase2 -> AdminRoundPhase.SPINNING
        bettingRemaining <= 5 -> AdminRoundPhase.BETS_LOCKED
        else -> AdminRoundPhase.BETTING_OPEN
      }
    return AdminRoundCycleState(
      roundNumber = effectiveRound,
      bettingSecondsRemaining = bettingRemaining,
      spinSecondsRemaining = spinRemaining,
      phase = phase,
      betDurationSeconds = dur,
      spinDurationSeconds = phase2Sec,
    )
  }

  fun computeEffectiveRoundNumber(settings: AdminGameSettings, nowMs: Long): Long =
    computeRoundCycleState(settings, nowMs).roundNumber

  fun derivePlayerId(username: String): String {
    return username
      .trim()
      .lowercase(Locale.US)
      .replace(Regex("[^a-z0-9_-]+"), "_")
      .trim('_')
      .take(64)
  }

  private val referralRandom = SecureRandom()

  fun generateReferralCode(usernameOrId: String, suffixOverride: String? = null): String {
    val cleanPrefix =
      usernameOrId
        .trim()
        .uppercase(Locale.US)
        .replace(Regex("[^A-Z0-9]"), "")
        .take(6)
        .ifEmpty { "PLAYER" }
    val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    val suffix =
      suffixOverride?.takeIf { it.isNotBlank() }
        ?: buildString(4) {
          repeat(4) { append(alphabet[referralRandom.nextInt(alphabet.length)]) }
        }
    return "LM-$cleanPrefix$suffix"
  }

  fun hasDuplicatePlayer(
    players: List<AdminPlayer>,
    rawUsername: String,
    derivedId: String,
  ): Boolean {
    val cleanName = rawUsername.trim()
    return players.any { p ->
      p.id.equals(derivedId, ignoreCase = true) ||
        p.userId.trim().equals(derivedId, ignoreCase = true) ||
        p.username.trim().equals(cleanName, ignoreCase = true)
    }
  }

  fun formatIsoTimestamp(epochMs: Long): String {
    val safeMs = if (epochMs > 0L) epochMs else System.currentTimeMillis()
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date(safeMs))
  }

  fun isPlayerLive(lastActiveMs: Long, nowMs: Long): Boolean {
    if (lastActiveMs <= 0L) return false
    val diff = nowMs - lastActiveMs
    return diff in -5_000L..LIVE_THRESHOLD_MS
  }

  fun isPlayerSessionActive(player: AdminPlayer, nowMs: Long): Boolean {
    if (player.currentSessionId.isBlank()) return false
    if (!player.isLoggedIn && !isPlayerLive(player.lastActiveMs, nowMs)) return false
    if (player.loginTimestampMs > 0L && (nowMs - player.loginTimestampMs) > SESSION_MAX_AGE_MS) {
      return false
    }
    return true
  }

  fun computeActiveSessionHistories(
    players: List<AdminPlayer>,
    sessionBets: List<AdminSessionBet>,
    nowMs: Long,
  ): List<ActiveSessionSummary> {
    val activePlayers = players.filter { isPlayerSessionActive(it, nowMs) }
    if (activePlayers.isEmpty()) return emptyList()

    val betsBySession = sessionBets.groupBy { it.sessionId }
    return activePlayers
      .map { player ->
        val rawBets = betsBySession[player.currentSessionId].orEmpty()
        val sortedBets =
          rawBets.sortedWith(
            compareByDescending<AdminSessionBet> {
              it.status.contains("PENDING", ignoreCase = true)
            }
              .thenByDescending { it.roundNumber }
              .thenByDescending { it.placedAtMs }
              .thenByDescending { it.updatedAtMs }
          )
        val totalBet = sortedBets.sumOf { it.betAmount.coerceAtLeast(0L) }
        val totalWon = sortedBets.sumOf { it.winAmount.coerceAtLeast(0L) }
        val pendingCount = sortedBets.count { it.status.contains("PENDING", ignoreCase = true) }
        val settledCount = (sortedBets.size - pendingCount).coerceAtLeast(0)
        ActiveSessionSummary(
          sessionId = player.currentSessionId,
          playerId = player.id,
          playerName = player.username.ifBlank { player.name.ifBlank { player.id } },
          userId = player.userId.ifBlank { player.id },
          isLive = isPlayerLive(player.lastActiveMs, nowMs),
          loginTimestampMs = player.loginTimestampMs,
          totalBet = totalBet,
          totalWon = totalWon,
          pendingCount = pendingCount,
          settledCount = settledCount,
          bets = sortedBets,
        )
      }
      .sortedWith(
        compareByDescending<ActiveSessionSummary> { it.pendingCount > 0 }
          .thenByDescending { it.isLive }
          .thenByDescending { it.bets.firstOrNull()?.placedAtMs ?: it.loginTimestampMs }
      )
  }

  fun formatLastSeen(lastActiveMs: Long, nowMs: Long): String {
    if (lastActiveMs <= 0L) return "Never active"
    val diffSec = ((nowMs - lastActiveMs).coerceAtLeast(0L)) / 1000L
    return when {
      diffSec < 60L -> "${diffSec}s ago"
      diffSec < 3600L -> "${diffSec / 60L}m ago"
      diffSec < 86_400L -> "${diffSec / 3600L}h ago"
      else -> "${diffSec / 86_400L}d ago"
    }
  }

  fun computeTopBetNumbers(
    bets: List<AdminRoundBet>,
    currentRoundNumber: Long,
    liveBets: List<AdminLiveBet> = emptyList(),
  ): List<NumberBetSummary> {
    val grouped = mutableMapOf<Int, MutableList<Pair<String, Long>>>()
    val seenPlayerNumber = mutableSetOf<String>()

    liveBets
      .filter {
        it.roundId == currentRoundNumber &&
          it.selectedNumber != null &&
          it.selectedNumber in 0..36 &&
          it.amount > 0L
      }
      .forEach { lb ->
        val num = lb.selectedNumber ?: return@forEach
        val uid = lb.userId.trim().ifBlank { lb.username.trim() }
        if (uid.isNotEmpty()) seenPlayerNumber.add("${uid}_num_$num")
        grouped.getOrPut(num) { mutableListOf() }.add(uid to lb.amount)
      }

    bets
      .filter {
        it.roundNumber == currentRoundNumber &&
          it.status.trim().equals("PENDING", ignoreCase = true) &&
          it.number in 0..36 &&
          it.amount > 0L
      }
      .forEach { rb ->
        val uid = rb.playerId.trim().ifBlank { rb.playerName.trim() }
        val key = "${uid}_num_${rb.number}"
        if (seenPlayerNumber.add(key)) {
          grouped.getOrPut(rb.number) { mutableListOf() }.add(uid to rb.amount)
        }
      }

    if (grouped.isEmpty()) return emptyList()
    return grouped
      .map { (number, entries) ->
        NumberBetSummary(
          number = number,
          totalAmount = entries.sumOf { it.second },
          bettorCount = entries.map { it.first }.filter { it.isNotEmpty() }.distinct().size,
        )
      }
      .sortedWith(compareByDescending<NumberBetSummary> { it.totalAmount }.thenBy { it.number })
      .take(5)
  }

  fun computeAutoExcludedNumbers(
    bets: List<AdminRoundBet>,
    currentRoundNumber: Long,
    liveBets: List<AdminLiveBet> = emptyList(),
  ): List<Int> {
    val fromRound =
      bets
        .filter {
          it.roundNumber == currentRoundNumber &&
            it.status.trim().equals("PENDING", ignoreCase = true) &&
            it.number in 0..36 &&
            it.amount > 0L
        }
        .map { it.number }
    val fromLive =
      liveBets
        .filter {
          it.roundId == currentRoundNumber &&
            it.status.contains("PENDING", ignoreCase = true) &&
            it.selectedNumber != null &&
            it.selectedNumber in 0..36 &&
            it.amount > 0L
        }
        .mapNotNull { it.selectedNumber }
    return (fromRound + fromLive).distinct().sorted()
  }

  fun computeLiveBalance(
    totalAddedBalance: Long,
    totalWithdrawn: Long,
    gameNetDelta: Long = 0L,
  ): Long = (totalAddedBalance - totalWithdrawn + gameNetDelta).coerceAtLeast(0L)

  fun enrichPlayersWithBetAnalytics(
    players: List<AdminPlayer>,
    liveBets: List<AdminLiveBet>,
    betHistoryEntries: List<AdminLiveBet>,
    currentRoundNumber: Long,
  ): List<AdminPlayer> {
    val pendingByUser = mutableMapOf<String, Long>()
    val settledBetByUser = mutableMapOf<String, Long>()
    val settledWinByUser = mutableMapOf<String, Long>()
    val latestRoundByUser = mutableMapOf<String, Long>()
    val latestWinByUser = mutableMapOf<String, Long>()
    val seenSettledKeys = mutableSetOf<String>()

    liveBets
      .filter { it.roundId == currentRoundNumber && it.status.contains("PENDING", ignoreCase = true) && it.amount > 0L }
      .forEach { lb ->
        val uid = lb.userId.trim()
        if (uid.isNotEmpty()) {
          pendingByUser[uid] = (pendingByUser[uid] ?: 0L) + lb.amount
        }
      }

    (betHistoryEntries + liveBets)
      .filter { !it.status.contains("PENDING", ignoreCase = true) && it.amount > 0L }
      .forEach { item ->
        val uid = item.userId.trim()
        if (uid.isEmpty()) return@forEach
        val dedup = "${uid}__${item.roundId}__${item.target}"
        if (!seenSettledKeys.add(dedup)) return@forEach
        settledBetByUser[uid] = (settledBetByUser[uid] ?: 0L) + item.amount.coerceAtLeast(0L)
        settledWinByUser[uid] = (settledWinByUser[uid] ?: 0L) + item.winAmount.coerceAtLeast(0L)
        val prevRound = latestRoundByUser[uid] ?: 0L
        if (item.roundId > prevRound) {
          latestRoundByUser[uid] = item.roundId
          latestWinByUser[uid] = item.winAmount.coerceAtLeast(0L)
        } else if (item.roundId == prevRound && item.roundId > 0L) {
          latestWinByUser[uid] = (latestWinByUser[uid] ?: 0L) + item.winAmount.coerceAtLeast(0L)
        }
      }

    return players.map { p ->
      val uid = p.userId.ifBlank { p.id }
      val pending = pendingByUser[uid] ?: pendingByUser[p.id] ?: 0L
      val settledBet = maxOf(p.settledCoinsBet, settledBetByUser[uid] ?: settledBetByUser[p.id] ?: 0L)
      val totalBet = settledBet + pending
      val totalWin =
        if (p.hasExplicitWinningCoins) p.totalWinningCoins.coerceAtLeast(0L)
        else maxOf(p.totalWinningCoins, settledWinByUser[uid] ?: settledWinByUser[p.id] ?: 0L).coerceAtLeast(0L)
      val histLatestRound = latestRoundByUser[uid] ?: latestRoundByUser[p.id] ?: 0L
      val resolvedLastWin =
        when {
          p.liveBalance <= 0L && totalWin == 0L -> 0L
          p.lastSpinRoundId > 0L && p.lastSpinRoundId >= histLatestRound -> p.lastSpinWinningCoins
          histLatestRound > 0L -> latestWinByUser[uid] ?: latestWinByUser[p.id] ?: 0L
          else -> p.lastSpinWinningCoins
        }
      val resolvedLastRound = maxOf(p.lastSpinRoundId, histLatestRound)
      p.copy(
        totalCoinsBet = totalBet,
        settledCoinsBet = settledBet,
        totalWinningCoins = totalWin,
        lastSpinWinningCoins = resolvedLastWin,
        lastSpinRoundId = resolvedLastRound,
      )
    }
  }

  fun computeDashboardAnalytics(
    players: List<AdminPlayer>,
    roundBets: List<AdminRoundBet>,
    sessionBets: List<AdminSessionBet>,
    recentSpins: List<AdminSpinRecord>,
    currentRoundNumber: Long,
    nowMs: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
    liveBets: List<AdminLiveBet> = emptyList(),
  ): AdminAnalyticsSummary {
    val onlineCount = players.count { isPlayerLive(it.lastActiveMs, nowMs) }
    val liveRoundBetSum =
      liveBets
        .filter { it.roundId == currentRoundNumber && it.amount > 0L }
        .sumOf { it.amount }
    val roundBetSum =
      roundBets
        .filter {
          it.roundNumber == currentRoundNumber &&
            it.status.trim().equals("PENDING", ignoreCase = true) &&
            it.amount > 0L
        }
        .sumOf { it.amount }
    val sessionPendingSum =
      sessionBets
        .filter {
          it.roundNumber == currentRoundNumber &&
            it.status.contains("PENDING", ignoreCase = true) &&
            it.betAmount > 0L
        }
        .sumOf { it.betAmount }
    val currentRoundCollected = maxOf(liveRoundBetSum, roundBetSum, sessionPendingSum)

    val allPendingFromLive =
      liveBets
        .filter { it.status.contains("PENDING", ignoreCase = true) && it.amount > 0L }
        .sumOf { it.amount }
    val usersAllTimeBet = players.sumOf { it.totalCoinsBet.coerceAtLeast(0L) }
    val spinsAllTimeBet = recentSpins.sumOf { it.totalBet.coerceAtLeast(0L) } + allPendingFromLive
    val allTimeBet = maxOf(usersAllTimeBet, spinsAllTimeBet, currentRoundCollected)

    val calNow = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
    val todayYear = calNow.get(Calendar.YEAR)
    val todayDay = calNow.get(Calendar.DAY_OF_YEAR)
    val calSpin = Calendar.getInstance(timeZone)

    var paidOutToday = 0L
    var collectedToday = 0L
    recentSpins.forEach { spin ->
      if (spin.createdAtMs > 0L) {
        calSpin.timeInMillis = spin.createdAtMs
        if (
          calSpin.get(Calendar.YEAR) == todayYear &&
            calSpin.get(Calendar.DAY_OF_YEAR) == todayDay
        ) {
          paidOutToday += spin.payoutWon.coerceAtLeast(0L)
          collectedToday += spin.totalBet.coerceAtLeast(0L)
        }
      }
    }

    return AdminAnalyticsSummary(
      onlineUsersCount = onlineCount,
      currentRoundCollectedCoins = currentRoundCollected,
      allTimeTotalCoinsBet = allTimeBet,
      totalPaidOutTodayCoins = paidOutToday,
      totalCollectedTodayCoins = collectedToday,
    )
  }

  fun filterPlayers(
    players: List<AdminPlayer>,
    filter: PlayerStatusFilter,
    searchQuery: String,
    nowMs: Long,
  ): List<AdminPlayer> {
    val cleanQuery = searchQuery.trim().lowercase(Locale.US)
    return players.filter { player ->
      val statusMatches =
        when (filter) {
          PlayerStatusFilter.ALL -> true
          PlayerStatusFilter.LIVE_ONLY -> isPlayerLive(player.lastActiveMs, nowMs)
          PlayerStatusFilter.OFFLINE_ONLY -> !isPlayerLive(player.lastActiveMs, nowMs)
        }
      if (!statusMatches) return@filter false
      if (cleanQuery.isEmpty()) return@filter true
      player.name.lowercase(Locale.US).contains(cleanQuery) ||
        player.username.lowercase(Locale.US).contains(cleanQuery) ||
        player.userId.lowercase(Locale.US).contains(cleanQuery) ||
        player.id.lowercase(Locale.US).contains(cleanQuery)
    }
  }

  fun removePlayerById(players: List<AdminPlayer>, playerId: String): List<AdminPlayer> =
    players.filterNot { it.id == playerId }

  private val UPI_REGEX = Regex("^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9.-]{2,32}$")

  fun validateUpiId(raw: String): String? {
    val clean = raw.trim().take(100)
    if (clean.isEmpty()) return ""
    return if (UPI_REGEX.matches(clean)) clean else null
  }

  fun normalizeWebOrApkUrl(raw: String, allowRelativeApk: Boolean = true): String? {
    var trimmed = raw.trim().trim('"', '\'').take(512)
    if (trimmed.isEmpty()) return ""
    if (trimmed.any { it.isWhitespace() || it.code < 32 }) return null
    val lower = trimmed.lowercase(Locale.US)
    if (
      lower.startsWith("javascript:") ||
        lower.startsWith("data:") ||
        lower.startsWith("vbscript:") ||
        lower.startsWith("file:")
    ) {
      return null
    }
    if (allowRelativeApk) {
      if (lower.startsWith("./") || lower.startsWith("/")) return trimmed
      if (Regex("^[^/:?#]+\\.apk(\\?.*)?$", RegexOption.IGNORE_CASE).matches(trimmed)) {
        return "./$trimmed"
      }
    }
    if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
      if (Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+([/?#].*)?$").matches(trimmed)) {
        trimmed = "https://$trimmed"
      } else {
        return null
      }
    }
    val afterScheme = trimmed.substringAfter("://")
    if (afterScheme.isEmpty() || afterScheme.startsWith("/") || !afterScheme.contains(".")) return null

    if (allowRelativeApk) {
      val driveId =
        Regex("drive\\.google\\.com/file/d/([^/?#]+)", RegexOption.IGNORE_CASE)
          .find(trimmed)
          ?.groupValues
          ?.getOrNull(1)
          ?: Regex("drive\\.google\\.com/(?:open|uc)\\?(?:[^#]*&)?id=([^&#]+)", RegexOption.IGNORE_CASE)
            .find(trimmed)
            ?.groupValues
            ?.getOrNull(1)
      if (!driveId.isNullOrBlank()) {
        return "https://drive.usercontent.google.com/download?id=$driveId&export=download&confirm=t"
      }
      if (Regex("^https?://(www\\.)?dropbox\\.com/", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) {
        var updated = trimmed.replace(Regex("([?&])dl=0(&|$)", RegexOption.IGNORE_CASE), "$1dl=1$2")
        if (!Regex("[?&]dl=1", RegexOption.IGNORE_CASE).containsMatchIn(updated)) {
          updated += if (updated.contains("?")) "&dl=1" else "?dl=1"
        }
        return updated
      }
      val ghBlob =
        Regex("^https?://github\\.com/([^/]+)/([^/]+)/blob/(.+)$", RegexOption.IGNORE_CASE)
          .find(trimmed)
      if (ghBlob != null) {
        val (owner, repo, rest) = ghBlob.destructured
        return "https://raw.githubusercontent.com/$owner/$repo/$rest"
      }
    }
    return trimmed
  }
}

class AdminRealtimeRepository(
  private val credentialStore: AdminCredentialStore,
) {
  suspend fun loadLocalSnapshot(): AdminSnapshot {
    val raw = credentialStore.loadLocalSnapshotJson()
    if (raw.isNullOrBlank()) return AdminSnapshot()
    return runCatching { parseSnapshotJson(JSONObject(raw)) }.getOrElse { AdminSnapshot() }
  }

  suspend fun saveLocalSnapshot(snapshot: AdminSnapshot) {
    val json = serializeSnapshotJson(snapshot).toString()
    credentialStore.saveLocalSnapshotJson(json)
  }

  suspend fun fetchRemoteSnapshot(dbUrl: String, authToken: String): Result<AdminSnapshot> =
    withContext(Dispatchers.IO) {
      runCatching {
        val raw = httpRequest("GET", buildEndpoint(dbUrl, "", authToken), null)
        if (raw.isBlank() || raw.trim() == "null") {
          AdminSnapshot()
        } else {
          parseSnapshotJson(JSONObject(raw))
        }
      }
    }

  suspend fun pushGameControlSettings(
    dbUrl: String,
    authToken: String,
    gameEnabled: Boolean,
    maintenanceMode: Boolean,
    maintenanceMessage: String,
    roundDurationSeconds: Int,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val now = System.currentTimeMillis()
        val safeDur = roundDurationSeconds.coerceIn(10, 300)
        val payload =
          JSONObject().apply {
            put("gameEnabled", gameEnabled)
            put("maintenanceMode", maintenanceMode)
            put("maintenanceMessage", maintenanceMessage.trim().take(200))
            put("roundDurationSeconds", safeDur)
            put("roundStartedAt", now)
            put("updatedAt", now)
          }
        httpRequest("PATCH", buildEndpoint(dbUrl, "settings/liveRound", authToken), payload.toString())
        val gsPayload =
          JSONObject().apply {
            put("roundDurationSeconds", safeDur)
            put("startTime", now)
            put("bettingEndTime", now + safeDur * 1000L)
            put("cycleEndTime", now + (safeDur + 8) * 1000L)
            put("updatedAt", now)
          }
        runCatching {
          httpRequest("PATCH", buildEndpoint(dbUrl, "gameState/currentRound", authToken), gsPayload.toString())
        }
        val globalPayload =
          JSONObject().apply {
            put("gameEnabled", gameEnabled)
            put("maintenanceMode", maintenanceMode)
            put("maintenanceMessage", maintenanceMessage.trim().take(200))
            put("roundDurationSeconds", safeDur)
            put("startTime", now)
            put("bettingEndTime", now + safeDur * 1000L)
            put("cycleEndTime", now + (safeDur + 8) * 1000L)
            put("updatedAt", now)
          }
        runCatching {
          httpRequest("PATCH", buildEndpoint(dbUrl, "global_game_state", authToken), globalPayload.toString())
        }
        Unit
      }
    }

  suspend fun pushForcedNumber(
    dbUrl: String,
    authToken: String,
    forcedNumber: Int?,
    lockedNumbers: List<Int> = if (forcedNumber != null) listOf(forcedNumber.coerceIn(0, 36)) else emptyList(),
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val now = System.currentTimeMillis()
        val cleanLocked =
          lockedNumbers.filter { it in 0..36 }.distinct().sorted().ifEmpty {
            forcedNumber?.takeIf { it in 0..36 }?.let { listOf(it) }.orEmpty()
          }
        val primaryForced = cleanLocked.firstOrNull() ?: forcedNumber?.takeIf { it in 0..36 }
        val isLocked = cleanLocked.isNotEmpty() || primaryForced != null
        val lockedArr = JSONArray().apply { cleanLocked.forEach { put(it) } }
        val payload =
          JSONObject().apply {
            if (!isLocked) {
              put("mode", "AUTO")
              put("forcedWinningNumber", JSONObject.NULL)
              put("admin_forced_number", JSONObject.NULL)
              put("locked_numbers", JSONArray())
              put("temporaryRoundLock", JSONObject.NULL)
              put("temporaryFilterOverride", JSONObject.NULL)
            } else {
              put("mode", "LOCKED")
              put("forcedWinningNumber", primaryForced)
              put("admin_forced_number", primaryForced)
              put("locked_numbers", lockedArr)
            }
            put("updatedAt", now)
          }
        httpRequest("PATCH", buildEndpoint(dbUrl, "settings/liveRound", authToken), payload.toString())
        val gsPayload =
          JSONObject().apply {
            if (!isLocked) {
              put("mode", "AUTO")
              put("forcedWinningNumber", JSONObject.NULL)
              put("admin_forced_number", JSONObject.NULL)
              put("locked_numbers", JSONArray())
            } else {
              put("mode", "LOCKED")
              put("forcedWinningNumber", primaryForced)
              put("admin_forced_number", primaryForced)
              put("locked_numbers", lockedArr)
            }
            put("updatedAt", now)
          }
        runCatching {
          httpRequest("PATCH", buildEndpoint(dbUrl, "gameState/currentRound", authToken), gsPayload.toString())
        }
        httpRequest("PATCH", buildEndpoint(dbUrl, "global_game_state", authToken), gsPayload.toString())
        Unit
      }
    }

  suspend fun pushLatestColorResult(
    dbUrl: String,
    authToken: String,
    result: LatestColorResult,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val payload =
          JSONObject().apply {
            put("periodId", result.periodId)
            put("winningNumber", result.winningNumber)
            put("winningColour", result.winningColour)
            put("announcementTitle", result.announcementTitle)
            put("timestamp", result.timestampMs)
          }.toString()
        httpRequest("PUT", buildEndpoint(dbUrl, "gameState/latestResult", authToken), payload)
        Unit
      }
    }

  suspend fun checkPlayerExists(
    dbUrl: String,
    authToken: String,
    playerId: String,
  ): Result<Boolean> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching false
        val pRaw = httpRequest("GET", buildEndpoint(dbUrl, "players/$playerId", authToken), null)
        if (pRaw.isNotBlank() && pRaw.trim() != "null") return@runCatching true
        val uRaw = httpRequest("GET", buildEndpoint(dbUrl, "users/$playerId", authToken), null)
        uRaw.isNotBlank() && uRaw.trim() != "null"
      }
    }

  suspend fun pushPlayer(
    dbUrl: String,
    authToken: String,
    player: AdminPlayer,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val payload = serializePlayer(player).toString()
        httpRequest(
          "PUT",
          buildEndpoint(dbUrl, "players/${player.id}", authToken),
          payload,
        )
        httpRequest(
          "PUT",
          buildEndpoint(dbUrl, "users/${player.id}", authToken),
          payload,
        )
        Unit
      }
    }

  suspend fun updatePlayerStatus(
    dbUrl: String,
    authToken: String,
    playerId: String,
    isActive: Boolean,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val now = System.currentTimeMillis()
        val payload =
          JSONObject().apply {
            put("is_active", isActive)
            put("isActive", isActive)
            put("isBlocked", !isActive)
            put("isAdmin", true)
            put("updatedByAdmin", true)
            if (!isActive) {
              put("forceLogoutAt", now)
              put("current_session_id", JSONObject.NULL)
              put("login_timestamp", JSONObject.NULL)
              put("isLoggedIn", false)
              put("lastActive", 0L)
            }
            put("updatedAt", now)
          }.toString()
        httpRequest(
          "PATCH",
          buildEndpoint(dbUrl, "players/$playerId", authToken),
          payload,
        )
        runCatching {
          httpRequest(
            "PATCH",
            buildEndpoint(dbUrl, "users/$playerId", authToken),
            payload,
          )
        }
        Unit
      }
    }

  suspend fun resetPlayerPassword(
    dbUrl: String,
    authToken: String,
    playerId: String,
    newPassword: String,
    newSalt: String,
    newHash: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val payload =
          JSONObject().apply {
            put("password", newPassword)
            put("passwordSalt", newSalt)
            put("passwordHash", newHash)
            put("isAdmin", true)
            put("updatedByAdmin", true)
            put("updatedAt", System.currentTimeMillis())
          }.toString()
        httpRequest(
          "PATCH",
          buildEndpoint(dbUrl, "players/$playerId", authToken),
          payload,
        )
        runCatching {
          httpRequest(
            "PATCH",
            buildEndpoint(dbUrl, "users/$playerId", authToken),
            payload,
          )
        }
        Unit
      }
    }

  suspend fun forceLogoutPlayer(
    dbUrl: String,
    authToken: String,
    playerId: String,
    currentSessionId: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val now = System.currentTimeMillis()
        if (currentSessionId.isNotBlank()) {
          runCatching {
            httpRequest(
              "DELETE",
              buildEndpoint(dbUrl, "active_session_bets/$currentSessionId", authToken),
              null,
            )
          }
        }
        val payload =
          JSONObject().apply {
            put("current_session_id", JSONObject.NULL)
            put("login_timestamp", JSONObject.NULL)
            put("isLoggedIn", false)
            put("lastActive", 0L)
            put("forceLogoutAt", now)
            put("isAdmin", true)
            put("updatedByAdmin", true)
            put("updatedAt", now)
          }.toString()
        httpRequest(
          "PATCH",
          buildEndpoint(dbUrl, "players/$playerId", authToken),
          payload,
        )
        runCatching {
          httpRequest(
            "PATCH",
            buildEndpoint(dbUrl, "users/$playerId", authToken),
            payload,
          )
        }
        Unit
      }
    }

  suspend fun deletePlayer(
    dbUrl: String,
    authToken: String,
    playerId: String,
    currentSessionId: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank() || playerId.isBlank()) return@runCatching
        httpRequest(
          "DELETE",
          buildEndpoint(dbUrl, "players/$playerId", authToken),
          null,
        )
        runCatching {
          httpRequest("DELETE", buildEndpoint(dbUrl, "users/$playerId", authToken), null)
        }
        runCatching {
          httpRequest(
            "DELETE",
            buildEndpoint(dbUrl, "wallet_transactions/$playerId", authToken),
            null,
          )
        }
        runCatching {
          httpRequest(
            "DELETE",
            buildEndpoint(dbUrl, "betHistory/$playerId", authToken),
            null,
          )
        }
        if (currentSessionId.isNotBlank()) {
          runCatching {
            httpRequest(
              "DELETE",
              buildEndpoint(dbUrl, "active_session_bets/$currentSessionId", authToken),
              null,
            )
          }
        }
        Unit
      }
    }

  suspend fun pushAnnouncement(
    dbUrl: String,
    authToken: String,
    announcementText: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val cleanText = announcementText.trim().take(240)
        val now = System.currentTimeMillis()
        val payload =
          JSONObject().apply {
            put("text", cleanText)
            put("updatedAt", now)
          }
        httpRequest(
          "PUT",
          buildEndpoint(dbUrl, "settings/announcement", authToken),
          payload.toString(),
        )
        Unit
      }
    }

  suspend fun logAdminTransaction(
    dbUrl: String,
    authToken: String,
    playerId: String,
    username: String,
    type: String,
    amount: Long,
    previousBalance: Long,
    balanceAfter: Long,
    totalAddedBalance: Long,
    totalWithdrawn: Long,
    adminId: String,
    note: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank() || playerId.isBlank() || amount <= 0L) return@runCatching
        val ts = System.currentTimeMillis()
        val normalizedType =
          if (type.equals("WITHDRAW", ignoreCase = true) || type.equals("DEDUCT", ignoreCase = true)) "WITHDRAW"
          else "ADD"
        val walletType = if (normalizedType == "ADD") "DEPOSIT" else "WITHDRAW"
        val txId = "atx_${ts}_${normalizedType.lowercase(Locale.US)}"
        val adminPayload =
          JSONObject().apply {
            put("txId", txId)
            put("userId", playerId)
            put("username", username)
            put("type", normalizedType)
            put("action", normalizedType)
            put("amount", amount)
            put("previousBalance", previousBalance)
            put("balanceAfter", balanceAfter)
            put("coins", balanceAfter)
            put("liveBalance", balanceAfter)
            put("totalAddedBalance", totalAddedBalance)
            put("totalWithdrawn", totalWithdrawn)
            put("isAdmin", true)
            put("adminId", adminId.ifBlank { "admin" })
            put("note", note.take(180))
            put("createdAt", AdminDomainRules.formatIsoTimestamp(ts))
            put("timestamp", ts)
          }
        httpRequest(
          "PUT",
          buildEndpoint(dbUrl, "adminTransactions/$txId", authToken),
          adminPayload.toString(),
        )
        val walletPayload =
          JSONObject().apply {
            put("txId", txId)
            put("type", walletType)
            put("amount", amount)
            put("balanceAfter", balanceAfter)
            put("note", note.take(180))
            put("isAdmin", true)
            put("timestamp", ts)
          }
        runCatching {
          httpRequest(
            "PUT",
            buildEndpoint(dbUrl, "wallet_transactions/$playerId/$txId", authToken),
            walletPayload.toString(),
          )
        }
        Unit
      }
    }

  suspend fun logWalletTransaction(
    dbUrl: String,
    authToken: String,
    playerId: String,
    type: String,
    amount: Long,
    balanceAfter: Long,
    note: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank() || playerId.isBlank() || amount <= 0L) return@runCatching
        val ts = System.currentTimeMillis()
        val txId = "tx_${ts}_${type.lowercase(Locale.US)}"
        val payload =
          JSONObject().apply {
            put("txId", txId)
            put("type", type.uppercase(Locale.US))
            put("amount", amount)
            put("balanceAfter", balanceAfter)
            put("note", note.take(180))
            put("isAdmin", true)
            put("timestamp", ts)
          }
        httpRequest(
          "PUT",
          buildEndpoint(dbUrl, "wallet_transactions/$playerId/$txId", authToken),
          payload.toString(),
        )
        Unit
      }
    }

  suspend fun pushAppRelease(
    dbUrl: String,
    authToken: String,
    release: AdminAppRelease,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val payload =
          JSONObject().apply {
            put("latestApkUrl", release.latestApkUrl.trim().take(512))
            put("appVersion", release.appVersion.trim().ifBlank { "v1.0" }.take(32))
            put("updatedAt", System.currentTimeMillis())
          }
        httpRequest(
          "PATCH",
          buildEndpoint(dbUrl, "settings/appRelease", authToken),
          payload.toString(),
        )
        Unit
      }
    }

  suspend fun pushPaymentInfo(
    dbUrl: String,
    authToken: String,
    payment: AdminPaymentInfo,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val payload =
          JSONObject().apply {
            put("upiId", payment.upiId.trim().take(100))
            put("qrCodeUrl", payment.qrCodeUrl.trim().take(512))
            put("updatedAt", System.currentTimeMillis())
          }
        httpRequest(
          "PATCH",
          buildEndpoint(dbUrl, "settings/payment", authToken),
          payload.toString(),
        )
        Unit
      }
    }

  data class RtdbAdminCredentials(
    val username: String,
    val salt: String,
    val passwordHash: String,
    val plainPassword: String,
  )

  suspend fun fetchRtdbAdminSecurity(
    dbUrl: String,
    authToken: String,
  ): RtdbAdminCredentials? =
    withContext(Dispatchers.IO) {
      if (dbUrl.isBlank()) return@withContext null
      runCatching {
        val raw = httpRequest("GET", buildEndpoint(dbUrl, "settings", authToken), null).trim()
        if (!raw.startsWith("{")) return@runCatching null
        val root = JSONObject(raw)
        val candidates =
          listOfNotNull(
            root.optJSONObject("adminSecurity"),
            root.optJSONObject("admin"),
            root.optJSONObject("adminCredentials"),
            root,
          )
        for (node in candidates) {
          val username =
            node.optString("adminUsername")
              .ifBlank { node.optString("username") }
              .ifBlank { node.optString("adminId") }
              .trim()
          val salt = node.optString("passwordSalt").ifBlank { node.optString("salt") }.trim()
          val hash = node.optString("passwordHash").ifBlank { node.optString("hash") }.trim()
          val plain = node.optString("adminPassword").ifBlank { node.optString("password") }.trim()
          if (username.isNotBlank() && (hash.isNotBlank() || plain.isNotBlank())) {
            return@runCatching RtdbAdminCredentials(
              username = username,
              salt = salt,
              passwordHash = hash,
              plainPassword = plain,
            )
          }
        }
        null
      }.getOrNull()
    }

  suspend fun pushAdminSecurityMetadata(
    dbUrl: String,
    authToken: String,
    adminUsername: String,
    passwordSalt: String = "",
    passwordHash: String = "",
    isDefault: Boolean = false,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val payload =
          JSONObject().apply {
            put("adminUsername", adminUsername.trim().take(64))
            if (passwordSalt.isNotBlank()) put("passwordSalt", passwordSalt)
            if (passwordHash.isNotBlank()) put("passwordHash", passwordHash)
            put("isDefault", isDefault)
            put("updatedAt", System.currentTimeMillis())
          }
        httpRequest(
          "PATCH",
          buildEndpoint(dbUrl, "settings/adminSecurity", authToken),
          payload.toString(),
        )
        Unit
      }
    }

  suspend fun probeServerTimeOffsetMs(
    dbUrl: String,
    authToken: String,
  ): Long? =
    withContext(Dispatchers.IO) {
      if (dbUrl.isBlank()) return@withContext null
      runCatching {
        val url = buildEndpoint(dbUrl, "healthProbes/android_admin", authToken)
        httpRequest("PUT", url, """{"ts":{".sv":"timestamp"}}""")
        val raw = httpRequest("GET", url, null)
        if (raw.trim().startsWith("{")) {
          val srv = JSONObject(raw).optLong("ts", 0L)
          if (srv > 0L) srv - System.currentTimeMillis() else null
        } else null
      }.getOrNull()
    }

  suspend fun executeRawWrite(
    dbUrl: String,
    authToken: String,
    method: String,
    path: String,
    jsonBody: String?,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        httpRequest(method, buildEndpoint(dbUrl, path, authToken), jsonBody)
        Unit
      }
    }

  suspend fun pushWatchdogRoundSettlement(
    dbUrl: String,
    authToken: String,
    settledRoundNumber: Long,
    nextRoundNumber: Long,
    nextRoundStartMs: Long,
    durationSec: Int,
    winningNumber: Int,
    nowServerMs: Long,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val colorLabel = AdminDomainRules.getColor(winningNumber).name
        val resObj =
          JSONObject().apply {
            put("roundNumber", settledRoundNumber)
            put("roundId", settledRoundNumber)
            put("winningNumber", winningNumber)
            put("color", colorLabel)
            put("createdAt", nowServerMs)
          }
        val resPayload = resObj.toString()
        val nextLivePatch =
          JSONObject().apply {
            put("mode", "AUTO")
            put("forcedWinningNumber", JSONObject.NULL)
            put("admin_forced_number", JSONObject.NULL)
            put("temporaryRoundLock", JSONObject.NULL)
            put("temporaryFilterOverride", JSONObject.NULL)
            put("roundNumber", nextRoundNumber)
            put("roundStartedAt", nextRoundStartMs)
            put("updatedAt", nowServerMs)
          }.toString()
        val betMs = durationSec.coerceIn(10, 300) * 1000L
        val cycleMs = (durationSec.coerceIn(10, 300) + 8) * 1000L
        val nextGamePatch =
          JSONObject().apply {
            put("roundNumber", nextRoundNumber)
            put("status", "RESULT")
            put("startTime", nextRoundStartMs)
            put("bettingEndTime", nextRoundStartMs + betMs)
            put("cycleEndTime", nextRoundStartMs + cycleMs)
            put("roundDurationSeconds", durationSec.coerceIn(10, 300))
            put("winningNumber", winningNumber)
            put("winningRoundNumber", settledRoundNumber)
            put("mode", "AUTO")
            put("forcedWinningNumber", JSONObject.NULL)
            put("admin_forced_number", JSONObject.NULL)
            put("updatedAt", nowServerMs)
          }.toString()

        httpRequest(
          "PUT",
          buildEndpoint(dbUrl, "resultsHistory/round_$settledRoundNumber", authToken),
          resPayload,
        )
        runCatching {
          httpRequest(
            "PUT",
            buildEndpoint(dbUrl, "results/round_$settledRoundNumber", authToken),
            resPayload,
          )
        }
        httpRequest("PATCH", buildEndpoint(dbUrl, "settings/liveRound", authToken), nextLivePatch)
        httpRequest("PATCH", buildEndpoint(dbUrl, "gameState/currentRound", authToken), nextGamePatch)

        val existingGlobal =
          runCatching {
            val raw = httpRequest("GET", buildEndpoint(dbUrl, "global_game_state", authToken), null)
            if (raw.trim().startsWith("{")) JSONObject(raw) else null
          }.getOrNull()
        val liveResultObj =
          JSONObject().apply {
            put("roundNumber", settledRoundNumber)
            put("winningNumber", winningNumber)
            put("color", colorLabel)
            put("createdAt", nowServerMs)
          }
        val entries = linkedMapOf<Long, JSONObject>()
        entries[settledRoundNumber] = liveResultObj
        if (existingGlobal != null && existingGlobal.has("live_results") && !existingGlobal.isNull("live_results")) {
          when (val rawArr = existingGlobal.opt("live_results")) {
            is JSONArray -> {
              for (i in 0 until rawArr.length()) {
                val item = rawArr.optJSONObject(i) ?: continue
                val rn = item.optLong("roundNumber", 0L)
                val wn = item.optInt("winningNumber", -1)
                if (rn > 0L && wn in 0..36 && !entries.containsKey(rn)) entries[rn] = item
              }
            }
            is JSONObject -> {
              val keys = rawArr.keys()
              while (keys.hasNext()) {
                val item = rawArr.optJSONObject(keys.next()) ?: continue
                val rn = item.optLong("roundNumber", 0L)
                val wn = item.optInt("winningNumber", -1)
                if (rn > 0L && wn in 0..36 && !entries.containsKey(rn)) entries[rn] = item
              }
            }
          }
        }
        val liveResultsArr =
          JSONArray().apply {
            entries.values.sortedByDescending { it.optLong("roundNumber", 0L) }.take(20).forEach { put(it) }
          }
        val globalPatch =
          JSONObject().apply {
            put("roundNumber", nextRoundNumber)
            put("status", "RESULT")
            put("startTime", nextRoundStartMs)
            put("bettingEndTime", nextRoundStartMs + betMs)
            put("cycleEndTime", nextRoundStartMs + cycleMs)
            put("roundDurationSeconds", durationSec.coerceIn(10, 300))
            put("winningNumber", winningNumber)
            put("winningRoundNumber", settledRoundNumber)
            put("live_result", liveResultObj)
            put("live_results", liveResultsArr)
            put("mode", "AUTO")
            put("forcedWinningNumber", JSONObject.NULL)
            put("admin_forced_number", JSONObject.NULL)
            put("locked_numbers", JSONArray())
            put("updatedAt", nowServerMs)
          }.toString()
        httpRequest("PATCH", buildEndpoint(dbUrl, "global_game_state", authToken), globalPatch)
        Unit
      }
    }

  suspend fun streamGlobalGameStateSse(
    dbUrl: String,
    authToken: String,
    isActiveCheck: () -> Boolean,
    onEvent: suspend () -> Unit,
  ) =
    withContext(Dispatchers.IO) {
      val endpoint = buildEndpoint(dbUrl, "global_game_state", authToken)
      var conn: HttpURLConnection? = null
      try {
        conn =
          (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Accept", "text/event-stream")
            setRequestProperty("Cache-Control", "no-cache")
            connectTimeout = 10_000
            readTimeout = 45_000
          }
        val code = conn.responseCode
        if (code !in 200..299) {
          throw IllegalStateException("SSE HTTP $code")
        }
        BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
          var eventName = ""
          val buf = StringBuilder()
          while (isActiveCheck()) {
            val line = reader.readLine() ?: break
            when {
              line.startsWith("event:") -> eventName = line.removePrefix("event:").trim()
              line.startsWith("data:") -> {
                val piece = line.removePrefix("data:").trim()
                if (piece != "null") {
                  if (buf.isNotEmpty()) buf.append('\n')
                  buf.append(piece)
                }
              }
              line.isBlank() -> {
                val payload = buf.toString().trim()
                buf.setLength(0)
                if (payload.isNotEmpty() && (eventName == "put" || eventName == "patch")) {
                  onEvent()
                }
                eventName = ""
              }
            }
          }
        }
      } finally {
        runCatching { conn?.disconnect() }
      }
    }

  private fun buildEndpoint(dbUrl: String, path: String, authToken: String): String {
    val base = dbUrl.trim().trimEnd('/')
    val cleanPath = path.trim('/')
    val tokenPart =
      if (authToken.isNotBlank()) "?auth=${URLEncoder.encode(authToken.trim(), "UTF-8")}" else ""
    return if (cleanPath.isEmpty()) "$base/.json$tokenPart" else "$base/$cleanPath.json$tokenPart"
  }

  private fun httpRequest(method: String, urlStr: String, body: String?): String {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection)
    return try {
      conn.connectTimeout = 8000
      conn.readTimeout = 8000
      if (method == "PATCH") {
        conn.requestMethod = "POST"
        conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
      } else {
        conn.requestMethod = method
      }
      conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      if (body != null) {
        conn.doOutput = true
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
          writer.write(body)
          writer.flush()
        }
      }
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val text =
        stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
      if (code !in 200..299) {
        if (code == 401 || code == 403) {
          throw IllegalStateException(
            "Permission Denied (HTTP $code): Check Firebase RTDB security rules or paste a valid Database Auth Secret / Firebase ID Token in Settings."
          )
        }
        throw IllegalStateException("Firebase HTTP $code: ${text.take(140)}")
      }
      text
    } finally {
      conn.disconnect()
    }
  }

  private fun JSONObject.safeOptString(key: String, fallback: String = ""): String {
    if (!has(key) || isNull(key)) return fallback
    val raw = optString(key, fallback)
    return if (raw == "null") fallback else raw
  }

  private fun parseSnapshotJson(root: JSONObject): AdminSnapshot {
    val settingsRoot = root.optJSONObject("settings")
    val announcementObj = settingsRoot?.optJSONObject("announcement")
    val parsedAnnouncement =
      when {
        announcementObj != null -> announcementObj.safeOptString("text", "").trim()
        settingsRoot?.has("announcement") == true && !settingsRoot.isNull("announcement") ->
          settingsRoot.safeOptString("announcement", "").trim()
        else -> ""
      }
    val sObj = settingsRoot?.optJSONObject("liveRound") ?: settingsRoot
    val gameStateRoot = root.optJSONObject("gameState")
    val gsObj = gameStateRoot?.optJSONObject("currentRound")
    val latestResObj = gameStateRoot?.optJSONObject("latestResult")
    val parsedLatestResult =
      latestResObj?.let { lr ->
        val num = lr.optInt("winningNumber", -1)
        if (num in 0..9) {
          LatestColorResult(
            periodId = lr.optLong("periodId", 1L).coerceAtLeast(1L),
            winningNumber = num,
            winningColour =
              lr.safeOptString("winningColour", "").trim().ifBlank {
                AdminDomainRules.winningColourForDigit(num)
              },
            announcementTitle =
              lr.safeOptString("announcementTitle", "Official Winning Result")
                .ifBlank { "Official Winning Result" },
            timestampMs = lr.optLong("timestamp", 0L).coerceAtLeast(0L),
          )
        } else null
      }
    val globalGsObj = root.optJSONObject("global_game_state")
    fun parseLockedList(obj: JSONObject?): List<Int> {
      if (obj == null || !obj.has("locked_numbers") || obj.isNull("locked_numbers")) return emptyList()
      val out = linkedSetOf<Int>()
      when (val raw = obj.opt("locked_numbers")) {
        is JSONArray -> {
          for (i in 0 until raw.length()) {
            val n = raw.optInt(i, -1)
            if (n in 0..36) out.add(n)
          }
        }
        is JSONObject -> {
          val keys = raw.keys()
          while (keys.hasNext()) {
            val n = raw.optInt(keys.next(), -1)
            if (n in 0..36) out.add(n)
          }
        }
      }
      return out.sorted()
    }
    val settings =
      if (globalGsObj != null || sObj != null || gsObj != null) {
        val forcedFromGlobal =
          globalGsObj?.let {
            when {
              it.has("admin_forced_number") && !it.isNull("admin_forced_number") ->
                it.optInt("admin_forced_number", -1).takeIf { n -> n in 0..36 }
              it.has("forcedWinningNumber") && !it.isNull("forcedWinningNumber") ->
                it.optInt("forcedWinningNumber", -1).takeIf { n -> n in 0..36 }
              else -> null
            }
          }
        val forcedFromLive =
          sObj?.let {
            when {
              it.has("admin_forced_number") && !it.isNull("admin_forced_number") ->
                it.optInt("admin_forced_number", -1).takeIf { n -> n in 0..36 }
              it.has("forcedWinningNumber") && !it.isNull("forcedWinningNumber") ->
                it.optInt("forcedWinningNumber", -1).takeIf { n -> n in 0..36 }
              else -> null
            }
          }
        val forcedFromGs =
          gsObj?.let {
            when {
              it.has("admin_forced_number") && !it.isNull("admin_forced_number") ->
                it.optInt("admin_forced_number", -1).takeIf { n -> n in 0..36 }
              it.has("forcedWinningNumber") && !it.isNull("forcedWinningNumber") ->
                it.optInt("forcedWinningNumber", -1).takeIf { n -> n in 0..36 }
              else -> null
            }
          }
        val globalLockedList = parseLockedList(globalGsObj)
        val liveLockedList = parseLockedList(sObj)
        val lrRound = sObj?.optLong("roundNumber", 1L)?.coerceAtLeast(1L) ?: 1L
        val gsRound = gsObj?.optLong("roundNumber", 1L)?.coerceAtLeast(1L) ?: 1L
        val globalRound = globalGsObj?.optLong("roundNumber", 1L)?.coerceAtLeast(1L) ?: 1L
        val effectiveRound = maxOf(globalRound, lrRound, gsRound)
        val lrStart = sObj?.optLong("roundStartedAt", 0L) ?: 0L
        val gsStart = gsObj?.optLong("startTime", 0L) ?: 0L
        val globalStart = globalGsObj?.optLong("startTime", globalGsObj.optLong("roundStartedAt", 0L)) ?: 0L
        val effectiveStart =
          when {
            globalGsObj != null && globalRound >= maxOf(lrRound, gsRound) && globalStart > 0L -> globalStart
            gsRound > lrRound && gsStart > 0L -> gsStart
            gsStart > 0L && gsStart >= lrStart -> gsStart
            lrStart > 0L -> lrStart
            else -> System.currentTimeMillis()
          }
        val effectiveLocked =
          when {
            globalGsObj != null -> globalLockedList.ifEmpty { forcedFromGlobal?.let { listOf(it) }.orEmpty() }
            liveLockedList.isNotEmpty() -> liveLockedList
            else -> (forcedFromLive ?: forcedFromGs)?.let { listOf(it) }.orEmpty()
          }
        val forcedRaw =
          effectiveLocked.firstOrNull()
            ?: if (globalGsObj != null) forcedFromGlobal else (forcedFromLive ?: forcedFromGs)
        val rawMode =
          globalGsObj?.optString("mode", "")?.ifBlank { null }
            ?: sObj?.optString("mode", "AUTO")
            ?: gsObj?.optString("mode", "AUTO")
            ?: "AUTO"
        val normalizedMode = if (forcedRaw != null || effectiveLocked.isNotEmpty()) "LOCKED" else rawMode
        val globalLiveRes = globalGsObj?.optJSONObject("live_result")
        val lastWinNum =
          globalGsObj?.takeIf { it.has("winningNumber") && !it.isNull("winningNumber") }
            ?.optInt("winningNumber", -1)
            ?.takeIf { it in 0..36 }
            ?: globalLiveRes?.optInt("winningNumber", -1)?.takeIf { it in 0..36 }
            ?: gsObj?.takeIf { it.has("winningNumber") && !it.isNull("winningNumber") }
              ?.optInt("winningNumber", -1)
              ?.takeIf { it in 0..36 }
            ?: sObj?.takeIf { it.has("winningNumber") && !it.isNull("winningNumber") }
              ?.optInt("winningNumber", -1)
              ?.takeIf { it in 0..36 }
        val lastWinRound =
          maxOf(
            globalGsObj?.optLong("winningRoundNumber", 0L)?.coerceAtLeast(0L) ?: 0L,
            globalLiveRes?.optLong("roundNumber", 0L)?.coerceAtLeast(0L) ?: 0L,
            gsObj?.optLong("winningRoundNumber", 0L)?.coerceAtLeast(0L) ?: 0L,
            sObj?.optLong("winningRoundNumber", 0L)?.coerceAtLeast(0L) ?: 0L,
          )
        AdminGameSettings(
          gameEnabled =
            if (globalGsObj != null && globalGsObj.has("gameEnabled")) globalGsObj.optBoolean("gameEnabled", true)
            else sObj?.optBoolean("gameEnabled", true) ?: true,
          maintenanceMode =
            if (globalGsObj != null && globalGsObj.has("maintenanceMode")) globalGsObj.optBoolean("maintenanceMode", false)
            else sObj?.optBoolean("maintenanceMode", false) ?: false,
          maintenanceMessage =
            globalGsObj?.safeOptString("maintenanceMessage", "")?.takeIf { it.isNotBlank() }
              ?: sObj?.safeOptString("maintenanceMessage", "")
              ?: "",
          roundDurationSeconds =
            (globalGsObj?.optInt("roundDurationSeconds", 0)?.takeIf { it > 0 }
              ?: sObj?.optInt("roundDurationSeconds", 0)?.takeIf { it > 0 }
              ?: gsObj?.optInt("roundDurationSeconds", 30)
              ?: 30).coerceIn(10, 300),
          mode = normalizedMode,
          forcedWinningNumber = forcedRaw,
          lockedNumbers = effectiveLocked,
          roundNumber = effectiveRound,
          roundStartedAtMs = effectiveStart,
          announcementText = parsedAnnouncement,
          lastWinningNumber = lastWinNum,
          lastWinningRoundNumber = lastWinRound,
        )
      } else {
        AdminGameSettings(announcementText = parsedAnnouncement)
      }

    val relObj = settingsRoot?.optJSONObject("appRelease") ?: root.optJSONObject("app_release")
    val release =
      if (relObj != null) {
        AdminAppRelease(
          latestApkUrl = relObj.optString("latestApkUrl", ""),
          appVersion = relObj.optString("appVersion", "v1.0").ifBlank { "v1.0" },
        )
      } else {
        AdminAppRelease()
      }

    val payObj = settingsRoot?.optJSONObject("payment")
    val paymentInfo =
      if (payObj != null) {
        AdminPaymentInfo(
          upiId = payObj.optString("upiId", "").trim(),
          qrCodeUrl = payObj.optString("qrCodeUrl", "").trim(),
        )
      } else {
        AdminPaymentInfo()
      }

    val players = mutableListOf<AdminPlayer>()
    val mergedRawPlayers = LinkedHashMap<String, JSONObject>()
    val playersObj = root.optJSONObject("players")
    if (playersObj != null) {
      val keys = playersObj.keys()
      while (keys.hasNext()) {
        val id = keys.next()
        val p = playersObj.optJSONObject(id) ?: continue
        mergedRawPlayers[id] = p
      }
    }
    val usersObj = root.optJSONObject("users")
    if (usersObj != null) {
      val keys = usersObj.keys()
      while (keys.hasNext()) {
        val id = keys.next()
        val u = usersObj.optJSONObject(id) ?: continue
        val prev = mergedRawPlayers[id]
        if (prev == null || u.optLong("updatedAt", 0L) >= prev.optLong("updatedAt", 0L)) {
          val combined = JSONObject(prev?.toString() ?: "{}")
          val uKeys = u.keys()
          while (uKeys.hasNext()) {
            val uk = uKeys.next()
            u.opt(uk)?.let { combined.put(uk, it) }
          }
          mergedRawPlayers[id] = combined
        } else {
          // Even if players/{id} has a newer updatedAt, preserve direct Console edits on users/{id}/coins or winningCoins.
          val combined = JSONObject(prev.toString())
          if (u.has("coins") && !u.isNull("coins")) {
            combined.put("coins", u.optLong("coins", 0L).coerceAtLeast(0L))
          }
          if (u.has("winningCoins") && !u.isNull("winningCoins")) {
            combined.put("winningCoins", u.optLong("winningCoins", 0L).coerceAtLeast(0L))
          }
          mergedRawPlayers[id] = combined
        }
      }
    }
    mergedRawPlayers.forEach { (id, p) ->
      val usernameVal = p.safeOptString("username", p.safeOptString("name", id)).ifBlank { id }
      val nameVal = p.safeOptString("name", usernameVal).ifBlank { usernameVal }
      val userIdVal = p.safeOptString("userId", id).ifBlank { id }
      val addedVal =
        when {
          p.has("totalAddedPoints") -> p.optLong("totalAddedPoints", 0L)
          p.has("totalAddedBalance") -> p.optLong("totalAddedBalance", 0L)
          else -> p.optLong("totalDeposited", 0L)
        }.coerceAtLeast(0L)
      val withdrawnVal =
        (if (p.has("totalWithdrawnPoints")) p.optLong("totalWithdrawnPoints", 0L)
        else p.optLong("totalWithdrawn", 0L)).coerceAtLeast(0L)
      val liveVal =
        when {
          p.has("coins") && !p.isNull("coins") -> p.optLong("coins", 0L)
          p.has("liveBalance") && !p.isNull("liveBalance") -> p.optLong("liveBalance", 0L)
          p.has("wallet_coins") && !p.isNull("wallet_coins") -> p.optLong("wallet_coins", 0L)
          p.has("balance") && !p.isNull("balance") -> p.optLong("balance", 0L)
          p.has("livePoints") && !p.isNull("livePoints") -> p.optLong("livePoints", 0L)
          else -> 0L
        }.coerceAtLeast(0L)
      val hasExplicitWin =
        (p.has("winningCoins") && !p.isNull("winningCoins")) ||
          (p.has("totalWinningCoins") && !p.isNull("totalWinningCoins")) ||
          (p.has("winning_coins") && !p.isNull("winning_coins"))
      val winCoinsVal =
        when {
          p.has("winningCoins") && !p.isNull("winningCoins") -> p.optLong("winningCoins", 0L)
          p.has("totalWinningCoins") && !p.isNull("totalWinningCoins") -> p.optLong("totalWinningCoins", 0L)
          p.has("winning_coins") && !p.isNull("winning_coins") -> p.optLong("winning_coins", 0L)
          else -> 0L
        }.coerceAtLeast(0L)
      players.add(
        AdminPlayer(
          id = id,
          username = usernameVal,
          userId = userIdVal,
          name = nameVal,
          password = p.safeOptString("password", ""),
          passwordHash = p.safeOptString("passwordHash", ""),
          passwordSalt = p.safeOptString("passwordSalt", ""),
          balance = liveVal,
          liveBalance = liveVal,
          totalDeposited = addedVal,
          totalAddedBalance = addedVal,
          totalWithdrawn = withdrawnVal,
          totalCoinsBet = p.optLong("totalCoinsBet", 0L).coerceAtLeast(0L),
          totalWinningCoins = winCoinsVal,
          hasExplicitWinningCoins = hasExplicitWin,
          lastSpinWinningCoins =
            if (p.has("lastSpinWinningCoins") && !p.isNull("lastSpinWinningCoins")) {
              p.optLong("lastSpinWinningCoins", 0L).coerceAtLeast(0L)
            } else null,
          lastSpinRoundId = p.optLong("lastSpinRoundId", 0L).coerceAtLeast(0L),
          lastActiveMs = p.optLong("lastActive", 0L).coerceAtLeast(0L),
          createdAtMs = p.optLong("createdAt", 0L).coerceAtLeast(0L),
          updatedAtMs = p.optLong("updatedAt", 0L).coerceAtLeast(0L),
          currentSessionId = p.safeOptString("current_session_id", "").trim(),
          loginTimestampMs =
            if (p.isNull("login_timestamp")) 0L
            else p.optLong("login_timestamp", 0L).coerceAtLeast(0L),
          isLoggedIn = p.optBoolean("isLoggedIn", false),
          role = p.safeOptString("role", "user").ifBlank { "user" },
          referralCode =
            p.safeOptString("referral_code", p.safeOptString("referralCode", "")).trim(),
          isActive =
            when {
              p.optBoolean("isBlocked", false) -> false
              p.has("is_active") -> p.optBoolean("is_active", true)
              p.has("isActive") -> p.optBoolean("isActive", true)
              else -> true
            },
          forceLogoutAtMs = p.optLong("forceLogoutAt", 0L).coerceAtLeast(0L),
          createdAtIso = p.safeOptString("created_at", "").trim(),
        )
      )
    }
    players.sortByDescending { it.createdAtMs }

    val roundBets = mutableListOf<AdminRoundBet>()
    val betsObj = root.optJSONObject("current_round_bets")
    if (betsObj != null) {
      val keys = betsObj.keys()
      while (keys.hasNext()) {
        val id = keys.next()
        val b = betsObj.optJSONObject(id) ?: continue
        val userIdVal =
          when {
            b.has("userId") -> b.optString("userId", id)
            b.has("user_id") -> b.optString("user_id", id)
            else -> b.optString("playerId", id)
          }.ifBlank { id }
        val numVal =
          when {
            b.has("selected_number") -> b.optInt("selected_number", 0)
            b.has("selectedNumber") -> b.optInt("selectedNumber", 0)
            else -> b.optInt("number", 0)
          }.coerceIn(0, 36)
        val amtVal =
          when {
            b.has("coins_bet") -> b.optLong("coins_bet", 0L)
            b.has("coinsBet") -> b.optLong("coinsBet", 0L)
            else -> b.optLong("amount", 0L)
          }.coerceAtLeast(0L)
        val roundVal =
          when {
            b.has("roundId") -> b.optLong("roundId", settings.roundNumber)
            b.has("round_id") -> b.optLong("round_id", settings.roundNumber)
            else -> b.optLong("roundNumber", settings.roundNumber)
          }
        roundBets.add(
          AdminRoundBet(
            id = id,
            playerId = userIdVal,
            playerName = b.optString("playerName", "Player"),
            number = numVal,
            amount = amtVal,
            roundNumber = roundVal,
            status = b.optString("status", "PENDING").ifBlank { "PENDING" },
          )
        )
      }
    }

    val sessionBets = mutableListOf<AdminSessionBet>()
    val activeSessionsObj = root.optJSONObject("active_session_bets")
    if (activeSessionsObj != null) {
      val sessionKeys = activeSessionsObj.keys()
      while (sessionKeys.hasNext()) {
        val sessId = sessionKeys.next()
        val sessMap = activeSessionsObj.optJSONObject(sessId) ?: continue
        val betKeys = sessMap.keys()
        while (betKeys.hasNext()) {
          val bKey = betKeys.next()
          val sb = sessMap.optJSONObject(bKey) ?: continue
          val pid =
            sb.optString("user_id", sb.optString("userId", "")).ifBlank { "player" }
          val pname = sb.optString("username", pid).ifBlank { pid }
          val selNum =
            if (sb.has("selected_number") && !sb.isNull("selected_number")) {
              sb.optInt("selected_number", -1).takeIf { it in 0..36 }
            } else {
              null
            }
          val selLabel =
            sb.optString("selected_label", selNum?.toString() ?: "-").ifBlank {
              selNum?.toString() ?: "-"
            }
          val winNum =
            if (sb.has("winning_number") && !sb.isNull("winning_number")) {
              sb.optInt("winning_number", -1).takeIf { it in 0..36 }
            } else {
              null
            }
          sessionBets.add(
            AdminSessionBet(
              betId = sb.optString("bet_id", bKey).ifBlank { bKey },
              sessionId = sb.optString("session_id", sessId).ifBlank { sessId },
              playerId = pid,
              playerName = pname,
              roundNumber = sb.optLong("round_id", settings.roundNumber).coerceAtLeast(1L),
              selectedLabel = selLabel,
              selectedNumber = selNum,
              betType = sb.optString("bet_type", "number").ifBlank { "number" },
              betAmount = sb.optLong("bet_amount", 0L).coerceAtLeast(0L),
              status = sb.optString("status", "LIVE / PENDING").ifBlank { "LIVE / PENDING" },
              winAmount = sb.optLong("win_amount", 0L).coerceAtLeast(0L),
              winningNumber = winNum,
              placedAtMs = sb.optLong("placed_at", 0L).coerceAtLeast(0L),
              settledAtMs = sb.optLong("settled_at", 0L).coerceAtLeast(0L),
              updatedAtMs = sb.optLong("updated_at", 0L).coerceAtLeast(0L),
            )
          )
        }
      }
    }

    val recentSpins = mutableListOf<AdminSpinRecord>()
    val seenSpinRoundNumbers = mutableSetOf<Long>()
    val spinsObj = root.optJSONObject("spins") ?: root.optJSONObject("recent_spins")
    if (spinsObj != null) {
      val keys = spinsObj.keys()
      while (keys.hasNext()) {
        val id = keys.next()
        val sp = spinsObj.optJSONObject(id) ?: continue
        val rn = sp.optLong("roundNumber", 0L)
        if (rn > 0L) seenSpinRoundNumbers.add(rn)
        recentSpins.add(
          AdminSpinRecord(
            id = id,
            winningNumber = sp.optInt("winningNumber", 0).coerceIn(0, 36),
            roundNumber = rn.coerceAtLeast(1L),
            totalBet = sp.optLong("totalBet", 0L).coerceAtLeast(0L),
            payoutWon = sp.optLong("payoutWon", 0L).coerceAtLeast(0L),
            playerName = sp.optString("playerName", "Auto Spin").ifBlank { "Auto Spin" },
            createdAtMs = sp.optLong("createdAt", 0L),
          )
        )
      }
    } else {
      val spinsArr = root.optJSONArray("recent_spins")
      if (spinsArr != null) {
        for (i in 0 until spinsArr.length()) {
          val sp = spinsArr.optJSONObject(i) ?: continue
          val rn = sp.optLong("roundNumber", 0L)
          if (rn > 0L) seenSpinRoundNumbers.add(rn)
          recentSpins.add(
            AdminSpinRecord(
              id = "spin_$i",
              winningNumber = sp.optInt("winningNumber", 0).coerceIn(0, 36),
              roundNumber = rn.coerceAtLeast(1L),
              totalBet = sp.optLong("totalBet", 0L).coerceAtLeast(0L),
              payoutWon = sp.optLong("payoutWon", 0L).coerceAtLeast(0L),
              playerName = sp.optString("playerName", "Auto Spin").ifBlank { "Auto Spin" },
              createdAtMs = sp.optLong("createdAt", 0L),
            )
          )
        }
      }
    }
    val resultsHistObj = root.optJSONObject("resultsHistory")
    if (resultsHistObj != null) {
      val keys = resultsHistObj.keys()
      while (keys.hasNext()) {
        val id = keys.next()
        val rh = resultsHistObj.optJSONObject(id) ?: continue
        val wNum = rh.optInt("winningNumber", -1)
        if (wNum !in 0..36) continue
        val rn = rh.optLong("roundNumber", 0L)
        if (rn > 0L && !seenSpinRoundNumbers.add(rn)) continue
        recentSpins.add(
          AdminSpinRecord(
            id = id,
            winningNumber = wNum,
            roundNumber = rn.coerceAtLeast(1L),
            totalBet = 0L,
            payoutWon = 0L,
            playerName = "24/7 Auto",
            createdAtMs = rh.optLong("createdAt", 0L),
          )
        )
      }
    }
    fun ingestGlobalResultRow(row: JSONObject?, prefix: String) {
      if (row == null) return
      val wNum = row.optInt("winningNumber", -1)
      if (wNum !in 0..36) return
      val rn = row.optLong("roundNumber", 0L)
      if (rn > 0L && !seenSpinRoundNumbers.add(rn)) return
      recentSpins.add(
        AdminSpinRecord(
          id = "${prefix}_${rn}_${row.optLong("createdAt", 0L)}",
          winningNumber = wNum,
          roundNumber = rn.coerceAtLeast(1L),
          totalBet = 0L,
          payoutWon = 0L,
          playerName = "Global Live",
          createdAtMs = row.optLong("createdAt", 0L),
        )
      )
    }
    if (globalGsObj != null) {
      if (globalGsObj.has("live_results") && !globalGsObj.isNull("live_results")) {
        when (val rawArr = globalGsObj.opt("live_results")) {
          is JSONArray -> {
            for (i in 0 until rawArr.length()) ingestGlobalResultRow(rawArr.optJSONObject(i), "global")
          }
          is JSONObject -> {
            val keys = rawArr.keys()
            while (keys.hasNext()) ingestGlobalResultRow(rawArr.optJSONObject(keys.next()), "global")
          }
        }
      }
      if (globalGsObj.has("live_result") && !globalGsObj.isNull("live_result")) {
        ingestGlobalResultRow(globalGsObj.optJSONObject("live_result"), "global_live")
      }
    }
    recentSpins.sortWith(compareByDescending<AdminSpinRecord> { it.roundNumber }.thenByDescending { it.createdAtMs })

    val liveBetsList = mutableListOf<AdminLiveBet>()
    val liveBetsObj = root.optJSONObject("liveBets")
    if (liveBetsObj != null) {
      val rKeys = liveBetsObj.keys()
      while (rKeys.hasNext()) {
        val rKey = rKeys.next()
        val roundMap = liveBetsObj.optJSONObject(rKey) ?: continue
        val fallbackRound = rKey.toLongOrNull() ?: settings.roundNumber
        val bKeys = roundMap.keys()
        while (bKeys.hasNext()) {
          val betKey = bKeys.next()
          val lb = roundMap.optJSONObject(betKey) ?: continue
          val amt = lb.optLong("amount", lb.optLong("bet_amount", 0L)).coerceAtLeast(0L)
          if (amt <= 0L) continue
          val tType = lb.safeOptString("targetType", lb.safeOptString("bet_type", "")).uppercase(Locale.US)
          val selNum =
            when {
              lb.has("selectedNumber") && !lb.isNull("selectedNumber") ->
                lb.optInt("selectedNumber", -1).takeIf { it in 0..36 }
              lb.has("selected_number") && !lb.isNull("selected_number") ->
                lb.optInt("selected_number", -1).takeIf { it in 0..36 }
              else -> {
                val rawT = lb.safeOptString("target", "").trim().removePrefix("#")
                rawT.toIntOrNull()?.takeIf { it in 0..36 && (tType.isBlank() || tType == "NUM" || tType == "NUMBER") }
              }
            }
          val uid = lb.safeOptString("userId", lb.safeOptString("user_id", "")).trim()
          liveBetsList.add(
            AdminLiveBet(
              betId = lb.safeOptString("betId", betKey).ifBlank { betKey },
              userId = uid,
              username = lb.safeOptString("username", lb.safeOptString("playerName", uid)).ifBlank { uid },
              target = lb.safeOptString("target", selNum?.toString() ?: "-"),
              targetType = tType.ifBlank { if (selNum != null) "NUM" else "OUTSIDE" },
              selectedNumber = selNum,
              amount = amt,
              winAmount = lb.optLong("winAmount", lb.optLong("win_amount", 0L)).coerceAtLeast(0L),
              roundId = lb.optLong("roundId", lb.optLong("round_id", fallbackRound)).coerceAtLeast(1L),
              timestampMs = lb.optLong("timestamp", lb.optLong("placed_at", 0L)).coerceAtLeast(0L),
              status = lb.safeOptString("status", "PENDING").ifBlank { "PENDING" },
            )
          )
        }
      }
    }

    val betHistoryEntries = mutableListOf<AdminLiveBet>()
    val betHistoryObj = root.optJSONObject("betHistory")
    if (betHistoryObj != null) {
      val uKeys = betHistoryObj.keys()
      while (uKeys.hasNext()) {
        val uidKey = uKeys.next()
        val uMap = betHistoryObj.optJSONObject(uidKey) ?: continue
        val bKeys = uMap.keys()
        while (bKeys.hasNext()) {
          val bKey = bKeys.next()
          val bh = uMap.optJSONObject(bKey) ?: continue
          val amt = bh.optLong("amount", bh.optLong("bet_amount", 0L)).coerceAtLeast(0L)
          if (amt <= 0L) continue
          val tType = bh.safeOptString("targetType", bh.safeOptString("bet_type", "")).uppercase(Locale.US)
          val selNum =
            if (bh.has("selectedNumber") && !bh.isNull("selectedNumber")) {
              bh.optInt("selectedNumber", -1).takeIf { it in 0..36 }
            } else null
          betHistoryEntries.add(
            AdminLiveBet(
              betId = bh.safeOptString("betId", bKey).ifBlank { bKey },
              userId = bh.safeOptString("userId", uidKey).ifBlank { uidKey },
              username = bh.safeOptString("username", uidKey).ifBlank { uidKey },
              target = bh.safeOptString("target", selNum?.toString() ?: bKey),
              targetType = tType.ifBlank { if (selNum != null) "NUM" else "OUTSIDE" },
              selectedNumber = selNum,
              amount = amt,
              winAmount = bh.optLong("winAmount", bh.optLong("win_amount", 0L)).coerceAtLeast(0L),
              roundId = bh.optLong("roundId", bh.optLong("round_id", 1L)).coerceAtLeast(1L),
              timestampMs = bh.optLong("timestamp", bh.optLong("placed_at", 0L)).coerceAtLeast(0L),
              status = bh.safeOptString("status", "LOST").ifBlank { "LOST" },
            )
          )
        }
      }
    }
    val legacyBhObj = root.optJSONObject("bet_history")
    if (legacyBhObj != null) {
      val uKeys = legacyBhObj.keys()
      while (uKeys.hasNext()) {
        val uidKey = uKeys.next()
        val sessRoot = legacyBhObj.optJSONObject(uidKey) ?: continue
        val sKeys = sessRoot.keys()
        while (sKeys.hasNext()) {
          val sKey = sKeys.next()
          val sessMap = sessRoot.optJSONObject(sKey) ?: continue
          val bKeys = sessMap.keys()
          while (bKeys.hasNext()) {
            val bKey = bKeys.next()
            val bh = sessMap.optJSONObject(bKey) ?: continue
            val amt = bh.optLong("bet_amount", bh.optLong("amount", 0L)).coerceAtLeast(0L)
            if (amt <= 0L) continue
            val selNum =
              if (bh.has("selected_number") && !bh.isNull("selected_number")) {
                bh.optInt("selected_number", -1).takeIf { it in 0..36 }
              } else null
            val bType = bh.safeOptString("bet_type", if (selNum != null) "NUM" else "OUTSIDE")
            val targetStr =
              if (bType.equals("NUM", ignoreCase = true) && selNum != null) selNum.toString()
              else bh.safeOptString("selected_label", bKey)
            betHistoryEntries.add(
              AdminLiveBet(
                betId = bh.safeOptString("bet_id", bKey).ifBlank { bKey },
                userId = bh.safeOptString("user_id", bh.safeOptString("userId", uidKey)).ifBlank { uidKey },
                username = bh.safeOptString("username", uidKey).ifBlank { uidKey },
                target = targetStr,
                targetType = bType,
                selectedNumber = selNum,
                amount = amt,
                winAmount = bh.optLong("win_amount", bh.optLong("winAmount", 0L)).coerceAtLeast(0L),
                roundId = bh.optLong("round_id", bh.optLong("roundId", 1L)).coerceAtLeast(1L),
                timestampMs = bh.optLong("placed_at", bh.optLong("timestamp", 0L)).coerceAtLeast(0L),
                status = bh.safeOptString("status", "LOST").ifBlank { "LOST" },
              )
            )
          }
        }
      }
    }

    val effectiveRound = AdminDomainRules.computeEffectiveRoundNumber(settings, System.currentTimeMillis())
    val enrichedPlayers =
      AdminDomainRules.enrichPlayersWithBetAnalytics(
        players = players,
        liveBets = liveBetsList,
        betHistoryEntries = betHistoryEntries,
        currentRoundNumber = effectiveRound,
      )

    return AdminSnapshot(
      settings = settings,
      appRelease = release,
      paymentInfo = paymentInfo,
      latestResult = parsedLatestResult,
      players = enrichedPlayers,
      roundBets = roundBets,
      liveBets = liveBetsList,
      betHistoryEntries = betHistoryEntries,
      sessionBets = sessionBets,
      recentSpins = recentSpins.take(150),
    )
  }

  private fun serializePlayer(p: AdminPlayer): JSONObject =
    JSONObject().apply {
      put("userId", p.userId.ifBlank { p.id })
      put("name", p.name.ifBlank { p.username })
      put("username", p.username)
      put("password", p.password)
      put("passwordHash", p.passwordHash)
      put("passwordSalt", p.passwordSalt)
      val safeLive = p.liveBalance.coerceAtLeast(0L)
      val safeWin = p.totalWinningCoins.coerceAtLeast(0L)
      put("coins", safeLive)
      put("livePoints", safeLive)
      put("liveBalance", safeLive)
      put("wallet_coins", safeLive)
      put("balance", safeLive)
      put("totalAddedPoints", p.totalAddedBalance.coerceAtLeast(0L))
      put("totalAddedBalance", p.totalAddedBalance.coerceAtLeast(0L))
      put("totalDeposited", p.totalAddedBalance.coerceAtLeast(0L))
      put("totalWithdrawnPoints", p.totalWithdrawn.coerceAtLeast(0L))
      put("totalWithdrawn", p.totalWithdrawn.coerceAtLeast(0L))
      put("totalCoinsBet", p.settledCoinsBet.coerceAtLeast(0L))
      put("winningCoins", safeWin)
      put("totalWinningCoins", safeWin)
      put("winning_coins", safeWin)
      if (p.lastSpinWinningCoins != null) {
        put("lastSpinWinningCoins", p.lastSpinWinningCoins.coerceAtLeast(0L))
      }
      if (p.lastSpinRoundId > 0L) {
        put("lastSpinRoundId", p.lastSpinRoundId)
      }
      put("role", p.role.ifBlank { "user" })
      if (p.referralCode.isNotBlank()) {
        put("referral_code", p.referralCode)
        put("referralCode", p.referralCode)
      }
      put("is_active", p.isActive)
      put("isActive", p.isActive)
      put("isAdmin", true)
      put("updatedByAdmin", true)
      put("lastActive", p.lastActiveMs)
      put("created_at", p.createdAtIso.ifBlank { AdminDomainRules.formatIsoTimestamp(p.createdAtMs) })
      put("createdAt", p.createdAtMs)
      put("updatedAt", p.updatedAtMs)
      if (p.currentSessionId.isNotBlank()) {
        put("current_session_id", p.currentSessionId)
      } else {
        put("current_session_id", JSONObject.NULL)
      }
      if (p.loginTimestampMs > 0L) {
        put("login_timestamp", p.loginTimestampMs)
      } else {
        put("login_timestamp", JSONObject.NULL)
      }
      put("isLoggedIn", p.isLoggedIn)
    }

  private fun serializeSnapshotJson(snapshot: AdminSnapshot): JSONObject {
    val root = JSONObject()
    val liveRoundObj =
      JSONObject().apply {
        put("gameEnabled", snapshot.settings.gameEnabled)
        put("maintenanceMode", snapshot.settings.maintenanceMode)
        put("maintenanceMessage", snapshot.settings.maintenanceMessage)
        put("roundDurationSeconds", snapshot.settings.roundDurationSeconds)
        put("mode", snapshot.settings.mode)
        if (snapshot.settings.forcedWinningNumber != null) {
          put("forcedWinningNumber", snapshot.settings.forcedWinningNumber)
          put("admin_forced_number", snapshot.settings.forcedWinningNumber)
        } else {
          put("forcedWinningNumber", JSONObject.NULL)
          put("admin_forced_number", JSONObject.NULL)
        }
        put("roundNumber", snapshot.settings.roundNumber)
        put("roundStartedAt", snapshot.settings.roundStartedAtMs)
        put("locked_numbers", JSONArray().apply { snapshot.settings.lockedNumbers.forEach { put(it) } })
        if (snapshot.settings.lastWinningNumber != null) {
          put("winningNumber", snapshot.settings.lastWinningNumber)
        }
        if (snapshot.settings.lastWinningRoundNumber > 0L) {
          put("winningRoundNumber", snapshot.settings.lastWinningRoundNumber)
        }
      }
    val appRelObj =
      JSONObject().apply {
        put("latestApkUrl", snapshot.appRelease.latestApkUrl)
        put("appVersion", snapshot.appRelease.appVersion)
      }
    val paymentObj =
      JSONObject().apply {
        put("upiId", snapshot.paymentInfo.upiId)
        put("qrCodeUrl", snapshot.paymentInfo.qrCodeUrl)
      }
    root.put(
      "settings",
      JSONObject().apply {
        put("liveRound", liveRoundObj)
        put("appRelease", appRelObj)
        put("payment", paymentObj)
        put(
          "announcement",
          JSONObject().apply {
            put("text", snapshot.settings.announcementText)
          },
        )
      },
    )
    val pObj = JSONObject()
    snapshot.players.forEach { p -> pObj.put(p.id, serializePlayer(p)) }
    root.put("players", pObj)
    val sArr = JSONArray()
    snapshot.recentSpins.forEach { sp ->
      sArr.put(
        JSONObject().apply {
          put("winningNumber", sp.winningNumber)
          put("roundNumber", sp.roundNumber)
          put("totalBet", sp.totalBet)
          put("payoutWon", sp.payoutWon)
          put("playerName", sp.playerName)
          put("createdAt", sp.createdAtMs)
        }
      )
    }
    root.put("recent_spins", sArr)
    val sessRootObj = JSONObject()
    snapshot.sessionBets.groupBy { it.sessionId }.forEach { (sessId, entries) ->
      val sessMapObj = JSONObject()
      entries.forEach { sb ->
        sessMapObj.put(
          sb.betId,
          JSONObject().apply {
            put("bet_id", sb.betId)
            put("session_id", sb.sessionId)
            put("user_id", sb.playerId)
            put("userId", sb.playerId)
            put("username", sb.playerName)
            put("round_id", sb.roundNumber)
            put("selected_number", sb.selectedNumber ?: JSONObject.NULL)
            put("selected_label", sb.selectedLabel)
            put("bet_type", sb.betType)
            put("bet_amount", sb.betAmount)
            put("status", sb.status)
            put("win_amount", sb.winAmount)
            put("winning_number", sb.winningNumber ?: JSONObject.NULL)
            put("placed_at", sb.placedAtMs)
            put("settled_at", sb.settledAtMs)
            put("updated_at", sb.updatedAtMs)
          },
        )
      }
      sessRootObj.put(sessId, sessMapObj)
    }
    root.put("active_session_bets", sessRootObj)
    return root
  }
}
