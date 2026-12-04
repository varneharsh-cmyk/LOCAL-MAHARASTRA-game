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
import com.example.model.RangeGroup
import com.example.model.RouletteRules
import com.google.firebase.firestore.FirebaseFirestoreException
import java.security.SecureRandom
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RouletteViewModel(
  private val repository: CasinoFirestoreRepository,
  private val currentUserId: String,
  private val adminAuthRepository: AdminAuthRepository? = null,
) : ViewModel() {

  private val soundEngine = CasinoSoundEngine()
  private val random = SecureRandom()

  private val _uiState = MutableStateFlow(RouletteUiState())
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

  private var roundAnchorEpochMs: Long = System.currentTimeMillis()
  private var lastAnchoredRoundNumber: Long = -1L
  private var lastExpiredRoundHandled: Long = -1L
  private var betSyncJob: kotlinx.coroutines.Job? = null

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
    startRoundCountdownTicker()
    startLiveStatusEvaluatorLoop()
    startActivePlayerHeartbeatLoop()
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
        val playerId = _uiState.value.activePlayerId
        if (!playerId.isNullOrBlank()) {
          repository.touchPlayerHeartbeat(currentUserId, playerId)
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
            _uiState.update { it.copy(roundSecondsRemaining = remaining) }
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
    if (state.isMaintenanceActive) {
      showToast(state.strings.maintenanceActiveToast)
      return
    }
    if (state.isBettingLocked) return
    val stake = state.selectedChip
    if (stake <= 0L) {
      showToast(state.strings.invalidCustomChip)
      return
    }
    if (state.walletBalance < stake || state.cloudWalletBalance <= 0L) {
      showToast(state.insufficientBalanceMessage)
      return
    }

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
      current.copy(
        numberBets = updatedNumbers,
        evenBet = updatedEven,
        oddBet = updatedOdd,
        redBet = updatedRed,
        blackBet = updatedBlack,
        rangeBets = updatedRanges,
        betStack = current.betStack + BetEntry(target, stake),
        toastMessage = null,
      )
    }

    if (target is BetTarget.SingleNumber) {
      syncCurrentNumberBetsToCloud()
    }
  }

  fun undoLastBet() {
    val state = _uiState.value
    if (state.isBettingLocked || state.betStack.isEmpty()) return
    val last = state.betStack.last()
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
      current.copy(
        numberBets = updatedNumbers,
        evenBet = updatedEven,
        oddBet = updatedOdd,
        redBet = updatedRed,
        blackBet = updatedBlack,
        rangeBets = updatedRanges,
        betStack = current.betStack.dropLast(1),
        toastMessage = null,
      )
    }

    if (last.target is BetTarget.SingleNumber) {
      syncCurrentNumberBetsToCloud()
    }
  }

  fun clearAllBets() {
    val state = _uiState.value
    if (state.isBettingLocked || state.totalBet == 0L) return
    val hadNumberBets = state.numberBets.isNotEmpty()
    soundEngine.playChipClick()
    _uiState.update {
      it.copy(
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 0L,
        blackBet = 0L,
        rangeBets = emptyMap(),
        betStack = emptyList(),
        toastMessage = null,
      )
    }
    if (hadNumberBets) {
      syncCurrentNumberBetsToCloud()
    }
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
    val forcedWinner =
      state.liveRoundSettings
        ?.takeIf { it.mode == "LOCKED" }
        ?.forcedWinningNumber
        ?.takeIf { it in 0..36 }
    val winner = forcedWinner ?: random.nextInt(RouletteRules.POCKET_COUNT)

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

    soundEngine.playSpinStart()
    _uiState.update {
      it.copy(
        isSpinning = true,
        pendingWinningNumber = winner,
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
    val nextRound = (_uiState.value.liveRoundSettings?.roundNumber ?: spunRoundNumber) + 1L
    lastAnchoredRoundNumber = nextRound
    roundAnchorEpochMs = System.currentTimeMillis()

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
        isSpinning = false,
        pendingWinningNumber = null,
        lastOutcome = outcome,
        history = updatedHistory,
        confettiBurstId = if (payout > 0L) nowId else current.confettiBurstId,
        liveRoundSettings = resetSettings,
        currentRoundBets = emptyList(),
        roundAnalytics = RouletteRules.computeLiveRoundAnalytics(emptyMap()),
        roundSecondsRemaining = 0,
        resultHoldSecondsRemaining = RouletteRules.RESULT_BANNER_HOLD_SECONDS,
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
    val hadBets = state.numberBets.isNotEmpty()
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
        statusEvaluationEpochMs = System.currentTimeMillis(),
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
      repository.touchPlayerHeartbeat(currentUserId, playerId)
    }
    if (hadBets) {
      syncCurrentNumberBetsToCloud()
    }
  }

  fun clearLedgerNotice() {
    _uiState.update { it.copy(ledgerNotice = null) }
  }

  fun createPlayer(rawUsername: String) {
    val state = _uiState.value
    if (state.isLedgerBusy) return
    val trimmed = rawUsername.trim()
    if (trimmed.length !in 2..32) {
      _uiState.update { it.copy(ledgerNotice = state.strings.invalidUsernameMsg) }
      return
    }
    soundEngine.playChipClick()
    _uiState.update { it.copy(isLedgerBusy = true, ledgerNotice = null) }
    viewModelScope.launch {
      repository
        .createPlayerInLedger(currentUserId, trimmed)
        .onSuccess { createdName ->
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
        .onSuccess { (username, _) ->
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
          _uiState.update { it.copy(isLedgerBusy = false, ledgerNotice = msg) }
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
