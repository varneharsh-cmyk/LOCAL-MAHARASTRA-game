package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.CasinoSoundEngine
import com.example.data.AdminAuthRepository
import com.example.data.CasinoFirestoreRepository
import com.example.data.LiveRoundSettings
import com.example.data.PlayerAuthRules
import com.example.data.PlayerSessionStore
import com.example.data.SpinRecord
import com.example.model.ApkReleaseHelper
import com.example.model.AppLanguage
import com.example.model.AppReleaseInfo
import com.example.model.BetValidationRejection
import com.example.model.LastRoundBetSnapshot
import com.example.model.OfficialWinningResult
import com.example.model.PendingRtdbWrite
import com.example.model.RangeGroup
import com.example.model.ReferralInviteHelper
import com.example.model.RouletteRules
import com.example.model.SelfHealingPolicy
import com.example.model.SessionBetRecord
import com.example.model.SessionBetStatus
import com.example.model.TileColor
import com.example.model.WalletTransactionRecord
import com.example.model.WalletTxType
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

class RouletteViewModel(
  private val repository: CasinoFirestoreRepository,
  private val currentUserId: String,
  private val adminAuthRepository: AdminAuthRepository? = null,
  private val playerSessionStore: PlayerSessionStore? = null,
  initialPlayerName: String = currentUserId,
  initialSessionId: String = "",
  initialLoginTimestampMs: Long = 0L,
  initialLiveBalance: Long? = null,
  initialWinningCoins: Long = 0L,
  initialTotalAdded: Long? = null,
  initialTotalWithdrawn: Long? = null,
  initialReferralCode: String = "",
  private val onSessionInvalidated: (String?) -> Unit = {},
) : ViewModel() {

  private val soundEngine = CasinoSoundEngine()
  private val random = SecureRandom()
  private val hasFirestoreAuth: Boolean
    get() = runCatching { Firebase.auth.currentUser != null }.getOrElse { false }

  private val _uiState =
    MutableStateFlow(
      RouletteUiState(
        currentUserId = currentUserId,
        activePlayerId = currentUserId.takeIf { it.isNotBlank() },
        activePlayerName = initialPlayerName.ifBlank { currentUserId },
        currentSessionId = initialSessionId,
        loginTimestampMs = initialLoginTimestampMs,
        rtdbSyncedLiveBalance = (initialLiveBalance ?: 0L).coerceAtLeast(0L),
        rtdbSyncedWinningCoins = initialWinningCoins.coerceAtLeast(0L),
        rtdbSyncedTotalAdded = (initialTotalAdded ?: 0L).coerceAtLeast(0L),
        rtdbSyncedTotalWithdrawn = (initialTotalWithdrawn ?: 0L).coerceAtLeast(0L),
        backendReferralCode = initialReferralCode.takeIf { it.isNotBlank() },
        isCloudSyncing = false,
      )
    )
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
  private var activeSpinPlayerName: String = initialPlayerName.ifBlank { currentUserId.ifBlank { "Player" } }
  private var activeSpinRoundNumber: Long = 1L
  private var activeSpinSessionId: String = ""

  private var roundAnchorEpochMs: Long = System.currentTimeMillis()
  private var lastAnchoredRoundNumber: Long = -1L
  private var lastExpiredRoundHandled: Long = -1L
  private var spinStartedAtMs: Long = 0L
  private var rtdbPreselectedWinner: Pair<Long, Int>? = null
  private var lastBetTapMonotonicMs: Long = 0L
  private var betSyncJob: Job? = null
  private var sessionBetSyncJob: Job? = null
  private var liveBetSyncJob: Job? = null
  private var reconnectJob: Job? = null
  private val currentRoundPlacedAtTimes = mutableMapOf<String, Long>()
  private val activeLiveBetKeysByRound = mutableMapOf<Long, MutableSet<String>>()
  private val globalPendingExposures = ConcurrentHashMap<Int, Long>()
  private val pendingRtdbQueue = mutableListOf<PendingRtdbWrite>()
  private val queueMutex = Mutex()
  private val walletTxMutex = Mutex()
  private val settledRtdbRoundNumbers: MutableSet<Long> = Collections.synchronizedSet(mutableSetOf())
  private val busyFlagStartedAtMs = mutableMapOf<String, Long>()

  @Volatile private var latestGlobalLiveResults: List<SpinRecord> = emptyList()
  @Volatile private var serverTimeOffsetMs: Long = 0L
  @Volatile private var lastCountdownHeartbeatMs: Long = System.currentTimeMillis()
  @Volatile private var lastRtdbSyncSuccessMs: Long = System.currentTimeMillis()
  @Volatile private var reconnectAttempt: Int = 0

  private val selfHealingExceptionHandler =
    CoroutineExceptionHandler { _, throwable ->
      if (throwable is CancellationException) return@CoroutineExceptionHandler
      Log.w(TAG, "Self-healing caught background error; recovering cleanly", throwable)
      spinStartedAtMs = 0L
      _uiState.update { cur ->
        cur.copy(
          isSpinning = false,
          isCloudSyncing = false,
          isGameSettingsBusy = false,
          isMonitorBusy = false,
          isApkSettingsBusy = false,
          isInviteRefreshing = false,
        )
      }
    }

  private fun safeLaunch(
    context: CoroutineContext = EmptyCoroutineContext,
    block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit,
  ): Job = viewModelScope.launch(context + selfHealingExceptionHandler, block = block)

  private fun getServerNowMs(): Long = System.currentTimeMillis() + serverTimeOffsetMs

  init {
    if (hasFirestoreAuth) {
      safeLaunch {
        repository.ensureUserProfileExists(currentUserId).onFailure { error ->
          Log.w(TAG, "Profile initialization failed", error)
          showToast(error.localizedMessage ?: "Failed to sync cloud wallet")
        }
        repository.ensureAppReleaseSettingsExists(currentUserId).onFailure { error ->
          Log.w(TAG, "App release initialization failed", error)
        }
      }
      observeUserAndLedgerStreams()
    }
    observeLocalPlayerPrefs()

    observeAdminSessionStream()
    observeAppReleaseStreams()
    refreshInviteDetails(silent = true)
    startRoundCountdownTicker()
    startSpinAndTimerWatchdogLoop()
    startSelfHealingHealthCheckLoop()
    startLiveStatusEvaluatorLoop()
    startActivePlayerHeartbeatLoop()
    startGlobalGameStateSseListener()
    startUserWalletSseListener()
    startResultsSseListener()
    startRtdbControlSyncLoop()
  }

  private fun observeLocalPlayerPrefs() {
    val store = playerSessionStore ?: return
    safeLaunch {
      store.preferencesFlow.collect { prefs ->
        val lang = AppLanguage.fromCode(prefs.languageCode)
        soundEngine.isMuted = prefs.muted
        _uiState.update { state ->
          state.copy(language = lang, isMuted = prefs.muted)
        }
      }
    }
  }

  private fun startRtdbControlSyncLoop() {
    safeLaunch {
      while (isActive) {
        runCatching { syncRtdbControlsAndPlayerSecurity() }
          .onFailure { Log.w(TAG, "RTDB control sync recovered", it) }
        delay(3_000L)
      }
    }
  }

  private fun startGlobalGameStateSseListener() {
    safeLaunch(Dispatchers.IO) {
      var backoffMs = 2_000L
      while (isActive) {
        var conn: HttpURLConnection? = null
        try {
          if (_uiState.value.isOffline) {
            delay(2_000L)
            continue
          }
          val sseUrl = "${ReferralInviteHelper.RTDB_BASE_URL}/global_game_state.json"
          conn =
            (URL(sseUrl).openConnection() as HttpURLConnection).apply {
              requestMethod = "GET"
              setRequestProperty("Accept", "text/event-stream")
              setRequestProperty("Cache-Control", "no-cache")
              connectTimeout = 10_000
              readTimeout = 45_000
            }
          val code = conn.responseCode
          if (code !in 200..299) {
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
            continue
          }
          backoffMs = 2_000L
          BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
            var eventType = ""
            val dataLines = StringBuilder()
            while (isActive) {
              val line = reader.readLine() ?: break
              when {
                line.startsWith("event:") -> eventType = line.removePrefix("event:").trim()
                line.startsWith("data:") -> {
                  val piece = line.removePrefix("data:").trim()
                  if (piece != "null") {
                    if (dataLines.isNotEmpty()) dataLines.append('\n')
                    dataLines.append(piece)
                  }
                }
                line.isBlank() -> {
                  val payloadStr = dataLines.toString().trim()
                  dataLines.setLength(0)
                  if (payloadStr.isNotEmpty() && (eventType == "put" || eventType == "patch")) {
                    val envelope = runCatching { JSONObject(payloadStr) }.getOrNull()
                    val path = envelope?.optString("path", "") ?: ""
                    val rawData = envelope?.opt("data")
                    if (eventType == "put" && path == "/" && rawData is JSONObject) {
                      applyGlobalGameStateJson(rawData)
                    } else {
                      refreshGlobalGameStateOnce()
                    }
                  }
                  eventType = ""
                }
              }
            }
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (err: Exception) {
          Log.w(TAG, "Global SSE listener reconnecting", err)
          delay(backoffMs)
          backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
        } finally {
          runCatching { conn?.disconnect() }
        }
      }
    }
  }

  private fun startUserWalletSseListener() {
    safeLaunch(Dispatchers.IO) {
      var backoffMs = 2_000L
      while (isActive) {
        val activePid = _uiState.value.effectivePlayerId.trim()
        if (activePid.isBlank() || _uiState.value.isOffline) {
          delay(1_500L)
          continue
        }
        val safePid = sanitizeRtdbKey(activePid)
        var conn: HttpURLConnection? = null
        try {
          val sseUrl = "${ReferralInviteHelper.RTDB_BASE_URL}/users/$safePid.json"
          conn =
            (URL(sseUrl).openConnection() as HttpURLConnection).apply {
              requestMethod = "GET"
              setRequestProperty("Accept", "text/event-stream")
              setRequestProperty("Cache-Control", "no-cache")
              connectTimeout = 10_000
              readTimeout = 45_000
            }
          val code = conn.responseCode
          if (code !in 200..299) {
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
            continue
          }
          backoffMs = 2_000L
          BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
            var eventType = ""
            val dataLines = StringBuilder()
            while (isActive) {
              val currentPidNow = _uiState.value.effectivePlayerId.trim()
              if (currentPidNow.isBlank() || sanitizeRtdbKey(currentPidNow) != safePid) break
              val line = reader.readLine() ?: break
              when {
                line.startsWith("event:") -> eventType = line.removePrefix("event:").trim()
                line.startsWith("data:") -> {
                  val piece = line.removePrefix("data:").trim()
                  if (piece != "null") {
                    if (dataLines.isNotEmpty()) dataLines.append('\n')
                    dataLines.append(piece)
                  }
                }
                line.isBlank() -> {
                  val payloadStr = dataLines.toString().trim()
                  dataLines.setLength(0)
                  if (payloadStr.isNotEmpty() && (eventType == "put" || eventType == "patch")) {
                    val envelope = runCatching { JSONObject(payloadStr) }.getOrNull()
                    val path = envelope?.optString("path", "") ?: ""
                    val rawData = envelope?.opt("data")
                    if (!walletTxMutex.isLocked && !_uiState.value.isSpinning) {
                      when {
                        eventType == "put" && path == "/" && (rawData == null || rawData == JSONObject.NULL) -> {
                          applySyncedBalancesToState(
                            activePid,
                            RtdbPlayerBalances(
                              liveBalance = 0L,
                              totalWinningCoins = 0L,
                              totalAddedBalance = 0L,
                              totalWithdrawn = 0L,
                              updatedAtMs = System.currentTimeMillis(),
                            ),
                          )
                          clearLocalBalanceCacheAsync()
                        }
                        (eventType == "put" || eventType == "patch") && path == "/" && rawData is JSONObject -> {
                          applyUserNodeJsonToState(activePid, rawData)
                        }
                        path in listOf("/coins", "/liveBalance", "/wallet_coins", "/balance", "/livePoints") -> {
                          val nextCoins =
                            when (rawData) {
                              is Number -> rawData.toLong().coerceAtLeast(0L)
                              is String -> rawData.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                              else -> 0L
                            }
                          applyLiveBalanceToState(activePid, nextCoins)
                          if (nextCoins <= 0L) clearLocalBalanceCacheAsync()
                        }
                        path in listOf("/winningCoins", "/totalWinningCoins", "/winning_coins") -> {
                          val nextWin =
                            when (rawData) {
                              is Number -> rawData.toLong().coerceAtLeast(0L)
                              is String -> rawData.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                              else -> 0L
                            }
                          applyWinningCoinsToState(activePid, nextWin)
                          if (nextWin <= 0L) clearLocalBalanceCacheAsync()
                        }
                        else -> {
                          val refreshed = fetchRtdbPlayerBalances(activePid)
                          if (refreshed != null && !walletTxMutex.isLocked && !_uiState.value.isSpinning) {
                            applySyncedBalancesToState(activePid, refreshed)
                          }
                        }
                      }
                    }
                  }
                  eventType = ""
                }
              }
            }
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (err: Exception) {
          Log.w(TAG, "User wallet SSE listener reconnecting", err)
          delay(backoffMs)
          backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
        } finally {
          runCatching { conn?.disconnect() }
        }
      }
    }
  }

  private fun startResultsSseListener() {
    safeLaunch(Dispatchers.IO) {
      var backoffMs = 2_000L
      while (isActive) {
        if (_uiState.value.effectivePlayerId.isBlank() || _uiState.value.isOffline) {
          delay(2_000L)
          continue
        }
        var conn: HttpURLConnection? = null
        try {
          val sseUrl = "${ReferralInviteHelper.RTDB_BASE_URL}/results.json"
          conn =
            (URL(sseUrl).openConnection() as HttpURLConnection).apply {
              requestMethod = "GET"
              setRequestProperty("Accept", "text/event-stream")
              setRequestProperty("Cache-Control", "no-cache")
              connectTimeout = 10_000
              readTimeout = 45_000
            }
          val code = conn.responseCode
          if (code !in 200..299) {
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
            continue
          }
          backoffMs = 2_000L
          BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
            var eventType = ""
            val dataLines = StringBuilder()
            while (isActive) {
              val line = reader.readLine() ?: break
              when {
                line.startsWith("event:") -> eventType = line.removePrefix("event:").trim()
                line.startsWith("data:") -> {
                  val piece = line.removePrefix("data:").trim()
                  if (piece != "null") {
                    if (dataLines.isNotEmpty()) dataLines.append('\n')
                    dataLines.append(piece)
                  }
                }
                line.isBlank() -> {
                  val payloadStr = dataLines.toString().trim()
                  dataLines.setLength(0)
                  if (payloadStr.isNotEmpty() && (eventType == "put" || eventType == "patch")) {
                    val envelope = runCatching { JSONObject(payloadStr) }.getOrNull()
                    val path = envelope?.optString("path", "") ?: ""
                    val rawData = envelope?.opt("data")
                    if (path == "/" && rawData is JSONObject) {
                      reconcileDeclaredResultsJson(rawData)
                    } else if (rawData is JSONObject && rawData.has("winningNumber")) {
                      val wNum = rawData.optInt("winningNumber", -1)
                      val rNum =
                        rawData.optLong("roundId", rawData.optLong("roundNumber", 0L))
                          .takeIf { it > 0L }
                          ?: path.removePrefix("/round_").toLongOrNull()
                          ?: 0L
                      if (rNum > 0L && wNum in 0..36 && !settledRtdbRoundNumbers.contains(rNum)) {
                        val uiNow = _uiState.value
                        if (!uiNow.isSpinning || activeSpinRoundNumber != rNum) {
                          settleUserRoundBetsOnceRtdb(rNum, wNum, emptyList())
                        }
                      }
                    }
                  }
                  eventType = ""
                }
              }
            }
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (err: Exception) {
          Log.w(TAG, "Results SSE listener reconnecting", err)
          delay(backoffMs)
          backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
        } finally {
          runCatching { conn?.disconnect() }
        }
      }
    }
  }

  fun onConnectivityChanged(isOnline: Boolean) {
    val prevOffline = _uiState.value.isOffline
    if (prevOffline == !isOnline) return
    _uiState.update { it.copy(isOffline = !isOnline) }
    if (isOnline) {
      reconnectAttempt = 0
      reconnectJob?.cancel()
      reconnectJob = null
      safeLaunch(Dispatchers.IO) {
        syncServerTimestampProbe()
        flushPendingRtdbQueue()
      }
      if (prevOffline) {
        refreshLiveSyncNow(showRestoredToast = true)
      }
    } else {
      scheduleRtdbReconnectBackoff()
    }
  }

  fun refreshLiveSyncNow(showRestoredToast: Boolean = false) {
    safeLaunch {
      syncServerTimestampProbe()
      flushPendingRtdbQueue()
      syncRtdbControlsAndPlayerSecurity()
      refreshInviteDetails(silent = true)
      if (showRestoredToast) {
        showToast(_uiState.value.strings.connectionRestoredToast)
      }
    }
  }

  private suspend fun syncServerTimestampProbe() {
    if (_uiState.value.isOffline) return
    withContext(Dispatchers.IO) {
      runCatching {
        val safeId = sanitizeRtdbKey(_uiState.value.effectivePlayerId.ifBlank { "anon" })
        val url = "${ReferralInviteHelper.RTDB_BASE_URL}/healthProbes/$safeId.json"
        httpWriteJsonStrict("PUT", url, """{"ts":{".sv":"timestamp"}}""")
        val raw = httpGetJson(url)
        if (raw.trim().startsWith("{")) {
          val srv = JSONObject(raw).optLong("ts", 0L)
          if (srv > 0L) {
            serverTimeOffsetMs = srv - System.currentTimeMillis()
          }
        }
      }
    }
  }

  private suspend fun httpWriteJsonQueued(
    method: String,
    urlString: String,
    jsonBody: String? = null,
  ) {
    if (_uiState.value.isOffline) {
      enqueuePendingRtdbWrite(method, urlString, jsonBody)
      scheduleRtdbReconnectBackoff()
      return
    }
    try {
      httpWriteJsonStrict(method, urlString, jsonBody)
      lastRtdbSyncSuccessMs = System.currentTimeMillis()
    } catch (err: IOException) {
      Log.w(TAG, "Queued RTDB write after transient failure ($method $urlString)", err)
      enqueuePendingRtdbWrite(method, urlString, jsonBody)
      scheduleRtdbReconnectBackoff()
    } catch (err: Exception) {
      Log.w(TAG, "Non-retriable RTDB write notice ($method $urlString)", err)
    }
  }

  private suspend fun enqueuePendingRtdbWrite(
    method: String,
    urlString: String,
    jsonBody: String?,
  ) {
    queueMutex.withLock {
      val now = System.currentTimeMillis()
      val write =
        PendingRtdbWrite(
          id = "${now}_${random.nextInt(10000)}",
          method = method,
          urlString = urlString,
          jsonBody = jsonBody,
          enqueuedAtMs = now,
        )
      SelfHealingPolicy.enqueueWriteDeduplicated(pendingRtdbQueue, write)
    }
  }

  private suspend fun flushPendingRtdbQueue() {
    if (_uiState.value.isOffline) return
    val snapshotList =
      queueMutex.withLock {
        if (pendingRtdbQueue.isEmpty()) return
        val copy = pendingRtdbQueue.toList()
        pendingRtdbQueue.clear()
        copy
      }
    val remaining = mutableListOf<PendingRtdbWrite>()
    var stop = false
    for (item in snapshotList) {
      if (stop) {
        remaining.add(item)
        continue
      }
      try {
        httpWriteJsonStrict(item.method, item.urlString, item.jsonBody)
        lastRtdbSyncSuccessMs = System.currentTimeMillis()
      } catch (_: IOException) {
        remaining.add(item)
        stop = true
      } catch (_: Exception) {
        // Non-IO error (e.g. rules mismatch) — drop so queue doesn't stall subsequent items
      }
    }
    if (remaining.isNotEmpty()) {
      queueMutex.withLock {
        val merged = (remaining + pendingRtdbQueue).takeLast(SelfHealingPolicy.MAX_QUEUE_SIZE)
        pendingRtdbQueue.clear()
        pendingRtdbQueue.addAll(merged)
      }
      scheduleRtdbReconnectBackoff()
    } else {
      reconnectAttempt = 0
    }
  }

  private fun scheduleRtdbReconnectBackoff() {
    if (reconnectJob?.isActive == true) return
    val delayMs = SelfHealingPolicy.computeBackoffDelayMs(reconnectAttempt)
    reconnectAttempt = (reconnectAttempt + 1).coerceAtMost(8)
    reconnectJob =
      safeLaunch(Dispatchers.IO) {
        delay(delayMs)
        reconnectJob = null
        if (_uiState.value.isOffline) {
          scheduleRtdbReconnectBackoff()
          return@safeLaunch
        }
        syncServerTimestampProbe()
        flushPendingRtdbQueue()
        val hasMore = queueMutex.withLock { pendingRtdbQueue.isNotEmpty() }
        if (hasMore && !_uiState.value.isOffline) {
          scheduleRtdbReconnectBackoff()
        }
      }
  }

  private suspend fun syncRtdbControlsAndPlayerSecurity() {
    val announcement = fetchRtdbAnnouncement()
    val globalObj = fetchRtdbGlobalGameStateJson()
    if (globalObj != null) {
      applyGlobalGameStateJson(globalObj)
    }
    val rtdbControl = fetchRtdbGameAndSettingsControl(preloadedGlobal = globalObj)
    val rtdbHistory = fetchRtdbResultsHistory()
    val rtdbSpins = fetchRtdbRecentSpins()
    val rtdbLatestDeclared = fetchRtdbLatestColorResult()

    if (rtdbLatestDeclared != null) {
      _uiState.update { it.copy(latestDeclaredResult = rtdbLatestDeclared) }
    }

    if (rtdbControl != null) {
      lastRtdbSyncSuccessMs = System.currentTimeMillis()
      val preWinner = rtdbControl.winningNumber
      val preWinnerRound = rtdbControl.winningRoundNumber
      if (preWinner != null && preWinner in 0..36 && preWinnerRound > 0L) {
        rtdbPreselectedWinner = preWinnerRound to preWinner
      }
      val effectiveRoundForBets =
        maxOf(_uiState.value.liveRoundSettings?.roundNumber ?: 1L, rtdbControl.roundNumber)
      fetchAndCacheGlobalExposures(effectiveRoundForBets)

      val globalLiveList = latestGlobalLiveResults
      _uiState.update { current ->
        val existing = current.liveRoundSettings ?: LiveRoundSettings()
        val effectiveRound = maxOf(existing.roundNumber, rtdbControl.roundNumber)
        val effectiveLocked =
          if (globalObj != null) rtdbControl.lockedNumbers
          else current.lockedNumbers
        val effectiveForced =
          rtdbControl.forcedWinningNumber ?: effectiveLocked.firstOrNull()
        val mergedMode =
          if (effectiveForced != null || effectiveLocked.isNotEmpty()) "LOCKED"
          else rtdbControl.mode
        val updatedSettings =
          existing.copy(
            mode = mergedMode,
            forcedWinningNumber = effectiveForced,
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
          when {
            globalLiveList.isNotEmpty() ->
              globalLiveList.map { it.winningNumber }.take(RouletteRules.MAX_HISTORY_SIZE)
            rtdbHistory.isNotEmpty() ->
              rtdbHistory.take(RouletteRules.MAX_HISTORY_SIZE)
            else -> current.history
          }
        val mergedRecentSpins =
          mergeGlobalAndRichSpins(
            globalLiveList = globalLiveList,
            richSpins = rtdbSpins.orEmpty(),
            fallbackSpins = current.recentSpins,
          )
        val liveOutcomeNum =
          globalLiveList.firstOrNull()?.winningNumber
            ?: rtdbControl.winningNumber
            ?: nextHistory.firstOrNull()
        current.copy(
          announcementText = announcement,
          liveRoundSettings = updatedSettings,
          lockedNumbers = effectiveLocked,
          globalLiveResult = liveOutcomeNum,
          history = nextHistory,
          recentSpins = mergedRecentSpins,
        )
      }
    } else {
      val globalLiveList = latestGlobalLiveResults
      _uiState.update { current ->
        val nextHistory =
          when {
            globalLiveList.isNotEmpty() ->
              globalLiveList.map { it.winningNumber }.take(RouletteRules.MAX_HISTORY_SIZE)
            rtdbHistory.isNotEmpty() -> rtdbHistory.take(RouletteRules.MAX_HISTORY_SIZE)
            else -> current.history
          }
        val mergedSpins =
          mergeGlobalAndRichSpins(
            globalLiveList = globalLiveList,
            richSpins = rtdbSpins.orEmpty(),
            fallbackSpins = current.recentSpins,
          )
        current.copy(
          announcementText = announcement,
          history = nextHistory,
          recentSpins = mergedSpins,
          globalLiveResult = globalLiveList.firstOrNull()?.winningNumber ?: nextHistory.firstOrNull() ?: current.globalLiveResult,
        )
      }
    }

    val snapshot = _uiState.value
    val activePid = snapshot.effectivePlayerId
    if (activePid.isNotBlank()) {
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

      val syncedBalances = fetchRtdbPlayerBalances(activePid)
      if (syncedBalances != null && !_uiState.value.isSpinning && !walletTxMutex.isLocked) {
        applySyncedBalancesToState(activePid, syncedBalances)
      }
      val resultsRaw =
        withContext(Dispatchers.IO) {
          runCatching {
            val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/results.json")
            if (raw.trim().startsWith("{")) JSONObject(raw) else null
          }.getOrNull()
        }
      if (resultsRaw != null) {
        reconcileDeclaredResultsJson(resultsRaw)
      }
      val txs = fetchRtdbWalletTransactions(activePid)
      if (txs != null) {
        _uiState.update { it.copy(myTransactions = txs) }
      }
    }
  }

  private fun forceLogoutDueToAdmin(blocked: Boolean) {
    val state = _uiState.value
    val prevPid = state.effectivePlayerId
    val prevSid = state.currentSessionId
    val prevBets = state.sessionBets
    currentRoundPlacedAtTimes.clear()
    settledRtdbRoundNumbers.clear()
    val msg =
      if (blocked) state.strings.blockedAccountLogoutMsg
      else state.strings.forceLogoutMsg
    _uiState.update {
      it.copy(
        activePlayerId = null,
        activePlayerName = "",
        rtdbSyncedLiveBalance = null,
        rtdbSyncedWinningCoins = null,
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
    viewModelScope.launch {
      if (prevSid.isNotBlank()) {
        archiveAndClearRtdbSession(prevPid, prevSid, prevBets)
      }
      playerSessionStore?.clearSession(msg)
      onSessionInvalidated(msg)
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
        val playerId = snapshot.effectivePlayerId
        if (playerId.isNotBlank()) {
          if (hasFirestoreAuth) {
            repository.touchPlayerHeartbeat(currentUserId, playerId)
          }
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

    if (hasFirestoreAuth) {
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

    // Global Live Results & Locked Numbers are fetched strictly from RTDB /global_game_state
    // rather than per-user Firestore spin collections.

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
    safeLaunch {
      while (isActive) {
        runCatching {
          lastCountdownHeartbeatMs = System.currentTimeMillis()
          val state = _uiState.value
          val settings = state.liveRoundSettings
          val durationSec =
            (settings?.roundDurationSeconds ?: RouletteRules.DEFAULT_ROUND_DURATION_SECONDS)
              .coerceIn(10, 300)

          if (state.isMaintenanceActive) {
            return@runCatching
          }

          // Watchdog check inside ticker too: ensure spin recovers <= 5s post-spin end
          if (SelfHealingPolicy.isSpinWatchdogTriggered(state.isSpinning, spinStartedAtMs, System.currentTimeMillis())) {
            val resolvedWinner =
              state.pendingWinningNumber?.takeIf { it in 0..36 }
                ?: RouletteRules.pickAutoWinningNumber(
                  pendingNumberExposures = emptyMap(),
                  forcedWinningNumber = null,
                  randomIndex = { bound -> random.nextInt(bound) },
                )
            completeSpin(resolvedWinner)
            return@runCatching
          }

          if (state.resultHoldSecondsRemaining > 0 && !state.isSpinning) {
            val nextHold = (state.resultHoldSecondsRemaining - 1).coerceAtLeast(0)
            if (nextHold == 0) {
              roundAnchorEpochMs = getServerNowMs()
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
              ((getServerNowMs() - roundAnchorEpochMs) / 1000L).coerceAtLeast(0L)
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
        }.onFailure { err ->
          Log.w(TAG, "Countdown tick recovered cleanly", err)
        }

        delay(1000L)
      }
    }
  }

  private fun startSpinAndTimerWatchdogLoop() {
    safeLaunch {
      while (isActive) {
        delay(1_000L)
        runCatching {
          val now = System.currentTimeMillis()
          val state = _uiState.value
          if (SelfHealingPolicy.isSpinWatchdogTriggered(state.isSpinning, spinStartedAtMs, now)) {
            Log.w(TAG, "Watchdog: spin exceeded 5s post-spin limit; forcing server sync & result declaration.")
            syncServerTimestampProbe()
            val winner =
              state.pendingWinningNumber?.takeIf { it in 0..36 }
                ?: rtdbPreselectedWinner?.takeIf { it.first == state.currentRoundNumber }?.second
                ?: RouletteRules.pickAutoWinningNumber(
                  pendingNumberExposures = emptyMap(),
                  forcedWinningNumber = null,
                  randomIndex = { bound -> random.nextInt(bound) },
                )
            completeSpin(winner)
          } else if (
            SelfHealingPolicy.isCountdownStalled(
              lastHeartbeatMs = lastCountdownHeartbeatMs,
              nowMs = now,
              isSpinning = state.isSpinning,
              isMaintenanceActive = state.isMaintenanceActive,
            )
          ) {
            Log.w(TAG, "Watchdog: countdown heartbeat stalled; syncing server timestamp & resetting timer.")
            lastCountdownHeartbeatMs = now
            syncServerTimestampProbe()
            val settings = state.liveRoundSettings
            val durationSec =
              (settings?.roundDurationSeconds ?: RouletteRules.DEFAULT_ROUND_DURATION_SECONDS).coerceIn(10, 300)
            val elapsedSec = ((getServerNowMs() - roundAnchorEpochMs) / 1000L).coerceAtLeast(0L)
            val remaining = (durationSec - elapsedSec.toInt()).coerceIn(0, durationSec)
            _uiState.update { it.copy(roundSecondsRemaining = remaining) }
          }
        }.onFailure { err ->
          Log.w(TAG, "Watchdog cycle recovered", err)
        }
      }
    }
  }

  private fun startSelfHealingHealthCheckLoop() {
    safeLaunch {
      while (isActive) {
        delay(SelfHealingPolicy.HEALTH_CHECK_INTERVAL_MS)
        runCatching {
          val now = System.currentTimeMillis()
          val cur = _uiState.value

          // Track & auto-release stuck busy UI flags > 15s so buttons stay responsive
          fun checkBusyFlag(key: String, isBusy: Boolean): Boolean {
            if (!isBusy) {
              busyFlagStartedAtMs.remove(key)
              return false
            }
            val start = busyFlagStartedAtMs.getOrPut(key) { now }
            return (now - start) >= 15_000L
          }
          val clearGameBusy = checkBusyFlag("gameSettings", cur.isGameSettingsBusy)
          val clearMonitorBusy = checkBusyFlag("monitor", cur.isMonitorBusy)
          val clearApkBusy = checkBusyFlag("apkSettings", cur.isApkSettingsBusy)
          val clearInviteBusy = checkBusyFlag("invite", cur.isInviteRefreshing)
          if (clearGameBusy || clearMonitorBusy || clearApkBusy || clearInviteBusy) {
            _uiState.update {
              it.copy(
                isGameSettingsBusy = if (clearGameBusy) false else it.isGameSettingsBusy,
                isMonitorBusy = if (clearMonitorBusy) false else it.isMonitorBusy,
                isApkSettingsBusy = if (clearApkBusy) false else it.isApkSettingsBusy,
                isInviteRefreshing = if (clearInviteBusy) false else it.isInviteRefreshing,
              )
            }
          }

          if (!cur.isSpinning && spinStartedAtMs > 0L) {
            spinStartedAtMs = 0L
          }

          // Re-sync wallet, security & pending offline queue if online
          if (!cur.isOffline) {
            withContext(Dispatchers.IO) { flushPendingRtdbQueue() }
            if ((now - lastRtdbSyncSuccessMs) >= 15_000L) {
              syncServerTimestampProbe()
              syncRtdbControlsAndPlayerSecurity()
            }
          }
        }.onFailure { err ->
          Log.w(TAG, "10s Health Check recovered cleanly", err)
        }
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
    val roundNumSnapshot = state.currentRoundNumber
    val pidSnapshot = state.effectivePlayerId
    val pnameSnapshot = state.effectivePlayerName
    val meta = metaForBetTarget(target)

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
      val activePid = current.effectivePlayerId
      val activePname = current.effectivePlayerName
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
      val optimisticBal = (current.cloudWalletBalance - stake).coerceAtLeast(0L)
      val updatedPlayers =
        if (current.activePlayerId != null) {
          current.lmPlayers.map { p ->
            if (p.id == current.activePlayerId) p.copy(balance = optimisticBal) else p
          }
        } else {
          current.lmPlayers
        }
      val betTxRecord =
        WalletTransactionRecord(
          txId = "bet_local_${nowMs}_${random.nextInt(900) + 100}",
          type = WalletTxType.BET,
          amount = stake,
          balanceAfter = optimisticBal,
          note = "Round #$roundNum • ${meta.selectedLabel}",
          timestampMs = nowMs,
        )
      current.copy(
        currentSessionId = activeSessId,
        loginTimestampMs = if (current.loginTimestampMs > 0L) current.loginTimestampMs else nowMs,
        rtdbSyncedLiveBalance = if (current.rtdbSyncedLiveBalance != null || activePid.isNotBlank()) optimisticBal else null,
        profileWalletBalance = if (current.activePlayerId == null) optimisticBal else current.profileWalletBalance,
        lmPlayers = updatedPlayers,
        numberBets = updatedNumbers,
        evenBet = updatedEven,
        oddBet = updatedOdd,
        redBet = updatedRed,
        blackBet = updatedBlack,
        rangeBets = updatedRanges,
        betStack = current.betStack + BetEntry(target, stake),
        sessionBets = pendingForRound + pastRoundBets,
        myTransactions = (listOf(betTxRecord) + current.myTransactions).take(50),
        confirmedRoundNumber = 0L,
        hapticChipToken = System.nanoTime(),
        toastMessage = null,
      )
    }

    if (target is BetTarget.SingleNumber) {
      syncCurrentNumberBetsToCloud()
    }
    syncActiveSessionBetsToRtdb()
    syncLiveBetsToRtdb()

    if (pidSnapshot.isNotBlank()) {
      safeLaunch(Dispatchers.IO) {
        walletTxMutex.withLock {
          val txRes =
            transactDeductUserBalanceRtdb(
              playerId = pidSnapshot,
              playerName = pnameSnapshot,
              stakeAmount = stake,
              note = "Round #$roundNumSnapshot Bet (${meta.selectedLabel})",
            )
          if (!txRes.ok) {
            val confirmedBal = txRes.currentBalance.coerceAtLeast(0L)
            _uiState.update { cur ->
              val rbNumbers = cur.numberBets.toMutableMap()
              val rbRanges = cur.rangeBets.toMutableMap()
              var rbEven = cur.evenBet
              var rbOdd = cur.oddBet
              var rbRed = cur.redBet
              var rbBlack = cur.blackBet
              if (cur.currentRoundNumber == roundNumSnapshot) {
                when (target) {
                  is BetTarget.SingleNumber -> {
                    val rem = (rbNumbers[target.number] ?: 0L) - stake
                    if (rem > 0L) rbNumbers[target.number] = rem else rbNumbers.remove(target.number)
                  }
                  BetTarget.Even -> rbEven = (rbEven - stake).coerceAtLeast(0L)
                  BetTarget.Odd -> rbOdd = (rbOdd - stake).coerceAtLeast(0L)
                  BetTarget.Red -> rbRed = (rbRed - stake).coerceAtLeast(0L)
                  BetTarget.Black -> rbBlack = (rbBlack - stake).coerceAtLeast(0L)
                  is BetTarget.Range -> {
                    val rem = (rbRanges[target.group] ?: 0L) - stake
                    if (rem > 0L) rbRanges[target.group] = rem else rbRanges.remove(target.group)
                  }
                }
              }
              val stackIdx = cur.betStack.indexOfLast { it.target == target && it.amount == stake }
              val nextStack =
                if (stackIdx >= 0) cur.betStack.toMutableList().also { it.removeAt(stackIdx) }
                else cur.betStack
              val rbPending =
                RouletteRules.buildPendingSessionBetsForRound(
                  sessionId = cur.currentSessionId,
                  playerId = cur.effectivePlayerId,
                  playerName = cur.effectivePlayerName,
                  roundNumber = cur.currentRoundNumber,
                  numberBets = rbNumbers,
                  evenBet = rbEven,
                  oddBet = rbOdd,
                  redBet = rbRed,
                  blackBet = rbBlack,
                  rangeBets = rbRanges,
                  placedAtTimesMs = currentRoundPlacedAtTimes,
                  nowEpochMs = System.currentTimeMillis(),
                )
              val pastRoundBets =
                cur.sessionBets.filterNot {
                  it.roundNumber == cur.currentRoundNumber && it.status == SessionBetStatus.PENDING
                }
              val rbPlayers =
                if (cur.activePlayerId != null) {
                  cur.lmPlayers.map { p ->
                    if (p.id == cur.activePlayerId) p.copy(balance = confirmedBal) else p
                  }
                } else {
                  cur.lmPlayers
                }
              val formatted = RouletteRules.formatRupees(confirmedBal).removePrefix("₹")
              cur.copy(
                rtdbSyncedLiveBalance = confirmedBal,
                lmPlayers = rbPlayers,
                numberBets = rbNumbers,
                evenBet = rbEven,
                oddBet = rbOdd,
                redBet = rbRed,
                blackBet = rbBlack,
                rangeBets = rbRanges,
                betStack = nextStack,
                sessionBets = rbPending + pastRoundBets,
                toastMessage = String.format(Locale.US, cur.strings.insufficientBalanceTemplate, formatted),
                toastId = System.nanoTime(),
              )
            }
            if (target is BetTarget.SingleNumber) {
              syncCurrentNumberBetsToCloud()
            }
            syncActiveSessionBetsToRtdb()
            syncLiveBetsToRtdb()
          } else {
            val confirmedBal = txRes.newBalance
            val placedTs = currentRoundPlacedAtTimes["r${roundNumSnapshot}_${meta.suffix}"] ?: nowMs
            upsertBetNodeInRtdb(
              playerId = pidSnapshot,
              playerName = pnameSnapshot,
              roundNumber = roundNumSnapshot,
              meta = meta,
              addAmount = stake,
              placedAtMs = placedTs,
            )
            applyLiveBalanceToState(pidSnapshot, confirmedBal)
          }
        }
      }
    }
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
    val roundNumSnapshot = state.currentRoundNumber
    val pidSnapshot = state.effectivePlayerId
    val pnameSnapshot = state.effectivePlayerName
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

      val activeSessId = ensureOrCreateLocalSessionId(current, nowMs)
      val activePid = current.effectivePlayerId
      val activePname = current.effectivePlayerName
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
      val optimisticBal = (current.cloudWalletBalance - snapshot.totalStake).coerceAtLeast(0L)
      val updatedPlayers =
        if (current.activePlayerId != null) {
          current.lmPlayers.map { p ->
            if (p.id == current.activePlayerId) p.copy(balance = optimisticBal) else p
          }
        } else {
          current.lmPlayers
        }
      val txRecord =
        WalletTransactionRecord(
          txId = "repeat_local_${nowMs}",
          type = WalletTxType.BET,
          amount = snapshot.totalStake,
          balanceAfter = optimisticBal,
          note = "Round #$roundNum Repeat Bet",
          timestampMs = nowMs,
        )
      current.copy(
        currentSessionId = activeSessId,
        loginTimestampMs = if (current.loginTimestampMs > 0L) current.loginTimestampMs else nowMs,
        rtdbSyncedLiveBalance = if (current.rtdbSyncedLiveBalance != null || activePid.isNotBlank()) optimisticBal else null,
        profileWalletBalance = if (current.activePlayerId == null) optimisticBal else current.profileWalletBalance,
        lmPlayers = updatedPlayers,
        numberBets = updatedNumbers,
        evenBet = updatedEven,
        oddBet = updatedOdd,
        redBet = updatedRed,
        blackBet = updatedBlack,
        rangeBets = updatedRanges,
        betStack = current.betStack + addedEntries,
        sessionBets = pendingForRound + pastRoundBets,
        myTransactions = (listOf(txRecord) + current.myTransactions).take(50),
        confirmedRoundNumber = 0L,
        hapticChipToken = System.nanoTime(),
        toastMessage = current.strings.repeatedLastBetToast,
        toastId = System.nanoTime(),
      )
    }

    if (snapshot.numberBets.isNotEmpty()) {
      syncCurrentNumberBetsToCloud()
    }
    syncActiveSessionBetsToRtdb()
    syncLiveBetsToRtdb()

    if (pidSnapshot.isNotBlank()) {
      safeLaunch(Dispatchers.IO) {
        walletTxMutex.withLock {
          val txRes =
            transactDeductUserBalanceRtdb(
              playerId = pidSnapshot,
              playerName = pnameSnapshot,
              stakeAmount = snapshot.totalStake,
              note = "Round #$roundNumSnapshot Repeat Bet",
            )
          if (!txRes.ok) {
            val confirmedBal = txRes.currentBalance.coerceAtLeast(0L)
            _uiState.update { cur ->
              val rbNumbers = cur.numberBets.toMutableMap()
              val rbRanges = cur.rangeBets.toMutableMap()
              var rbEven = cur.evenBet
              var rbOdd = cur.oddBet
              var rbRed = cur.redBet
              var rbBlack = cur.blackBet
              if (cur.currentRoundNumber == roundNumSnapshot) {
                snapshot.numberBets.forEach { (num, amt) ->
                  val rem = (rbNumbers[num] ?: 0L) - amt
                  if (rem > 0L) rbNumbers[num] = rem else rbNumbers.remove(num)
                }
                snapshot.rangeBets.forEach { (grp, amt) ->
                  val rem = (rbRanges[grp] ?: 0L) - amt
                  if (rem > 0L) rbRanges[grp] = rem else rbRanges.remove(grp)
                }
                rbEven = (rbEven - snapshot.evenBet).coerceAtLeast(0L)
                rbOdd = (rbOdd - snapshot.oddBet).coerceAtLeast(0L)
                rbRed = (rbRed - snapshot.redBet).coerceAtLeast(0L)
                rbBlack = (rbBlack - snapshot.blackBet).coerceAtLeast(0L)
              }
              val rbPending =
                RouletteRules.buildPendingSessionBetsForRound(
                  sessionId = cur.currentSessionId,
                  playerId = cur.effectivePlayerId,
                  playerName = cur.effectivePlayerName,
                  roundNumber = cur.currentRoundNumber,
                  numberBets = rbNumbers,
                  evenBet = rbEven,
                  oddBet = rbOdd,
                  redBet = rbRed,
                  blackBet = rbBlack,
                  rangeBets = rbRanges,
                  placedAtTimesMs = currentRoundPlacedAtTimes,
                  nowEpochMs = System.currentTimeMillis(),
                )
              val pastRoundBets =
                cur.sessionBets.filterNot {
                  it.roundNumber == cur.currentRoundNumber && it.status == SessionBetStatus.PENDING
                }
              val rbPlayers =
                if (cur.activePlayerId != null) {
                  cur.lmPlayers.map { p ->
                    if (p.id == cur.activePlayerId) p.copy(balance = confirmedBal) else p
                  }
                } else {
                  cur.lmPlayers
                }
              val formatted = RouletteRules.formatRupees(confirmedBal).removePrefix("₹")
              cur.copy(
                rtdbSyncedLiveBalance = confirmedBal,
                lmPlayers = rbPlayers,
                numberBets = rbNumbers,
                evenBet = rbEven,
                oddBet = rbOdd,
                redBet = rbRed,
                blackBet = rbBlack,
                rangeBets = rbRanges,
                betStack = cur.betStack.dropLast(addedEntries.size.coerceAtMost(cur.betStack.size)),
                sessionBets = rbPending + pastRoundBets,
                toastMessage = String.format(Locale.US, cur.strings.insufficientBalanceTemplate, formatted),
                toastId = System.nanoTime(),
              )
            }
            if (snapshot.numberBets.isNotEmpty()) {
              syncCurrentNumberBetsToCloud()
            }
            syncActiveSessionBetsToRtdb()
            syncLiveBetsToRtdb()
          } else {
            val confirmedBal = txRes.newBalance
            addedEntries.forEach { entry ->
              val meta = metaForBetTarget(entry.target)
              val placedTs = currentRoundPlacedAtTimes["r${roundNumSnapshot}_${meta.suffix}"] ?: nowMs
              upsertBetNodeInRtdb(
                playerId = pidSnapshot,
                playerName = pnameSnapshot,
                roundNumber = roundNumSnapshot,
                meta = meta,
                addAmount = entry.amount,
                placedAtMs = placedTs,
              )
            }
            applyLiveBalanceToState(pidSnapshot, confirmedBal)
          }
        }
      }
    }
  }

  fun undoLastBet() {
    val state = _uiState.value
    if (state.isBettingLocked || state.betStack.isEmpty()) return
    val last = state.betStack.last()
    val nowMs = System.currentTimeMillis()
    val roundNumSnapshot = state.currentRoundNumber
    val pidSnapshot = state.effectivePlayerId
    val pnameSnapshot = state.effectivePlayerName
    val meta = metaForBetTarget(last.target)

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
      val activePid = current.effectivePlayerId
      val activePname = current.effectivePlayerName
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
      val optimisticBal = current.cloudWalletBalance + last.amount
      val updatedPlayers =
        if (current.activePlayerId != null) {
          current.lmPlayers.map { p ->
            if (p.id == current.activePlayerId) p.copy(balance = optimisticBal) else p
          }
        } else {
          current.lmPlayers
        }
      current.copy(
        rtdbSyncedLiveBalance = if (current.rtdbSyncedLiveBalance != null || activePid.isNotBlank()) optimisticBal else null,
        profileWalletBalance = if (current.activePlayerId == null) optimisticBal else current.profileWalletBalance,
        lmPlayers = updatedPlayers,
        numberBets = updatedNumbers,
        evenBet = updatedEven,
        oddBet = updatedOdd,
        redBet = updatedRed,
        blackBet = updatedBlack,
        rangeBets = updatedRanges,
        betStack = current.betStack.dropLast(1),
        sessionBets = pendingForRound + pastRoundBets,
        confirmedRoundNumber = 0L,
        toastMessage = null,
      )
    }

    if (last.target is BetTarget.SingleNumber) {
      syncCurrentNumberBetsToCloud()
    }
    syncActiveSessionBetsToRtdb()
    syncLiveBetsToRtdb()

    if (pidSnapshot.isNotBlank() && last.amount > 0L) {
      safeLaunch(Dispatchers.IO) {
        walletTxMutex.withLock {
          val refunded =
            decrementUnsettledBetNodeInRtdb(
              playerId = pidSnapshot,
              roundNumber = roundNumSnapshot,
              suffix = meta.suffix,
              decAmount = last.amount,
            )
          if (refunded > 0L) {
            val nextBal =
              transactRefundUserBalanceRtdb(
                playerId = pidSnapshot,
                playerName = pnameSnapshot,
                refundAmount = refunded,
                note = "Round #$roundNumSnapshot Undo (${meta.selectedLabel})",
              )
            if (nextBal != null) {
              applyLiveBalanceToState(pidSnapshot, nextBal)
            }
          }
        }
      }
    }
  }

  fun clearAllBets() {
    val state = _uiState.value
    if (state.isBettingLocked || state.totalBet == 0L) return
    val hadNumberBets = state.numberBets.isNotEmpty()
    val roundNum = state.currentRoundNumber
    val pidSnapshot = state.effectivePlayerId
    val pnameSnapshot = state.effectivePlayerName
    val totalCleared = state.totalBet
    val clearedTargets = buildList {
      state.numberBets.forEach { (num, amt) ->
        if (amt > 0L) add("num_$num" to amt)
      }
      if (state.evenBet > 0L) add("out_EVEN" to state.evenBet)
      if (state.oddBet > 0L) add("out_ODD" to state.oddBet)
      if (state.redBet > 0L) add("out_RED" to state.redBet)
      if (state.blackBet > 0L) add("out_BLACK" to state.blackBet)
      state.rangeBets.forEach { (grp, amt) ->
        if (amt > 0L) add("out_${grp.name}" to amt)
      }
    }
    currentRoundPlacedAtTimes.keys.removeAll { it.startsWith("r${roundNum}_") }
    soundEngine.playChipClick()
    _uiState.update { current ->
      val remainingSessionBets =
        current.sessionBets.filterNot {
          it.roundNumber == roundNum && it.status == SessionBetStatus.PENDING
        }
      val optimisticBal = current.cloudWalletBalance + totalCleared
      val updatedPlayers =
        if (current.activePlayerId != null) {
          current.lmPlayers.map { p ->
            if (p.id == current.activePlayerId) p.copy(balance = optimisticBal) else p
          }
        } else {
          current.lmPlayers
        }
      current.copy(
        rtdbSyncedLiveBalance = if (current.rtdbSyncedLiveBalance != null || current.effectivePlayerId.isNotBlank()) optimisticBal else null,
        profileWalletBalance = if (current.activePlayerId == null) optimisticBal else current.profileWalletBalance,
        lmPlayers = updatedPlayers,
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 0L,
        blackBet = 0L,
        rangeBets = emptyMap(),
        betStack = emptyList(),
        sessionBets = remainingSessionBets,
        confirmedRoundNumber = 0L,
        toastMessage = null,
      )
    }
    if (hadNumberBets) {
      syncCurrentNumberBetsToCloud()
    }
    syncActiveSessionBetsToRtdb()
    syncLiveBetsToRtdb()

    if (pidSnapshot.isNotBlank() && clearedTargets.isNotEmpty()) {
      safeLaunch(Dispatchers.IO) {
        walletTxMutex.withLock {
          var totalRefunded = 0L
          clearedTargets.forEach { (suffix, amt) ->
            totalRefunded +=
              decrementUnsettledBetNodeInRtdb(
                playerId = pidSnapshot,
                roundNumber = roundNum,
                suffix = suffix,
                decAmount = amt,
              )
          }
          if (totalRefunded > 0L) {
            val nextBal =
              transactRefundUserBalanceRtdb(
                playerId = pidSnapshot,
                playerName = pnameSnapshot,
                refundAmount = totalRefunded,
                note = "Round #$roundNum Cleared Bets",
              )
            if (nextBal != null) {
              applyLiveBalanceToState(pidSnapshot, nextBal)
            }
          }
        }
      }
    }
  }

  fun confirmCurrentBets() {
    val state = _uiState.value
    if (state.isMaintenanceActive) {
      showToast(state.strings.maintenanceActiveToast)
      return
    }
    if (state.isBettingLocked) return
    if (state.totalBet <= 0L) {
      showToast(state.strings.placeBetFirst)
      return
    }
    soundEngine.playChipClick()
    val roundNum = state.currentRoundNumber
    val formattedBet = RouletteRules.formatRupees(state.totalBet)
    val confirmedMsg = String.format(Locale.US, state.strings.betConfirmedToastTemplate, roundNum, formattedBet)
    _uiState.update {
      it.copy(
        confirmedRoundNumber = roundNum,
        hapticChipToken = System.nanoTime(),
        toastMessage = confirmedMsg,
        toastId = System.nanoTime(),
      )
    }
    if (state.numberBets.isNotEmpty()) {
      syncCurrentNumberBetsToCloud()
    }
    syncActiveSessionBetsToRtdb()
    syncLiveBetsToRtdb()
  }

  private fun syncCurrentNumberBetsToCloud() {
    if (!hasFirestoreAuth) return
    val snapshot = _uiState.value
    betSyncJob?.cancel()
    betSyncJob =
      viewModelScope.launch {
        repository.syncCurrentRoundNumberBets(
          userId = currentUserId,
          playerId = snapshot.effectivePlayerId,
          playerName = snapshot.effectivePlayerName,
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
      playerSessionStore?.savePreferences(language, muted)
      if (hasFirestoreAuth) {
        repository.updatePreferences(currentUserId, language, muted)
      }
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
      playerSessionStore?.savePreferences(lang, nextMuted)
      if (hasFirestoreAuth) {
        repository.updatePreferences(currentUserId, lang, nextMuted)
      }
    }
  }

  fun dismissToast() {
    _uiState.update { it.copy(toastMessage = null) }
  }

  private fun triggerAutoRoundSpin(): Int? {
    val state = _uiState.value
    if (state.isSpinning || state.isMaintenanceActive) return null

    // Bet stake is already deducted immediately from liveBalance on bet placement.
    val hasValidStake = state.totalBet > 0L
    val activeExposures = mutableMapOf<Int, Long>()
    globalPendingExposures.forEach { (num, amt) ->
      if (num in 0..36 && amt > 0L) {
        activeExposures[num] = (activeExposures[num] ?: 0L) + amt
      }
    }
    val forcedWinner =
      state.lockedNumbers.firstOrNull()?.takeIf { it in 0..36 }
        ?: state.liveRoundSettings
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
    activeSpinPlayerId = state.effectivePlayerId
    activeSpinPlayerName = state.effectivePlayerName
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
    } else {
      soundEngine.playResultRevealChime()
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

    // activeSpinBaseBalance already has activeSpinBetTotal deducted; add payout only if won.
    val newBalance = (activeSpinBaseBalance + payout).coerceAtLeast(0L)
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
        if (spunPlayerId != null && payout > 0L) {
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
      val winTxList =
        if (payout > 0L) {
          listOf(
            WalletTransactionRecord(
              txId = "win_${settledAtMs}",
              type = WalletTxType.WIN,
              amount = payout,
              balanceAfter = newBalance,
              note = "Round #$spunRoundNumber Win (#$winningNumber)",
              timestampMs = settledAtMs,
            )
          )
        } else {
          emptyList()
        }
      val allowOptimisticWinCredit = payout > 0L && !settledRtdbRoundNumbers.contains(spunRoundNumber)
      val lostAllCoins = payout == 0L && newBalance <= 0L
      if (lostAllCoins) {
        clearLocalBalanceCacheAsync()
      }
      current.copy(
        profileWalletBalance =
          when {
            lostAllCoins -> 0L
            spunPlayerId == null && allowOptimisticWinCredit -> newBalance
            else -> current.profileWalletBalance
          },
        rtdbSyncedLiveBalance =
          when {
            lostAllCoins -> 0L
            current.rtdbSyncedLiveBalance != null && allowOptimisticWinCredit -> newBalance
            else -> current.rtdbSyncedLiveBalance
          },
        rtdbSyncedWinningCoins =
          when {
            lostAllCoins -> 0L
            allowOptimisticWinCredit -> (current.rtdbSyncedWinningCoins ?: 0L) + payout
            else -> current.rtdbSyncedWinningCoins
          },
        lmPlayers =
          if (lostAllCoins && spunPlayerId != null) {
            updatedPlayers.map { p -> if (p.id == spunPlayerId) p.copy(balance = 0L) else p }
          } else {
            updatedPlayers
          },
        numberBets = emptyMap(),
        evenBet = 0L,
        oddBet = 0L,
        redBet = 0L,
        blackBet = 0L,
        rangeBets = emptyMap(),
        betStack = emptyList(),
        confirmedRoundNumber = 0L,
        sessionBets = settledSessionBets,
        myTransactions = (winTxList + current.myTransactions).take(50),
        isSpinning = false,
        pendingWinningNumber = null,
        lastOutcome = outcome,
        history = updatedHistory,
        recentSpins =
          mergeGlobalAndRichSpins(
            globalLiveList =
              listOf(
                SpinRecord(
                  id = "round_$spunRoundNumber",
                  userId = "",
                  winningNumber = winningNumber,
                  parity = parity.name,
                  winningRange = winningRange?.name ?: "NONE",
                  totalBet = activeSpinBetTotal,
                  payoutWon = payout,
                  roundNumber = spunRoundNumber,
                  playerName = "Global Live",
                  betSummary = betSummary.ifBlank { "No Bets" },
                )
              ) + latestGlobalLiveResults,
            richSpins = current.recentSpins,
            fallbackSpins = current.recentSpins,
          ),
        lockedNumbers = emptyList(),
        globalLiveResult = winningNumber,
        confettiBurstId = if (payout > 0L) nowId else current.confettiBurstId,
        hapticWinToken = if (payout > 0L) nowId else current.hapticWinToken,
        liveRoundSettings = resetSettings,
        currentRoundBets = emptyList(),
        roundAnalytics = RouletteRules.computeLiveRoundAnalytics(emptyMap()),
        roundSecondsRemaining = 0,
        resultHoldSecondsRemaining = RouletteRules.RESULT_BANNER_HOLD_SECONDS,
      )
    }
    globalPendingExposures.clear()

    spinStartedAtMs = 0L
    val nextRoundStartMs = settledAtMs + (RouletteRules.RESULT_BANNER_HOLD_SECONDS * 1000L)
    val durationSec =
      (_uiState.value.liveRoundSettings?.roundDurationSeconds
        ?: RouletteRules.DEFAULT_ROUND_DURATION_SECONDS)
        .coerceIn(10, 300)
    val hadBetStake = activeSpinBetTotal > 0L
    val settledThisRoundBets = _uiState.value.sessionBets.filter { it.roundNumber == spunRoundNumber }

    syncActiveSessionBetsToRtdb(archiveSession = true)
    viewModelScope.launch(Dispatchers.IO) {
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
        betSummary = betSummary,
        settledAtMs = settledAtMs,
      )
      if (!spunPlayerId.isNullOrBlank()) {
        settleUserRoundBetsOnceRtdb(
          roundNumber = spunRoundNumber,
          winningNumber = winningNumber,
          fallbackBets = settledThisRoundBets,
        )
      }
    }

    if (hasFirestoreAuth) {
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
    val nextLocked = (state.lockedNumbers + parsed).distinct().sorted()
    viewModelScope.launch {
      repository
        .lockNextWinningNumber(currentUserId, parsed)
        .onSuccess { locked ->
          val msg = String.format(Locale.US, state.strings.numberLockedTemplate, locked)
          _uiState.update { current ->
            current.copy(
              isMonitorBusy = false,
              adminMonitorNotice = msg,
              lockedNumbers = nextLocked,
              liveRoundSettings =
                (current.liveRoundSettings ?: LiveRoundSettings()).copy(
                  mode = "LOCKED",
                  forcedWinningNumber = locked,
                ),
            )
          }
          withContext(Dispatchers.IO) {
            val arr = JSONArray()
            nextLocked.forEach { arr.put(it) }
            val patch =
              JSONObject().apply {
                put("mode", "LOCKED")
                put("forcedWinningNumber", locked)
                put("admin_forced_number", locked)
                put("locked_numbers", arr)
                put("updatedAt", System.currentTimeMillis())
              }.toString()
            httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/global_game_state.json", patch)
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
              lockedNumbers = emptyList(),
              liveRoundSettings =
                (current.liveRoundSettings ?: LiveRoundSettings()).copy(
                  mode = "AUTO",
                  forcedWinningNumber = null,
                ),
            )
          }
          withContext(Dispatchers.IO) {
            val patch =
              JSONObject().apply {
                put("mode", "AUTO")
                put("forcedWinningNumber", JSONObject.NULL)
                put("admin_forced_number", JSONObject.NULL)
                put("locked_numbers", JSONArray())
                put("updatedAt", System.currentTimeMillis())
              }.toString()
            httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/global_game_state.json", patch)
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
    val cleanId = enteredId.trim()
    if (cleanId.isEmpty()) {
      _uiState.update {
        it.copy(
          isAdminAuthBusy = false,
          adminAuthNotice = "Please enter Admin ID (admin@gmail.com or admin).",
          isAdminAuthError = true,
          adminAuthErrorToken = it.adminAuthErrorToken + 1L,
        )
      }
      return
    }
    if (enteredPassword.isBlank()) {
      _uiState.update {
        it.copy(
          isAdminAuthBusy = false,
          adminAuthNotice = "Please enter Admin Password (123456 or admin123).",
          isAdminAuthError = true,
          adminAuthErrorToken = it.adminAuthErrorToken + 1L,
        )
      }
      return
    }

    // Guaranteed immediate admin check (no remote lock or version block)
    if (com.example.data.AdminAuthDefaults.isMasterAdminCredentials(cleanId, enteredPassword)) {
      soundEngine.playChipClick()
      _uiState.update { current ->
        current.copy(
          isAdminAuthBusy = false,
          isAdminUnlocked = true,
          adminAuthNotice = null,
          isAdminAuthError = false,
        )
      }
      return
    }

    val state = _uiState.value
    if (state.isAdminAuthBusy) return
    val authRepo = adminAuthRepository ?: return
    soundEngine.playChipClick()
    _uiState.update { it.copy(isAdminAuthBusy = true, adminAuthNotice = null, isAdminAuthError = false) }
    viewModelScope.launch {
      runCatching {
        authRepo.unlockAdmin(cleanId, enteredPassword)
      }.onSuccess { unlocked ->
        _uiState.update { current ->
          current.copy(
            isAdminAuthBusy = false,
            isAdminUnlocked = unlocked,
            adminAuthNotice =
              if (unlocked) null
              else "Invalid Admin ID ('$cleanId') or Password. Use admin@gmail.com / 123456 (or admin / admin123).",
            isAdminAuthError = !unlocked,
            adminAuthErrorToken = if (unlocked) current.adminAuthErrorToken else current.adminAuthErrorToken + 1L,
          )
        }
      }.onFailure { err ->
        _uiState.update { current ->
          current.copy(
            isAdminAuthBusy = false,
            isAdminUnlocked = false,
            adminAuthNotice = "Login failed: ${err.localizedMessage ?: err::class.java.simpleName}",
            isAdminAuthError = true,
            adminAuthErrorToken = current.adminAuthErrorToken + 1L,
          )
        }
      }
    }
  }

  fun lockAdminPanel() {
    soundEngine.playChipClick()
    _uiState.update { current ->
      current.copy(
        isAdminUnlocked = false,
        adminAuthNotice = null,
        isAdminAuthError = false,
      )
    }
  }

  fun declareLatestColorResult(winningNumber: Int) {
    val state = _uiState.value
    if (state.isMonitorBusy) return
    if (winningNumber !in 0..9) {
      _uiState.update { it.copy(adminMonitorNotice = "Please choose a winning number between 0 and 9.") }
      return
    }
    soundEngine.playChipClick()
    val periodId = state.currentRoundNumber
    val winningColour = RouletteRules.winningColourForDigit(winningNumber)
    val nowMs = getServerNowMs()
    val resultObj =
      OfficialWinningResult(
        periodId = periodId,
        winningNumber = winningNumber,
        winningColour = winningColour,
        announcementTitle = "Official Winning Result",
        timestampMs = nowMs,
      )
    _uiState.update {
      it.copy(
        isMonitorBusy = true,
        latestDeclaredResult = resultObj,
        adminMonitorNotice = "Announced #$winningNumber ($winningColour) for Period #$periodId",
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      val payload =
        JSONObject().apply {
          put("periodId", periodId)
          put("winningNumber", winningNumber)
          put("winningColour", winningColour)
          put("announcementTitle", "Official Winning Result")
          put("timestamp", nowMs)
        }.toString()
      httpWriteJsonQueued("PUT", "${ReferralInviteHelper.RTDB_BASE_URL}/gameState/latestResult.json", payload)
      _uiState.update { it.copy(isMonitorBusy = false) }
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
    val totalWinningCoins: Long,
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
    val lockedNumbers: List<Int>,
    val winningNumber: Int?,
    val winningRoundNumber: Long,
    val gameEnabled: Boolean,
    val maintenanceMode: Boolean,
    val maintenanceMessage: String,
  )

  private suspend fun fetchRtdbLatestColorResult(): OfficialWinningResult? =
    withContext(Dispatchers.IO) {
      runCatching {
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/gameState/latestResult.json")
        if (!raw.trim().startsWith("{")) return@runCatching null
        val obj = JSONObject(raw)
        val num = obj.optInt("winningNumber", -1)
        if (num !in 0..9) return@runCatching null
        val colour =
          obj.optString("winningColour", "").trim().ifBlank {
            RouletteRules.winningColourForDigit(num)
          }
        OfficialWinningResult(
          periodId = obj.optLong("periodId", 1L).coerceAtLeast(1L),
          winningNumber = num,
          winningColour = colour,
          announcementTitle =
            obj.optString("announcementTitle", "Official Winning Result")
              .ifBlank { "Official Winning Result" },
          timestampMs = obj.optLong("timestamp", 0L).coerceAtLeast(0L),
        )
      }.getOrNull()
    }

  private suspend fun fetchRtdbGlobalGameStateJson(): JSONObject? =
    withContext(Dispatchers.IO) {
      runCatching {
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/global_game_state.json")
        if (raw.trim().startsWith("{")) JSONObject(raw) else null
      }.getOrNull()
    }

  private suspend fun refreshGlobalGameStateOnce() {
    val gObj = fetchRtdbGlobalGameStateJson() ?: return
    applyGlobalGameStateJson(gObj)
  }

  private fun parseLockedNumbersFromJson(obj: JSONObject?): List<Int> {
    if (obj == null) return emptyList()
    val nums = linkedSetOf<Int>()
    if (obj.has("locked_numbers") && !obj.isNull("locked_numbers")) {
      when (val raw = obj.opt("locked_numbers")) {
        is JSONArray -> {
          for (i in 0 until raw.length()) {
            val n = raw.optInt(i, -1)
            if (n in 0..36) nums.add(n)
          }
        }
        is JSONObject -> {
          val keys = raw.keys()
          while (keys.hasNext()) {
            val k = keys.next()
            val n = raw.optInt(k, -1)
            if (n in 0..36) nums.add(n)
          }
        }
      }
    }
    if (nums.isEmpty()) {
      val mode = obj.optString("mode", "AUTO")
      val forced =
        when {
          obj.has("admin_forced_number") && !obj.isNull("admin_forced_number") ->
            obj.optInt("admin_forced_number", -1).takeIf { it in 0..36 }
          obj.has("forcedWinningNumber") && !obj.isNull("forcedWinningNumber") ->
            obj.optInt("forcedWinningNumber", -1).takeIf { it in 0..36 }
          else -> null
        }
      if (forced != null && (mode == "LOCKED" || obj.optString("mode", "").isBlank())) {
        nums.add(forced)
      }
    }
    return nums.sorted()
  }

  private fun parseGlobalLiveResults(obj: JSONObject?): List<SpinRecord> {
    if (obj == null) return emptyList()
    val rows = mutableMapOf<Long, SpinRecord>()
    fun ingestItem(item: JSONObject?) {
      if (item == null) return
      val wNum = item.optInt("winningNumber", -1)
      if (wNum !in 0..36) return
      val rNum = item.optLong("roundNumber", 0L).coerceAtLeast(1L)
      val parity = RouletteRules.parityFor(wNum)
      val range = RouletteRules.rangeGroupFor(wNum)
      val createdAt = item.optLong("createdAt", 0L)
      val prev = rows[rNum]
      if (prev == null || createdAt >= prev.id.removePrefix("global_${rNum}_").toLongOrNull().let { it ?: 0L }) {
        rows[rNum] =
          SpinRecord(
            id = "global_${rNum}_${createdAt}",
            userId = "",
            winningNumber = wNum,
            parity = parity.name,
            winningRange = range?.name ?: "NONE",
            totalBet = 0L,
            payoutWon = 0L,
            roundNumber = rNum,
            playerName = "Global Live",
            betSummary = "Global Result",
          )
      }
    }
    if (obj.has("live_results") && !obj.isNull("live_results")) {
      when (val raw = obj.opt("live_results")) {
        is JSONArray -> {
          for (i in 0 until raw.length()) ingestItem(raw.optJSONObject(i))
        }
        is JSONObject -> {
          val keys = raw.keys()
          while (keys.hasNext()) ingestItem(raw.optJSONObject(keys.next()))
        }
      }
    }
    if (obj.has("live_result") && !obj.isNull("live_result")) {
      ingestItem(obj.optJSONObject("live_result"))
    }
    return rows.values
      .sortedByDescending { it.roundNumber }
      .take(RouletteRules.MAX_HISTORY_SIZE)
  }

  private fun buildUpdatedGlobalLiveResultsArray(
    existingJson: JSONObject?,
    spunRoundNumber: Long,
    winningNumber: Int,
    colorLabel: String,
    settledAtMs: Long,
  ): JSONArray {
    val entries = linkedMapOf<Long, JSONObject>()
    val newObj =
      JSONObject().apply {
        put("roundNumber", spunRoundNumber)
        put("winningNumber", winningNumber)
        put("color", colorLabel)
        put("createdAt", settledAtMs)
      }
    entries[spunRoundNumber] = newObj
    if (existingJson != null && existingJson.has("live_results") && !existingJson.isNull("live_results")) {
      when (val raw = existingJson.opt("live_results")) {
        is JSONArray -> {
          for (i in 0 until raw.length()) {
            val row = raw.optJSONObject(i) ?: continue
            val rn = row.optLong("roundNumber", 0L)
            val wn = row.optInt("winningNumber", -1)
            if (rn > 0L && wn in 0..36 && !entries.containsKey(rn)) {
              entries[rn] = row
            }
          }
        }
        is JSONObject -> {
          val keys = raw.keys()
          while (keys.hasNext()) {
            val row = raw.optJSONObject(keys.next()) ?: continue
            val rn = row.optLong("roundNumber", 0L)
            val wn = row.optInt("winningNumber", -1)
            if (rn > 0L && wn in 0..36 && !entries.containsKey(rn)) {
              entries[rn] = row
            }
          }
        }
      }
    }
    latestGlobalLiveResults.forEach { sp ->
      if (sp.roundNumber > 0L && sp.winningNumber in 0..36 && !entries.containsKey(sp.roundNumber)) {
        entries[sp.roundNumber] =
          JSONObject().apply {
            put("roundNumber", sp.roundNumber)
            put("winningNumber", sp.winningNumber)
            put("color", sp.parity)
            put("createdAt", settledAtMs)
          }
      }
    }
    val sorted = entries.values.sortedByDescending { it.optLong("roundNumber", 0L) }.take(RouletteRules.MAX_HISTORY_SIZE)
    return JSONArray().apply { sorted.forEach { put(it) } }
  }

  private fun mergeGlobalAndRichSpins(
    globalLiveList: List<SpinRecord>,
    richSpins: List<SpinRecord>,
    fallbackSpins: List<SpinRecord>,
  ): List<SpinRecord> {
    val richByRound = richSpins.associateBy { it.roundNumber }
    if (globalLiveList.isEmpty()) {
      return if (richSpins.isNotEmpty()) richSpins else fallbackSpins
    }
    return globalLiveList
      .map { g ->
        val rich = richByRound[g.roundNumber]
        if (rich != null && rich.winningNumber == g.winningNumber) rich else g
      }
      .take(RouletteRules.MAX_HISTORY_SIZE)
  }

  private fun applyGlobalGameStateJson(gsObj: JSONObject) {
    lastRtdbSyncSuccessMs = System.currentTimeMillis()
    val locked = parseLockedNumbersFromJson(gsObj)
    val forced =
      locked.firstOrNull()
        ?: when {
          gsObj.has("admin_forced_number") && !gsObj.isNull("admin_forced_number") ->
            gsObj.optInt("admin_forced_number", -1).takeIf { it in 0..36 }
          gsObj.has("forcedWinningNumber") && !gsObj.isNull("forcedWinningNumber") ->
            gsObj.optInt("forcedWinningNumber", -1).takeIf { it in 0..36 }
          else -> null
        }
    val mode =
      if (locked.isNotEmpty() || forced != null) "LOCKED"
      else gsObj.optString("mode", "AUTO").ifBlank { "AUTO" }
    val roundNum = gsObj.optLong("roundNumber", 1L).coerceAtLeast(1L)
    val dur =
      gsObj.optInt("roundDurationSeconds", RouletteRules.DEFAULT_ROUND_DURATION_SECONDS).coerceIn(10, 300)
    val startMs =
      gsObj.optLong("startTime", gsObj.optLong("roundStartedAt", 0L)).coerceAtLeast(0L)
    val gameEnabled = gsObj.optBoolean("gameEnabled", true)
    val maint = gsObj.optBoolean("maintenanceMode", false) || !gameEnabled
    val maintMsg = gsObj.optString("maintenanceMessage", "")
    val liveResultObj = gsObj.optJSONObject("live_result")
    val winNum =
      gsObj.takeIf { it.has("winningNumber") && !it.isNull("winningNumber") }
        ?.optInt("winningNumber", -1)
        ?.takeIf { it in 0..36 }
        ?: liveResultObj?.optInt("winningNumber", -1)?.takeIf { it in 0..36 }
    val winRound =
      maxOf(
        gsObj.optLong("winningRoundNumber", 0L).coerceAtLeast(0L),
        liveResultObj?.optLong("roundNumber", 0L)?.coerceAtLeast(0L) ?: 0L,
      )
    if (winNum != null && winNum in 0..36 && winRound > 0L) {
      rtdbPreselectedWinner = winRound to winNum
    }
    val parsedLiveResults = parseGlobalLiveResults(gsObj)
    if (parsedLiveResults.isNotEmpty()) {
      latestGlobalLiveResults = parsedLiveResults
    }

    _uiState.update { current ->
      val existing = current.liveRoundSettings ?: LiveRoundSettings()
      val effectiveRound = maxOf(existing.roundNumber, roundNum)
      val updatedSettings =
        existing.copy(
          mode = mode,
          forcedWinningNumber = forced,
          roundNumber = effectiveRound,
          roundDurationSeconds = dur,
          maintenanceMode = maint,
          maintenanceMessage = maintMsg,
          roundStartedAt =
            if (startMs > 0L) Timestamp(Date(startMs))
            else existing.roundStartedAt,
        )
      if (effectiveRound != lastAnchoredRoundNumber && !current.isSpinning && startMs > 0L) {
        lastAnchoredRoundNumber = effectiveRound
        roundAnchorEpochMs = startMs
      }
      val nextHistory =
        if (parsedLiveResults.isNotEmpty()) {
          parsedLiveResults.map { it.winningNumber }.take(RouletteRules.MAX_HISTORY_SIZE)
        } else {
          current.history
        }
      val nextRecentSpins =
        if (parsedLiveResults.isNotEmpty()) {
          mergeGlobalAndRichSpins(parsedLiveResults, current.recentSpins, current.recentSpins)
        } else {
          current.recentSpins
        }
      current.copy(
        liveRoundSettings = updatedSettings,
        lockedNumbers = locked,
        globalLiveResult = winNum ?: nextHistory.firstOrNull() ?: current.globalLiveResult,
        history = nextHistory,
        recentSpins = nextRecentSpins,
      )
    }

    val remoteStatus = gsObj.optString("status", "").trim()
    if (
      remoteStatus.equals("SPINNING", ignoreCase = true) &&
        winRound == roundNum &&
        winNum != null &&
        winNum in 0..36 &&
        !_uiState.value.isSpinning &&
        lastExpiredRoundHandled != roundNum &&
        !settledRtdbRoundNumbers.contains(roundNum)
    ) {
      safeLaunch(Dispatchers.Main) {
        if (!_uiState.value.isSpinning && lastExpiredRoundHandled != roundNum) {
          lastExpiredRoundHandled = roundNum
          triggerAutoRoundSpin()
        }
      }
    }
  }

  private suspend fun fetchAndCacheGlobalExposures(roundNum: Long) {
    withContext(Dispatchers.IO) {
      runCatching {
        val nextMap = mutableMapOf<Int, Long>()
        val lbRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/liveBets/$roundNum.json")
        if (lbRaw.trim().startsWith("{")) {
          val obj = JSONObject(lbRaw)
          val keys = obj.keys()
          while (keys.hasNext()) {
            val row = obj.optJSONObject(keys.next()) ?: continue
            val st = row.optString("status", "PENDING")
            if (!st.contains("PENDING", ignoreCase = true)) continue
            val amt = row.optLong("amount", row.optLong("bet_amount", 0L)).coerceAtLeast(0L)
            if (amt <= 0L) continue
            val num =
              when {
                row.has("selectedNumber") && !row.isNull("selectedNumber") ->
                  row.optInt("selectedNumber", -1).takeIf { it in 0..36 }
                row.optString("targetType", "").equals("NUM", ignoreCase = true) ->
                  row.optString("target", "").trim().toIntOrNull()?.takeIf { it in 0..36 }
                else -> null
              } ?: continue
            nextMap[num] = (nextMap[num] ?: 0L) + amt
          }
        }
        val crRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/current_round_bets.json")
        if (crRaw.trim().startsWith("{")) {
          val obj = JSONObject(crRaw)
          val keys = obj.keys()
          while (keys.hasNext()) {
            val row = obj.optJSONObject(keys.next()) ?: continue
            val rId = row.optLong("roundId", row.optLong("roundNumber", roundNum))
            if (rId != roundNum) continue
            val num =
              when {
                row.has("selectedNumber") && !row.isNull("selectedNumber") ->
                  row.optInt("selectedNumber", -1)
                row.has("selected_number") && !row.isNull("selected_number") ->
                  row.optInt("selected_number", -1)
                else -> row.optInt("number", -1)
              }
            if (num !in 0..36) continue
            val amt = row.optLong("amount", row.optLong("coinsBet", row.optLong("coins_bet", 0L))).coerceAtLeast(0L)
            if (amt <= 0L) continue
            nextMap[num] = maxOf(nextMap[num] ?: 0L, amt)
          }
        }
        globalPendingExposures.clear()
        globalPendingExposures.putAll(nextMap)
      }
    }
  }

  private suspend fun fetchRtdbGameAndSettingsControl(
    preloadedGlobal: JSONObject? = null,
  ): RtdbGameControlSnapshot? =
    withContext(Dispatchers.IO) {
      runCatching {
        val globalObj = preloadedGlobal ?: fetchRtdbGlobalGameStateJson()
        val gsRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/gameState/currentRound.json")
        val lrRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/settings/liveRound.json")
        val gsObj = if (gsRaw.trim().startsWith("{")) JSONObject(gsRaw) else null
        val lrObj = if (lrRaw.trim().startsWith("{")) JSONObject(lrRaw) else null
        if (globalObj == null && gsObj == null && lrObj == null) return@runCatching null

        val globalRound = globalObj?.optLong("roundNumber", 1L)?.coerceAtLeast(1L) ?: 1L
        val gsRound = gsObj?.optLong("roundNumber", 1L)?.coerceAtLeast(1L) ?: 1L
        val lrRound = lrObj?.optLong("roundNumber", 1L)?.coerceAtLeast(1L) ?: 1L
        val roundNum = maxOf(globalRound, gsRound, lrRound)
        val dur =
          (globalObj?.optInt("roundDurationSeconds", 0)?.takeIf { it > 0 }
            ?: lrObj?.optInt("roundDurationSeconds", 0)?.takeIf { it > 0 }
            ?: gsObj?.optInt("roundDurationSeconds", RouletteRules.DEFAULT_ROUND_DURATION_SECONDS)
            ?: RouletteRules.DEFAULT_ROUND_DURATION_SECONDS).coerceIn(10, 300)
        val globalStart = globalObj?.optLong("startTime", globalObj.optLong("roundStartedAt", 0L)) ?: 0L
        val gsStart = gsObj?.optLong("startTime", 0L) ?: 0L
        val lrStart = lrObj?.optLong("roundStartedAt", 0L) ?: 0L
        val startMs =
          when {
            globalObj != null && globalRound >= maxOf(gsRound, lrRound) && globalStart > 0L -> globalStart
            gsRound >= lrRound && gsStart > 0L -> gsStart
            lrStart > 0L -> lrStart
            else -> globalStart
          }
        val lockedNums =
          if (globalObj != null) parseLockedNumbersFromJson(globalObj)
          else emptyList()
        val forcedFromGlobal =
          lockedNums.firstOrNull()
            ?: globalObj?.let {
              when {
                it.has("admin_forced_number") && !it.isNull("admin_forced_number") ->
                  it.optInt("admin_forced_number", -1).takeIf { n -> n in 0..36 }
                it.has("forcedWinningNumber") && !it.isNull("forcedWinningNumber") ->
                  it.optInt("forcedWinningNumber", -1).takeIf { n -> n in 0..36 }
                else -> null
              }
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
        val forced =
          if (globalObj != null) forcedFromGlobal
          else (forcedFromLr ?: forcedFromGs)
        val effectiveLocked =
          when {
            lockedNums.isNotEmpty() -> lockedNums
            forced != null -> listOf(forced)
            else -> emptyList()
          }
        val mode =
          if (forced != null || effectiveLocked.isNotEmpty()) "LOCKED"
          else globalObj?.optString("mode", "")?.ifBlank { null }
            ?: lrObj?.optString("mode", "AUTO")?.ifBlank { "AUTO" }
            ?: "AUTO"
        val globalLiveRes = globalObj?.optJSONObject("live_result")
        val winNum =
          globalObj?.takeIf { it.has("winningNumber") && !it.isNull("winningNumber") }
            ?.optInt("winningNumber", -1)
            ?.takeIf { it in 0..36 }
            ?: globalLiveRes?.optInt("winningNumber", -1)?.takeIf { it in 0..36 }
            ?: gsObj?.takeIf { it.has("winningNumber") && !it.isNull("winningNumber") }
              ?.optInt("winningNumber", -1)
              ?.takeIf { it in 0..36 }
        val winRound =
          maxOf(
            globalObj?.optLong("winningRoundNumber", 0L)?.coerceAtLeast(0L) ?: 0L,
            globalLiveRes?.optLong("roundNumber", 0L)?.coerceAtLeast(0L) ?: 0L,
            gsObj?.optLong("winningRoundNumber", 0L)?.coerceAtLeast(0L) ?: 0L,
          )

        RtdbGameControlSnapshot(
          roundNumber = roundNum,
          roundDurationSeconds = dur,
          startTimeMs = startMs,
          mode = mode,
          forcedWinningNumber = forced,
          lockedNumbers = effectiveLocked,
          winningNumber = winNum,
          winningRoundNumber = winRound,
          gameEnabled =
            if (globalObj != null && globalObj.has("gameEnabled")) globalObj.optBoolean("gameEnabled", true)
            else lrObj?.optBoolean("gameEnabled", true) ?: true,
          maintenanceMode =
            if (globalObj != null && globalObj.has("maintenanceMode")) globalObj.optBoolean("maintenanceMode", false)
            else lrObj?.optBoolean("maintenanceMode", false) ?: false,
          maintenanceMessage =
            globalObj?.optString("maintenanceMessage", "")?.takeIf { it.isNotBlank() }
              ?: lrObj?.optString("maintenanceMessage", "")
              ?: "",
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

  private suspend fun pushRtdbRoundSettlement(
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
    betSummary: String,
    settledAtMs: Long,
  ) {
    runCatching {
      val resultJson =
        JSONObject().apply {
          put("roundNumber", spunRoundNumber)
          put("roundId", spunRoundNumber)
          put("winningNumber", winningNumber)
          put("color", colorLabel)
          put("createdAt", settledAtMs)
        }
      httpWriteJsonQueued(
        method = "PUT",
        urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/results/round_$spunRoundNumber.json",
        jsonBody = resultJson.toString(),
      )
      httpWriteJsonQueued(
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
      httpWriteJsonQueued(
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
      httpWriteJsonQueued(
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
      httpWriteJsonQueued(
        method = "PATCH",
        urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/gameState/currentRound.json",
        jsonBody = nextGamePatch.toString(),
      )
      val existingGlobal = fetchRtdbGlobalGameStateJson()
      val updatedLiveResultsArr =
        buildUpdatedGlobalLiveResultsArray(
          existingJson = existingGlobal,
          spunRoundNumber = spunRoundNumber,
          winningNumber = winningNumber,
          colorLabel = colorLabel,
          settledAtMs = settledAtMs,
        )
      val globalPatch =
        JSONObject().apply {
          put("roundNumber", nextRoundNumber)
          put("status", "RESULT")
          put("startTime", nextRoundStartMs)
          put("bettingEndTime", nextRoundStartMs + durationSec * 1000L)
          put("cycleEndTime", nextRoundStartMs + (durationSec + 8) * 1000L)
          put("roundDurationSeconds", durationSec)
          put("winningNumber", winningNumber)
          put("winningRoundNumber", spunRoundNumber)
          put("live_result", resultJson)
          put("live_results", updatedLiveResultsArr)
          put("mode", "AUTO")
          put("forcedWinningNumber", JSONObject.NULL)
          put("admin_forced_number", JSONObject.NULL)
          put("locked_numbers", JSONArray())
          put("updatedAt", settledAtMs)
        }
      httpWriteJsonQueued(
        method = "PATCH",
        urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/global_game_state.json",
        jsonBody = globalPatch.toString(),
      )
      activeLiveBetKeysByRound.remove(spunRoundNumber)
      httpWriteJsonQueued(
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

  private suspend fun fetchRtdbRecentSpins(): List<SpinRecord>? =
    withContext(Dispatchers.IO) {
      runCatching {
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/spins.json")
        if (raw.isBlank() || raw.trim() == "null" || !raw.trim().startsWith("{")) {
          return@runCatching emptyList()
        }
        val obj = JSONObject(raw)
        val rows = mutableListOf<Pair<Long, SpinRecord>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val sp = obj.optJSONObject(k) ?: continue
          val wNum = sp.optInt("winningNumber", -1)
          if (wNum !in 0..36) continue
          val rNum = sp.optLong("roundNumber", 1L).coerceAtLeast(1L)
          val createdMs = sp.optLong("createdAt", 0L)
          val parity = RouletteRules.parityFor(wNum)
          val range = RouletteRules.rangeGroupFor(wNum)
          rows.add(
            createdMs to
              SpinRecord(
                id = k,
                userId = sp.optString("playerId", ""),
                winningNumber = wNum,
                parity = parity.name,
                winningRange = range?.name ?: "NONE",
                totalBet = sp.optLong("totalBet", 0L).coerceAtLeast(0L),
                payoutWon = sp.optLong("payoutWon", 0L).coerceAtLeast(0L),
                roundNumber = rNum,
                playerName = sp.optString("playerName", "Auto Spin").ifBlank { "Auto Spin" },
                betSummary = sp.optString("betSummary", "No Bets").ifBlank { "No Bets" },
              )
          )
        }
        rows
          .sortedWith(
            compareByDescending<Pair<Long, SpinRecord>> { it.second.roundNumber }
              .thenByDescending { it.first }
          )
          .take(RouletteRules.MAX_HISTORY_SIZE)
          .map { it.second }
      }.getOrNull()
    }

  private suspend fun fetchRtdbPlayerSecurityState(playerId: String): RtdbPlayerSecurityState? =
    withContext(Dispatchers.IO) {
      val safeId = sanitizeRtdbKey(playerId)
      runCatching {
        val pRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/players/$safeId.json")
        val uRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/users/$safeId.json")
        if (pRaw.isBlank() && uRaw.isBlank()) return@runCatching null
        val pObj = if (pRaw.trim().startsWith("{")) JSONObject(pRaw) else null
        val uObj = if (uRaw.trim().startsWith("{")) JSONObject(uRaw) else null
        val obj = PlayerAuthRules.mergePlayerNodes(pObj, uObj)
        if (obj == null) {
          // Account was deleted from RTDB by Admin
          return@runCatching RtdbPlayerSecurityState(isBlocked = true, forceLogoutAtMs = Long.MAX_VALUE)
        }
        val forceLogoutAt = obj.optLong("forceLogoutAt", 0L)
        RtdbPlayerSecurityState(
          isBlocked = PlayerAuthRules.isRecordBlocked(obj),
          forceLogoutAtMs = forceLogoutAt,
        )
      }.getOrNull()
    }

  private data class BetRtdbMeta(
    val suffix: String,
    val targetStr: String,
    val targetType: String,
    val selectedNumber: Int?,
    val selectedLabel: String,
  )

  private fun metaForBetTarget(target: BetTarget): BetRtdbMeta =
    when (target) {
      is BetTarget.SingleNumber ->
        BetRtdbMeta(
          suffix = "num_${target.number}",
          targetStr = target.number.toString(),
          targetType = "NUM",
          selectedNumber = target.number,
          selectedLabel = "#${target.number}",
        )
      BetTarget.Even -> BetRtdbMeta("out_EVEN", "EVEN", "EVEN", null, "EVEN")
      BetTarget.Odd -> BetRtdbMeta("out_ODD", "ODD", "ODD", null, "ODD")
      BetTarget.Red -> BetRtdbMeta("out_RED", "RED", "RED", null, "RED")
      BetTarget.Black -> BetRtdbMeta("out_BLACK", "BLACK", "BLACK", null, "BLACK")
      is BetTarget.Range ->
        BetRtdbMeta(
          suffix = "out_${target.group.name}",
          targetStr = "${target.group.min}-${target.group.max}",
          targetType = target.group.name,
          selectedNumber = null,
          selectedLabel = "${target.group.min}-${target.group.max}",
        )
    }

  private fun calculateWinAmountForRtdbBet(
    targetType: String,
    selectedNumber: Int?,
    amount: Long,
    winningNumber: Int,
  ): Long {
    if (amount <= 0L || winningNumber !in 0..36) return 0L
    val t = targetType.trim().uppercase(Locale.US)
    return when {
      t == "NUM" || t == "NUMBER" ->
        if (selectedNumber == winningNumber) amount * RouletteRules.SINGLE_NUMBER_MULTIPLIER else 0L
      t == "EVEN" ->
        if (winningNumber != 0 && winningNumber % 2 == 0) amount * RouletteRules.EVEN_ODD_MULTIPLIER else 0L
      t == "ODD" ->
        if (winningNumber != 0 && winningNumber % 2 != 0) amount * RouletteRules.EVEN_ODD_MULTIPLIER else 0L
      t == "RED" ->
        if (RouletteRules.tileColorFor(winningNumber) == TileColor.RED) amount * RouletteRules.COLOR_MULTIPLIER else 0L
      t == "BLACK" ->
        if (RouletteRules.tileColorFor(winningNumber) == TileColor.SLATE) amount * RouletteRules.COLOR_MULTIPLIER else 0L
      t == "PART_1" ->
        if (winningNumber in RangeGroup.PART_1) amount * RouletteRules.RANGE_GROUP_MULTIPLIER else 0L
      t == "PART_2" ->
        if (winningNumber in RangeGroup.PART_2) amount * RouletteRules.RANGE_GROUP_MULTIPLIER else 0L
      t == "PART_3" ->
        if (winningNumber in RangeGroup.PART_3) amount * RouletteRules.RANGE_GROUP_MULTIPLIER else 0L
      else -> 0L
    }
  }

  private fun clearLocalBalanceCacheAsync() {
    val store = playerSessionStore ?: return
    safeLaunch(Dispatchers.IO) {
      store.clearCachedBalancesLocal()
    }
  }

  private fun applyLiveBalanceToState(playerId: String, liveBalance: Long) {
    val safeBal = liveBalance.coerceAtLeast(0L)
    if (safeBal <= 0L) clearLocalBalanceCacheAsync()
    _uiState.update { cur ->
      if (cur.effectivePlayerId != playerId && sanitizeRtdbKey(cur.effectivePlayerId) != sanitizeRtdbKey(playerId)) {
        return@update cur
      }
      val updatedPlayers =
        if (cur.activePlayerId != null) {
          cur.lmPlayers.map { p ->
            if (p.id == cur.activePlayerId) p.copy(balance = safeBal) else p
          }
        } else {
          cur.lmPlayers
        }
      cur.copy(
        rtdbSyncedLiveBalance = safeBal,
        profileWalletBalance = if (cur.activePlayerId == null) safeBal else cur.profileWalletBalance,
        lmPlayers = updatedPlayers,
      )
    }
  }

  private fun applyWinningCoinsToState(playerId: String, winningCoins: Long) {
    val safeWin = winningCoins.coerceAtLeast(0L)
    if (safeWin <= 0L) clearLocalBalanceCacheAsync()
    _uiState.update { cur ->
      if (cur.effectivePlayerId != playerId && sanitizeRtdbKey(cur.effectivePlayerId) != sanitizeRtdbKey(playerId)) {
        return@update cur
      }
      cur.copy(rtdbSyncedWinningCoins = safeWin)
    }
  }

  private fun applySyncedBalancesToState(playerId: String, syncedBalances: RtdbPlayerBalances) {
    val safeLive = syncedBalances.liveBalance.coerceAtLeast(0L)
    val safeWin = syncedBalances.totalWinningCoins.coerceAtLeast(0L)
    if (safeLive <= 0L || safeWin <= 0L) clearLocalBalanceCacheAsync()
    _uiState.update { cur ->
      if (cur.effectivePlayerId != playerId && sanitizeRtdbKey(cur.effectivePlayerId) != sanitizeRtdbKey(playerId)) {
        return@update cur
      }
      val updatedPlayers =
        if (cur.activePlayerId != null) {
          cur.lmPlayers.map { p ->
            if (p.id == cur.activePlayerId) {
              p.copy(
                balance = safeLive,
                totalDeposited = syncedBalances.totalAddedBalance.coerceAtLeast(0L),
                totalWithdrawn = syncedBalances.totalWithdrawn.coerceAtLeast(0L),
              )
            } else p
          }
        } else {
          cur.lmPlayers
        }
      cur.copy(
        rtdbSyncedLiveBalance = safeLive,
        rtdbSyncedWinningCoins = safeWin,
        rtdbSyncedTotalAdded = syncedBalances.totalAddedBalance.coerceAtLeast(0L),
        rtdbSyncedTotalWithdrawn = syncedBalances.totalWithdrawn.coerceAtLeast(0L),
        lmPlayers = updatedPlayers,
      )
    }
  }

  private fun applyUserNodeJsonToState(playerId: String, uObj: JSONObject) {
    val live = PlayerAuthRules.readFirstLongOrNull(uObj, *PlayerAuthRules.COINS_KEYS)
    val winCoins = PlayerAuthRules.readFirstLongOrNull(uObj, *PlayerAuthRules.WINNING_COINS_KEYS)
    val added =
      listOf("totalAddedBalance", "totalAddedPoints", "totalDeposited")
        .firstOrNull { uObj.has(it) && !uObj.isNull(it) }
        ?.let { uObj.optLong(it, 0L).coerceAtLeast(0L) }
    val withdrawn =
      listOf("totalWithdrawn", "totalWithdrawnPoints")
        .firstOrNull { uObj.has(it) && !uObj.isNull(it) }
        ?.let { uObj.optLong(it, 0L).coerceAtLeast(0L) }
    if ((live != null && live <= 0L) || (winCoins != null && winCoins <= 0L)) {
      clearLocalBalanceCacheAsync()
    }
    _uiState.update { cur ->
      if (cur.effectivePlayerId != playerId && sanitizeRtdbKey(cur.effectivePlayerId) != sanitizeRtdbKey(playerId)) {
        return@update cur
      }
      val nextLive = (live ?: cur.rtdbSyncedLiveBalance ?: 0L).coerceAtLeast(0L)
      val nextWin = (winCoins ?: cur.rtdbSyncedWinningCoins ?: 0L).coerceAtLeast(0L)
      val updatedPlayers =
        if (cur.activePlayerId != null) {
          cur.lmPlayers.map { p ->
            if (p.id == cur.activePlayerId) p.copy(balance = nextLive) else p
          }
        } else cur.lmPlayers
      cur.copy(
        rtdbSyncedLiveBalance = nextLive,
        rtdbSyncedWinningCoins = nextWin,
        rtdbSyncedTotalAdded = added ?: cur.rtdbSyncedTotalAdded,
        rtdbSyncedTotalWithdrawn = withdrawn ?: cur.rtdbSyncedTotalWithdrawn,
        lmPlayers = updatedPlayers,
      )
    }
  }

  private sealed interface RtdbTxResult {
    data class Committed(val value: JSONObject?) : RtdbTxResult
    data object Aborted : RtdbTxResult
    data class Failed(val error: Throwable? = null) : RtdbTxResult
  }

  private data class DeductBalanceResult(
    val ok: Boolean,
    val newBalance: Long = 0L,
    val currentBalance: Long = 0L,
  )

  private suspend fun httpRtdbRunTransaction(
    pathWithoutJson: String,
    mutator: (JSONObject?) -> Pair<Boolean, JSONObject?>,
  ): RtdbTxResult {
    val cleanPath = pathWithoutJson.trimStart('/')
    val urlStr = "${ReferralInviteHelper.RTDB_BASE_URL}/$cleanPath.json"
    var lastErr: Throwable? = null
    for (attempt in 0 until 6) {
      var getConn: HttpURLConnection? = null
      var writeConn: HttpURLConnection? = null
      try {
        getConn =
          (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("X-Firebase-ETag", "true")
            connectTimeout = 5000
            readTimeout = 5000
          }
        val getCode = getConn.responseCode
        val etag = getConn.getHeaderField("ETag").orEmpty()
        if (getCode !in 200..299) {
          delay(50L * (attempt + 1))
          continue
        }
        val raw =
          BufferedReader(InputStreamReader(getConn.inputStream, Charsets.UTF_8)).use { it.readText() }
        val trimmed = raw.trim()
        val currentObj =
          if (trimmed.isNotEmpty() && trimmed != "null" && trimmed.startsWith("{")) {
            JSONObject(trimmed)
          } else {
            null
          }
        val (shouldCommit, nextObj) = mutator(currentObj)
        if (!shouldCommit) {
          return RtdbTxResult.Aborted
        }
        writeConn =
          (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            if (etag.isNotBlank()) {
              setRequestProperty("If-Match", etag)
            }
            if (nextObj == null) {
              requestMethod = "DELETE"
            } else {
              requestMethod = "PUT"
              setRequestProperty("Content-Type", "application/json; charset=UTF-8")
              doOutput = true
              OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                writer.write(nextObj.toString())
                writer.flush()
              }
            }
          }
        val writeCode = writeConn.responseCode
        when {
          writeCode in 200..299 -> return RtdbTxResult.Committed(nextObj)
          writeCode == 412 -> {
            delay(45L * (attempt + 1))
            continue
          }
          writeCode >= 500 || writeCode == 408 || writeCode == 429 -> {
            delay(75L * (attempt + 1))
            continue
          }
          else -> {
            return RtdbTxResult.Failed(IOException("RTDB TX rejected HTTP $writeCode"))
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (err: Exception) {
        lastErr = err
        delay(60L * (attempt + 1))
      } finally {
        runCatching { getConn?.disconnect() }
        runCatching { writeConn?.disconnect() }
      }
    }
    return RtdbTxResult.Failed(lastErr)
  }

  private fun buildSafeUserTxBase(
    existing: JSONObject?,
    safePid: String,
    playerName: String,
  ): JSONObject {
    val base = if (existing != null) JSONObject(existing.toString()) else JSONObject()
    if (base.optString("userId", "").isBlank()) base.put("userId", safePid)
    if (base.optString("username", "").isBlank()) base.put("username", playerName.ifBlank { safePid })
    return base
  }

  private suspend fun fetchPlayerFallbackJson(safePid: String): JSONObject? =
    runCatching {
      val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json")
      if (raw.trim().startsWith("{")) JSONObject(raw) else null
    }.getOrNull()

  private suspend fun transactDeductUserBalanceRtdb(
    playerId: String,
    playerName: String,
    stakeAmount: Long,
    note: String,
  ): DeductBalanceResult {
    val amount = stakeAmount.coerceAtLeast(0L)
    if (playerId.isBlank() || amount <= 0L) {
      return DeductBalanceResult(ok = false, currentBalance = _uiState.value.cloudWalletBalance)
    }
    val safePid = sanitizeRtdbKey(playerId)
    val playerFallback = fetchPlayerFallbackJson(safePid)
    var latestSeenBal = _uiState.value.cloudWalletBalance
    val txRes =
      httpRtdbRunTransaction("users/$safePid") { cur ->
        val base = buildSafeUserTxBase(cur, safePid, playerName)
        val currBal = PlayerAuthRules.resolveCoinsBalance(base, playerFallback)
        latestSeenBal = currBal
        if (currBal < amount) {
          return@httpRtdbRunTransaction false to null
        }
        val nextBal = (currBal - amount).coerceAtLeast(0L)
        val prevBet =
          maxOf(
            base.optLong("totalCoinsBet", 0L).coerceAtLeast(0L),
            playerFallback?.optLong("totalCoinsBet", 0L)?.coerceAtLeast(0L) ?: 0L,
          )
        base.put("coins", nextBal)
        base.put("liveBalance", nextBal)
        base.put("wallet_coins", nextBal)
        base.put("balance", nextBal)
        base.put("livePoints", nextBal)
        base.put("totalCoinsBet", prevBet + amount)
        base.put("updatedAt", System.currentTimeMillis())
        true to base
      }
    return when (txRes) {
      is RtdbTxResult.Committed -> {
        val committed = txRes.value ?: JSONObject()
        val nextBal = PlayerAuthRules.readFirstLong(committed, *PlayerAuthRules.COINS_KEYS)
        val totalBet = committed.optLong("totalCoinsBet", 0L).coerceAtLeast(0L)
        val nowMs = System.currentTimeMillis()
        val pPatch =
          JSONObject().apply {
            put("coins", nextBal)
            put("liveBalance", nextBal)
            put("wallet_coins", nextBal)
            put("balance", nextBal)
            put("livePoints", nextBal)
            put("totalCoinsBet", totalBet)
            put("updatedAt", nowMs)
          }.toString()
        httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json", pPatch)
        pushRtdbWalletTransaction(
          playerId = safePid,
          type = WalletTxType.BET,
          amount = amount,
          balanceAfter = nextBal,
          note = note,
          tsMs = nowMs,
        )
        DeductBalanceResult(ok = true, newBalance = nextBal, currentBalance = nextBal)
      }
      is RtdbTxResult.Aborted -> DeductBalanceResult(ok = false, currentBalance = latestSeenBal)
      is RtdbTxResult.Failed -> DeductBalanceResult(ok = false, currentBalance = latestSeenBal)
    }
  }

  private suspend fun transactRefundUserBalanceRtdb(
    playerId: String,
    playerName: String,
    refundAmount: Long,
    note: String,
  ): Long? {
    val amount = refundAmount.coerceAtLeast(0L)
    if (playerId.isBlank() || amount <= 0L) return null
    val safePid = sanitizeRtdbKey(playerId)
    val playerFallback = fetchPlayerFallbackJson(safePid)
    val txRes =
      httpRtdbRunTransaction("users/$safePid") { cur ->
        val base = buildSafeUserTxBase(cur, safePid, playerName)
        val currBal = PlayerAuthRules.resolveCoinsBalance(base, playerFallback)
        val nextBal = (currBal + amount).coerceAtLeast(0L)
        val prevBet = base.optLong("totalCoinsBet", 0L).coerceAtLeast(0L)
        base.put("coins", nextBal)
        base.put("liveBalance", nextBal)
        base.put("wallet_coins", nextBal)
        base.put("balance", nextBal)
        base.put("livePoints", nextBal)
        base.put("totalCoinsBet", (prevBet - amount).coerceAtLeast(0L))
        base.put("updatedAt", System.currentTimeMillis())
        true to base
      }
    if (txRes is RtdbTxResult.Committed) {
      val committed = txRes.value ?: return null
      val nextBal = PlayerAuthRules.readFirstLong(committed, *PlayerAuthRules.COINS_KEYS)
      val totalBet = committed.optLong("totalCoinsBet", 0L).coerceAtLeast(0L)
      val nowMs = System.currentTimeMillis()
      val pPatch =
        JSONObject().apply {
          put("coins", nextBal)
          put("liveBalance", nextBal)
          put("wallet_coins", nextBal)
          put("balance", nextBal)
          put("livePoints", nextBal)
          put("totalCoinsBet", totalBet)
          put("updatedAt", nowMs)
        }.toString()
      httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json", pPatch)
      pushRtdbWalletTransaction(
        playerId = safePid,
        type = WalletTxType.DEPOSIT,
        amount = amount,
        balanceAfter = nextBal,
        note = note,
        tsMs = nowMs,
        typeOverride = "REFUND",
      )
      return nextBal
    }
    return null
  }

  private suspend fun transactCreditWinningCoinsRtdb(
    playerId: String,
    playerName: String,
    roundNumber: Long,
    winningNumber: Int,
    wonAmount: Long,
    settledStake: Long,
  ) {
    if (playerId.isBlank()) return
    val safePid = sanitizeRtdbKey(playerId)
    val won = wonAmount.coerceAtLeast(0L)
    val playerFallback = fetchPlayerFallbackJson(safePid)
    val txRes =
      httpRtdbRunTransaction("users/$safePid") { cur ->
        val base = buildSafeUserTxBase(cur, safePid, playerName)
        val currBal = PlayerAuthRules.resolveCoinsBalance(base, playerFallback)
        val currWin = PlayerAuthRules.resolveWinningCoinsBalance(base, playerFallback)
        val nextBal = if (won > 0L) (currBal + won).coerceAtLeast(0L) else currBal.coerceAtLeast(0L)
        // Strict loss reset: whenever balance hits 0 (all coins lost), reset both coins and winningCoins to 0.
        val nextWin =
          when {
            nextBal <= 0L -> 0L
            won > 0L -> (currWin + won).coerceAtLeast(0L)
            else -> currWin.coerceAtLeast(0L)
          }
        base.put("coins", nextBal)
        base.put("liveBalance", nextBal)
        base.put("wallet_coins", nextBal)
        base.put("balance", nextBal)
        base.put("livePoints", nextBal)
        base.put("winningCoins", nextWin)
        base.put("totalWinningCoins", nextWin)
        base.put("winning_coins", nextWin)
        base.put("lastSpinWinningCoins", if (nextBal <= 0L) 0L else won)
        base.put("lastSpinStake", settledStake.coerceAtLeast(0L))
        base.put("lastSpinRoundId", roundNumber)
        base.put("updatedAt", System.currentTimeMillis())
        true to base
      }
    if (txRes is RtdbTxResult.Committed) {
      val committed = txRes.value ?: return
      val nextBal = PlayerAuthRules.readFirstLong(committed, *PlayerAuthRules.COINS_KEYS)
      val nextWin = PlayerAuthRules.readFirstLong(committed, *PlayerAuthRules.WINNING_COINS_KEYS)
      if (nextBal <= 0L || nextWin <= 0L) {
        clearLocalBalanceCacheAsync()
      }
      val nowMs = System.currentTimeMillis()
      val pPatch =
        JSONObject().apply {
          put("coins", nextBal)
          put("liveBalance", nextBal)
          put("wallet_coins", nextBal)
          put("balance", nextBal)
          put("livePoints", nextBal)
          put("winningCoins", nextWin)
          put("totalWinningCoins", nextWin)
          put("winning_coins", nextWin)
          put("lastSpinWinningCoins", if (nextBal <= 0L) 0L else won)
          put("lastSpinStake", settledStake.coerceAtLeast(0L))
          put("lastSpinRoundId", roundNumber)
          put("updatedAt", nowMs)
        }.toString()
      httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json", pPatch)
      if (won > 0L) {
        pushRtdbWalletTransaction(
          playerId = safePid,
          type = WalletTxType.WIN,
          amount = won,
          balanceAfter = nextBal,
          note = "Round #$roundNumber Win (#$winningNumber)",
          tsMs = nowMs,
        )
      }
      _uiState.update { cur ->
        if (cur.effectivePlayerId != playerId && sanitizeRtdbKey(cur.effectivePlayerId) != safePid) {
          return@update cur
        }
        val updatedPlayers =
          if (cur.activePlayerId != null) {
            cur.lmPlayers.map { p ->
              if (p.id == cur.activePlayerId) p.copy(balance = nextBal) else p
            }
          } else cur.lmPlayers
        cur.copy(
          rtdbSyncedLiveBalance = nextBal,
          rtdbSyncedWinningCoins = nextWin,
          profileWalletBalance = if (cur.activePlayerId == null) nextBal else cur.profileWalletBalance,
          lmPlayers = updatedPlayers,
        )
      }
    }
  }

  private suspend fun upsertBetNodeInRtdb(
    playerId: String,
    playerName: String,
    roundNumber: Long,
    meta: BetRtdbMeta,
    addAmount: Long,
    placedAtMs: Long,
  ) {
    if (playerId.isBlank() || addAmount <= 0L) return
    val safePid = sanitizeRtdbKey(playerId)
    val nowMs = System.currentTimeMillis()
    httpRtdbRunTransaction("bets/$safePid/$roundNumber/${meta.suffix}") { cur ->
      if (cur != null && (cur.optString("status", "").equals("settled", ignoreCase = true) || cur.optBoolean("settled", false))) {
        return@httpRtdbRunTransaction false to null
      }
      val prevAmt = cur?.optLong("amount", 0L)?.coerceAtLeast(0L) ?: 0L
      val firstTs = cur?.optLong("timestamp", 0L)?.takeIf { it > 0L } ?: placedAtMs
      val nextObj =
        JSONObject().apply {
          put("betId", meta.suffix)
          put("userId", safePid)
          put("username", playerName.ifBlank { safePid })
          put("roundId", roundNumber)
          put("target", meta.targetStr)
          put("targetType", meta.targetType)
          put("selectedNumber", meta.selectedNumber ?: JSONObject.NULL)
          put("amount", prevAmt + addAmount)
          put("status", "pending")
          put("settled", false)
          put("outcome", "PENDING")
          put("winAmount", 0L)
          put("timestamp", firstTs)
          put("updatedAt", nowMs)
        }
      true to nextObj
    }
  }

  private suspend fun decrementUnsettledBetNodeInRtdb(
    playerId: String,
    roundNumber: Long,
    suffix: String,
    decAmount: Long,
  ): Long {
    if (playerId.isBlank() || decAmount <= 0L) return 0L
    val safePid = sanitizeRtdbKey(playerId)
    var refunded = 0L
    val txRes =
      httpRtdbRunTransaction("bets/$safePid/$roundNumber/$suffix") { cur ->
        if (cur == null) return@httpRtdbRunTransaction false to null
        if (cur.optString("status", "").equals("settled", ignoreCase = true) || cur.optBoolean("settled", false)) {
          return@httpRtdbRunTransaction false to null
        }
        val curAmt = cur.optLong("amount", 0L).coerceAtLeast(0L)
        if (curAmt <= 0L) return@httpRtdbRunTransaction false to null
        val actualDec = minOf(curAmt, decAmount)
        refunded = actualDec
        val rem = (curAmt - actualDec).coerceAtLeast(0L)
        if (rem <= 0L) {
          true to null
        } else {
          val updated = JSONObject(cur.toString()).apply {
            put("amount", rem)
            put("updatedAt", System.currentTimeMillis())
          }
          true to updated
        }
      }
    return if (txRes is RtdbTxResult.Committed) refunded else 0L
  }

  private suspend fun reconcileDeclaredResultsJson(resultsObj: JSONObject) {
    val activePid = _uiState.value.effectivePlayerId.trim()
    if (activePid.isBlank()) return
    val safePid = sanitizeRtdbKey(activePid)
    val userBetsRaw =
      runCatching {
        val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/bets/$safePid.json")
        if (raw.trim().startsWith("{")) JSONObject(raw) else null
      }.getOrNull() ?: return
    val rKeys = resultsObj.keys()
    while (rKeys.hasNext()) {
      val rKey = rKeys.next()
      val rObj = resultsObj.optJSONObject(rKey) ?: continue
      val wNum = rObj.optInt("winningNumber", -1)
      if (wNum !in 0..36) continue
      val rNum =
        rObj.optLong("roundId", rObj.optLong("roundNumber", 0L))
          .takeIf { it > 0L }
          ?: rKey.removePrefix("round_").toLongOrNull()
          ?: continue
      val roundBetsNode = userBetsRaw.optJSONObject(rNum.toString()) ?: continue
      var hasUnsettled = false
      val bKeys = roundBetsNode.keys()
      while (bKeys.hasNext()) {
        val b = roundBetsNode.optJSONObject(bKeys.next()) ?: continue
        val amt = b.optLong("amount", 0L)
        val isSettled = b.optString("status", "").equals("settled", ignoreCase = true) || b.optBoolean("settled", false)
        if (amt > 0L && !isSettled) {
          hasUnsettled = true
          break
        }
      }
      if (hasUnsettled && !settledRtdbRoundNumbers.contains(rNum)) {
        val uiNow = _uiState.value
        if (!uiNow.isSpinning || activeSpinRoundNumber != rNum) {
          settleUserRoundBetsOnceRtdb(rNum, wNum, emptyList())
        }
      }
    }
  }

  private suspend fun settleUserRoundBetsOnceRtdb(
    roundNumber: Long,
    winningNumber: Int,
    fallbackBets: List<SessionBetRecord>,
  ) {
    if (roundNumber <= 0L || winningNumber !in 0..36) return
    val snapshot = _uiState.value
    val activePid = snapshot.effectivePlayerId.trim()
    if (activePid.isBlank()) return
    val safePid = sanitizeRtdbKey(activePid)
    val pname = snapshot.effectivePlayerName.ifBlank { safePid }
    val sessionId = snapshot.currentSessionId

    walletTxMutex.withLock {
      val nowSettled = System.currentTimeMillis()
      val existingRoundObj =
        runCatching {
          val raw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/bets/$safePid/$roundNumber.json")
          if (raw.trim().startsWith("{")) JSONObject(raw) else null
        }.getOrNull() ?: JSONObject()

      val mergedBySuffix = linkedMapOf<String, JSONObject>()
      val existingKeys = existingRoundObj.keys()
      while (existingKeys.hasNext()) {
        val sKey = existingKeys.next()
        val obj = existingRoundObj.optJSONObject(sKey) ?: continue
        mergedBySuffix[sKey] = obj
      }
      fallbackBets
        .filter { it.roundNumber == roundNumber && it.betAmount > 0L }
        .forEach { fb ->
          val suffix =
            if (fb.selectedNumber != null) "num_${fb.selectedNumber}"
            else "out_${fb.betType}"
          if (!mergedBySuffix.containsKey(suffix)) {
            mergedBySuffix[suffix] =
              JSONObject().apply {
                put("betId", suffix)
                put("userId", safePid)
                put("username", pname)
                put("roundId", roundNumber)
                put("target", fb.selectedNumber?.toString() ?: fb.selectedLabel)
                put("targetType", if (fb.selectedNumber != null) "NUM" else fb.betType)
                put("selectedNumber", fb.selectedNumber ?: JSONObject.NULL)
                put("amount", fb.betAmount)
                put("status", "pending")
                put("settled", false)
                put("timestamp", fb.placedAtMs)
              }
          }
        }

      if (mergedBySuffix.isEmpty()) return@withLock

      var settledStake = 0L
      var totalWon = 0L
      val activePatch = JSONObject()
      val flatHistoryPatch = JSONObject()
      val liveBetsPatch = JSONObject()

      for ((suffix, rawBet) in mergedBySuffix) {
        val rawAmt = rawBet.optLong("amount", rawBet.optLong("bet_amount", 0L)).coerceAtLeast(0L)
        if (rawAmt <= 0L) continue
        if (rawBet.optString("status", "").equals("settled", ignoreCase = true) || rawBet.optBoolean("settled", false)) {
          continue
        }
        val txRes =
          httpRtdbRunTransaction("bets/$safePid/$roundNumber/$suffix") { cur ->
            val base = cur ?: rawBet
            if (base.optString("status", "").equals("settled", ignoreCase = true) || base.optBoolean("settled", false)) {
              return@httpRtdbRunTransaction false to null
            }
            val amt = base.optLong("amount", rawAmt).coerceAtLeast(0L)
            if (amt <= 0L) return@httpRtdbRunTransaction false to null
            val tType = base.optString("targetType", base.optString("bet_type", "NUM"))
            val selNum =
              if (base.has("selectedNumber") && !base.isNull("selectedNumber")) {
                base.optInt("selectedNumber", -1).takeIf { it in 0..36 }
              } else null
            val winAmt = calculateWinAmountForRtdbBet(tType, selNum, amt, winningNumber)
            val outcomeStr = if (winAmt > 0L) "WON" else "LOST"
            val updated =
              JSONObject(base.toString()).apply {
                put("betId", suffix)
                put("userId", safePid)
                put("roundId", roundNumber)
                put("amount", amt)
                put("status", "settled")
                put("settled", true)
                put("outcome", outcomeStr)
                put("winAmount", winAmt)
                put("winningNumber", winningNumber)
                put("settledAt", nowSettled)
                put("updatedAt", nowSettled)
              }
            true to updated
          }
        if (txRes is RtdbTxResult.Committed && txRes.value != null) {
          val settledVal = txRes.value
          val finalAmt = settledVal.optLong("amount", rawAmt).coerceAtLeast(0L)
          val finalWin = settledVal.optLong("winAmount", 0L).coerceAtLeast(0L)
          val finalOutcome = if (finalWin > 0L) "WON" else "LOST"
          settledStake += finalAmt
          totalWon += finalWin

          val betKey = "r${roundNumber}_$suffix"
          val liveBetId = "${safePid}_$suffix"
          val placedAtMs = settledVal.optLong("timestamp", nowSettled).takeIf { it > 0L } ?: nowSettled
          val selNum =
            if (settledVal.has("selectedNumber") && !settledVal.isNull("selectedNumber")) {
              settledVal.optInt("selectedNumber", -1).takeIf { it in 0..36 }
            } else null
          val tType =
            settledVal.optString("targetType", if (selNum != null) "NUM" else "OUTSIDE")
          val selLabel =
            if (tType.equals("NUM", ignoreCase = true) && selNum != null) "#$selNum"
            else settledVal.optString("target", suffix)

          if (sessionId.isNotBlank()) {
            val sessPayload =
              JSONObject().apply {
                put("bet_id", betKey)
                put("session_id", sessionId)
                put("user_id", safePid)
                put("userId", safePid)
                put("username", pname)
                put("round_id", roundNumber)
                put("roundId", roundNumber)
                put("selected_number", selNum ?: JSONObject.NULL)
                put("selected_label", selLabel)
                put("bet_type", tType)
                put("bet_amount", finalAmt)
                put("status", "settled")
                put("settled", true)
                put("outcome", finalOutcome)
                put("win_amount", finalWin)
                put("winning_number", winningNumber)
                put("placed_at", placedAtMs)
                put("settled_at", nowSettled)
                put("updated_at", nowSettled)
              }
            activePatch.put(betKey, sessPayload)
          }

          val histRow =
            JSONObject().apply {
              put("betId", liveBetId)
              put("userId", safePid)
              put("username", pname)
              put("roundId", roundNumber)
              put("target", settledVal.optString("target", selLabel))
              put("targetType", tType)
              put("selectedNumber", if (tType.equals("NUM", ignoreCase = true) && selNum != null) selNum else JSONObject.NULL)
              put("amount", finalAmt)
              put("winAmount", finalWin)
              put("status", "settled")
              put("settled", true)
              put("outcome", finalOutcome)
              put("winningNumber", winningNumber)
              put("timestamp", placedAtMs)
              put("settledAt", nowSettled)
            }
          flatHistoryPatch.put(betKey, histRow)
          liveBetsPatch.put(liveBetId, histRow)
        }
      }

      if (settledStake <= 0L && totalWon <= 0L) {
        settledRtdbRoundNumbers.add(roundNumber)
        val synced = fetchRtdbPlayerBalances(activePid)
        if (synced != null) {
          applySyncedBalancesToState(activePid, synced)
        }
        return@withLock
      }

      transactCreditWinningCoinsRtdb(
        playerId = activePid,
        playerName = pname,
        roundNumber = roundNumber,
        winningNumber = winningNumber,
        wonAmount = totalWon,
        settledStake = settledStake,
      )
      settledRtdbRoundNumbers.add(roundNumber)

      if (flatHistoryPatch.length() > 0) {
        httpWriteJsonQueued(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/betHistory/$safePid.json",
          jsonBody = flatHistoryPatch.toString(),
        )
      }
      if (liveBetsPatch.length() > 0) {
        httpWriteJsonQueued(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/liveBets/$roundNumber.json",
          jsonBody = liveBetsPatch.toString(),
        )
      }
      if (sessionId.isNotBlank() && activePatch.length() > 0) {
        val safeSid = sanitizeRtdbKey(sessionId)
        httpWriteJsonQueued(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/active_session_bets/$safeSid.json",
          jsonBody = activePatch.toString(),
        )
        httpWriteJsonQueued(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/bet_history/$safePid/$safeSid.json",
          jsonBody = activePatch.toString(),
        )
      }
    }
  }

  private suspend fun fetchRtdbPlayerBalances(playerId: String): RtdbPlayerBalances? =
    withContext(Dispatchers.IO) {
      val safeId = sanitizeRtdbKey(playerId)
      runCatching {
        val pRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/players/$safeId.json")
        val uRaw = httpGetJson("${ReferralInviteHelper.RTDB_BASE_URL}/users/$safeId.json")
        val pObj = if (pRaw.trim().startsWith("{")) JSONObject(pRaw) else null
        val uObj = if (uRaw.trim().startsWith("{")) JSONObject(uRaw) else null
        if (uObj == null && pObj == null) {
          return@runCatching RtdbPlayerBalances(0L, 0L, 0L, 0L, 0L)
        }
        // Always prioritize users/{userId}/coins & users/{userId}/winningCoins so Console or Admin edits apply immediately.
        val live = PlayerAuthRules.resolveCoinsBalance(uObj, pObj)
        val winCoins = PlayerAuthRules.resolveWinningCoinsBalance(uObj, pObj)
        val added =
          (PlayerAuthRules.readFirstLongOrNull(uObj, "totalAddedBalance", "totalAddedPoints", "totalDeposited")
            ?: PlayerAuthRules.readFirstLongOrNull(pObj, "totalAddedBalance", "totalAddedPoints", "totalDeposited")
            ?: 0L)
            .coerceAtLeast(0L)
        val withdrawn =
          (PlayerAuthRules.readFirstLongOrNull(uObj, "totalWithdrawn", "totalWithdrawnPoints")
            ?: PlayerAuthRules.readFirstLongOrNull(pObj, "totalWithdrawn", "totalWithdrawnPoints")
            ?: 0L)
            .coerceAtLeast(0L)
        val updatedAt = maxOf(uObj?.optLong("updatedAt", 0L) ?: 0L, pObj?.optLong("updatedAt", 0L) ?: 0L)
        RtdbPlayerBalances(
          liveBalance = live,
          totalWinningCoins = winCoins,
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
                "ADD", "DEPOSIT", "REFUND" -> WalletTxType.DEPOSIT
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

  private suspend fun pushRtdbWalletTransaction(
    playerId: String,
    type: WalletTxType,
    amount: Long,
    balanceAfter: Long,
    note: String,
    tsMs: Long,
    typeOverride: String? = null,
  ) {
    if (playerId.isBlank() || amount <= 0L) return
    val safePid = sanitizeRtdbKey(playerId)
    val txId = "tx_${tsMs}_${(typeOverride ?: type.name).lowercase(Locale.US)}_${random.nextInt(900) + 100}"
    val body =
      JSONObject().apply {
        put("txId", txId)
        put("type", typeOverride ?: type.name)
        put("amount", amount)
        put("balanceAfter", balanceAfter)
        put("note", note.take(180))
        put("timestamp", tsMs)
      }.toString()
    httpWriteJsonQueued(
      method = "PUT",
      urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/wallet_transactions/$safePid/$txId.json",
      jsonBody = body,
    )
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

  private fun httpWriteJsonStrict(method: String, urlString: String, jsonBody: String? = null) {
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
      val code = conn.responseCode
      if (code >= 500 || code == 408 || code == 429) {
        throw IOException("Transient HTTP $code")
      }
    } finally {
      conn.disconnect()
    }
  }

  private fun httpWriteJson(method: String, urlString: String, jsonBody: String? = null) {
    httpWriteJsonStrict(method, urlString, jsonBody)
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
    val playerId = snapshot.effectivePlayerId.ifBlank { return }
    val safePid = sanitizeRtdbKey(playerId)
    val safeSid = sanitizeRtdbKey(sessionId)
    val nowMs = System.currentTimeMillis()
    val payloadJson = serializeSessionBetsMap(snapshot.sessionBets, nowMs).toString()

    sessionBetSyncJob?.cancel()
    sessionBetSyncJob =
      safeLaunch(Dispatchers.IO) {
        httpWriteJsonQueued(
          method = "PUT",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/active_session_bets/$safeSid.json",
          jsonBody = payloadJson,
        )
        if (archiveSession && snapshot.sessionBets.isNotEmpty()) {
          httpWriteJsonQueued(
            method = "PATCH",
            urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/bet_history/$safePid/$safeSid.json",
            jsonBody = payloadJson,
          )
        }
      }
  }

  private fun syncLiveBetsToRtdb() {
    val snapshot = _uiState.value
    val playerId = snapshot.effectivePlayerId.ifBlank { return }
    val safePid = sanitizeRtdbKey(playerId)
    val playerName = snapshot.effectivePlayerName
    val roundNum = snapshot.currentRoundNumber
    val nowMs = System.currentTimeMillis()

    data class LiveBetPayload(
      val betId: String,
      val target: String,
      val targetType: String,
      val selectedNumber: Int?,
      val amount: Long,
      val timestamp: Long,
    )

    val desired = mutableListOf<LiveBetPayload>()
    snapshot.numberBets.forEach { (num, amt) ->
      if (num in 0..36 && amt > 0L) {
        val ts = currentRoundPlacedAtTimes["r${roundNum}_num_$num"] ?: nowMs
        desired.add(
          LiveBetPayload(
            betId = "${safePid}_num_$num",
            target = num.toString(),
            targetType = "NUM",
            selectedNumber = num,
            amount = amt,
            timestamp = ts,
          )
        )
      }
    }
    if (snapshot.evenBet > 0L) {
      desired.add(
        LiveBetPayload(
          betId = "${safePid}_out_EVEN",
          target = "EVEN",
          targetType = "EVEN",
          selectedNumber = null,
          amount = snapshot.evenBet,
          timestamp = currentRoundPlacedAtTimes["r${roundNum}_out_EVEN"] ?: nowMs,
        )
      )
    }
    if (snapshot.oddBet > 0L) {
      desired.add(
        LiveBetPayload(
          betId = "${safePid}_out_ODD",
          target = "ODD",
          targetType = "ODD",
          selectedNumber = null,
          amount = snapshot.oddBet,
          timestamp = currentRoundPlacedAtTimes["r${roundNum}_out_ODD"] ?: nowMs,
        )
      )
    }
    if (snapshot.redBet > 0L) {
      desired.add(
        LiveBetPayload(
          betId = "${safePid}_out_RED",
          target = "RED",
          targetType = "RED",
          selectedNumber = null,
          amount = snapshot.redBet,
          timestamp = currentRoundPlacedAtTimes["r${roundNum}_out_RED"] ?: nowMs,
        )
      )
    }
    if (snapshot.blackBet > 0L) {
      desired.add(
        LiveBetPayload(
          betId = "${safePid}_out_BLACK",
          target = "BLACK",
          targetType = "BLACK",
          selectedNumber = null,
          amount = snapshot.blackBet,
          timestamp = currentRoundPlacedAtTimes["r${roundNum}_out_BLACK"] ?: nowMs,
        )
      )
    }
    snapshot.rangeBets.forEach { (grp, amt) ->
      if (amt > 0L) {
        desired.add(
          LiveBetPayload(
            betId = "${safePid}_out_${grp.name}",
            target = "${grp.min}-${grp.max}",
            targetType = grp.name,
            selectedNumber = null,
            amount = amt,
            timestamp = currentRoundPlacedAtTimes["r${roundNum}_out_${grp.name}"] ?: nowMs,
          )
        )
      }
    }

    val desiredIds = desired.map { it.betId }.toSet()
    val tracked = activeLiveBetKeysByRound.getOrPut(roundNum) { mutableSetOf() }
    val staleIds = tracked.filter { it !in desiredIds }
    tracked.clear()
    tracked.addAll(desiredIds)

    liveBetSyncJob?.cancel()
    liveBetSyncJob =
      safeLaunch(Dispatchers.IO) {
        desired.forEach { item ->
          val payload =
            JSONObject().apply {
              put("betId", item.betId)
              put("userId", safePid)
              put("username", playerName)
              put("target", item.target)
              put("targetType", item.targetType)
              put("selectedNumber", item.selectedNumber ?: JSONObject.NULL)
              put("amount", item.amount)
              put("roundId", roundNum)
              put("timestamp", item.timestamp)
              put("updatedAt", nowMs)
              put("status", "PENDING")
              put("winAmount", 0L)
            }.toString()
          httpWriteJsonQueued(
            method = "PUT",
            urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/liveBets/$roundNum/${item.betId}.json",
            jsonBody = payload,
          )
        }
        staleIds.forEach { oldId ->
          httpWriteJsonQueued(
            method = "DELETE",
            urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/liveBets/$roundNum/$oldId.json",
            jsonBody = null,
          )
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
          val nowMs = System.currentTimeMillis()
          roundAnchorEpochMs = nowMs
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
          withContext(Dispatchers.IO) {
            val gPatch =
              JSONObject().apply {
                put("maintenanceMode", maintenanceMode)
                put("maintenanceMessage", safeMessage)
                put("roundDurationSeconds", safeDuration)
                put("startTime", nowMs)
                put("bettingEndTime", nowMs + safeDuration * 1000L)
                put("cycleEndTime", nowMs + (safeDuration + 8) * 1000L)
                put("updatedAt", nowMs)
              }.toString()
            httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/global_game_state.json", gPatch)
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
        rtdbSyncedWinningCoins = null,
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
    val prevPlayerId = state.effectivePlayerId
    val prevSessionId = state.currentSessionId
    val prevBets = state.sessionBets
    currentRoundPlacedAtTimes.clear()
    settledRtdbRoundNumbers.clear()
    soundEngine.playChipClick()
    _uiState.update {
      it.copy(
        activePlayerId = null,
        activePlayerName = "",
        rtdbSyncedLiveBalance = null,
        rtdbSyncedWinningCoins = null,
        rtdbSyncedTotalAdded = null,
        rtdbSyncedTotalWithdrawn = null,
        currentSessionId = "",
        loginTimestampMs = 0L,
        isSpinning = false,
        pendingWinningNumber = null,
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
    viewModelScope.launch {
      if (prevSessionId.isNotBlank() || prevPlayerId.isNotBlank()) {
        archiveAndClearRtdbSession(prevPlayerId, prevSessionId, prevBets)
      }
      playerSessionStore?.clearSession(null)
      onSessionInvalidated(null)
    }
    syncCurrentNumberBetsToCloud()
  }

  fun clearLedgerNotice() {
    _uiState.update { it.copy(ledgerNotice = null) }
  }

  fun createPlayerInLedger(rawUsername: String, rawInitialCoins: String = "0") {
    val state = _uiState.value
    if (state.isLedgerBusy) return
    val trimmed = rawUsername.trim()
    if (trimmed.length !in 2..32) {
      _uiState.update { it.copy(ledgerNotice = state.strings.invalidUsernameMsg) }
      return
    }
    val initialCoins = rawInitialCoins.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val playerId =
      trimmed.lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .ifBlank { "player_${System.currentTimeMillis() % 10000}" }
    if (state.lmPlayers.any { it.id.equals(playerId, ignoreCase = true) || it.username.equals(trimmed, ignoreCase = true) }) {
      _uiState.update { it.copy(ledgerNotice = state.strings.duplicatePlayerMsg) }
      return
    }
    soundEngine.playChipClick()
    _uiState.update { it.copy(isLedgerBusy = true, ledgerNotice = null) }
    viewModelScope.launch {
      if (hasFirestoreAuth) {
        repository.createPlayerInLedger(currentUserId, trimmed)
        if (initialCoins > 0L) {
          repository.adjustPlayerBalance(currentUserId, playerId, initialCoins, isDeposit = true)
        }
      }
      val nowMs = getServerNowMs()
      withContext(Dispatchers.IO) {
        val playerPayload =
          JSONObject().apply {
            put("username", trimmed)
            put("coins", initialCoins)
            put("liveBalance", initialCoins)
            put("wallet_coins", initialCoins)
            put("balance", initialCoins)
            put("livePoints", initialCoins)
            put("winningCoins", 0L)
            put("totalWinningCoins", 0L)
            put("winning_coins", 0L)
            put("totalDeposited", initialCoins)
            put("totalWithdrawn", 0L)
            put("createdAt", nowMs)
            put("updatedAt", nowMs)
          }.toString()
        val userPayload =
          JSONObject().apply {
            put("username", trimmed)
            put("coins", initialCoins)
            put("liveBalance", initialCoins)
            put("wallet_coins", initialCoins)
            put("balance", initialCoins)
            put("livePoints", initialCoins)
            put("winningCoins", 0L)
            put("totalWinningCoins", 0L)
            put("winning_coins", 0L)
            put("totalAddedBalance", initialCoins)
            put("totalWithdrawn", 0L)
            put("updatedAt", nowMs)
          }.toString()
        httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/players/$playerId.json", playerPayload)
        httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/users/$playerId.json", userPayload)
      }
      val createdPlayer =
        com.example.data.LmPlayer(
          id = playerId,
          userId = currentUserId,
          username = trimmed,
          balance = initialCoins,
          totalDeposited = initialCoins,
          totalWithdrawn = 0L,
        )
      _uiState.update { current ->
        val nextList =
          if (current.lmPlayers.any { it.id == playerId }) current.lmPlayers
          else (listOf(createdPlayer) + current.lmPlayers)
        current.copy(
          isLedgerBusy = false,
          lmPlayers = nextList,
          ledgerNotice = String.format(Locale.US, current.strings.playerCreatedTemplate, trimmed),
        )
      }
    }
  }

  fun depositToPlayer(playerId: String, rawAmount: String) {
    val state = _uiState.value
    if (state.isLedgerBusy) return
    val amount = rawAmount.trim().toLongOrNull() ?: 0L
    if (amount <= 0L) {
      _uiState.update { it.copy(ledgerNotice = state.strings.invalidAmountMsg) }
      return
    }
    soundEngine.playChipClick()
    _uiState.update { it.copy(isLedgerBusy = true, ledgerNotice = null) }
    viewModelScope.launch {
      val safePid = sanitizeRtdbKey(playerId)
      val existing = state.lmPlayers.firstOrNull { it.id == playerId }
      val username = existing?.username ?: playerId
      if (hasFirestoreAuth) {
        repository.adjustPlayerBalance(currentUserId, playerId, amount, isDeposit = true)
      }
      val nowMs = getServerNowMs()
      var resolvedBalance = ((existing?.balance ?: 0L) + amount).coerceAtLeast(0L)
      var resolvedDeposited = ((existing?.totalDeposited ?: 0L) + amount).coerceAtLeast(0L)
      withContext(Dispatchers.IO) {
        val playerFallback = fetchPlayerFallbackJson(safePid)
        val txRes =
          httpRtdbRunTransaction("users/$safePid") { cur ->
            val base = buildSafeUserTxBase(cur, safePid, username)
            val currBal = PlayerAuthRules.resolveCoinsBalance(base, playerFallback)
            val currAdded =
              (PlayerAuthRules.readFirstLongOrNull(base, "totalAddedBalance", "totalAddedPoints", "totalDeposited")
                ?: existing?.totalDeposited
                ?: 0L)
                .coerceAtLeast(0L)
            val nextBal = (currBal + amount).coerceAtLeast(0L)
            val nextAdded = (currAdded + amount).coerceAtLeast(0L)
            resolvedBalance = nextBal
            resolvedDeposited = nextAdded
            base.put("coins", nextBal)
            base.put("liveBalance", nextBal)
            base.put("wallet_coins", nextBal)
            base.put("balance", nextBal)
            base.put("livePoints", nextBal)
            base.put("totalAddedBalance", nextAdded)
            base.put("updatedAt", nowMs)
            true to base
          }
        if (txRes !is RtdbTxResult.Committed) {
          val userPatch =
            JSONObject().apply {
              put("coins", resolvedBalance)
              put("liveBalance", resolvedBalance)
              put("wallet_coins", resolvedBalance)
              put("balance", resolvedBalance)
              put("livePoints", resolvedBalance)
              put("totalAddedBalance", resolvedDeposited)
              put("updatedAt", nowMs)
            }.toString()
          httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/users/$safePid.json", userPatch)
        }
        val playerPatch =
          JSONObject().apply {
            put("coins", resolvedBalance)
            put("liveBalance", resolvedBalance)
            put("wallet_coins", resolvedBalance)
            put("balance", resolvedBalance)
            put("livePoints", resolvedBalance)
            put("totalDeposited", resolvedDeposited)
            put("updatedAt", nowMs)
          }.toString()
        httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json", playerPatch)
      }
      _uiState.update { current ->
        val updatedPlayers =
          current.lmPlayers.map {
            if (it.id == playerId) it.copy(balance = resolvedBalance, totalDeposited = resolvedDeposited) else it
          }
        val formattedAdded = RouletteRules.formatRupees(amount).removePrefix("₹")
        val formattedBal = RouletteRules.formatRupees(resolvedBalance).removePrefix("₹")
        val isSelf = current.effectivePlayerId == playerId || sanitizeRtdbKey(current.effectivePlayerId) == safePid
        current.copy(
          isLedgerBusy = false,
          lmPlayers = updatedPlayers,
          rtdbSyncedLiveBalance = if (isSelf) resolvedBalance else current.rtdbSyncedLiveBalance,
          rtdbSyncedTotalAdded = if (isSelf) resolvedDeposited else current.rtdbSyncedTotalAdded,
          ledgerNotice = String.format(Locale.US, current.strings.playerDepositedTemplate, formattedAdded, username, formattedBal),
        )
      }
    }
  }

  fun withdrawFromPlayer(playerId: String, rawAmount: String) {
    val state = _uiState.value
    if (state.isLedgerBusy) return
    val amount = rawAmount.trim().toLongOrNull() ?: 0L
    if (amount <= 0L) {
      _uiState.update { it.copy(ledgerNotice = state.strings.invalidAmountMsg) }
      return
    }
    val existing = state.lmPlayers.firstOrNull { it.id == playerId }
    val currentBal = existing?.balance ?: 0L
    if (currentBal < amount) {
      _uiState.update { it.copy(ledgerNotice = state.strings.insufficientPlayerBalanceMsg) }
      return
    }
    soundEngine.playChipClick()
    _uiState.update { it.copy(isLedgerBusy = true, ledgerNotice = null) }
    viewModelScope.launch {
      val safePid = sanitizeRtdbKey(playerId)
      var resolvedBalance = (currentBal - amount).coerceAtLeast(0L)
      var resolvedWithdrawn = (existing?.totalWithdrawn ?: 0L) + amount
      val username = existing?.username ?: playerId
      if (hasFirestoreAuth) {
        repository.adjustPlayerBalance(currentUserId, playerId, amount, isDeposit = false)
      }
      val nowMs = getServerNowMs()
      withContext(Dispatchers.IO) {
        val playerFallback = fetchPlayerFallbackJson(safePid)
        val txRes =
          httpRtdbRunTransaction("users/$safePid") { cur ->
            val base = buildSafeUserTxBase(cur, safePid, username)
            val liveCurr = PlayerAuthRules.resolveCoinsBalance(base, playerFallback)
            val prevWithdrawn =
              (PlayerAuthRules.readFirstLongOrNull(base, "totalWithdrawn", "totalWithdrawnPoints")
                ?: existing?.totalWithdrawn
                ?: 0L)
                .coerceAtLeast(0L)
            val nextBal = (liveCurr - amount).coerceAtLeast(0L)
            val deducted = minOf(liveCurr, amount)
            val nextWithdrawn = prevWithdrawn + deducted
            resolvedBalance = nextBal
            resolvedWithdrawn = nextWithdrawn
            base.put("coins", nextBal)
            base.put("liveBalance", nextBal)
            base.put("wallet_coins", nextBal)
            base.put("balance", nextBal)
            base.put("livePoints", nextBal)
            base.put("winningCoins", 0L)
            base.put("totalWinningCoins", 0L)
            base.put("winning_coins", 0L)
            base.put("lastSpinWinningCoins", 0L)
            base.put("totalWithdrawn", nextWithdrawn)
            base.put("updatedAt", nowMs)
            true to base
          }
        if (txRes !is RtdbTxResult.Committed) {
          val userPatch =
            JSONObject().apply {
              put("coins", resolvedBalance)
              put("liveBalance", resolvedBalance)
              put("wallet_coins", resolvedBalance)
              put("balance", resolvedBalance)
              put("livePoints", resolvedBalance)
              put("winningCoins", 0L)
              put("totalWinningCoins", 0L)
              put("winning_coins", 0L)
              put("lastSpinWinningCoins", 0L)
              put("totalWithdrawn", resolvedWithdrawn)
              put("updatedAt", nowMs)
            }.toString()
          httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/users/$safePid.json", userPatch)
        }
        val playerPatch =
          JSONObject().apply {
            put("coins", resolvedBalance)
            put("liveBalance", resolvedBalance)
            put("wallet_coins", resolvedBalance)
            put("balance", resolvedBalance)
            put("livePoints", resolvedBalance)
            put("winningCoins", 0L)
            put("totalWinningCoins", 0L)
            put("winning_coins", 0L)
            put("lastSpinWinningCoins", 0L)
            put("totalWithdrawn", resolvedWithdrawn)
            put("updatedAt", nowMs)
          }.toString()
        httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json", playerPatch)
      }
      clearLocalBalanceCacheAsync()
      _uiState.update { current ->
        val updatedPlayers =
          current.lmPlayers.map {
            if (it.id == playerId) it.copy(balance = resolvedBalance, totalWithdrawn = resolvedWithdrawn) else it
          }
        val formattedOut = RouletteRules.formatRupees(amount).removePrefix("₹")
        val formattedBal = RouletteRules.formatRupees(resolvedBalance).removePrefix("₹")
        val isSelf = current.effectivePlayerId == playerId || sanitizeRtdbKey(current.effectivePlayerId) == safePid
        current.copy(
          isLedgerBusy = false,
          lmPlayers = updatedPlayers,
          rtdbSyncedLiveBalance = if (isSelf) resolvedBalance else current.rtdbSyncedLiveBalance,
          rtdbSyncedWinningCoins = if (isSelf) 0L else current.rtdbSyncedWinningCoins,
          rtdbSyncedTotalWithdrawn = if (isSelf) resolvedWithdrawn else current.rtdbSyncedTotalWithdrawn,
          ledgerNotice = String.format(Locale.US, current.strings.playerWithdrawnTemplate, formattedOut, username, formattedBal),
        )
      }
    }
  }

  fun settlePlayerToZero(playerId: String) {
    val state = _uiState.value
    if (state.isLedgerBusy) return
    val existing = state.lmPlayers.firstOrNull { it.id == playerId }
    val currentBal = existing?.balance ?: 0L
    if (currentBal <= 0L) {
      _uiState.update { it.copy(ledgerNotice = state.strings.alreadyZeroMsg) }
      return
    }
    soundEngine.playChipClick()
    _uiState.update { it.copy(isLedgerBusy = true, ledgerNotice = null) }
    viewModelScope.launch {
      val safePid = sanitizeRtdbKey(playerId)
      var resolvedWithdrawn = (existing?.totalWithdrawn ?: 0L) + currentBal
      var settledAmt = currentBal
      val username = existing?.username ?: playerId
      if (hasFirestoreAuth) {
        repository.clearAndSettleToZero(currentUserId, playerId)
      }
      val nowMs = getServerNowMs()
      withContext(Dispatchers.IO) {
        val playerFallback = fetchPlayerFallbackJson(safePid)
        val txRes =
          httpRtdbRunTransaction("users/$safePid") { cur ->
            val base = buildSafeUserTxBase(cur, safePid, username)
            val liveCurr = PlayerAuthRules.resolveCoinsBalance(base, playerFallback)
            val prevWithdrawn =
              (PlayerAuthRules.readFirstLongOrNull(base, "totalWithdrawn", "totalWithdrawnPoints")
                ?: existing?.totalWithdrawn
                ?: 0L)
                .coerceAtLeast(0L)
            settledAmt = liveCurr
            val nextWithdrawn = prevWithdrawn + liveCurr
            resolvedWithdrawn = nextWithdrawn
            base.put("coins", 0L)
            base.put("liveBalance", 0L)
            base.put("wallet_coins", 0L)
            base.put("balance", 0L)
            base.put("livePoints", 0L)
            base.put("winningCoins", 0L)
            base.put("totalWinningCoins", 0L)
            base.put("winning_coins", 0L)
            base.put("lastSpinWinningCoins", 0L)
            base.put("totalWithdrawn", nextWithdrawn)
            base.put("updatedAt", nowMs)
            true to base
          }
        if (txRes !is RtdbTxResult.Committed) {
          val userPatch =
            JSONObject().apply {
              put("coins", 0L)
              put("liveBalance", 0L)
              put("wallet_coins", 0L)
              put("balance", 0L)
              put("livePoints", 0L)
              put("winningCoins", 0L)
              put("totalWinningCoins", 0L)
              put("winning_coins", 0L)
              put("lastSpinWinningCoins", 0L)
              put("totalWithdrawn", resolvedWithdrawn)
              put("updatedAt", nowMs)
            }.toString()
          httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/users/$safePid.json", userPatch)
        }
        val playerPatch =
          JSONObject().apply {
            put("coins", 0L)
            put("liveBalance", 0L)
            put("wallet_coins", 0L)
            put("balance", 0L)
            put("livePoints", 0L)
            put("winningCoins", 0L)
            put("totalWinningCoins", 0L)
            put("winning_coins", 0L)
            put("lastSpinWinningCoins", 0L)
            put("totalWithdrawn", resolvedWithdrawn)
            put("updatedAt", nowMs)
          }.toString()
        httpWriteJsonQueued("PATCH", "${ReferralInviteHelper.RTDB_BASE_URL}/players/$safePid.json", playerPatch)
      }
      clearLocalBalanceCacheAsync()
      _uiState.update { current ->
        val updatedPlayers =
          current.lmPlayers.map {
            if (it.id == playerId) it.copy(balance = 0L, totalWithdrawn = resolvedWithdrawn) else it
          }
        val formattedPaid = RouletteRules.formatRupees(settledAmt).removePrefix("₹")
        val isSelf = current.effectivePlayerId == playerId || sanitizeRtdbKey(current.effectivePlayerId) == safePid
        current.copy(
          isLedgerBusy = false,
          lmPlayers = updatedPlayers,
          rtdbSyncedLiveBalance = if (isSelf) 0L else current.rtdbSyncedLiveBalance,
          rtdbSyncedWinningCoins = if (isSelf) 0L else current.rtdbSyncedWinningCoins,
          rtdbSyncedTotalWithdrawn = if (isSelf) resolvedWithdrawn else current.rtdbSyncedTotalWithdrawn,
          ledgerNotice = String.format(Locale.US, current.strings.playerSettledTemplate, formattedPaid, username),
        )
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
