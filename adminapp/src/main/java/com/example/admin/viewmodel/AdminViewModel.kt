package com.example.admin.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.admin.data.AdminAppRelease
import com.example.admin.data.AdminCredentialDefaults
import com.example.admin.data.AdminCredentialStore
import com.example.admin.data.AdminDomainRules
import com.example.admin.data.AdminGameSettings
import com.example.admin.data.AdminPlayer
import com.example.admin.data.AdminRealtimeRepository
import com.example.admin.data.AdminRoundBet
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
  val players: List<AdminPlayer> = emptyList(),
  val roundBets: List<AdminRoundBet> = emptyList(),
  val recentSpins: List<AdminSpinRecord> = emptyList(),
  val topBetNumbers: List<NumberBetSummary> = emptyList(),
  val userStatusCounts: UserStatusCounts = UserStatusCounts(),
  val playerFilter: PlayerStatusFilter = PlayerStatusFilter.ALL,
  val playerSearchQuery: String = "",
  val roundSecondsRemaining: Int = 30,
  val evaluationEpochMs: Long = System.currentTimeMillis(),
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
        val elapsedSec = ((now - current.settings.roundStartedAtMs).coerceAtLeast(0L) / 1000L).toInt()
        val remaining = (dur - (elapsedSec % dur)).coerceIn(1, dur)

        if (tick % 5 == 0) {
          val counts = computeCounts(current.players, now)
          _uiState.update {
            it.copy(
              roundSecondsRemaining = remaining,
              evaluationEpochMs = now,
              userStatusCounts = counts,
            )
          }
        } else {
          _uiState.update { it.copy(roundSecondsRemaining = remaining) }
        }

        if (tick % 4 == 0 && current.isUnlocked && current.firebaseDbUrl.isNotBlank()) {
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
            showNotice("Switched to Local Standalone Mode.")
          } else {
            syncFromRemote(silent = false)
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
        .onSuccess { showNotice("Locked next winning number to $num.") }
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
        .onSuccess { showNotice("Reset to 24/7 Auto Random Mode.") }
        .onFailure { showNotice("Saved locally; remote push failed: ${it.message}", isError = true) }
    }
  }

  fun createPlayer(rawUsername: String, rawPassword: String) {
    val cleanName = rawUsername.trim()
    val playerId = AdminDomainRules.derivePlayerId(cleanName)
    if (cleanName.length !in 2..32 || playerId.isEmpty()) {
      showNotice("Username must be 2–32 characters (letters/numbers).", isError = true)
      return
    }
    if (rawPassword.length !in 4..64) {
      showNotice("Player password must be 4–64 characters.", isError = true)
      return
    }
    if (_uiState.value.players.any { it.id == playerId }) {
      showNotice("Player '$cleanName' already exists.", isError = true)
      return
    }
    val now = System.currentTimeMillis()
    val salt = StandalonePasswordHasher.generateSaltHex()
    val hash = StandalonePasswordHasher.hashSha256Hex(rawPassword, salt)
    val newPlayer =
      AdminPlayer(
        id = playerId,
        username = cleanName,
        userId = playerId,
        name = cleanName,
        password = rawPassword,
        passwordHash = hash,
        passwordSalt = salt,
        balance = 0L,
        liveBalance = 0L,
        totalDeposited = 0L,
        totalAddedBalance = 0L,
        totalWithdrawn = 0L,
        lastActiveMs = 0L,
        createdAtMs = now,
        updatedAtMs = now,
      )
    val updatedPlayers = listOf(newPlayer) + _uiState.value.players
    persistSnapshot(players = updatedPlayers)
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushPlayer(state.firebaseDbUrl, state.firebaseAuthToken, newPlayer)
        .onSuccess { showNotice("Created ID '$cleanName' with ₹0 starting balance.") }
        .onFailure { showNotice("Created locally; remote push failed: ${it.message}", isError = true) }
    }
  }

  fun adjustBalance(playerId: String, rawAmount: String, isDeposit: Boolean) {
    val amount = rawAmount.trim().toLongOrNull() ?: 0L
    if (amount <= 0L) {
      showNotice("Enter a valid positive rupee amount.", isError = true)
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
    persistSnapshot(players = updatedPlayers)
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushPlayer(state.firebaseDbUrl, state.firebaseAuthToken, updated)
        .onSuccess {
          val action = if (isDeposit) "Credited" else "Withdrew"
          showNotice("$action ${AdminDomainRules.formatRupees(amount)} for ${updated.username}.")
        }
        .onFailure { showNotice("Updated locally; remote push failed: ${it.message}", isError = true) }
    }
  }

  fun settleToZero(playerId: String) {
    val existing = _uiState.value.players.firstOrNull { it.id == playerId } ?: return
    if (existing.liveBalance == 0L) {
      showNotice("${existing.username} is already at ₹0.")
      return
    }
    val now = System.currentTimeMillis()
    val updated =
      existing.copy(
        balance = 0L,
        liveBalance = 0L,
        totalWithdrawn = existing.totalWithdrawn + existing.liveBalance,
        updatedAtMs = now,
      )
    val updatedPlayers = _uiState.value.players.map { if (it.id == playerId) updated else it }
    persistSnapshot(players = updatedPlayers)
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushPlayer(state.firebaseDbUrl, state.firebaseAuthToken, updated)
        .onSuccess { showNotice("Settled ${updated.username} balance to ₹0.") }
        .onFailure { showNotice("Settled locally; remote push failed: ${it.message}", isError = true) }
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
        .onSuccess { showNotice("Game & Maintenance settings saved.") }
        .onFailure { showNotice("Saved locally; remote push failed: ${it.message}", isError = true) }
    }
  }

  fun saveAppRelease(apkUrl: String, version: String) {
    val cleanUrl = apkUrl.trim().take(512)
    if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
      showNotice("APK download URL must start with https:// or http://.", isError = true)
      return
    }
    val cleanVersion = version.trim().ifBlank { "v1.0" }.take(32)
    val updatedRelease = AdminAppRelease(latestApkUrl = cleanUrl, appVersion = cleanVersion)
    persistSnapshot(appRelease = updatedRelease)
    viewModelScope.launch {
      val state = _uiState.value
      repository
        .pushAppRelease(state.firebaseDbUrl, state.firebaseAuthToken, updatedRelease)
        .onSuccess { showNotice("Updated latest APK link ($cleanVersion).") }
        .onFailure { showNotice("Saved locally; remote push failed: ${it.message}", isError = true) }
    }
  }

  fun updateAdminCredentials(newId: String, newPassword: String) {
    viewModelScope.launch {
      credentialStore
        .updateCredentials(newId, newPassword)
        .onSuccess { updatedId -> showNotice("Admin login updated for '$updatedId'.") }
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
    players: List<AdminPlayer> = _uiState.value.players,
  ) {
    val snapshot =
      AdminSnapshot(
        settings = settings,
        appRelease = appRelease,
        players = players,
        roundBets = _uiState.value.roundBets,
        recentSpins = _uiState.value.recentSpins,
      )
    applySnapshot(snapshot)
    viewModelScope.launch { repository.saveLocalSnapshot(snapshot) }
  }

  private fun applySnapshot(snapshot: AdminSnapshot) {
    val now = System.currentTimeMillis()
    val counts = computeCounts(snapshot.players, now)
    val topBets = AdminDomainRules.computeTopBetNumbers(snapshot.roundBets, snapshot.settings.roundNumber)
    _uiState.update {
      it.copy(
        settings = snapshot.settings,
        appRelease = snapshot.appRelease,
        players = snapshot.players,
        roundBets = snapshot.roundBets,
        recentSpins = snapshot.recentSpins,
        topBetNumbers = topBets,
        userStatusCounts = counts,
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
