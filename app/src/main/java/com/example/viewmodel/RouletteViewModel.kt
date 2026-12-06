package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.CasinoSoundEngine
import com.example.data.AdminAuthRepository
import com.example.data.CasinoFirestoreRepository
import com.example.data.LiveRoundSettings
import com.example.model.ApkReleaseHelper
import com.example.model.AppLanguage
import com.example.model.AppReleaseInfo
import com.example.model.BetValidationRejection
import com.example.model.LastRoundBetSnapshot
import com.example.model.RangeGroup
import com.example.model.ReferralInviteHelper
import com.example.model.RouletteRules
import com.example.model.SessionBetRecord
import com.example.model.SessionBetStatus
import com.example.model.WalletTransactionRecord
import com.example.model.WalletTxType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.Date
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.util.Locale
import org.json.JSONArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class RouletteViewModel(
  private val repository: CasinoFirestoreRepository,
  private val currentUserId: String,
  private val adminAuthRepository: AdminAuthRepository? = null,
) : ViewModel() {

  private val soundEngine = CasinoSoundEngine()
  private val random = SecureRandom()

  private val _uiState = MutableStateFlow(RouletteUiState(currentUserId = currentUserId))
  val uiState: StateFlow<RouletteUiState> = _uiState.asStateFlow()

  private var activeSpinBetTotal: Long = 0L
  private var activeSpinNumberBets: Map<Int, Long> = emptyMap()
  private var activeSpinEvenBet: Long = 0L
  private var activeSpinOddBet: Long = 0L
  private var activeSpinRedBet: Long = 0L
  private var activeSpinBlackBet: Long = 0L
  private var activeSpinRangeBets: Map<RangeGroup, Long> = emptyMap()
  private var activeSpinBaseBalance: Long = 0L
  private var activeSpinPlayerId: String? = null
  private var activeSpinPlayerName: String = "Main Wallet"
  private var activeSpinRoundNumber: Long = 1L
  private var activeSpinSessionId: String = ""

  private var roundAnchorEpochMs: Long = System.currentTimeMillis()
  private var lastAnchoredRoundNumber: Long = -1L
  private var lastExpiredRoundHandled: Long = -1L
  private var spinStartedAtMs: Long = 0L
  private var rtdbPreselectedWinner: Pair<Long, Int>? = null
  private var lastBetTapMonotonicMs: Long = 0L
  private var betSyncJob: kotlinx.coroutines.Job? = null
  private var sessionBetSyncJob: kotlinx.coroutines.Job? = null
  private val currentRoundPlacedAtTimes = mutableMapOf<String, Long>()

  init {
    viewModelScope.launch {
      repository.ensureUserProfileExists(currentUserId).onFailure { error ->
        Log.w(TAG, "Profile initialization failed", error)
        showToast(error.localizedMessage ?: "Failed to sync cloud wallet")
      }
      repository.ensureLiveRoundSettingsExists(currentUserId).onFailure { error ->
        Log.w(TAG, "Live round initialization failed", error)
      }
      repository.ensureAppReleaseSettingsExists(currentUserId).onFailure { error ->
        Log.w(TAG, "App release initialization failed", error)
      }
    }

    observeUserAndLedgerStreams()
    observeLiveRoundStreams()
    observeAdminSessionStream()
    observeAppReleaseStreams()
    refreshInviteDetails(silent = true)
    startRoundCountdownTicker()
    startLiveStatusEvaluatorLoop()
    startActivePlayerHeartbeatLoop()
    startRtdbControlSyncLoop()
  }

  private fun startRtdbControlSyncLoop() {
    viewModelScope.launch {
      while (isActive) {
        syncRtdbControlsAndPlayerSecurity()
        delay(4_500L)
      }
    }
  }

  fun onConnectivityChanged(isOnline: Boolean) {
    val prevOffline = _uiState.value.isOffline
    if (prevOffline == !isOnline) return
    _uiState.update { it.copy(isOffline = !isOnline) }
    if (isOnline && prevOffline) {
      refreshLiveSyncNow(showRestoredToast = true)
    }
  }

  fun refreshLiveSyncNow(showRestoredToast: Boolean = false) {
    viewModelScope.launch {
      syncRtdbControlsAndPlayerSecurity()
      refreshInviteDetails(silent = true)
      if (showRestoredToast) {
        showToast(_uiState.value.strings.connectionRestoredToast)
      }
    }
  }

  private suspend fun syncRtdbControlsAndPlayerSecurity() {
    val announcement = fetchRtdbAnnouncement()
    val rtdbControl = fetchRtdbGameAndSettingsControl()
    val rtdbHistory = fetchRtdbResultsHistory()

    if (rtdbControl != null) {
      val preWinner = rtdbControl.winningNumber
      val preWinnerRound = rtdbControl.winningRoundNumber
      if (preWinner != null && preWinner in 0..36 && preWinnerRound > 0L) {
        rtdbPreselectedWinner = preWinnerRound to preWinner
      }
      _uiState.update { current ->
        val existing = current.liveRoundSettings ?: LiveRoundSettings()
        val effectiveRound = maxOf(existing.roundNumber, rtdbControl.roundNumber)
        val mergedMode =
          if (rtdbControl.forcedWinningNumber != null) "LOCKED" else rtdbControl.mode
        val updatedSettings =
          existing.copy(
            mode = mergedMode,
            forcedWinningNumber = rtdbControl.forcedWinningNumber,
            roundNumber = effectiveRound,
            roundDurationSeconds = rtdbControl.roundDurationSeconds,
            maintenanceMode = rtdbControl.maintenanceMode || !rtdbControl.gameEnabled,
            maintenanceMessage = rtdbControl.maintenanceMessage,
            roundStartedAt =
              if (rtdbControl.startTimeMs > 0L) Timestamp(Date(rtdbControl.startTimeMs))
              else existing.roundStartedAt,
          )
        if (effectiveRound != lastAnchoredRoundNumber && !current.isSpinning && rtdbControl.startTimeMs > 0L) {
          lastAnchoredRoundNumber = effectiveRound
          roundAnchorEpochMs = rtdbControl.startTimeMs
        }
        val nextHistory =
          if (rtdbHistory.isEmpty()) {
            current.history
          } else if (current.history.isEmpty()) {
            rtdbHistory.take(RouletteRules.MAX_HISTORY_SIZE)
          } else if (
            rtdbHistory.first() != current.history.first() &&
              rtdbControl.winningRoundNumber >= current.currentRoundNumber - 1L
          ) {
            (listOf(rtdbHistory.first()) + current.history).take(RouletteRules.MAX_HISTORY_SIZE)
          } else {
            current.history
          }
        current.copy(
          announcementText = announcement,
          liveRoundSettings = updatedSettings,
          history = nextHistory,
        )
      }
    } else {
      _uiState.update { current ->
        if (current.announcementText != announcement) {
          current.copy(announcementText = announcement)
        } else {
          current
        }
      }
    }

    val snapshot = _uiState.value
    val activePid = snapshot.activePlayerId
    if (!activePid.isNullOrBlank()) {
      val securityState = fetchRtdbPlayerSecurityState(activePid)
      if (securityState != null) {
        if (securityState.isBlocked) {
          forceLogoutDueToAdmin(blocked = true)
          return
        }
        if (
          securityState.forceLogoutAtMs > 0L &&
            snapshot.loginTimestampMs > 0L &&
            securityState.forceLogoutAtMs > snapshot.loginTimestampMs
        ) {
          forceLogoutDueToAdmin(blocked = false)
          return
        }
      }
    }

    val effectivePid =
      activePid?.takeIf { it.isNotBlank() } ?: snapshot.currentUserId.takeIf { it.isNotBlank() }
    if (!effectivePid.isNullOrBlank()) {
      val syncedBalances = fetchRtdbPlayerBalances(effectivePid)
      if (syncedBalances != null && !_uiState.value.isSpinning) {
        _uiState.update {
          it.copy(
            rtdbSyncedLiveBalance = syncedBalances.liveBalance,
            rtdbSyncedTotalAdded = syncedBalances.totalAddedBalance,
            rtdbSyncedTotalWithdrawn = syncedBalances.totalWithdrawn,
          )
        }
      }
      val txs = fetchRtdbWalletTransactions(effectivePid)
      if (txs != null) {
        _uiState.update { it.copy(myTransactions = txs) }
      }
    }
  }

  private fun forceLogoutDueToAdmin(blocked: Boolean) {
    val state = _uiState.value
    val prevPid = state.activePlayerId ?: state.currentUserId
    val prevSid = state.currentSessionId
    val prevBets = state.sessionBets
    currentRoundPlacedAtTimes.clear()
    val msg =
      if (blocked) state.strings.blockedAccountLogoutMsg
      else state.strings.forceLogoutMsg
    _uiState.update {
      it.copy(
        activePlayerId = null,
        rtdbSyncedLiveBalance = null,
        rtdbSyncedTotalAdded = null,
        rtdbSyncedTotalWithdrawn = null,
        currentSessionId = "",
        loginTimestampMs = 0L,
        isActivePlayerBlocked = blocked,
        sessionBets = emptyList(),
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 0L,
        blackBet = 0L,
        rangeBets = emptyMap(),
        betStack = emptyList(),
        toastMessage = msg,
        toastId = System.nanoTime(),
      )
    }
    if (prevSid.isNotBlank()) {
      viewModelScope.launch {
        archiveAndClearRtdbSession(prevPid, prevSid, prevBets)
      }
    }
    syncCurrentNumberBetsToCloud()
  }

  private fun startLiveStatusEvaluatorLoop() {
    viewModelScope.launch {
      while (isActive) {
        delay(RouletteRules.LIVE_STATUS_EVALUATION_INTERVAL_MS)
        _uiState.update { it.copy(statusEvaluationEpochMs = System.currentTimeMillis()) }
      }
    }
  }

  private fun startActivePlayerHeartbeatLoop() {
    viewModelScope.launch {
      while (isActive) {
        val snapshot = _uiState.value
        val playerId = snapshot.activePlayerId
        if (!playerId.isNullOrBlank()) {
          repository.touchPlayerHeartbeat(currentUserId, playerId)
          if (snapshot.currentSessionId.isNotBlank()) {
            pushRtdbPlayerSessionHeartbeat(playerId, snapshot.currentSessionId)
          }
        }
        delay(RouletteRules.PLAYER_HEARTBEAT_INTERVAL_MS)
      }
    }
  }

  private fun observeAdminSessionStream() {
    val authRepo = adminAuthRepository ?: return
    viewModelScope.launch {
      authRepo.ensureInitialized()
      authRepo.sessionState.collect { session ->
        _uiState.update { state ->
          state.copy(
            isAdminUnlocked = session.isUnlocked,
            adminId = session.adminId,
            isUsingDefaultAdminCreds = session.isUsingDefaultCreds,
          )
        }
      }
    }
  }

  private fun observeAppReleaseStreams() {
    adminAuthRepository?.let { authRepo ->
      viewModelScope.launch {
        authRepo.appReleaseState.collect { cached ->
          _uiState.update { state ->
            if (state.appRelease.latestApkUrl.isBlank() && cached.latestApkUrl.isNotBlank()) {
              state.copy(appRelease = cached)
            } else {
              state
            }
          }
        }
      }
    }

    viewModelScope.launch {
      repository
        .observeAppReleaseSettings(currentUserId)
        .catch { error ->
          val rootError = unwrapFirestoreError(error)
          Log.w(TAG, "Error observing app release settings", rootError)
        }
        .collect { settings ->
          if (settings != null) {
            val info =
              AppReleaseInfo(
                latestApkUrl = settings.latestApkUrl,
                appVersion = ApkReleaseHelper.normalizeVersion(settings.appVersion),
              )
            _uiState.update { it.copy(appRelease = info) }
            adminAuthRepository?.cacheAppRelease(info.latestApkUrl, info.appVersion)
          }
        }
    }
  }

  private fun observeUserAndLedgerStreams() {
    viewModelScope.launch {
      repository
        .observeWalletProfile(currentUserId)
        .catch { error ->
          val rootError = unwrapFirestoreError(error)
          Log.w(TAG, "Error observing wallet profile", rootError)
          _uiState.update { it.copy(isCloudSyncing = false) }
          showToast(rootError.localizedMessage ?: "Failed to sync wallet")
        }
        .collect { profile ->
          if (profile != null) {
            val lang = AppLanguage.fromCode(profile.languageCode)
            soundEngine.isMuted = profile.muted
            _uiState.update { state ->
              state.copy(
                profileWalletBalance = profile.walletBalance,
                language = lang,
                isMuted = profile.muted,
                isCloudSyncing = false,
              )
            }
          } else {
            _uiState.update { it.copy(isCloudSyncing = false) }
          }
        }
    }

    viewModelScope.launch {
      repository
        .observeRecentSpins(currentUserId)
        .catch { error ->
          val rootError = unwrapFirestoreError(error)
          Log.w(TAG, "Error observing spin history", rootError)
        }
        .collect { spins ->
          val numbers = spins.map { it.winningNumber }.take(RouletteRules.MAX_HISTORY_SIZE)
          _uiState.update { state -> state.copy(history = numbers, recentSpins = spins) }
        }
    }

    viewModelScope.launch {
      repository
        .observeLmPlayers(currentUserId)
        .catch { error ->
          val rootError = unwrapFirestoreError(error)
          Log.w(TAG, "Error observing player ledger", rootError)
        }
        .collect { players ->
          _uiState.update { state -> state.copy(lmPlayers = players) }
        }
    }
  }

  private fun observeLiveRoundStreams() {
    viewModelScope.launch {
      repository
        .observeLiveRoundSettings(currentUserId)
        .catch { error ->
          val rootError = unwrapFirestoreError(error)
          Log.w(TAG, "Error observing live round settings", rootError)
        }
        .collect { settings ->
          if (settings != null) {
            val roundNum = settings.roundNumber.coerceAtLeast(1L)
            if (roundNum != lastAnchoredRoundNumber) {
              lastAnchoredRoundNumber = roundNum
              val serverMs = settings.roundStartedAt?.toDate()?.time
              val nowMs = System.currentTimeMillis()
              val durationMs =
                settings.roundDurationSeconds
                  .coerceIn(10, 300)
                  .toLong() * 1000L
              roundAnchorEpochMs =
                if (serverMs != null && (nowMs - serverMs) in 0L..durationMs) {
                  serverMs
                } else {
                  nowMs
                }
            }
            _uiState.update { it.copy(liveRoundSettings = settings) }
          }
        }
    }

    viewModelScope.launch {
      repository
        .observeCurrentRoundBets(currentUserId)
        .catch { error ->
          val rootError = unwrapFirestoreError(error)
          Log.w(TAG, "Error observing current round bets", rootError)
        }
        .collect { entries ->
          val aggregated =
            entries
              .filter { it.number in 0..36 && it.amount > 0L }
              .groupBy { it.number }
              .mapValues { (_, list) -> list.sumOf { it.amount } }
          val analytics = RouletteRules.computeLiveRoundAnalytics(aggregated)
          _uiState.update {
            it.copy(
              currentRoundBets = entries,
              roundAnalytics = analytics,
            )
          }
        }
    }
  }

  private fun startRoundCountdownTicker() {
    viewModelScope.launch {
      while (isActive) {
        val state = _uiState.value
        val settings = state.liveRoundSettings
        val durationSec =
          (settings?.roundDurationSeconds ?: RouletteRules.DEFAULT_ROUND_DURATION_SECONDS)
            .coerceIn(10, 300)

        if (state.isMaintenanceActive) {
          delay(1000L)
          continue
        }

        // Safety watchdog: ensure the 24/7 loop never stays stuck if UI composition pauses during spin
        if (state.isSpinning && spinStartedAtMs > 0L && (System.currentTimeMillis() - spinStartedAtMs) >= 8_500L) {
          completeSpin(state.pendingWinningNumber ?: 0)
          delay(1000L)
          continue
        }

        if (state.resultHoldSecondsRemaining > 0 && !state.isSpinning) {
          val nextHold = (state.resultHoldSecondsRemaining - 1).coerceAtLeast(0)
          if (nextHold == 0) {
            roundAnchorEpochMs = System.currentTimeMillis()
            _uiState.update {
              it.copy(
                resultHoldSecondsRemaining = 0,
                roundSecondsRemaining = durationSec,
              )
            }
          } else {
            _uiState.update { it.copy(resultHoldSecondsRemaining = nextHold) }
          }
        } else if (!state.isSpinning) {
          val roundNum = (settings?.roundNumber ?: 1L).coerceAtLeast(1L)
          val elapsedSec =
            ((System.currentTimeMillis() - roundAnchorEpochMs) / 1000L).coerceAtLeast(0L)
          val remaining = (durationSec - elapsedSec.toInt()).coerceIn(0, durationSec)

          if (state.roundSecondsRemaining != remaining) {
            val isUrgentCountdownTick =
              remaining in 1..RouletteRules.BETTING_LOCK_THRESHOLD_SECONDS
            if (isUrgentCountdownTick) {
              soundEngine.playTimerTick()
            }
            _uiState.update {
              it.copy(
                roundSecondsRemaining = remaining,
                hapticTickToken =
                  if (isUrgentCountdownTick) System.nanoTime() else it.hapticTickToken,
              )
            }
          }

          if (remaining == 0 && lastExpiredRoundHandled != roundNum) {
            lastExpiredRoundHandled = roundNum
            triggerAutoRoundSpin()
          }
        }

        delay(1000L)
      }
    }
  }

  private fun unwrapFirestoreError(error: Throwable): Throwable {
    val firestoreError =
      generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    return firestoreError ?: error
  }

  fun selectChip(amount: Long) {
    if (_uiState.value.isBettingLocked) return
    soundEngine.playChipClick()
    _uiState.update { it.copy(selectedChip = amount, toastMessage = null) }
  }

  fun onCustomChipInputChanged(input: String) {
    val filtered = input.filter { it.isDigit() }.take(6)
    _uiState.update { it.copy(customChipInput = filtered) }
  }

  fun applyCustomChip() {
    val state = _uiState.value
    if (state.isBettingLocked) return
    val amount = state.customChipInput.toLongOrNull()
    if (amount == null || amount <= 0L) {
      showToast(state.strings.invalidCustomChip)
      return
    }
    soundEngine.playChipClick()
    _uiState.update { it.copy(selectedChip = amount, toastMessage = null) }
  }

  fun placeNumberBet(number: Int) {
    placeBet(BetTarget.SingleNumber(number))
  }

  fun placeEvenBet() {
    placeBet(BetTarget.Even)
  }

  fun placeOddBet() {
    placeBet(BetTarget.Odd)
  }

  fun placeRedBet() {
    placeBet(BetTarget.Red)
  }

  fun placeBlackBet() {
    placeBet(BetTarget.Black)
  }

  fun placeRangeBet(group: RangeGroup) {
    placeBet(BetTarget.Range(group))
  }

  private fun placeBet(target: BetTarget) {
    val state = _uiState.value
    val nowMonoMs = System.nanoTime() / 1_000_000L
    val msSinceLastTap =
      if (lastBetTapMonotonicMs == 0L) Long.MAX_VALUE else (nowMonoMs - lastBetTapMonotonicMs)
    val stake = state.selectedChip
    val validation =
      RouletteRules.validateBetPlacement(
        stakeToAdd = stake,
        currentBalance = state.walletBalance,
        secondsRemaining = state.roundSecondsRemaining,
        isSpinning = state.isSpinning,
        isResultHold = state.isResultHoldActive,
        isMaintenanceActive = state.isMaintenanceActive,
        isAccountBlocked = state.isActivePlayerBlocked,
        msSinceLastTap = msSinceLastTap,
      )
    if (!validation.isAllowed) {
      when (validation.rejection) {
        BetValidationRejection.ACCOUNT_BLOCKED -> showToast(state.strings.blockedAccountLogoutMsg)
        BetValidationRejection.MAINTENANCE_ACTIVE -> showToast(state.strings.maintenanceActiveToast)
        BetValidationRejection.INVALID_AMOUNT -> showToast(state.strings.invalidCustomChip)
        BetValidationRejection.INSUFFICIENT_BALANCE -> showToast(state.insufficientBalanceMessage)
        BetValidationRejection.ROUND_LOCKED_OR_SPINNING,
        BetValidationRejection.DOUBLE_TAP_COOLDOWN,
        null -> Unit
      }
      return
    }
    lastBetTapMonotonicMs = nowMonoMs

    val nowMs = System.currentTimeMillis()
    soundEngine.playChipClick()
    _uiState.update { current ->
      val updatedNumbers = current.numberBets.toMutableMap()
      val updatedRanges = current.rangeBets.toMutableMap()
      var updatedEven = current.evenBet
      var updatedOdd = current.oddBet
      var updatedRed = current.redBet
      var updatedBlack = current.blackBet
      when (target) {
        is BetTarget.SingleNumber -> {
          updatedNumbers[target.number] = (updatedNumbers[target.number] ?: 0L) + stake
        }
        BetTarget.Even -> updatedEven += stake
        BetTarget.Odd -> updatedOdd += stake
        BetTarget.Red -> updatedRed += stake
        BetTarget.Black -> updatedBlack += stake
        is BetTarget.Range -> {
          updatedRanges[target.group] = (updatedRanges[target.group] ?: 0L) + stake
        }
      }
      val activeSessId = ensureOrCreateLocalSessionId(current, nowMs)
      val activePid = current.activePlayer?.id ?: current.currentUserId.ifBlank { "main_wallet" }
      val activePname = current.activePlayer?.username ?: "Main Wallet"
      val roundNum = current.currentRoundNumber
      val pendingForRound =
        RouletteRules.buildPendingSessionBetsForRound(
          sessionId = activeSessId,
          playerId = activePid,
          playerName = activePname,
          roundNumber = roundNum,
          numberBets = updatedNumbers,
          evenBet = updatedEven,
          oddBet = updatedOdd,
          redBet = updatedRed,
          blackBet = updatedBlack,
          rangeBets = updatedRanges,
          placedAtTimesMs = currentRoundPlacedAtTimes,
          nowEpochMs = nowMs,
        )
      val pastRoundBets =
        current.sessionBets.filterNot {
          it.roundNumber == roundNum && it.status == SessionBetStatus.PENDING
        }
      current.copy(
        currentSessionId = activeSessId,
        loginTimestampMs = if (current.loginTimestampMs > 0L) current.loginTimestampMs else nowMs,
        numberBets = updatedNumbers,
        evenBet = updatedEven,
        oddBet = updatedOdd,
        redBet = updatedRed,
        blackBet = updatedBlack,
        rangeBets = updatedRanges,
        betStack = current.betStack + BetEntry(target, stake),
        sessionBets = pendingForRound + pastRoundBets,
        hapticChipToken = System.nanoTime(),
        toastMessage = null,
      )
    }

    if (target is BetTarget.SingleNumber) {
      syncCurrentNumberBetsToCloud()
    }
    syncActiveSessionBetsToRtdb()
  }

  fun repeatLastBet() {
    val state = _uiState.value
    val snapshot = state.lastCompletedBetSnapshot
    if (snapshot == null || !snapshot.isNotEmpty) {
      showToast(state.strings.noPreviousBetToast)
      return
    }
    val nowMonoMs = System.nanoTime() / 1_000_000L
    val msSinceLastTap =
      if (lastBetTapMonotonicMs == 0L) Long.MAX_VALUE else (nowMonoMs - lastBetTapMonotonicMs)
    val validation =
      RouletteRules.validateBetPlacement(
        stakeToAdd = snapshot.totalStake,
        currentBalance = state.walletBalance,
        secondsRemaining = state.roundSecondsRemaining,
        isSpinning = state.isSpinning,
        isResultHold = state.isResultHoldActive,
        isMaintenanceActive = state.isMaintenanceActive,
        isAccountBlocked = state.isActivePlayerBlocked,
        msSinceLastTap = msSinceLastTap,
      )
    if (!validation.isAllowed) {
      when (validation.rejection) {
        BetValidationRejection.ACCOUNT_BLOCKED -> showToast(state.strings.blockedAccountLogoutMsg)
        BetValidationRejection.MAINTENANCE_ACTIVE -> showToast(state.strings.maintenanceActiveToast)
        BetValidationRejection.INSUFFICIENT_BALANCE -> showToast(state.insufficientBalanceMessage)
        BetValidationRejection.INVALID_AMOUNT,
        BetValidationRejection.ROUND_LOCKED_OR_SPINNING,
        BetValidationRejection.DOUBLE_TAP_COOLDOWN,
        null -> Unit
      }
      return
    }
    lastBetTapMonotonicMs = nowMonoMs

    val nowMs = System.currentTimeMillis()
    soundEngine.playChipClick()
    _uiState.update { current ->
      val updatedNumbers = current.numberBets.toMutableMap()
      snapshot.numberBets.forEach { (num, amt) ->
        if (amt > 0L) updatedNumbers[num] = (updatedNumbers[num] ?: 0L) + amt
      }
      val updatedRanges = current.rangeBets.toMutableMap()
      snapshot.rangeBets.forEach { (grp, amt) ->
        if (amt > 0L) updatedRanges[grp] = (updatedRanges[grp] ?: 0L) + amt
      }
      val updatedEven = current.evenBet + snapshot.evenBet
      val updatedOdd = current.oddBet + snapshot.oddBet
      val updatedRed = current.redBet + snapshot.redBet
      val updatedBlack = current.blackBet + snapshot.blackBet

      val addedEntries = buildList {
        snapshot.numberBets.forEach { (num, amt) ->
          if (amt > 0L) add(BetEntry(BetTarget.SingleNumber(num), amt))
        }
        if (snapshot.evenBet > 0L) add(BetEntry(BetTarget.Even, snapshot.evenBet))
        if (snapshot.oddBet > 0L) add(BetEntry(BetTarget.Odd, snapshot.oddBet))
        if (snapshot.redBet > 0L) add(BetEntry(BetTarget.Red, snapshot.redBet))
        if (snapshot.blackBet > 0L) add(BetEntry(BetTarget.Black, snapshot.blackBet))
        snapshot.rangeBets.forEach { (grp, amt) ->
          if (amt > 0L) add(BetEntry(BetTarget.Range(grp), amt))
        }
      }

      val activeSessId = ensureOrCreateLocalSessionId(current, nowMs)
      val activePid = current.activePlayer?.id ?: current.currentUserId.ifBlank { "main_wallet" }
      val activePname = current.activePlayer?.username ?: "Main Wallet"
      val roundNum = current.currentRoundNumber
      val pendingForRound =
        RouletteRules.buildPendingSessionBetsForRound(
          sessionId = activeSessId,
          playerId = activePid,
          playerName = activePname,
          roundNumber = roundNum,
          numberBets = updatedNumbers,
          evenBet = updatedEven,
          oddBet = updatedOdd,
          redBet = updatedRed,
          blackBet = updatedBlack,
          rangeBets = updatedRanges,
          placedAtTimesMs = currentRoundPlacedAtTimes,
          nowEpochMs = nowMs,
        )
      val pastRoundBets =
        current.sessionBets.filterNot {
          it.roundNumber == roundNum && it.status == SessionBetStatus.PENDING
        }
      current.copy(
        currentSessionId = activeSessId,
        loginTimestampMs = if (current.loginTimestampMs > 0L) current.loginTimestampMs else nowMs,
        numberBets = updatedNumbers,
        evenBet = updatedEven,
        oddBet = updatedOdd,
        redBet = updatedRed,
        blackBet = updatedBlack,
        rangeBets = updatedRanges,
        betStack = current.betStack + addedEntries,
        sessionBets = pendingForRound + pastRoundBets,
        hapticChipToken = System.nanoTime(),
        toastMessage = current.strings.repeatedLastBetToast,
        toastId = System.nanoTime(),
      )
    }

    if (snapshot.numberBets.isNotEmpty()) {
      syncCurrentNumberBetsToCloud()
    }
    syncActiveSessionBetsToRtdb()
  }

  fun undoLastBet() {
    val state = _uiState.value
    if (state.isBettingLocked || state.betStack.isEmpty()) return
    val last = state.betStack.last()
    val nowMs = System.currentTimeMillis()
    soundEngine.playChipClick()
    _uiState.update { current ->
      val updatedNumbers = current.numberBets.toMutableMap()
      val updatedRanges = current.rangeBets.toMutableMap()
      var updatedEven = current.evenBet
      var updatedOdd = current.oddBet
      var updatedRed = current.redBet
      var updatedBlack = current.blackBet
      when (last.target) {
        is BetTarget.SingleNumber -> {
          val remaining = (updatedNumbers[last.target.number] ?: 0L) - last.amount
          if (remaining > 0L) {
            updatedNumbers[last.target.number] = remaining
          } else {
            updatedNumbers.remove(last.target.number)
          }
        }
        BetTarget.Even -> updatedEven = (updatedEven - last.amount).coerceAtLeast(0L)
        BetTarget.Odd -> updatedOdd = (updatedOdd - last.amount).coerceAtLeast(0L)
        BetTarget.Red -> updatedRed = (updatedRed - last.amount).coerceAtLeast(0L)
        BetTarget.Black -> updatedBlack = (updatedBlack - last.amount).coerceAtLeast(0L)
        is BetTarget.Range -> {
          val remaining = (updatedRanges[last.target.group] ?: 0L) - last.amount
          if (remaining > 0L) {
            updatedRanges[last.target.group] = remaining
          } else {
            updatedRanges.remove(last.target.group)
          }
        }
      }
      val roundNum = current.currentRoundNumber
      val activeSessId = current.currentSessionId
      val activePid = current.activePlayer?.id ?: current.currentUserId.ifBlank { "main_wallet" }
      val activePname = current.activePlayer?.username ?: "Main Wallet"
      val pendingForRound =
        RouletteRules.buildPendingSessionBetsForRound(
          sessionId = activeSessId,
          playerId = activePid,
          playerName = activePname,
          roundNumber = roundNum,
          numberBets = updatedNumbers,
          evenBet = updatedEven,
          oddBet = updatedOdd,
          redBet = updatedRed,
          blackBet = updatedBlack,
          rangeBets = updatedRanges,
          placedAtTimesMs = currentRoundPlacedAtTimes,
          nowEpochMs = nowMs,
        )
      val pastRoundBets =
        current.sessionBets.filterNot {
          it.roundNumber == roundNum && it.status == SessionBetStatus.PENDING
        }
      current.copy(
        numberBets = updatedNumbers,
        evenBet = updatedEven,
        oddBet = updatedOdd,
        redBet = updatedRed,
        blackBet = updatedBlack,
        rangeBets = updatedRanges,
        betStack = current.betStack.dropLast(1),
        sessionBets = pendingForRound + pastRoundBets,
        toastMessage = null,
      )
    }

    if (last.target is BetTarget.SingleNumber) {
      syncCurrentNumberBetsToCloud()
    }
    syncActiveSessionBetsToRtdb()
  }

  fun clearAllBets() {
    val state = _uiState.value
    if (state.isBettingLocked || state.totalBet == 0L) return
    val hadNumberBets = state.numberBets.isNotEmpty()
    val roundNum = state.currentRoundNumber
    currentRoundPlacedAtTimes.keys.removeAll { it.startsWith("r${roundNum}_") }
    soundEngine.playChipClick()
    _uiState.update { current ->
      val remainingSessionBets =
        current.sessionBets.filterNot {
          it.roundNumber == roundNum && it.status == SessionBetStatus.PENDING
        }
      current.copy(
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 0L,
        blackBet = 0L,
        rangeBets = emptyMap(),
        betStack = emptyList(),
        sessionBets = remainingSessionBets,
        toastMessage = null,
      )
    }
    if (hadNumberBets) {
      syncCurrentNumberBetsToCloud()
    }
    syncActiveSessionBetsToRtdb()
  }

  private fun syncCurrentNumberBetsToCloud() {
    val snapshot = _uiState.value
    betSyncJob?.cancel()
    betSyncJob =
      viewModelScope.launch {
        repository.syncCurrentRoundNumberBets(
          userId = currentUserId,
          playerId = snapshot.activePlayer?.id,
          playerName = snapshot.activePlayer?.username ?: "Main Wallet",
          roundNumber = snapshot.currentRoundNumber,
          numberBets = snapshot.numberBets,
        )
      }
  }

  fun setLanguage(language: AppLanguage) {
    soundEngine.playChipClick()
    val muted = _uiState.value.isMuted
    _uiState.update { it.copy(language = language, toastMessage = null) }
    viewModelScope.launch {
      repository.updatePreferences(currentUserId, language, muted)
    }
  }

  fun toggleMute() {
    val nextMuted = !_uiState.value.isMuted
    val lang = _uiState.value.language
    soundEngine.isMuted = nextMuted
    if (!nextMuted) {
      soundEngine.playChipClick()
    }
    _uiState.update { it.copy(isMuted = nextMuted) }
    viewModelScope.launch {
      repository.updatePreferences(currentUserId, lang, nextMuted)
    }
  }

  fun dismissToast() {
    _uiState.update { it.copy(toastMessage = null) }
  }

  private fun triggerAutoRoundSpin(): Int? {
    val state = _uiState.value
    if (state.isSpinning || state.isMaintenanceActive) return null

    val hasValidStake = state.totalBet > 0L && state.totalBet <= state.cloudWalletBalance
    val activeExposures = mutableMapOf<Int, Long>()
    state.currentRoundBets
      .filter { it.roundNumber == state.currentRoundNumber && it.number in 0..36 && it.amount > 0L }
      .forEach { bet ->
        activeExposures[bet.number] = (activeExposures[bet.number] ?: 0L) + bet.amount
      }
    state.numberBets.forEach { (num, amt) ->
      if (num in 0..36 && amt > 0L) {
        activeExposures[num] = maxOf(activeExposures[num] ?: 0L, amt)
      }
    }
    val forcedWinner =
      state.liveRoundSettings
        ?.takeIf { it.mode == "LOCKED" }
        ?.forcedWinningNumber
        ?.takeIf { it in 0..36 }
    val syncedRtdbWinner =
      rtdbPreselectedWinner
        ?.takeIf { (rNum, wNum) -> rNum == state.currentRoundNumber && wNum in 0..36 }
        ?.second
    val winner =
      forcedWinner
        ?: syncedRtdbWinner
        ?: RouletteRules.pickAutoWinningNumber(
          pendingNumberExposures = activeExposures,
          forcedWinningNumber = null,
          randomIndex = { bound -> random.nextInt(bound) },
        )

    if (hasValidStake) {
      activeSpinBetTotal = state.totalBet
      activeSpinNumberBets = state.numberBets
      activeSpinEvenBet = state.evenBet
      activeSpinOddBet = state.oddBet
      activeSpinRedBet = state.redBet
      activeSpinBlackBet = state.blackBet
      activeSpinRangeBets = state.rangeBets
    } else {
      activeSpinBetTotal = 0L
      activeSpinNumberBets = emptyMap()
      activeSpinEvenBet = 0L
      activeSpinOddBet = 0L
      activeSpinRedBet = 0L
      activeSpinBlackBet = 0L
      activeSpinRangeBets = emptyMap()
    }
    activeSpinBaseBalance = state.cloudWalletBalance
    activeSpinPlayerId = state.activePlayer?.id
    activeSpinPlayerName = state.activePlayer?.username ?: "Main Wallet"
    activeSpinRoundNumber = state.currentRoundNumber
    activeSpinSessionId = state.currentSessionId
    spinStartedAtMs = System.currentTimeMillis()

    val capturedSnapshot =
      if (hasValidStake) {
        LastRoundBetSnapshot(
          numberBets = state.numberBets,
          evenBet = state.evenBet,
          oddBet = state.oddBet,
          redBet = state.redBet,
          blackBet = state.blackBet,
          rangeBets = state.rangeBets,
        )
      } else {
        state.lastCompletedBetSnapshot
      }

    soundEngine.playSpinStart()
    _uiState.update {
      it.copy(
        isSpinning = true,
        pendingWinningNumber = winner,
        lastCompletedBetSnapshot = capturedSnapshot,
        toastMessage = null,
      )
    }
    return winner
  }

  fun initiateSpin(): Int? {
    val state = _uiState.value
    if (state.isMaintenanceActive) {
      showToast(state.strings.maintenanceActiveToast)
      return null
    }
    if (state.isSpinning || state.isResultHoldActive) return null
    if (state.cloudWalletBalance <= 0L || state.totalBet > state.cloudWalletBalance) {
      showToast(state.insufficientBalanceMessage)
      return null
    }
    if (state.totalBet <= 0L) {
      if (state.cloudWalletBalance < state.selectedChip) {
        showToast(state.insufficientBalanceMessage)
      } else {
        showToast(state.strings.placeBetFirst)
      }
      return null
    }
    return triggerAutoRoundSpin()
  }

  fun onWheelPocketTick() {
    soundEngine.playWheelTick()
  }

  fun completeSpin(winningNumber: Int) {
    val breakdown =
      RouletteRules.calculateBreakdownForOutcome(
        winningNumber = winningNumber,
        numberBets = activeSpinNumberBets,
        evenBet = activeSpinEvenBet,
        oddBet = activeSpinOddBet,
        rangeBets = activeSpinRangeBets,
        redBet = activeSpinRedBet,
        blackBet = activeSpinBlackBet,
      )
    val payout = breakdown.totalWin

    if (payout > 0L) {
      val isBig = payout >= activeSpinBetTotal * 5L || breakdown.numberWin > 0L
      soundEngine.playWinFanfare(isBigWin = isBig)
    } else if (activeSpinBetTotal > 0L) {
      soundEngine.playLossThud()
    }

    val nowId = System.nanoTime()
    val winningRange = RouletteRules.rangeGroupFor(winningNumber)
    val parity = RouletteRules.parityFor(winningNumber)
    val outcome =
      SpinOutcome(
        winningNumber = winningNumber,
        parity = parity,
        winningRange = winningRange,
        totalBetPlaced = activeSpinBetTotal,
        numberWin = breakdown.numberWin,
        parityWin = breakdown.parityWin,
        rangeWin = breakdown.rangeWin,
        colorWin = breakdown.colorWin,
        payoutWon = payout,
        spinId = nowId,
      )

    val newBalance = (activeSpinBaseBalance - activeSpinBetTotal + payout).coerceAtLeast(0L)
    val spunPlayerId = activeSpinPlayerId
    val spunPlayerName = activeSpinPlayerName
    val spunRoundNumber = activeSpinRoundNumber
    val betSummary =
      RouletteRules.formatBetSummary(
        numberBets = activeSpinNumberBets,
        evenBet = activeSpinEvenBet,
        oddBet = activeSpinOddBet,
        rangeBets = activeSpinRangeBets,
        redBet = activeSpinRedBet,
        blackBet = activeSpinBlackBet,
      )
    val settledAtMs = System.currentTimeMillis()
    val nextRound = (_uiState.value.liveRoundSettings?.roundNumber ?: spunRoundNumber) + 1L
    lastAnchoredRoundNumber = nextRound
    roundAnchorEpochMs = settledAtMs
    currentRoundPlacedAtTimes.clear()

    _uiState.update { current ->
      val updatedHistory =
        (listOf(winningNumber) + current.history).take(RouletteRules.MAX_HISTORY_SIZE)
      val updatedPlayers =
        if (spunPlayerId != null && activeSpinBetTotal > 0L) {
          current.lmPlayers.map { player ->
            if (player.id == spunPlayerId) player.copy(balance = newBalance) else player
          }
        } else {
          current.lmPlayers
        }
      val resetSettings =
        (current.liveRoundSettings ?: LiveRoundSettings()).copy(
          mode = "AUTO",
          forcedWinningNumber = null,
          roundNumber = nextRound,
        )
      val settledSessionBets =
        RouletteRules.settleSessionBetsForRound(
          existingSessionBets = current.sessionBets,
          roundNumber = spunRoundNumber,
          winningNumber = winningNumber,
          settledAtMs = settledAtMs,
        )
      val newLocalTxs = buildList {
        if (payout > 0L) {
          add(
            WalletTransactionRecord(
              txId = "win_${settledAtMs}",
              type = WalletTxType.WIN,
              amount = payout,
              balanceAfter = newBalance,
              note = "Round #$spunRoundNumber Win (#$winningNumber)",
              timestampMs = settledAtMs,
            )
          )
        }
        if (activeSpinBetTotal > 0L) {
          add(
            WalletTransactionRecord(
              txId = "bet_${settledAtMs}",
              type = WalletTxType.BET,
              amount = activeSpinBetTotal,
              balanceAfter = (activeSpinBaseBalance - activeSpinBetTotal).coerceAtLeast(0L),
              note = "Round #$spunRoundNumber • $betSummary",
              timestampMs = settledAtMs - 1L,
            )
          )
        }
      }
      current.copy(
        profileWalletBalance =
          if (spunPlayerId == null && activeSpinBetTotal > 0L) newBalance
          else current.profileWalletBalance,
        rtdbSyncedLiveBalance =
          if (current.rtdbSyncedLiveBalance != null && (activeSpinBetTotal > 0L || payout > 0L)) newBalance
          else current.rtdbSyncedLiveBalance,
        lmPlayers = updatedPlayers,
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 0L,
        blackBet = 0L,
        rangeBets = emptyMap(),
        betStack = emptyList(),
        sessionBets = settledSessionBets,
        myTransactions = (newLocalTxs + current.myTransactions).take(50),
        isSpinning = false,
        pendingWinningNumber = null,
        lastOutcome = outcome,
        history = updatedHistory,
        confettiBurstId = if (payout > 0L) nowId else current.confettiBurstId,
        hapticWinToken = if (payout > 0L) nowId else current.hapticWinToken,
        liveRoundSettings = resetSettings,
        currentRoundBets = emptyList(),
        roundAnalytics = RouletteRules.computeLiveRoundAnalytics(emptyMap()),
        roundSecondsRemaining = 0,
        resultHoldSecondsRemaining = RouletteRules.RESULT_BANNER_HOLD_SECONDS,
      )
    }

    spinStartedAtMs = 0L
    val nextRoundStartMs = settledAtMs + (RouletteRules.RESULT_BANNER_HOLD_SECONDS * 1000L)
    val durationSec =
      (_uiState.value.liveRoundSettings?.roundDurationSeconds
        ?: RouletteRules.DEFAULT_ROUND_DURATION_SECONDS)
        .coerceIn(10, 300)
    val hadBetStake = activeSpinBetTotal > 0L

    syncActiveSessionBetsToRtdb(archiveSession = true)
    viewModelScope.launch(Dispatchers.IO) {
      if (spunPlayerId != null && (hadBetStake || payout > 0L)) {
        if (hadBetStake) {
          pushRtdbWalletTransaction(
            playerId = spunPlayerId,
            type = WalletTxType.BET,
            amount = activeSpinBetTotal,
            balanceAfter = (activeSpinBaseBalance - activeSpinBetTotal).coerceAtLeast(0L),
            note = "Round #$spunRoundNumber • $betSummary",
            tsMs = settledAtMs - 1L,
          )
        }
        if (payout > 0L) {
          pushRtdbWalletTransaction(
            playerId = spunPlayerId,
            type = WalletTxType.WIN,
            amount = payout,
            balanceAfter = newBalance,
            note = "Round #$spunRoundNumber Win (#$winningNumber)",
            tsMs = settledAtMs,
          )
        }
      }
      pushRtdbRoundSettlement(
        spunRoundNumber = spunRoundNumber,
        nextRoundNumber = nextRound,
        nextRoundStartMs = nextRoundStartMs,
        durationSec = durationSec,
        winningNumber = winningNumber,
        colorLabel = parity.name,
        spunPlayerId = spunPlayerId,
        spunPlayerName = spunPlayerName,
        totalBet = if (hadBetStake) activeSpinBetTotal else 0L,
        payout = payout,
        newBalance = newBalance,
        betSummary = betSummary,
        settledAtMs = settledAtMs,
      )
    }

    viewModelScope.launch {
      repository
        .recordSpinResult(
          userId = currentUserId,
          activePlayerId = spunPlayerId,
          playerName = spunPlayerName,
          newBalance = newBalance,
          winningNumber = winningNumber,
          parity = parity,
          winningRange = winningRange,
          totalBet = activeSpinBetTotal,
          payoutWon = payout,
          numberWin = breakdown.numberWin,
          parityWin = breakdown.parityWin,
          rangeWin = breakdown.rangeWin,
          colorWin = breakdown.colorWin,
          currentRoundNumber = spunRoundNumber,
          betSummary = betSummary,
          nextRoundNumber = nextRound,
        )
        .onFailure { error ->
          showToast(error.localizedMessage ?: "Failed to sync spin to Firestore")
        }
    }
  }

  fun lockWinningNumber(rawNumber: String) {
    val state = _uiState.value
    if (state.isMonitorBusy || state.isSpinning) return
    val parsed = rawNumber.trim().toIntOrNull()
    if (parsed == null || parsed !in 0..36) {
      _uiState.update { it.copy(adminMonitorNotice = state.strings.invalidWinningNumberMsg) }
      return
    }
    soundEngine.playChipClick()
    _uiState.update { it.copy(isMonitorBusy = true, adminMonitorNotice = null) }
    viewModelScope.launch {
      repository
        .lockNextWinningNumber(currentUserId, parsed)
        .onSuccess { locked ->
          val msg = String.format(Locale.US, state.strings.numberLockedTemplate, locked)
          _uiState.update { current ->
            current.copy(
              isMonitorBusy = false,
              adminMonitorNotice = msg,
              liveRoundSettings =
                (current.liveRoundSettings ?: LiveRoundSettings()).copy(
                  mode = "LOCKED",
                  forcedWinningNumber = locked,
                ),
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isMonitorBusy = false,
              adminMonitorNotice = error.localizedMessage ?: "Failed to lock winning number",
            )
          }
        }
    }
  }

  fun resetToAutoMode() {
    val state = _uiState.value
    if (state.isMonitorBusy) return
    soundEngine.playChipClick()
    _uiState.update { it.copy(isMonitorBusy = true, adminMonitorNotice = null) }
    viewModelScope.launch {
      repository
        .resetToAutoMode(currentUserId)
        .onSuccess {
          _uiState.update { current ->
            current.copy(
              isMonitorBusy = false,
              adminMonitorNotice = state.strings.autoModeRestoredNotice,
              liveRoundSettings =
                (current.liveRoundSettings ?: LiveRoundSettings()).copy(
                  mode = "AUTO",
                  forcedWinningNumber = null,
                ),
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isMonitorBusy = false,
              adminMonitorNotice = error.localizedMessage ?: "Failed to restore Auto mode",
            )
          }
        }
    }
  }

  fun clearAdminMonitorNotice() {
    _uiState.update { it.copy(adminMonitorNotice = null) }
  }

  fun clearAdminAuthNotice() {
    _uiState.update { it.copy(adminAuthNotice = null, isAdminAuthError = false) }
  }

  fun unlockAdminPanel(enteredId: String, enteredPassword: String) {
    val state = _uiState.value
    if (state.isAdminAuthBusy) return
    val authRepo = adminAuthRepository ?: return
    soundEngine.playChipClick()
    _uiState.update { it.copy(isAdminAuthBusy = true, adminAuthNotice = null, isAdminAuthError = false) }
    viewModelScope.launch {
      val unlocked = authRepo.unlockAdmin(enteredId, enteredPassword)
      _uiState.update { current ->
        current.copy(
          isAdminAuthBusy = false,
          isAdminUnlocked = unlocked,
          adminAuthNotice = if (unlocked) null else current.strings.invalidAdminCredentialsMsg,
          isAdminAuthError = !unlocked,
        )
      }
    }
  }

  fun lockAdminPanel() {
    val authRepo = adminAuthRepository ?: return
    soundEngine.playChipClick()
    viewModelScope.launch {
      authRepo.lockAdmin()
      _uiState.update { current ->
        current.copy(
          isAdminUnlocked = false,
          adminAuthNotice = current.strings.adminLockedNotice,
          isAdminAuthError = false,
        )
      }
    }
  }

  fun updateAdminCredentials(newAdminId: String, newPassword: String) {
    val state = _uiState.value
    if (state.isAdminAuthBusy) return
    val authRepo = adminAuthRepository ?: return
    soundEngine.playChipClick()
    _uiState.update { it.copy(isAdminAuthBusy = true, adminAuthNotice = null, isAdminAuthError = false) }
    viewModelScope.launch {
      authRepo
        .updateCredentials(newAdminId, newPassword)
        .onSuccess {
          _uiState.update { current ->
            current.copy(
              isAdminAuthBusy = false,
              adminAuthNotice = current.strings.adminCredsSavedMsg,
              isAdminAuthError = false,
            )
          }
        }
        .onFailure {
          _uiState.update { current ->
            current.copy(
              isAdminAuthBusy = false,
              adminAuthNotice = current.strings.invalidAdminCredsFormatMsg,
              isAdminAuthError = true,
            )
          }
        }
    }
  }

  fun setPlayerStatusFilter(filter: PlayerStatusFilter) {
    soundEngine.playChipClick()
    _uiState.update { it.copy(playerStatusFilter = filter) }
  }

  fun clearApkSettingsNotice() {
    _uiState.update { it.copy(apkSettingsNotice = null, isApkSettingsError = false) }
  }

  fun saveApkReleaseSettings(rawUrl: String, rawVersion: String) {
    val state = _uiState.value
    if (state.isApkSettingsBusy) return
    val trimmedUrl = rawUrl.trim()
    val trimmedVersion = rawVersion.trim()

    if (trimmedUrl.isNotEmpty() && ApkReleaseHelper.normalizeValidApkUrl(trimmedUrl) == null) {
      _uiState.update {
        it.copy(apkSettingsNotice = state.strings.invalidApkUrlMsg, isApkSettingsError = true)
      }
      return
    }
    if (trimmedVersion.length !in 1..32) {
      _uiState.update {
        it.copy(apkSettingsNotice = state.strings.invalidAppVersionMsg, isApkSettingsError = true)
      }
      return
    }

    soundEngine.playChipClick()
    _uiState.update {
      it.copy(isApkSettingsBusy = true, apkSettingsNotice = null, isApkSettingsError = false)
    }
    viewModelScope.launch {
      repository
        .updateAppReleaseSettings(currentUserId, trimmedUrl, trimmedVersion)
        .onSuccess { info ->
          adminAuthRepository?.cacheAppRelease(info.latestApkUrl, info.appVersion)
          val msg =
            String.format(
              Locale.US,
              state.strings.apkReleaseSavedTemplate,
              ApkReleaseHelper.formatVersionBadge(info.appVersion),
            )
          _uiState.update {
            it.copy(
              isApkSettingsBusy = false,
              appRelease = info,
              apkSettingsNotice = msg,
              isApkSettingsError = false,
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isApkSettingsBusy = false,
              apkSettingsNotice = error.localizedMessage ?: "Failed to save APK release link",
              isApkSettingsError = true,
            )
          }
        }
    }
  }

  fun notifyApkStatus(message: String) {
    showToast(message)
  }

  fun refreshInviteDetails(silent: Boolean = false) {
    if (_uiState.value.isInviteRefreshing) return
    if (!silent) {
      _uiState.update { it.copy(isInviteRefreshing = true) }
    }
    viewModelScope.launch {
      val (rtdbApkUrl, rtdbVersion) = fetchRtdbAppRelease()
      val activeId = _uiState.value.activePlayer?.id ?: _uiState.value.activePlayerId ?: currentUserId
      val serverReferralCode = fetchRtdbPlayerReferralCode(activeId)

      _uiState.update { state ->
        val normalizedRtdbUrl = ApkReleaseHelper.normalizeValidApkUrl(rtdbApkUrl).orEmpty()
        val updatedRelease =
          if (normalizedRtdbUrl.isNotBlank()) {
            AppReleaseInfo(
              latestApkUrl = normalizedRtdbUrl,
              appVersion = ApkReleaseHelper.normalizeVersion(rtdbVersion),
            )
          } else {
            state.appRelease
          }
        state.copy(
          appRelease = updatedRelease,
          rtdbLatestApkUrl = normalizedRtdbUrl,
          backendReferralCode = serverReferralCode ?: state.backendReferralCode,
          isInviteRefreshing = false,
        )
      }
      val normalized = ApkReleaseHelper.normalizeValidApkUrl(rtdbApkUrl)
      if (!normalized.isNullOrBlank()) {
        adminAuthRepository?.cacheAppRelease(normalized, ApkReleaseHelper.normalizeVersion(rtdbVersion))
      }
      if (!silent) {
        showToast("Referral code & latest APK link synced!")
      }
    }
  }

  private suspend fun fetchRtdbAppRelease(): Pair<String, String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/settings/appRelease.json")
        if (raw.isBlank() || raw.trim() == "null") return@runCatching "" to AppReleaseInfo.DEFAULT_APP_VERSION
        val obj = JSONObject(raw)
        val url = obj.optString("latestApkUrl", "").trim()
        val version = obj.optString("appVersion", AppReleaseInfo.DEFAULT_APP_VERSION).trim()
        url to version
      }.getOrElse { "" to AppReleaseInfo.DEFAULT_APP_VERSION }
    }

  private suspend fun fetchRtdbPlayerReferralCode(playerId: String): String? =
    withContext(Dispatchers.IO) {
      if (playerId.isBlank()) return@withContext null
      runCatching {
        val safeId = playerId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        if (safeId.isEmpty()) return@runCatching null
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/players/$safeId.json")
        if (raw.isBlank() || raw.trim() == "null") return@runCatching null
        val obj = JSONObject(raw)
        obj.optString("referralCode", "").trim().takeIf { it.isNotEmpty() }
      }.getOrNull()
    }

  private data class RtdbPlayerSecurityState(
    val isBlocked: Boolean,
    val forceLogoutAtMs: Long,
  )

  private data class RtdbPlayerBalances(
    val liveBalance: Long,
    val totalAddedBalance: Long,
    val totalWithdrawn: Long,
    val updatedAtMs: Long,
  )

  private data class RtdbGameControlSnapshot(
    val roundNumber: Long,
    val roundDurationSeconds: Int,
    val startTimeMs: Long,
    val mode: String,
    val forcedWinningNumber: Int?,
    val winningNumber: Int?,
    val winningRoundNumber: Long,
    val gameEnabled: Boolean,
    val maintenanceMode: Boolean,
    val maintenanceMessage: String,
  )

  private suspend fun fetchRtdbGameAndSettingsControl(): RtdbGameControlSnapshot? =
    withContext(Dispatchers.IO) {
      runCatching {
        val gsRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/gameState/currentRound.json")
        val lrRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/settings/liveRound.json")
        val gsObj = if (gsRaw.trim().startsWith("{")) JSONObject(gsRaw) else null
        val lrObj = if (lrRaw.trim().startsWith("{")) JSONObject(lrRaw) else null
        if (gsObj == null && lrObj == null) return@runCatching null

        val gsRound = gsObj?.optLong("roundNumber", 1L)?.coerceAtLeast(1L) ?: 1L
        val lrRound = lrObj?.optLong("roundNumber", 1L)?.coerceAtLeast(1L) ?: 1L
        val roundNum = maxOf(gsRound, lrRound)
        val dur =
          (lrObj?.optInt("roundDurationSeconds", 0)?.takeIf { it > 0 }
            ?: gsObj?.optInt("roundDurationSeconds", RouletteRules.DEFAULT_ROUND_DURATION_SECONDS)
            ?: RouletteRules.DEFAULT_ROUND_DURATION_SECONDS).coerceIn(10, 300)
        val startMs =
          if (gsRound >= lrRound && gsObj != null && gsObj.optLong("startTime", 0L) > 0L) {
            gsObj.optLong("startTime", 0L)
          } else {
            lrObj?.optLong("roundStartedAt", 0L) ?: 0L
          }
        val forcedFromLr =
          lrObj?.let {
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
        val forced = forcedFromLr ?: forcedFromGs
        val mode =
          if (forced != null) "LOCKED"
          else lrObj?.optString("mode", "AUTO")?.ifBlank { "AUTO" } ?: "AUTO"
        val winNum =
          gsObj?.takeIf { it.has("winningNumber") && !it.isNull("winningNumber") }
            ?.optInt("winningNumber", -1)
            ?.takeIf { it in 0..36 }
        val winRound = gsObj?.optLong("winningRoundNumber", 0L)?.coerceAtLeast(0L) ?: 0L

        RtdbGameControlSnapshot(
          roundNumber = roundNum,
          roundDurationSeconds = dur,
          startTimeMs = startMs,
          mode = mode,
          forcedWinningNumber = forced,
          winningNumber = winNum,
          winningRoundNumber = winRound,
          gameEnabled = lrObj?.optBoolean("gameEnabled", true) ?: true,
          maintenanceMode = lrObj?.optBoolean("maintenanceMode", false) ?: false,
          maintenanceMessage = lrObj?.optString("maintenanceMessage", "") ?: "",
        )
      }.getOrNull()
    }

  private suspend fun fetchRtdbResultsHistory(): List<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/resultsHistory.json")
        if (raw.isBlank() || raw.trim() == "null" || !raw.trim().startsWith("{")) return@runCatching emptyList()
        val obj = JSONObject(raw)
        val rows = mutableListOf<Triple<Long, Long, Int>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val row = obj.optJSONObject(k) ?: continue
          val wNum = row.optInt("winningNumber", -1)
          if (wNum !in 0..36) continue
          val rn = row.optLong("roundNumber", 0L)
          val ts = row.optLong("createdAt", 0L)
          rows.add(Triple(rn, ts, wNum))
        }
        rows.sortedWith(compareByDescending<Triple<Long, Long, Int>> { it.first }.thenByDescending { it.second })
          .take(RouletteRules.MAX_HISTORY_SIZE)
          .map { it.third }
      }.getOrElse { emptyList() }
    }

  private fun pushRtdbRoundSettlement(
    spunRoundNumber: Long,
    nextRoundNumber: Long,
    nextRoundStartMs: Long,
    durationSec: Int,
    winningNumber: Int,
    colorLabel: String,
    spunPlayerId: String?,
    spunPlayerName: String,
    totalBet: Long,
    payout: Long,
    newBalance: Long,
    betSummary: String,
    settledAtMs: Long,
  ) {
    runCatching {
      val resultJson =
        JSONObject().apply {
          put("roundNumber", spunRoundNumber)
          put("winningNumber", winningNumber)
          put("color", colorLabel)
          put("createdAt", settledAtMs)
        }
      httpWriteJson(
        method = "PUT",
        urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/resultsHistory/round_$spunRoundNumber.json",
        jsonBody = resultJson.toString(),
      )
      val spinJson =
        JSONObject(resultJson.toString()).apply {
          put("playerId", spunPlayerId ?: "")
          put("playerName", spunPlayerName)
          put("totalBet", totalBet)
          put("payoutWon", payout)
          put("betSummary", betSummary)
        }
      httpWriteJson(
        method = "PUT",
        urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/spins/round_$spunRoundNumber.json",
        jsonBody = spinJson.toString(),
      )
      val nextLivePatch =
        JSONObject().apply {
          put("mode", "AUTO")
          put("forcedWinningNumber", JSONObject.NULL)
          put("admin_forced_number", JSONObject.NULL)
          put("temporaryRoundLock", JSONObject.NULL)
          put("temporaryFilterOverride", JSONObject.NULL)
          put("roundNumber", nextRoundNumber)
          put("roundStartedAt", nextRoundStartMs)
          put("updatedAt", settledAtMs)
        }
      httpWriteJson(
        method = "PATCH",
        urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/settings/liveRound.json",
        jsonBody = nextLivePatch.toString(),
      )
      val nextGamePatch =
        JSONObject().apply {
          put("roundNumber", nextRoundNumber)
          put("status", "RESULT")
          put("startTime", nextRoundStartMs)
          put("bettingEndTime", nextRoundStartMs + durationSec * 1000L)
          put("cycleEndTime", nextRoundStartMs + (durationSec + 8) * 1000L)
          put("roundDurationSeconds", durationSec)
          put("winningNumber", winningNumber)
          put("winningRoundNumber", spunRoundNumber)
          put("mode", "AUTO")
          put("forcedWinningNumber", JSONObject.NULL)
          put("admin_forced_number", JSONObject.NULL)
          put("updatedAt", settledAtMs)
        }
      httpWriteJson(
        method = "PATCH",
        urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/gameState/currentRound.json",
        jsonBody = nextGamePatch.toString(),
      )
      val targetPid = spunPlayerId?.takeIf { it.isNotBlank() } ?: currentUserId.takeIf { it.isNotBlank() }
      if (!targetPid.isNullOrBlank() && (totalBet > 0L || payout > 0L)) {
        val safePid = sanitizeRtdbKey(targetPid)
        val balPatch =
          JSONObject().apply {
            put("livePoints", newBalance)
            put("liveBalance", newBalance)
            put("balance", newBalance)
            put("coins", newBalance)
            put("updatedAt", settledAtMs)
          }
        runCatching {
          httpWriteJson(
            method = "PATCH",
            urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json",
            jsonBody = balPatch.toString(),
          )
        }
        runCatching {
          httpWriteJson(
            method = "PATCH",
            urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/users/$safePid.json",
            jsonBody = balPatch.toString(),
          )
        }
      }
      httpWriteJson(
        method = "DELETE",
        urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/current_round_bets.json",
        jsonBody = null,
      )
    }.onFailure { err ->
      Log.w(TAG, "RTDB round settlement sync failed", err)
    }
  }

  private suspend fun fetchRtdbAnnouncement(): String =
    withContext(Dispatchers.IO) {
      runCatching {
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/settings/announcement.json")
        if (raw.isBlank() || raw.trim() == "null") return@runCatching ""
        if (raw.trim().startsWith("{")) {
          JSONObject(raw).optString("text", "").trim()
        } else {
          raw.trim().removeSurrounding("\"")
        }
      }.getOrElse { "" }
    }

  private suspend fun fetchRtdbPlayerSecurityState(playerId: String): RtdbPlayerSecurityState? =
    withContext(Dispatchers.IO) {
      val safeId = sanitizeRtdbKey(playerId)
      runCatching {
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/players/$safeId.json")
        if (raw.isBlank() || raw.trim() == "null") return@runCatching null
        val obj = JSONObject(raw)
        val activeCamel = if (obj.has("isActive")) obj.optBoolean("isActive", true) else true
        val activeSnake = if (obj.has("is_active")) obj.optBoolean("is_active", true) else true
        val blockedFlag = obj.optBoolean("isBlocked", false)
        val forceLogoutAt = obj.optLong("forceLogoutAt", 0L)
        RtdbPlayerSecurityState(
          isBlocked = !activeCamel || !activeSnake || blockedFlag,
          forceLogoutAtMs = forceLogoutAt,
        )
      }.getOrNull()
    }

  private suspend fun fetchRtdbPlayerBalances(playerId: String): RtdbPlayerBalances? =
    withContext(Dispatchers.IO) {
      val safeId = sanitizeRtdbKey(playerId)
      runCatching {
        val pRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/players/$safeId.json")
        val uRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/users/$safeId.json")
        val pObj = if (pRaw.trim().startsWith("{")) JSONObject(pRaw) else null
        val uObj = if (uRaw.trim().startsWith("{")) JSONObject(uRaw) else null
        val chosen =
          when {
            pObj != null && uObj != null -> {
              if (uObj.optLong("updatedAt", 0L) >= pObj.optLong("updatedAt", 0L)) uObj else pObj
            }
            uObj != null -> uObj
            pObj != null -> pObj
            else -> return@runCatching null
          }
        val fallback = if (chosen === uObj) pObj else uObj
        fun readLong(vararg keys: String): Long? {
          for (obj in listOfNotNull(chosen, fallback)) {
            for (k in keys) {
              if (obj.has(k) && !obj.isNull(k)) {
                return obj.optLong(k, 0L).coerceAtLeast(0L)
              }
            }
          }
          return null
        }
        val live = readLong("liveBalance", "livePoints", "balance", "coins") ?: return@runCatching null
        val added = readLong("totalAddedBalance", "totalAddedPoints", "totalDeposited") ?: 0L
        val withdrawn = readLong("totalWithdrawn", "totalWithdrawnPoints") ?: 0L
        val updatedAt = chosen.optLong("updatedAt", 0L)
        RtdbPlayerBalances(
          liveBalance = live,
          totalAddedBalance = added,
          totalWithdrawn = withdrawn,
          updatedAtMs = updatedAt,
        )
      }.getOrNull()
    }

  private suspend fun fetchRtdbWalletTransactions(playerId: String): List<WalletTransactionRecord>? =
    withContext(Dispatchers.IO) {
      val safeId = sanitizeRtdbKey(playerId)
      runCatching {
        val byId = LinkedHashMap<String, WalletTransactionRecord>()
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/wallet_transactions/$safeId.json")
        if (raw.trim().startsWith("{")) {
          val obj = JSONObject(raw)
          val keys = obj.keys()
          while (keys.hasNext()) {
            val k = keys.next()
            val row = obj.optJSONObject(k) ?: continue
            val typeStr = row.optString("type", "BET").uppercase(Locale.US)
            val txType =
              when (typeStr) {
                "ADD", "DEPOSIT" -> WalletTxType.DEPOSIT
                "WITHDRAW" -> WalletTxType.WITHDRAW
                "WIN" -> WalletTxType.WIN
                else -> WalletTxType.BET
              }
            val txId = row.optString("txId", k).ifBlank { k }
            byId[txId] =
              WalletTransactionRecord(
                txId = txId,
                type = txType,
                amount = row.optLong("amount", 0L).coerceAtLeast(0L),
                balanceAfter = row.optLong("balanceAfter", row.optLong("liveBalance", 0L)).coerceAtLeast(0L),
                note = row.optString("note", ""),
                timestampMs = row.optLong("timestamp", row.optLong("timestampMs", 0L)),
              )
          }
        }
        val adminRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/adminTransactions.json")
        if (adminRaw.trim().startsWith("{")) {
          val aObj = JSONObject(adminRaw)
          val aKeys = aObj.keys()
          while (aKeys.hasNext()) {
            val k = aKeys.next()
            val row = aObj.optJSONObject(k) ?: continue
            val rowUid = row.optString("userId", row.optString("user_id", "")).trim()
            if (!rowUid.equals(safeId, ignoreCase = true) && !rowUid.equals(playerId, ignoreCase = true)) {
              continue
            }
            val typeStr = row.optString("type", row.optString("action", "ADD")).uppercase(Locale.US)
            val txType =
              if (typeStr == "WITHDRAW" || typeStr == "DEDUCT") WalletTxType.WITHDRAW
              else WalletTxType.DEPOSIT
            val txId = row.optString("txId", k).ifBlank { k }
            val defaultNote =
              if (txType == WalletTxType.DEPOSIT) "Admin Added Points" else "Admin Withdrew Points"
            byId[txId] =
              WalletTransactionRecord(
                txId = txId,
                type = txType,
                amount = row.optLong("amount", 0L).coerceAtLeast(0L),
                balanceAfter = row.optLong("balanceAfter", row.optLong("liveBalance", 0L)).coerceAtLeast(0L),
                note = row.optString("note", defaultNote).ifBlank { defaultNote },
                timestampMs = row.optLong("timestamp", row.optLong("createdAt", 0L)),
              )
          }
        }
        byId.values.sortedByDescending { it.timestampMs }.take(50)
      }.getOrNull()
    }

  private fun pushRtdbWalletTransaction(
    playerId: String,
    type: WalletTxType,
    amount: Long,
    balanceAfter: Long,
    note: String,
    tsMs: Long,
  ) {
    if (playerId.isBlank() || amount <= 0L) return
    val safePid = sanitizeRtdbKey(playerId)
    val txId = "tx_${tsMs}_${type.name.lowercase(Locale.US)}_${random.nextInt(900) + 100}"
    runCatching {
      val body =
        JSONObject().apply {
          put("txId", txId)
          put("type", type.name)
          put("amount", amount)
          put("balanceAfter", balanceAfter)
          put("note", note.take(180))
          put("timestamp", tsMs)
        }.toString()
      httpWriteJson(
        method = "PUT",
        urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/wallet_transactions/$safePid/$txId.json",
        jsonBody = body,
      )
    }.onFailure { err ->
      Log.w(TAG, "Failed writing wallet transaction", err)
    }
  }

  private fun httpGetJson(urlString: String): String {
    val conn = (URL(urlString).openConnection() as HttpURLConnection)
    return try {
      conn.requestMethod = "GET"
      conn.connectTimeout = 5000
      conn.readTimeout = 5000
      if (conn.responseCode !in 200..299) return ""
      BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
    } finally {
      conn.disconnect()
    }
  }

  private fun httpWriteJson(method: String, urlString: String, jsonBody: String? = null) {
    val conn = (URL(urlString).openConnection() as HttpURLConnection)
    try {
      conn.connectTimeout = 5000
      conn.readTimeout = 5000
      if (method == "PATCH") {
        conn.requestMethod = "POST"
        conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
      } else {
        conn.requestMethod = method
      }
      if (jsonBody != null) {
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        conn.doOutput = true
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
          writer.write(jsonBody)
          writer.flush()
        }
      }
      conn.responseCode
    } finally {
      conn.disconnect()
    }
  }

  private fun sanitizeRtdbKey(raw: String): String =
    raw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "player" }.take(64)

  private fun ensureOrCreateLocalSessionId(state: RouletteUiState, nowMs: Long): String {
    if (state.currentSessionId.isNotBlank()) return state.currentSessionId
    val pid = state.activePlayer?.id ?: state.currentUserId.ifBlank { "main_wallet" }
    val randSuffix = (1000 + random.nextInt(9000)).toString()
    return RouletteRules.generateSessionId(pid, nowMs, randSuffix)
  }

  private fun serializeSessionBetsMap(bets: List<SessionBetRecord>, nowMs: Long): JSONObject {
    val root = JSONObject()
    bets.forEach { b ->
      root.put(
        b.betId,
        JSONObject().apply {
          put("bet_id", b.betId)
          put("session_id", b.sessionId)
          put("user_id", b.playerId)
          put("userId", b.playerId)
          put("username", b.playerName)
          put("round_id", b.roundNumber)
          put("selected_number", b.selectedNumber ?: JSONObject.NULL)
          put("selected_label", b.selectedLabel)
          put("bet_type", b.betType)
          put("bet_amount", b.betAmount)
          put(
            "status",
            when (b.status) {
              SessionBetStatus.PENDING -> "LIVE / PENDING"
              SessionBetStatus.WON -> "WON"
              SessionBetStatus.LOST -> "LOST"
            },
          )
          put("win_amount", b.winAmount)
          put("winning_number", b.winningNumber ?: JSONObject.NULL)
          put("placed_at", b.placedAtMs)
          put("settled_at", b.settledAtMs ?: JSONObject.NULL)
          put("updated_at", nowMs)
        },
      )
    }
    return root
  }

  private fun syncActiveSessionBetsToRtdb(archiveSession: Boolean = false) {
    val snapshot = _uiState.value
    val sessionId = snapshot.currentSessionId
    if (sessionId.isBlank()) return
    val playerId = snapshot.activePlayer?.id ?: return
    val safePid = sanitizeRtdbKey(playerId)
    val safeSid = sanitizeRtdbKey(sessionId)
    val nowMs = System.currentTimeMillis()
    val payloadJson = serializeSessionBetsMap(snapshot.sessionBets, nowMs).toString()

    sessionBetSyncJob?.cancel()
    sessionBetSyncJob =
      viewModelScope.launch(Dispatchers.IO) {
        runCatching {
          httpWriteJson(
            method = "PUT",
            urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/active_session_bets/$safeSid.json",
            jsonBody = payloadJson,
          )
          if (archiveSession && snapshot.sessionBets.isNotEmpty()) {
            httpWriteJson(
              method = "PATCH",
              urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/bet_history/$safePid/$safeSid.json",
              jsonBody = payloadJson,
            )
          }
        }.onFailure { err ->
          Log.w(TAG, "Session bet RTDB sync failed", err)
        }
      }
  }

  private suspend fun pushRtdbPlayerSessionLogin(
    playerId: String,
    playerName: String,
    sessionId: String,
    loginTs: Long,
  ) {
    val safePid = sanitizeRtdbKey(playerId)
    withContext(Dispatchers.IO) {
      val body =
        JSONObject().apply {
          put("userId", safePid)
          put("username", playerName)
          put("current_session_id", sessionId)
          put("login_timestamp", loginTs)
          put("isLoggedIn", true)
          put("lastActive", loginTs)
          put("updatedAt", loginTs)
        }.toString()
      runCatching {
        httpWriteJson(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json",
          jsonBody = body,
        )
      }.onFailure { err ->
        Log.w(TAG, "RTDB player session login sync failed", err)
      }
      runCatching {
        httpWriteJson(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/users/$safePid.json",
          jsonBody = body,
        )
      }
    }
  }

  private suspend fun pushRtdbPlayerSessionHeartbeat(playerId: String, sessionId: String) {
    val safePid = sanitizeRtdbKey(playerId)
    val now = System.currentTimeMillis()
    withContext(Dispatchers.IO) {
      val body =
        JSONObject().apply {
          put("current_session_id", sessionId)
          put("isLoggedIn", true)
          put("lastActive", now)
        }.toString()
      runCatching {
        httpWriteJson(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json",
          jsonBody = body,
        )
      }.onFailure { err ->
        Log.w(TAG, "RTDB player heartbeat sync failed", err)
      }
      runCatching {
        httpWriteJson(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/users/$safePid.json",
          jsonBody = body,
        )
      }
    }
  }

  private suspend fun archiveAndClearRtdbSession(
    playerId: String,
    sessionId: String,
    bets: List<SessionBetRecord>,
  ) {
    if (sessionId.isBlank()) return
    val safePid = sanitizeRtdbKey(playerId)
    val safeSid = sanitizeRtdbKey(sessionId)
    val nowMs = System.currentTimeMillis()
    withContext(Dispatchers.IO) {
      runCatching {
        if (bets.isNotEmpty()) {
          httpWriteJson(
            method = "PATCH",
            urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/bet_history/$safePid/$safeSid.json",
            jsonBody = serializeSessionBetsMap(bets, nowMs).toString(),
          )
        }
        httpWriteJson(
          method = "DELETE",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/active_session_bets/$safeSid.json",
          jsonBody = null,
        )
        val logoutPatch =
          JSONObject().apply {
            put("current_session_id", JSONObject.NULL)
            put("login_timestamp", JSONObject.NULL)
            put("isLoggedIn", false)
            put("lastActive", 0)
            put("updatedAt", nowMs)
          }.toString()
        httpWriteJson(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json",
          jsonBody = logoutPatch,
        )
        runCatching {
          httpWriteJson(
            method = "PATCH",
            urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/users/$safePid.json",
            jsonBody = logoutPatch,
          )
        }
      }.onFailure { err ->
        Log.w(TAG, "RTDB session logout cleanup failed", err)
      }
    }
  }

  fun clearGameSettingsNotice() {
    _uiState.update { it.copy(gameSettingsNotice = null, isGameSettingsError = false) }
  }

  fun saveGameControlSettings(
    maintenanceMode: Boolean,
    maintenanceMessage: String,
    roundDurationSeconds: Int,
  ) {
    val state = _uiState.value
    if (state.isGameSettingsBusy) return
    val safeDuration = roundDurationSeconds.coerceIn(10, 300)
    val safeMessage = maintenanceMessage.trim().take(200)
    soundEngine.playChipClick()
    _uiState.update {
      it.copy(isGameSettingsBusy = true, gameSettingsNotice = null, isGameSettingsError = false)
    }
    viewModelScope.launch {
      repository
        .updateGameControlSettings(
          userId = currentUserId,
          maintenanceMode = maintenanceMode,
          maintenanceMessage = safeMessage,
          roundDurationSeconds = safeDuration,
        )
        .onSuccess {
          roundAnchorEpochMs = System.currentTimeMillis()
          _uiState.update { current ->
            current.copy(
              isGameSettingsBusy = false,
              gameSettingsNotice = current.strings.gameSettingsSavedMsg,
              isGameSettingsError = false,
              roundSecondsRemaining = safeDuration,
              liveRoundSettings =
                (current.liveRoundSettings ?: LiveRoundSettings()).copy(
                  maintenanceMode = maintenanceMode,
                  maintenanceMessage = safeMessage,
                  roundDurationSeconds = safeDuration,
                ),
            )
          }
        }
        .onFailure { error ->
          _uiState.update { current ->
            current.copy(
              isGameSettingsBusy = false,
              gameSettingsNotice = error.localizedMessage ?: "Failed to update game settings",
              isGameSettingsError = true,
            )
          }
        }
    }
  }

  fun selectActivePlayer(playerId: String) {
    val state = _uiState.value
    if (state.isSpinning) return
    val player = state.lmPlayers.firstOrNull { it.id == playerId } ?: return
    val prevPlayerId = state.activePlayerId
    val prevSessionId = state.currentSessionId
    val prevBets = state.sessionBets
    val hadBets = state.numberBets.isNotEmpty()
    val nowMs = System.currentTimeMillis()
    val newSessionId =
      RouletteRules.generateSessionId(
        playerId = playerId,
        nowEpochMs = nowMs,
        suffix = (1000 + random.nextInt(9000)).toString(),
      )
    currentRoundPlacedAtTimes.clear()
    soundEngine.playChipClick()
    val formatted = RouletteRules.formatRupees(player.balance).removePrefix("₹")
    val msg =
      String.format(
        Locale.US,
        state.strings.playerActivatedTemplate,
        player.username,
        formatted,
      )
    _uiState.update {
      it.copy(
        activePlayerId = playerId,
        rtdbSyncedLiveBalance = null,
        rtdbSyncedTotalAdded = null,
        rtdbSyncedTotalWithdrawn = null,
        currentSessionId = newSessionId,
        loginTimestampMs = nowMs,
        sessionBets = emptyList(),
        statusEvaluationEpochMs = nowMs,
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 0L,
        blackBet = 0L,
        rangeBets = emptyMap(),
        betStack = emptyList(),
        ledgerNotice = msg,
      )
    }
    viewModelScope.launch {
      if (!prevPlayerId.isNullOrBlank() && prevSessionId.isNotBlank()) {
        archiveAndClearRtdbSession(prevPlayerId, prevSessionId, prevBets)
      }
      repository.touchPlayerHeartbeat(currentUserId, playerId)
      pushRtdbPlayerSessionLogin(playerId, player.username, newSessionId, nowMs)
    }
    if (hadBets) {
      syncCurrentNumberBetsToCloud()
    }
  }

  fun logoutActivePlayerSession() {
    val state = _uiState.value
    if (state.isSpinning) return
    val prevPlayerId = state.activePlayerId ?: state.currentUserId
    val prevSessionId = state.currentSessionId
    val prevBets = state.sessionBets
    currentRoundPlacedAtTimes.clear()
    soundEngine.playChipClick()
    _uiState.update {
      it.copy(
        activePlayerId = null,
        rtdbSyncedLiveBalance = null,
        rtdbSyncedTotalAdded = null,
        rtdbSyncedTotalWithdrawn = null,
        currentSessionId = "",
        loginTimestampMs = 0L,
        sessionBets = emptyList(),
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 0L,
        blackBet = 0L,
        rangeBets = emptyMap(),
        betStack = emptyList(),
        adminMonitorNotice = "Logged out active session and archived history.",
      )
    }
    if (prevSessionId.isNotBlank()) {
      viewModelScope.launch {
        archiveAndClearRtdbSession(prevPlayerId, prevSessionId, prevBets)
      }
    }
    syncCurrentNumberBetsToCloud()
  }

  fun clearLedgerNotice() {
    _uiState.update { it.copy(ledgerNotice = null) }
  }



  private fun showToast(message: String) {
    _uiState.update { it.copy(toastMessage = message, toastId = System.nanoTime()) }
  }

  override fun onCleared() {
    super.onCleared()
    soundEngine.release()
  }

  private companion object {
    const val TAG = "RouletteVM"
  }
}
