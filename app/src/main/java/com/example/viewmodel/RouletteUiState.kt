package com.example.viewmodel

import com.example.data.LiveRoundSettings
import com.example.data.LmPlayer
import com.example.data.RoundBetEntry
import com.example.data.SpinRecord
import com.example.model.AppLanguage
import com.example.model.AppReleaseInfo
import com.example.model.GameStrings
import com.example.model.InviteSharePayload
import com.example.model.LastRoundBetSnapshot
import com.example.model.LiveRoundAnalytics
import com.example.model.LocalizedStrings
import com.example.model.OfficialWinningResult
import com.example.model.ParityType
import com.example.model.PastResultsStats
import com.example.model.RangeGroup
import com.example.model.ReferralInviteHelper
import com.example.model.RouletteRules
import com.example.model.SessionBetRecord
import com.example.model.SessionBetTotals
import com.example.model.UserStatusCounts
import com.example.model.WalletTransactionRecord
import java.util.Locale

enum class PlayerStatusFilter {
  ALL,
  LIVE_ONLY,
  OFFLINE_ONLY,
}

sealed interface BetTarget {
  data class SingleNumber(val number: Int) : BetTarget
  data object Even : BetTarget
  data object Odd : BetTarget
  data object Red : BetTarget
  data object Black : BetTarget
  data class Range(val group: RangeGroup) : BetTarget
}

data class BetEntry(val target: BetTarget, val amount: Long)

data class SpinOutcome(
  val winningNumber: Int,
  val parity: ParityType,
  val winningRange: RangeGroup?,
  val totalBetPlaced: Long,
  val numberWin: Long,
  val parityWin: Long,
  val rangeWin: Long,
  val colorWin: Long = 0L,
  val payoutWon: Long,
  val spinId: Long,
)

data class RouletteUiState(
  val profileWalletBalance: Long = 0L,
  val activePlayerId: String? = null,
  val activePlayerName: String = "",
  val rtdbSyncedLiveBalance: Long? = null,
  val rtdbSyncedWinningCoins: Long? = null,
  val rtdbSyncedTotalAdded: Long? = null,
  val rtdbSyncedTotalWithdrawn: Long? = null,
  val isCloudSyncing: Boolean = false,
  val selectedChip: Long = 10L,
  val customChipInput: String = "",
  val numberBets: Map<Int, Long> = emptyMap(),
  val evenBet: Long = 0L,
  val oddBet: Long = 0L,
  val redBet: Long = 0L,
  val blackBet: Long = 0L,
  val rangeBets: Map<RangeGroup, Long> = emptyMap(),
  val betStack: List<BetEntry> = emptyList(),
  val isSpinning: Boolean = false,
  val pendingWinningNumber: Int? = null,
  val lastOutcome: SpinOutcome? = null,
  val history: List<Int> = emptyList(),
  val recentSpins: List<SpinRecord> = emptyList(),
  val lockedNumbers: List<Int> = emptyList(),
  val globalLiveResult: Int? = null,
  val language: AppLanguage = AppLanguage.ENGLISH,
  val isMuted: Boolean = false,
  val toastMessage: String? = null,
  val toastId: Long = 0L,
  val confettiBurstId: Long = 0L,
  val lmPlayers: List<LmPlayer> = emptyList(),
  val isLedgerBusy: Boolean = false,
  val ledgerNotice: String? = null,
  val liveRoundSettings: LiveRoundSettings? = null,
  val currentRoundBets: List<RoundBetEntry> = emptyList(),
  val roundAnalytics: LiveRoundAnalytics = LiveRoundAnalytics(),
  val roundSecondsRemaining: Int = RouletteRules.DEFAULT_ROUND_DURATION_SECONDS,
  val resultHoldSecondsRemaining: Int = 0,
  val isMonitorBusy: Boolean = false,
  val adminMonitorNotice: String? = null,
  val isAdminUnlocked: Boolean = true,
  val adminId: String = "admin",
  val isUsingDefaultAdminCreds: Boolean = true,
  val isAdminAuthBusy: Boolean = false,
  val adminAuthNotice: String? = null,
  val isAdminAuthError: Boolean = false,
  val adminAuthErrorToken: Long = 0L,
  val latestDeclaredResult: OfficialWinningResult? = null,
  val statusEvaluationEpochMs: Long = System.currentTimeMillis(),
  val playerStatusFilter: PlayerStatusFilter = PlayerStatusFilter.ALL,
  val appRelease: AppReleaseInfo = AppReleaseInfo(),
  val isApkSettingsBusy: Boolean = false,
  val apkSettingsNotice: String? = null,
  val isApkSettingsError: Boolean = false,
  val isGameSettingsBusy: Boolean = false,
  val gameSettingsNotice: String? = null,
  val isGameSettingsError: Boolean = false,
  val currentUserId: String = "",
  val currentSessionId: String = "",
  val loginTimestampMs: Long = 0L,
  val sessionBets: List<SessionBetRecord> = emptyList(),
  val backendReferralCode: String? = null,
  val rtdbLatestApkUrl: String = "",
  val isInviteRefreshing: Boolean = false,
  val isOffline: Boolean = false,
  val announcementText: String = "",
  val lastCompletedBetSnapshot: LastRoundBetSnapshot? = null,
  val myTransactions: List<WalletTransactionRecord> = emptyList(),
  val isActivePlayerBlocked: Boolean = false,
  val hapticTickToken: Long = 0L,
  val hapticWinToken: Long = 0L,
  val hapticChipToken: Long = 0L,
  val isBetActionBusy: Boolean = false,
  val confirmedRoundNumber: Long = 0L,
) {
  val strings: LocalizedStrings
    get() = GameStrings.forLanguage(language)

  val activePlayer: LmPlayer?
    get() = activePlayerId?.let { id -> lmPlayers.firstOrNull { it.id == id } }

  val effectivePlayerId: String
    get() =
      activePlayer?.id?.takeIf { it.isNotBlank() }
        ?: activePlayerId?.takeIf { it.isNotBlank() }
        ?: currentUserId

  val effectivePlayerName: String
    get() =
      activePlayer?.username?.takeIf { it.isNotBlank() }
        ?: activePlayerName.takeIf { it.isNotBlank() }
        ?: currentUserId.ifBlank { "Player" }

  val cloudWalletBalance: Long
    get() = (rtdbSyncedLiveBalance ?: 0L).coerceAtLeast(0L)

  val winningCoins: Long
    get() = (rtdbSyncedWinningCoins ?: 0L).coerceAtLeast(0L)

  val totalAddedWalletBalance: Long
    get() = (rtdbSyncedTotalAdded ?: 0L).coerceAtLeast(0L)

  val totalWithdrawnWalletBalance: Long
    get() = (rtdbSyncedTotalWithdrawn ?: 0L).coerceAtLeast(0L)

  val totalBet: Long
    get() = numberBets.values.sum() + evenBet + oddBet + redBet + blackBet + rangeBets.values.sum()

  // Live balance in RTDB (users/$userId/coins) is deducted immediately on bet placement.
  val walletBalance: Long
    get() = cloudWalletBalance.coerceAtLeast(0L)

  val isResultHoldActive: Boolean
    get() = resultHoldSecondsRemaining > 0 && !isSpinning

  val isLast5SecondsLocked: Boolean
    get() =
      !isSpinning &&
        !isResultHoldActive &&
        roundSecondsRemaining in 1..RouletteRules.BETTING_LOCK_THRESHOLD_SECONDS

  val isMaintenanceActive: Boolean
    get() = liveRoundSettings?.maintenanceMode == true

  val isBettingLocked: Boolean
    get() =
      isMaintenanceActive ||
        isSpinning ||
        isResultHoldActive ||
        roundSecondsRemaining <= RouletteRules.BETTING_LOCK_THRESHOLD_SECONDS

  val isInsufficientBalance: Boolean
    get() =
      totalBet == 0L && (cloudWalletBalance <= 0L || cloudWalletBalance < selectedChip)

  val insufficientBalanceMessage: String
    get() {
      val formatted = RouletteRules.formatRupees(cloudWalletBalance).removePrefix("₹")
      return String.format(Locale.US, strings.insufficientBalanceTemplate, formatted)
    }

  val potentialMaxWin: Long
    get() =
      RouletteRules.calculatePotentialMaxWin(
        numberBets = numberBets,
        evenBet = evenBet,
        oddBet = oddBet,
        rangeBets = rangeBets,
        redBet = redBet,
        blackBet = blackBet,
      )

  val pastResultsStats: PastResultsStats
    get() = RouletteRules.computePastResultsStats(history)

  val userStatusCounts: UserStatusCounts
    get() =
      RouletteRules.computeUserStatusCounts(
        lastActiveTimesMs = lmPlayers.map { it.lastActive?.toDate()?.time },
        nowEpochMs = statusEvaluationEpochMs,
      )

  val isLockedOverrideActive: Boolean
    get() =
      lockedNumbers.isNotEmpty() ||
        (liveRoundSettings?.mode == "LOCKED" &&
          (liveRoundSettings.forcedWinningNumber ?: -1) in 0..36)

  val currentRoundNumber: Long
    get() = (liveRoundSettings?.roundNumber ?: 1L).coerceAtLeast(1L)

  val inviteSharePayload: InviteSharePayload
    get() {
      val code =
        ReferralInviteHelper.deriveReferralCode(
          explicitServerCode = backendReferralCode,
          activePlayerId = effectivePlayerId,
          activePlayerName = effectivePlayerName,
          firebaseUserId = currentUserId,
        )
      val rawUrl = appRelease.latestApkUrl.ifBlank { rtdbLatestApkUrl }
      return ReferralInviteHelper.buildPayload(referralCode = code, rawApkLink = rawUrl)
    }

  val sessionBetTotals: SessionBetTotals
    get() = RouletteRules.computeSessionBetTotals(sessionBets)

  val isCurrentRoundBetConfirmed: Boolean
    get() = confirmedRoundNumber == currentRoundNumber && totalBet > 0L
}
