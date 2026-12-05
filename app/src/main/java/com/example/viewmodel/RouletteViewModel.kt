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
import com.google.firebase.firestore.FirebaseFirestoreException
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
    _uiState.update { current ->
      if (current.announcementText != announcement) {
        current.copy(announcementText = announcement)
      } else {
        current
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
      val txs = fetchRtdbWalletTransactions(activePid)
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
    val winner =
      RouletteRules.pickAutoWinningNumber(
        pendingNumberExposures = activeExposures,
        forcedWinningNumber = forcedWinner,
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

    syncActiveSessionBetsToRtdb(archiveSession = true)
    if (spunPlayerId != null && (activeSpinBetTotal > 0L || payout > 0L)) {
      viewModelScope.launch(Dispatchers.IO) {
        if (activeSpinBetTotal > 0L) {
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

  private suspend fun fetchRtdbWalletTransactions(playerId: String): List<WalletTransactionRecord>? =
    withContext(Dispatchers.IO) {
      val safeId = sanitizeRtdbKey(playerId)
      runCatching {
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/wallet_transactions/$safeId.json")
        if (raw.isBlank() || raw.trim() == "null") return@runCatching emptyList()
        val obj = JSONObject(raw)
        val list = mutableListOf<WalletTransactionRecord>()
        val keys = obj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val row = obj.optJSONObject(k) ?: continue
          val typeStr = row.optString("type", "BET").uppercase(Locale.US)
          val txType =
            when (typeStr) {
              "DEPOSIT" -> WalletTxType.DEPOSIT
              "WITHDRAW" -> WalletTxType.WITHDRAW
              "WIN" -> WalletTxType.WIN
              else -> WalletTxType.BET
            }
          list.add(
            WalletTransactionRecord(
              txId = row.optString("txId", k),
              type = txType,
              amount = row.optLong("amount", 0L),
              balanceAfter = row.optLong("balanceAfter", 0L),
              note = row.optString("note", ""),
              timestampMs = row.optLong("timestamp", row.optLong("timestampMs", 0L)),
            )
          )
        }
        list.sortedByDescending { it.timestampMs }.take(50)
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
      runCatching {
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
        httpWriteJson(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json",
          jsonBody = body,
        )
      }.onFailure { err ->
        Log.w(TAG, "RTDB player session login sync failed", err)
      }
    }
  }

  private suspend fun pushRtdbPlayerSessionHeartbeat(playerId: String, sessionId: String) {
    val safePid = sanitizeRtdbKey(playerId)
    val now = System.currentTimeMillis()
    withContext(Dispatchers.IO) {
      runCatching {
        val body =
          JSONObject().apply {
            put("current_session_id", sessionId)
            put("isLoggedIn", true)
            put("lastActive", now)
          }.toString()
        httpWriteJson(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json",
          jsonBody = body,
        )
      }.onFailure { err ->
        Log.w(TAG, "RTDB player heartbeat sync failed", err)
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

  fun createPlayer(rawUsername: String, rawInitialCoins: String = "0") {
    val state = _uiState.value
    if (state.isLedgerBusy) return
    val trimmed = rawUsername.trim()
    if (trimmed.length !in 2..32) {
      _uiState.update { it.copy(ledgerNotice = state.strings.invalidUsernameMsg) }
      return
    }
    val coinsTrimmed = rawInitialCoins.trim()
    val initialCoins = if (coinsTrimmed.isEmpty()) 0L else coinsTrimmed.toLongOrNull()
    if (initialCoins == null || initialCoins < 0L) {
      _uiState.update { it.copy(ledgerNotice = state.strings.invalidAmountMsg) }
      return
    }
    val alreadyExists =
      state.lmPlayers.any { it.username.trim().equals(trimmed, ignoreCase = true) }
    if (alreadyExists) {
      _uiState.update { it.copy(ledgerNotice = state.strings.duplicatePlayerMsg) }
      return
    }
    soundEngine.playChipClick()
    _uiState.update { it.copy(isLedgerBusy = true, ledgerNotice = null) }
    viewModelScope.launch {
      repository
        .createPlayerInLedger(currentUserId, trimmed)
        .onSuccess { createdName ->
          if (initialCoins > 0L) {
            val createdId = repository.computePlayerDocId(createdName)
            repository.adjustPlayerBalance(currentUserId, createdId, initialCoins, isDeposit = true)
          }
          val msg = String.format(Locale.US, state.strings.playerCreatedTemplate, createdName)
          _uiState.update { it.copy(isLedgerBusy = false, ledgerNotice = msg) }
        }
        .onFailure { error ->
          val msg =
            when (error.message) {
              "DUPLICATE_PLAYER" -> state.strings.duplicatePlayerMsg
              "INVALID_USERNAME" -> state.strings.invalidUsernameMsg
              else -> error.localizedMessage ?: "Failed to create player"
            }
          _uiState.update { it.copy(isLedgerBusy = false, ledgerNotice = msg) }
        }
    }
  }

  fun adjustPlayerBalance(playerId: String, rawAmount: String, isDeposit: Boolean) {
    val state = _uiState.value
    if (state.isLedgerBusy) return
    val amount = rawAmount.trim().toLongOrNull()
    if (amount == null || amount <= 0L) {
      _uiState.update { it.copy(ledgerNotice = state.strings.invalidAmountMsg) }
      return
    }
    soundEngine.playChipClick()
    _uiState.update { it.copy(isLedgerBusy = true, ledgerNotice = null) }
    viewModelScope.launch {
      repository
        .adjustPlayerBalance(currentUserId, playerId, amount, isDeposit)
        .onSuccess { (username, updatedBalance) ->
          val formattedAmount = RouletteRules.formatRupees(amount).removePrefix("₹")
          val template =
            if (isDeposit) state.strings.playerDepositedTemplate
            else state.strings.playerWithdrawnTemplate
          val msg =
            if (state.language == AppLanguage.ENGLISH) {
              String.format(Locale.US, template, formattedAmount, username)
            } else {
              String.format(Locale.US, template, username, formattedAmount)
            }
          val ts = System.currentTimeMillis()
          val txType = if (isDeposit) WalletTxType.DEPOSIT else WalletTxType.WITHDRAW
          val txRecord =
            WalletTransactionRecord(
              txId = "tx_$ts",
              type = txType,
              amount = amount,
              balanceAfter = updatedBalance,
              note = if (isDeposit) "Admin Deposit" else "Admin Withdraw",
              timestampMs = ts,
            )
          _uiState.update { current ->
            val updatedTxs =
              if (current.activePlayerId == playerId) {
                (listOf(txRecord) + current.myTransactions).take(50)
              } else {
                current.myTransactions
              }
            current.copy(isLedgerBusy = false, ledgerNotice = msg, myTransactions = updatedTxs)
          }
          viewModelScope.launch(Dispatchers.IO) {
            pushRtdbWalletTransaction(
              playerId = playerId,
              type = txType,
              amount = amount,
              balanceAfter = updatedBalance,
              note = if (isDeposit) "Admin Deposit" else "Admin Withdraw",
              tsMs = ts,
            )
          }
        }
        .onFailure { error ->
          val msg =
            when (error.message) {
              "INSUFFICIENT_PLAYER_BALANCE" -> state.strings.insufficientPlayerBalanceMsg
              "INVALID_AMOUNT" -> state.strings.invalidAmountMsg
              else -> error.localizedMessage ?: "Failed to update player balance"
            }
          _uiState.update { it.copy(isLedgerBusy = false, ledgerNotice = msg) }
        }
    }
  }

  fun settlePlayerToZero(playerId: String) {
    val state = _uiState.value
    if (state.isLedgerBusy) return
    soundEngine.playChipClick()
    _uiState.update { it.copy(isLedgerBusy = true, ledgerNotice = null) }
    viewModelScope.launch {
      repository
        .clearAndSettleToZero(currentUserId, playerId)
        .onSuccess { (username, settledAmount) ->
          val formattedAmount = RouletteRules.formatRupees(settledAmount).removePrefix("₹")
          val msg =
            String.format(
              Locale.US,
              state.strings.playerSettledTemplate,
              username,
              formattedAmount,
            )
          val hadNumberBets = state.activePlayerId == playerId && state.numberBets.isNotEmpty()
          _uiState.update { current ->
            val clearBets = current.activePlayerId == playerId
            current.copy(
              isLedgerBusy = false,
              ledgerNotice = msg,
              numberBets = if (clearBets) emptyMap() else current.numberBets,
              evenBet = if (clearBets) 0L else current.evenBet,
              oddBet = if (clearBets) 0L else current.oddBet,
              redBet = if (clearBets) 0L else current.redBet,
              blackBet = if (clearBets) 0L else current.blackBet,
              rangeBets = if (clearBets) emptyMap() else current.rangeBets,
              betStack = if (clearBets) emptyList() else current.betStack,
            )
          }
          if (hadNumberBets) {
            syncCurrentNumberBetsToCloud()
          }
        }
        .onFailure { error ->
          val msg =
            when (error.message) {
              "ALREADY_ZERO_BALANCE" -> state.strings.alreadyZeroMsg
              else -> error.localizedMessage ?: "Failed to settle balance"
            }
          _uiState.update { it.copy(isLedgerBusy = false, ledgerNotice = msg) }
        }
    }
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
