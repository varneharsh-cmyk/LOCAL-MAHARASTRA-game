package com.example.admin.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.admin.data.ActiveSessionSummary
import com.example.admin.data.AdminAnalyticsSummary
import com.example.admin.data.AdminAppRelease
import com.example.admin.data.AdminCredentialDefaults
import com.example.admin.data.AdminCredentialStore
import com.example.admin.data.AdminDomainRules
import com.example.admin.data.AdminGameSettings
import com.example.admin.data.AdminPaymentInfo
import com.example.admin.data.AdminPlayer
import com.example.admin.data.AdminRealtimeRepository
import com.example.admin.data.AdminRoundBet
import com.example.admin.data.AdminSessionBet
import com.example.admin.data.AdminSnapshot
import com.example.admin.data.AdminSpinRecord
import com.example.admin.data.NumberBetSummary
import com.example.admin.data.PlayerStatusFilter
import com.example.admin.data.StandalonePasswordHasher
import com.example.admin.data.UserStatusCounts
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AdminUiState(
  val isUnlocked: Boolean = false,
  val adminId: String = AdminCredentialDefaults.DEFAULT_ADMIN_ID,
  val isUsingDefaultCreds: Boolean = true,
  val firebaseDbUrl: String = "",
  val firebaseAuthToken: String = "",
  val isCloudConnected: Boolean = false,
  val isSyncing: Boolean = false,
  val syncErrorMessage: String? = null,
  val loginNotice: String? = null,
  val isAuthBusy: Boolean = false,
  val dashboardNotice: String? = null,
  val isDashboardError: Boolean = false,
  val isBusy: Boolean = false,
  val settings: AdminGameSettings = AdminGameSettings(),
  val appRelease: AdminAppRelease = AdminAppRelease(),
  val paymentInfo: AdminPaymentInfo = AdminPaymentInfo(),
  val players: List<AdminPlayer> = emptyList(),
  val roundBets: List<AdminRoundBet> = emptyList(),
  val sessionBets: List<AdminSessionBet> = emptyList(),
  val activeSessionHistories: List<ActiveSessionSummary> = emptyList(),
  val selectedSessionPlayerId: String? = null,
  val recentSpins: List<AdminSpinRecord> = emptyList(),
  val topBetNumbers: List<NumberBetSummary> = emptyList(),
  val excludedBetNumbers: List<Int> = emptyList(),
  val userStatusCounts: UserStatusCounts = UserStatusCounts(),
  val analyticsSummary: AdminAnalyticsSummary = AdminAnalyticsSummary(),
  val playerFilter: PlayerStatusFilter = PlayerStatusFilter.ALL,
  val playerSearchQuery: String = "",
  val roundSecondsRemaining: Int = 30,
  val displayedRoundNumber: Long = 1L,
  val isPhase2SpinningOrResult: Boolean = false,
  val evaluationEpochMs: Long = System.currentTimeMillis(),
  val isCreateUserDialogOpen: Boolean = false,
  val isCreatingUser: Boolean = false,
  val createUserDialogError: String? = null,
  val createUserSuccessMessage: String? = null,
  val passwordResetPlayer: AdminPlayer? = null,
  val isResettingPassword: Boolean = false,
  val passwordResetError: String? = null,
  val deleteConfirmPlayer: AdminPlayer? = null,
  val isDeletingUser: Boolean = false,
  val deleteUserError: String? = null,
)

class AdminViewModel(
  private val credentialStore: AdminCredentialStore,
  private val repository: AdminRealtimeRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AdminUiState())
  val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      credentialStore.ensureInitialized()
      val local = repository.loadLocalSnapshot()
      applySnapshot(local)
    }

    viewModelScope.launch {
      credentialStore.sessionFlow.collect { session ->
        _uiState.update {
          it.copy(
            isUnlocked = session.isUnlocked,
            adminId = session.adminId,
            isUsingDefaultCreds = session.isUsingDefaultCreds,
            firebaseDbUrl = session.firebaseDbUrl,
            firebaseAuthToken = session.firebaseAuthToken,
          )
        }
        if (session.isUnlocked && session.firebaseDbUrl.isNotBlank()) {
          syncFromRemote(silent = true)
        }
      }
    }

    // Countdown + 5-second live-online refresh + 4-second remote sync loop
    viewModelScope.launch {
      var tick = 0
      while (isActive) {
        delay(1_000L)
        tick++
        val now = System.currentTimeMillis()
        val current = _uiState.value
        val dur = current.settings.roundDurationSeconds.coerceIn(10, 300)
        val phase2Sec = 8
        val cycleSec = dur + phase2Sec
        val rawDiffMs = now - current.settings.roundStartedAtMs
        val isPreNextCycle = rawDiffMs < 0L && -rawDiffMs <= phase2Sec * 1000L
        val elapsedSec = (rawDiffMs.coerceAtLeast(0L) / 1000L).toInt()
        val cyclesPassed = if (isPreNextCycle) 0 else elapsedSec / cycleSec
        val posInCycle = if (isPreNextCycle) dur else (elapsedSec % cycleSec)
        val effectiveRound = (current.settings.roundNumber + cyclesPassed).coerceAtLeast(1L)
        val isPhase2 = isPreNextCycle || posInCycle >= dur
        val remaining =
          if (isPhase2) 0
          else (dur - posInCycle).coerceIn(1, dur)

        if (tick % 5 == 0) {
          val counts = computeCounts(current.players, now)
          val activeHistories =
            AdminDomainRules.computeActiveSessionHistories(
              players = current.players,
              sessionBets = current.sessionBets,
              nowMs = now,
            )
          val analytics =
            AdminDomainRules.computeDashboardAnalytics(
              players = current.players,
              roundBets = current.roundBets,
              sessionBets = current.sessionBets,
              recentSpins = current.recentSpins,
              currentRoundNumber = effectiveRound,
              nowMs = now,
            )
          val validFilter =
            current.selectedSessionPlayerId?.takeIf { id ->
              activeHistories.any { it.playerId == id }
            }
          _uiState.update {
            it.copy(
              roundSecondsRemaining = remaining,
              displayedRoundNumber = effectiveRound,
              isPhase2SpinningOrResult = isPhase2,
              evaluationEpochMs = now,
              userStatusCounts = counts,
              analyticsSummary = analytics,
              activeSessionHistories = activeHistories,
              selectedSessionPlayerId = validFilter,
            )
          }
        } else {
          _uiState.update {
            it.copy(
              roundSecondsRemaining = remaining,
              displayedRoundNumber = effectiveRound,
              isPhase2SpinningOrResult = isPhase2,
            )
          }
        }

        if (tick % 2 == 0 && current.isUnlocked && current.firebaseDbUrl.isNotBlank()) {
          syncFromRemote(silent = true)
        }
      }
    }
  }

  fun unlock(enteredId: String, enteredPass: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, loginNotice = null) }
      val ok = credentialStore.unlock(enteredId, enteredPass)
      if (!ok) {
        _uiState.update {
          it.copy(isAuthBusy = false, loginNotice = "Invalid Admin ID or Password.")
        }
      } else {
        _uiState.update { it.copy(isAuthBusy = false, loginNotice = null) }
        if (_uiState.value.firebaseDbUrl.isNotBlank()) {
          syncFromRemote(silent = true)
        }
      }
    }
  }

  fun lock() {
    viewModelScope.launch {
      credentialStore.lock()
      _uiState.update { it.copy(dashboardNotice = null, loginNotice = null) }
    }
  }

  fun clearLoginNotice() {
    _uiState.update { it.copy(loginNotice = null) }
  }

  fun clearDashboardNotice() {
    _uiState.update { it.copy(dashboardNotice = null, isDashboardError = false) }
  }

  fun setPlayerFilter(filter: PlayerStatusFilter) {
    _uiState.update { it.copy(playerFilter = filter) }
  }

  fun setPlayerSearchQuery(query: String) {
    _uiState.update { it.copy(playerSearchQuery = query.take(64)) }
  }

  fun selectSessionPlayerFilter(playerId: String?) {
    _uiState.update { it.copy(selectedSessionPlayerId = playerId) }
  }

  fun openCreateUserDialog() {
    _uiState.update {
      it.copy(
        isCreateUserDialogOpen = true,
        createUserDialogError = null,
        createUserSuccessMessage = null,
      )
    }
  }

  fun dismissCreateUserDialog() {
    if (_uiState.value.isCreatingUser) return
    _uiState.update { it.copy(isCreateUserDialogOpen = false, createUserDialogError = null) }
  }

  fun syncFromRemote(silent: Boolean = false) {
    val dbUrl = _uiState.value.firebaseDbUrl
    val token = _uiState.value.firebaseAuthToken
    if (dbUrl.isBlank()) {
      if (!silent) {
        showNotice("Paste your Firebase Realtime Database URL in Settings to sync.", isError = true)
      }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isSyncing = true) }
      val res = repository.fetchRemoteSnapshot(dbUrl, token)
      res
        .onSuccess { snapshot ->
          repository.saveLocalSnapshot(snapshot)
          applySnapshot(snapshot)
          _uiState.update {
            it.copy(
              isSyncing = false,
              isCloudConnected = true,
              syncErrorMessage = null,
            )
          }
          if (!silent) showNotice("Synced with Firebase Realtime Database.")
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isSyncing = false,
              isCloudConnected = false,
              syncErrorMessage = err.message ?: "Sync failed",
            )
          }
          if (!silent) {
            showNotice("Firebase sync failed: ${err.message ?: "Check URL & rules"}", isError = true)
          }
        }
    }
  }

  fun saveFirebaseConfig(dbUrl: String, authToken: String) {
    viewModelScope.launch {
      val res = credentialStore.saveFirebaseConfig(dbUrl, authToken)
      res
        .onSuccess { cleanUrl ->
          if (cleanUrl.isBlank()) {
            _uiState.update {
              it.copy(isCloudConnected = false, syncErrorMessage = null)
            }
            showNotice("Settings Saved Successfully — Local Standalone Mode.")
          } else {
            val tokenNote = if (authToken.isNotBlank()) " (?auth=SECRET active)" else ""
            showNotice("Settings Saved Successfully — Firebase RTDB Config$tokenNote")
            syncFromRemote(silent = true)
          }
        }
        .onFailure { err ->
          showNotice(err.message ?: "Invalid Firebase URL.", isError = true)
        }
    }
  }

  fun lockWinningNumber(rawInput: String) {
    val num = rawInput.trim().toIntOrNull()
    if (num == null || num !in 0..36) {
      showNotice("Enter a valid winning number between 0 and 36.", isError = true)
      return
    }
    updateSettings { cur ->
      cur.copy(mode = "LOCKED", forcedWinningNumber = num)
    }
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushForcedNumber(state.firebaseDbUrl, state.firebaseAuthToken, num)
        .onSuccess {
          showNotice("Locked #$num (bypasses exclusion filter for next round only, then resets to null).")
        }
        .onFailure { showNotice("Saved locally; remote push failed: ${it.message}", isError = true) }
    }
  }

  fun resetToAutoMode() {
    updateSettings { cur ->
      cur.copy(mode = "AUTO", forcedWinningNumber = null)
    }
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushForcedNumber(state.firebaseDbUrl, state.firebaseAuthToken, null)
        .onSuccess {
          showNotice("🔄 Restarted Regular Auto Mode! Overrides & temporary locks cleared without stopping timers or live users.")
        }
        .onFailure { showNotice("Saved locally; remote push failed: ${it.message}", isError = true) }
    }
  }

  fun createPlayer(
    rawUsername: String,
    rawPassword: String,
    rawInitialCoins: String = "0",
    isActive: Boolean = true,
  ) {
    if (_uiState.value.isCreatingUser) return
    val cleanName = rawUsername.trim()
    val playerId = AdminDomainRules.derivePlayerId(cleanName)
    if (cleanName.isEmpty()) {
      val msg = "Username / User ID cannot be empty."
      _uiState.update { it.copy(createUserDialogError = msg, createUserSuccessMessage = null) }
      showNotice(msg, isError = true)
      return
    }
    if (cleanName.length !in 2..32 || playerId.isEmpty()) {
      val msg = "Username / User ID must be 2–32 characters (letters/numbers)."
      _uiState.update { it.copy(createUserDialogError = msg, createUserSuccessMessage = null) }
      showNotice(msg, isError = true)
      return
    }
    if (rawPassword.isEmpty()) {
      val msg = "Password cannot be empty."
      _uiState.update { it.copy(createUserDialogError = msg, createUserSuccessMessage = null) }
      showNotice(msg, isError = true)
      return
    }
    if (rawPassword.length !in 4..64) {
      val msg = "Password must be 4–64 characters."
      _uiState.update { it.copy(createUserDialogError = msg, createUserSuccessMessage = null) }
      showNotice(msg, isError = true)
      return
    }
    val coinsTrimmed = rawInitialCoins.trim()
    val initialCoins =
      if (coinsTrimmed.isEmpty()) 0L
      else coinsTrimmed.toLongOrNull()
    if (initialCoins == null || initialCoins < 0L) {
      val msg = "Initial Coins Balance must be 0 or greater."
      _uiState.update { it.copy(createUserDialogError = msg, createUserSuccessMessage = null) }
      showNotice(msg, isError = true)
      return
    }
    if (AdminDomainRules.hasDuplicatePlayer(_uiState.value.players, cleanName, playerId)) {
      val msg = "Username / User ID already exists"
      _uiState.update { it.copy(createUserDialogError = msg, createUserSuccessMessage = null) }
      showNotice(msg, isError = true)
      return
    }

    _uiState.update {
      it.copy(
        isCreatingUser = true,
        createUserDialogError = null,
        createUserSuccessMessage = null,
      )
    }
    viewModelScope.launch {
      val state = _uiState.value
      if (state.firebaseDbUrl.isNotBlank()) {
        val existsRes = repository.checkPlayerExists(state.firebaseDbUrl, state.firebaseAuthToken, playerId)
        existsRes.onSuccess { exists ->
          if (exists) {
            val dupMsg = "Username / User ID already exists"
            _uiState.update {
              it.copy(isCreatingUser = false, createUserDialogError = dupMsg, createUserSuccessMessage = null)
            }
            showNotice(dupMsg, isError = true)
            return@launch
          }
        }.onFailure { err ->
          val errMsg = "Connection error checking User ID: ${err.message ?: "Retry"}"
          _uiState.update {
            it.copy(isCreatingUser = false, createUserDialogError = errMsg, createUserSuccessMessage = null)
          }
          showNotice(errMsg, isError = true)
          return@launch
        }
      }

      val now = System.currentTimeMillis()
      val salt = StandalonePasswordHasher.generateSaltHex()
      val hash = StandalonePasswordHasher.hashSha256Hex(rawPassword, salt)
      val referralCode = AdminDomainRules.generateReferralCode(playerId)
      val newPlayer =
        AdminPlayer(
          id = playerId,
          username = cleanName,
          userId = playerId,
          name = cleanName,
          password = rawPassword,
          passwordHash = hash,
          passwordSalt = salt,
          balance = initialCoins,
          liveBalance = initialCoins,
          totalDeposited = initialCoins,
          totalAddedBalance = initialCoins,
          totalWithdrawn = 0L,
          lastActiveMs = 0L,
          createdAtMs = now,
          updatedAtMs = now,
          role = "user",
          referralCode = referralCode,
          isActive = isActive,
          createdAtIso = AdminDomainRules.formatIsoTimestamp(now),
        )

      if (state.firebaseDbUrl.isNotBlank()) {
        val pushRes = repository.pushPlayer(state.firebaseDbUrl, state.firebaseAuthToken, newPlayer)
        if (pushRes.isFailure) {
          val err = pushRes.exceptionOrNull()
          val errMsg = "Failed to create user: ${err?.message ?: "Permission or network error"}"
          _uiState.update {
            it.copy(isCreatingUser = false, createUserDialogError = errMsg, createUserSuccessMessage = null)
          }
          showNotice(errMsg, isError = true)
          return@launch
        }
      }

      val updatedPlayers =
        listOf(newPlayer) + _uiState.value.players.filterNot { it.id == playerId }
      persistSnapshot(players = updatedPlayers)
      val statusLabel = if (isActive) "Active" else "Inactive"
      val successMsg =
        "User ID Created Successfully — '$cleanName' (ID: $playerId, ${AdminDomainRules.formatRupees(initialCoins)}, $statusLabel)"
      _uiState.update {
        it.copy(
          isCreatingUser = false,
          isCreateUserDialogOpen = false,
          createUserDialogError = null,
          createUserSuccessMessage = successMsg,
        )
      }
      showNotice(successMsg)
    }
  }

  fun togglePlayerStatus(playerId: String) {
    val existing = _uiState.value.players.firstOrNull { it.id == playerId } ?: return
    val nextActive = !existing.isActive
    val now = System.currentTimeMillis()
    val updated =
      if (!nextActive) {
        existing.copy(
          isActive = false,
          currentSessionId = "",
          loginTimestampMs = 0L,
          isLoggedIn = false,
          lastActiveMs = 0L,
          forceLogoutAtMs = now,
          updatedAtMs = now,
        )
      } else {
        existing.copy(isActive = true, updatedAtMs = now)
      }
    val updatedPlayers = _uiState.value.players.map { if (it.id == playerId) updated else it }
    persistSnapshot(players = updatedPlayers)
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .updatePlayerStatus(state.firebaseDbUrl, state.firebaseAuthToken, playerId, nextActive)
        .onSuccess {
          val msg =
            if (nextActive) "Unblocked & activated ${updated.username}."
            else "Blocked ${updated.username} and ended any active session."
          showNotice(msg)
        }
        .onFailure {
          showNotice("Updated locally; remote push failed: ${it.message}", isError = true)
        }
    }
  }

  fun openResetPasswordDialog(player: AdminPlayer) {
    _uiState.update {
      it.copy(passwordResetPlayer = player, passwordResetError = null)
    }
  }

  fun dismissResetPasswordDialog() {
    if (_uiState.value.isResettingPassword) return
    _uiState.update { it.copy(passwordResetPlayer = null, passwordResetError = null) }
  }

  fun confirmResetUserPassword(playerId: String, newPassword: String) {
    if (_uiState.value.isResettingPassword) return
    if (newPassword.length !in 4..64) {
      _uiState.update { it.copy(passwordResetError = "Password must be 4–64 characters.") }
      return
    }
    val existing = _uiState.value.players.firstOrNull { it.id == playerId } ?: return
    _uiState.update { it.copy(isResettingPassword = true, passwordResetError = null) }
    val salt = StandalonePasswordHasher.generateSaltHex()
    val hash = StandalonePasswordHasher.hashSha256Hex(newPassword, salt)
    val now = System.currentTimeMillis()
    val updated =
      existing.copy(
        password = newPassword,
        passwordSalt = salt,
        passwordHash = hash,
        updatedAtMs = now,
      )
    val updatedPlayers = _uiState.value.players.map { if (it.id == playerId) updated else it }
    persistSnapshot(players = updatedPlayers)
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .resetPlayerPassword(
          dbUrl = state.firebaseDbUrl,
          authToken = state.firebaseAuthToken,
          playerId = playerId,
          newPassword = newPassword,
          newSalt = salt,
          newHash = hash,
        )
        .onSuccess {
          _uiState.update {
            it.copy(
              isResettingPassword = false,
              passwordResetPlayer = null,
              passwordResetError = null,
            )
          }
          showNotice("🔑 Password reset for ${updated.username}.")
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isResettingPassword = false,
              passwordResetPlayer = null,
              passwordResetError = null,
            )
          }
          showNotice("Updated locally; remote push failed: ${err.message}", isError = true)
        }
    }
  }

  fun forceLogoutUser(playerId: String) {
    val existing = _uiState.value.players.firstOrNull { it.id == playerId } ?: return
    val oldSessionId = existing.currentSessionId
    val now = System.currentTimeMillis()
    val updated =
      existing.copy(
        currentSessionId = "",
        loginTimestampMs = 0L,
        isLoggedIn = false,
        lastActiveMs = 0L,
        forceLogoutAtMs = now,
        updatedAtMs = now,
      )
    val updatedPlayers = _uiState.value.players.map { if (it.id == playerId) updated else it }
    persistSnapshot(players = updatedPlayers)
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .forceLogoutPlayer(
          dbUrl = state.firebaseDbUrl,
          authToken = state.firebaseAuthToken,
          playerId = playerId,
          currentSessionId = oldSessionId,
        )
        .onSuccess {
          showNotice("🔒 Force logged out ${updated.username}.")
        }
        .onFailure { err ->
          showNotice("Forced logout locally; remote push failed: ${err.message}", isError = true)
        }
    }
  }

  fun requestDeletePlayer(player: AdminPlayer) {
    _uiState.update {
      it.copy(deleteConfirmPlayer = player, deleteUserError = null)
    }
  }

  fun dismissDeletePlayerDialog() {
    if (_uiState.value.isDeletingUser) return
    _uiState.update {
      it.copy(deleteConfirmPlayer = null, deleteUserError = null)
    }
  }

  fun confirmDeletePlayer() {
    val target = _uiState.value.deleteConfirmPlayer ?: return
    if (_uiState.value.isDeletingUser) return
    _uiState.update { it.copy(isDeletingUser = true, deleteUserError = null) }

    viewModelScope.launch {
      val state = _uiState.value
      val remoteRes =
        if (state.firebaseDbUrl.isNotBlank()) {
          repository.deletePlayer(
            dbUrl = state.firebaseDbUrl,
            authToken = state.firebaseAuthToken,
            playerId = target.id,
            currentSessionId = target.currentSessionId,
          )
        } else {
          Result.success(Unit)
        }

      remoteRes
        .onSuccess {
          val updatedPlayers = AdminDomainRules.removePlayerById(_uiState.value.players, target.id)
          val updatedSessionBets =
            if (target.currentSessionId.isNotBlank()) {
              _uiState.value.sessionBets.filterNot { it.sessionId == target.currentSessionId }
            } else {
              _uiState.value.sessionBets
            }
          persistSnapshot(players = updatedPlayers, sessionBets = updatedSessionBets)
          _uiState.update {
            it.copy(
              isDeletingUser = false,
              deleteConfirmPlayer = null,
              deleteUserError = null,
            )
          }
          showNotice("User Deleted Successfully — '${target.username}' removed.")
        }
        .onFailure { err ->
          val msg = "Failed to delete user: ${err.message ?: "Permission or network error"}"
          _uiState.update {
            it.copy(isDeletingUser = false, deleteUserError = msg)
          }
          showNotice(msg, isError = true)
        }
    }
  }

  fun publishAnnouncement(rawText: String) {
    val clean = rawText.trim().take(240)
    if (clean.isEmpty()) {
      clearAnnouncement()
      return
    }
    updateSettings { cur -> cur.copy(announcementText = clean) }
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushAnnouncement(state.firebaseDbUrl, state.firebaseAuthToken, clean)
        .onSuccess { showNotice("📢 Live announcement published to User App.") }
        .onFailure { showNotice("Saved locally; remote push failed: ${it.message}", isError = true) }
    }
  }

  fun clearAnnouncement() {
    updateSettings { cur -> cur.copy(announcementText = "") }
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushAnnouncement(state.firebaseDbUrl, state.firebaseAuthToken, "")
        .onSuccess { showNotice("Live announcement cleared.") }
        .onFailure { showNotice("Cleared locally; remote push failed: ${it.message}", isError = true) }
    }
  }

  fun adjustBalance(playerId: String, rawAmount: String, isDeposit: Boolean) {
    if (_uiState.value.isBusy) return
    val amount = rawAmount.trim().toLongOrNull() ?: 0L
    if (amount <= 0L) {
      showNotice("Enter a valid positive points amount.", isError = true)
      return
    }
    val existing = _uiState.value.players.firstOrNull { it.id == playerId } ?: return
    if (!isDeposit && amount > existing.liveBalance) {
      showNotice("Cannot withdraw more than current Live Balance (${AdminDomainRules.formatRupees(existing.liveBalance)}).", isError = true)
      return
    }
    val now = System.currentTimeMillis()
    val updated =
      if (isDeposit) {
        val nextLive = existing.liveBalance + amount
        val nextAdded = existing.totalAddedBalance + amount
        existing.copy(
          balance = nextLive,
          liveBalance = nextLive,
          totalDeposited = nextAdded,
          totalAddedBalance = nextAdded,
          updatedAtMs = now,
        )
      } else {
        val nextLive = existing.liveBalance - amount
        existing.copy(
          balance = nextLive,
          liveBalance = nextLive,
          totalWithdrawn = existing.totalWithdrawn + amount,
          updatedAtMs = now,
        )
      }
    val updatedPlayers = _uiState.value.players.map { if (it.id == playerId) updated else it }
    _uiState.update { it.copy(isBusy = true) }
    persistSnapshot(players = updatedPlayers)
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushPlayer(state.firebaseDbUrl, state.firebaseAuthToken, updated)
        .onSuccess {
          val txType = if (isDeposit) "ADD" else "WITHDRAW"
          val txNote = if (isDeposit) "Admin + Add Points" else "Admin - Withdraw Points"
          repository.logAdminTransaction(
            dbUrl = state.firebaseDbUrl,
            authToken = state.firebaseAuthToken,
            playerId = playerId,
            username = updated.username,
            type = txType,
            amount = amount,
            previousBalance = existing.liveBalance,
            balanceAfter = updated.liveBalance,
            totalAddedBalance = updated.totalAddedBalance,
            totalWithdrawn = updated.totalWithdrawn,
            adminId = state.adminId,
            note = txNote,
          ).onFailure { txErr ->
            showNotice("Balance updated, but adminTransactions log failed: ${txErr.message}", isError = true)
          }
          val action = if (isDeposit) "+ Added" else "- Withdrawn"
          showNotice("$action ${AdminDomainRules.formatRupees(amount)} for ${updated.username}.")
        }
        .onFailure {
          val errText = it.message.orEmpty()
          val hint =
            if (errText.contains("Permission Denied", ignoreCase = true) || errText.contains("401") || errText.contains("403")) {
              " Open Settings and save your RTDB Database Secret."
            } else ""
          showNotice("Updated locally; remote push failed: $errText$hint", isError = true)
        }
      _uiState.update { it.copy(isBusy = false) }
    }
  }

  fun settleToZero(playerId: String) {
    if (_uiState.value.isBusy) return
    val existing = _uiState.value.players.firstOrNull { it.id == playerId } ?: return
    if (existing.liveBalance == 0L) {
      showNotice("${existing.username} is already at ₹0.")
      return
    }
    val clearedAmt = existing.liveBalance
    val now = System.currentTimeMillis()
    val updated =
      existing.copy(
        balance = 0L,
        liveBalance = 0L,
        totalWithdrawn = existing.totalWithdrawn + clearedAmt,
        updatedAtMs = now,
      )
    val updatedPlayers = _uiState.value.players.map { if (it.id == playerId) updated else it }
    _uiState.update { it.copy(isBusy = true) }
    persistSnapshot(players = updatedPlayers)
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushPlayer(state.firebaseDbUrl, state.firebaseAuthToken, updated)
        .onSuccess {
          repository.logAdminTransaction(
            dbUrl = state.firebaseDbUrl,
            authToken = state.firebaseAuthToken,
            playerId = playerId,
            username = updated.username,
            type = "WITHDRAW",
            amount = clearedAmt,
            previousBalance = existing.liveBalance,
            balanceAfter = 0L,
            totalAddedBalance = updated.totalAddedBalance,
            totalWithdrawn = updated.totalWithdrawn,
            adminId = state.adminId,
            note = "Admin Settled to ₹0",
          )
          showNotice("Settled ${updated.username} balance to ₹0.")
        }
        .onFailure { showNotice("Settled locally; remote push failed: ${it.message}", isError = true) }
      _uiState.update { it.copy(isBusy = false) }
    }
  }

  fun saveGameControlSettings(
    gameEnabled: Boolean,
    maintenanceMode: Boolean,
    maintenanceMessage: String,
    roundDurationSeconds: Int,
  ) {
    val safeDuration = roundDurationSeconds.coerceIn(10, 300)
    val safeMsg = maintenanceMessage.trim().take(200)
    updateSettings { cur ->
      cur.copy(
        gameEnabled = gameEnabled,
        maintenanceMode = maintenanceMode,
        maintenanceMessage = safeMsg,
        roundDurationSeconds = safeDuration,
      )
    }
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushGameControlSettings(
          dbUrl = state.firebaseDbUrl,
          authToken = state.firebaseAuthToken,
          gameEnabled = gameEnabled,
          maintenanceMode = maintenanceMode,
          maintenanceMessage = safeMsg,
          roundDurationSeconds = safeDuration,
        )
        .onSuccess { showNotice("Settings Saved Successfully — Game & Maintenance updated.") }
        .onFailure { showNotice("Saved locally; remote push failed: ${it.message}", isError = true) }
    }
  }

  fun saveAppRelease(apkUrl: String, version: String) {
    savePaymentAndAppInfo(
      upiId = _uiState.value.paymentInfo.upiId,
      qrCodeUrl = _uiState.value.paymentInfo.qrCodeUrl,
      apkUrl = apkUrl,
      version = version,
    )
  }

  fun savePaymentAndAppInfo(
    upiId: String,
    qrCodeUrl: String,
    apkUrl: String,
    version: String,
  ) {
    val cleanUpi = AdminDomainRules.validateUpiId(upiId)
    if (cleanUpi == null) {
      showNotice("Enter a valid UPI ID (e.g. merchant@upi or 9876543210@ybl).", isError = true)
      return
    }
    val cleanQr = AdminDomainRules.normalizeWebOrApkUrl(qrCodeUrl, allowRelativeApk = false)
    if (cleanQr == null) {
      showNotice("Enter a valid QR Code link starting with https:// or http://", isError = true)
      return
    }
    val cleanApkUrl = AdminDomainRules.normalizeWebOrApkUrl(apkUrl, allowRelativeApk = true)
    if (apkUrl.trim().isNotEmpty() && cleanApkUrl == null) {
      showNotice("Enter a valid APK link (e.g. https://..., drive.google.com/..., or ./Local_Maharashtra.apk).", isError = true)
      return
    }

    val finalPayment = AdminPaymentInfo(upiId = cleanUpi, qrCodeUrl = cleanQr)
    val cleanVersion = version.trim().ifBlank { "v3.0" }.take(32)
    val updatedRelease = AdminAppRelease(latestApkUrl = cleanApkUrl.orEmpty(), appVersion = cleanVersion)
    persistSnapshot(appRelease = updatedRelease, paymentInfo = finalPayment)

    viewModelScope.launch {
      val state = _uiState.value
      val payRes = repository.pushPaymentInfo(state.firebaseDbUrl, state.firebaseAuthToken, finalPayment)
      val relRes = repository.pushAppRelease(state.firebaseDbUrl, state.firebaseAuthToken, updatedRelease)
      val failure = payRes.exceptionOrNull() ?: relRes.exceptionOrNull()
      if (failure == null) {
        showNotice("Settings Saved Successfully — Payment & App Info updated ($cleanVersion).")
      } else {
        showNotice("Saved locally; remote push failed: ${failure.message}", isError = true)
      }
    }
  }


  fun updateAdminCredentials(newId: String, newPassword: String) {
    viewModelScope.launch {
      credentialStore
        .updateCredentials(newId, newPassword)
        .onSuccess { updatedId ->
          val state = _uiState.value
          repository.pushAdminSecurityMetadata(state.firebaseDbUrl, state.firebaseAuthToken, updatedId)
          showNotice("Settings Saved Successfully — Admin login updated for '$updatedId'.")
        }
        .onFailure { err -> showNotice(err.message ?: "Invalid credentials format.", isError = true) }
    }
  }

  private fun updateSettings(transform: (AdminGameSettings) -> AdminGameSettings) {
    val next = transform(_uiState.value.settings)
    persistSnapshot(settings = next)
  }

  private fun persistSnapshot(
    settings: AdminGameSettings = _uiState.value.settings,
    appRelease: AdminAppRelease = _uiState.value.appRelease,
    paymentInfo: AdminPaymentInfo = _uiState.value.paymentInfo,
    players: List<AdminPlayer> = _uiState.value.players,
    sessionBets: List<AdminSessionBet> = _uiState.value.sessionBets,
  ) {
    val snapshot =
      AdminSnapshot(
        settings = settings,
        appRelease = appRelease,
        paymentInfo = paymentInfo,
        players = players,
        roundBets = _uiState.value.roundBets,
        sessionBets = sessionBets,
        recentSpins = _uiState.value.recentSpins,
      )
    applySnapshot(snapshot)
    viewModelScope.launch { repository.saveLocalSnapshot(snapshot) }
  }

  private fun applySnapshot(snapshot: AdminSnapshot) {
    val now = System.currentTimeMillis()
    val counts = computeCounts(snapshot.players, now)
    val topBets = AdminDomainRules.computeTopBetNumbers(snapshot.roundBets, snapshot.settings.roundNumber)
    val excludedNums = AdminDomainRules.computeAutoExcludedNumbers(snapshot.roundBets, snapshot.settings.roundNumber)
    val activeHistories =
      AdminDomainRules.computeActiveSessionHistories(
        players = snapshot.players,
        sessionBets = snapshot.sessionBets,
        nowMs = now,
      )
    val analytics =
      AdminDomainRules.computeDashboardAnalytics(
        players = snapshot.players,
        roundBets = snapshot.roundBets,
        sessionBets = snapshot.sessionBets,
        recentSpins = snapshot.recentSpins,
        currentRoundNumber = snapshot.settings.roundNumber,
        nowMs = now,
      )
    _uiState.update { cur ->
      val validFilter =
        cur.selectedSessionPlayerId?.takeIf { id ->
          activeHistories.any { it.playerId == id }
        }
      cur.copy(
        settings = snapshot.settings,
        appRelease = snapshot.appRelease,
        paymentInfo = snapshot.paymentInfo,
        players = snapshot.players,
        roundBets = snapshot.roundBets,
        sessionBets = snapshot.sessionBets,
        activeSessionHistories = activeHistories,
        selectedSessionPlayerId = validFilter,
        recentSpins = snapshot.recentSpins,
        topBetNumbers = topBets,
        excludedBetNumbers = excludedNums,
        userStatusCounts = counts,
        analyticsSummary = analytics,
        evaluationEpochMs = now,
      )
    }
  }

  private fun computeCounts(players: List<AdminPlayer>, nowMs: Long): UserStatusCounts {
    val live = players.count { AdminDomainRules.isPlayerLive(it.lastActiveMs, nowMs) }
    return UserStatusCounts(totalIds = players.size, liveOnline = live, offline = (players.size - live).coerceAtLeast(0))
  }

  private fun showNotice(msg: String, isError: Boolean = false) {
    _uiState.update { it.copy(dashboardNotice = msg, isDashboardError = isError) }
  }
}
