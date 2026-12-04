package com.example.admin.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.NumberFormat
import java.util.Locale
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

data class AdminGameSettings(
  val gameEnabled: Boolean = true,
  val maintenanceMode: Boolean = false,
  val maintenanceMessage: String = "",
  val roundDurationSeconds: Int = 30,
  val mode: String = "AUTO",
  val forcedWinningNumber: Int? = null,
  val roundNumber: Long = 1L,
  val roundStartedAtMs: Long = System.currentTimeMillis(),
)

data class AdminAppRelease(
  val latestApkUrl: String = "",
  val appVersion: String = "v1.0",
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
  val lastActiveMs: Long = 0L,
  val createdAtMs: Long = 0L,
  val updatedAtMs: Long = 0L,
)

data class AdminRoundBet(
  val id: String,
  val playerId: String,
  val playerName: String,
  val number: Int,
  val amount: Long,
  val roundNumber: Long,
)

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

data class AdminSnapshot(
  val settings: AdminGameSettings = AdminGameSettings(),
  val appRelease: AdminAppRelease = AdminAppRelease(),
  val players: List<AdminPlayer> = emptyList(),
  val roundBets: List<AdminRoundBet> = emptyList(),
  val recentSpins: List<AdminSpinRecord> = emptyList(),
)

object AdminDomainRules {
  const val LIVE_THRESHOLD_MS = 25_000L
  private val RED_NUMBERS =
    setOf(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)
  private val indiaLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()

  fun getColor(number: Int): NumberColor =
    when {
      number == 0 -> NumberColor.GREEN
      number in RED_NUMBERS -> NumberColor.RED
      else -> NumberColor.BLACK
    }

  fun formatRupees(amount: Long): String {
    val formatter = NumberFormat.getNumberInstance(indiaLocale)
    return "₹${formatter.format(amount)}"
  }

  fun derivePlayerId(username: String): String {
    return username
      .trim()
      .lowercase(Locale.US)
      .replace(Regex("[^a-z0-9_-]+"), "_")
      .trim('_')
      .take(64)
  }

  fun isPlayerLive(lastActiveMs: Long, nowMs: Long): Boolean {
    if (lastActiveMs <= 0L) return false
    val diff = nowMs - lastActiveMs
    return diff in -5_000L..LIVE_THRESHOLD_MS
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
  ): List<NumberBetSummary> {
    val active = bets.filter { it.roundNumber == currentRoundNumber && it.amount > 0L }
    if (active.isEmpty()) return emptyList()
    return active
      .groupBy { it.number }
      .map { (number, entries) ->
        NumberBetSummary(
          number = number,
          totalAmount = entries.sumOf { it.amount },
          bettorCount = entries.map { it.playerId }.distinct().size,
        )
      }
      .sortedWith(compareByDescending<NumberBetSummary> { it.totalAmount }.thenBy { it.number })
      .take(3)
  }

  fun computeLiveBalance(
    totalAddedBalance: Long,
    totalWithdrawn: Long,
    gameNetDelta: Long = 0L,
  ): Long = (totalAddedBalance - totalWithdrawn + gameNetDelta).coerceAtLeast(0L)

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
        val payload =
          JSONObject().apply {
            put("gameEnabled", gameEnabled)
            put("maintenanceMode", maintenanceMode)
            put("maintenanceMessage", maintenanceMessage.trim().take(200))
            put("roundDurationSeconds", roundDurationSeconds.coerceIn(10, 300))
            put("updatedAt", System.currentTimeMillis())
          }
        httpRequest("PATCH", buildEndpoint(dbUrl, "settings/liveRound", authToken), payload.toString())
        Unit
      }
    }

  suspend fun pushForcedNumber(
    dbUrl: String,
    authToken: String,
    forcedNumber: Int?,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (dbUrl.isBlank()) return@runCatching
        val payload =
          JSONObject().apply {
            if (forcedNumber == null) {
              put("mode", "AUTO")
              put("forcedWinningNumber", JSONObject.NULL)
            } else {
              put("mode", "LOCKED")
              put("forcedWinningNumber", forcedNumber.coerceIn(0, 36))
            }
            put("updatedAt", System.currentTimeMillis())
          }
        httpRequest("PATCH", buildEndpoint(dbUrl, "settings/liveRound", authToken), payload.toString())
        Unit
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
        val payload = serializePlayer(player)
        httpRequest(
          "PUT",
          buildEndpoint(dbUrl, "players/${player.id}", authToken),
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
        throw IllegalStateException("Firebase HTTP $code: ${text.take(140)}")
      }
      text
    } finally {
      conn.disconnect()
    }
  }

  private fun parseSnapshotJson(root: JSONObject): AdminSnapshot {
    val settingsRoot = root.optJSONObject("settings")
    val sObj = settingsRoot?.optJSONObject("liveRound") ?: settingsRoot
    val settings =
      if (sObj != null) {
        val forcedRaw =
          if (sObj.has("forcedWinningNumber") && !sObj.isNull("forcedWinningNumber")) {
            sObj.optInt("forcedWinningNumber", -1).takeIf { it in 0..36 }
          } else null
        AdminGameSettings(
          gameEnabled = sObj.optBoolean("gameEnabled", true),
          maintenanceMode = sObj.optBoolean("maintenanceMode", false),
          maintenanceMessage = sObj.optString("maintenanceMessage", ""),
          roundDurationSeconds = sObj.optInt("roundDurationSeconds", 30).coerceIn(10, 300),
          mode = sObj.optString("mode", "AUTO"),
          forcedWinningNumber = forcedRaw,
          roundNumber = sObj.optLong("roundNumber", 1L).coerceAtLeast(1L),
          roundStartedAtMs =
            sObj.optLong("roundStartedAt", System.currentTimeMillis()).takeIf { it > 0L }
              ?: System.currentTimeMillis(),
        )
      } else {
        AdminGameSettings()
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

    val players = mutableListOf<AdminPlayer>()
    val playersObj = root.optJSONObject("players")
    if (playersObj != null) {
      val keys = playersObj.keys()
      while (keys.hasNext()) {
        val id = keys.next()
        val p = playersObj.optJSONObject(id) ?: continue
        val usernameVal = p.optString("username", p.optString("name", id)).ifBlank { id }
        val nameVal = p.optString("name", usernameVal).ifBlank { usernameVal }
        val userIdVal = p.optString("userId", id).ifBlank { id }
        val addedVal =
          (if (p.has("totalAddedBalance")) p.optLong("totalAddedBalance", 0L)
          else p.optLong("totalDeposited", 0L)).coerceAtLeast(0L)
        val withdrawnVal = p.optLong("totalWithdrawn", 0L).coerceAtLeast(0L)
        val liveVal =
          when {
            p.has("liveBalance") -> p.optLong("liveBalance", 0L)
            p.has("balance") -> p.optLong("balance", 0L)
            else -> AdminDomainRules.computeLiveBalance(addedVal, withdrawnVal)
          }.coerceAtLeast(0L)
        players.add(
          AdminPlayer(
            id = id,
            username = usernameVal,
            userId = userIdVal,
            name = nameVal,
            password = p.optString("password", ""),
            passwordHash = p.optString("passwordHash", ""),
            passwordSalt = p.optString("passwordSalt", ""),
            balance = liveVal,
            liveBalance = liveVal,
            totalDeposited = addedVal,
            totalAddedBalance = addedVal,
            totalWithdrawn = withdrawnVal,
            lastActiveMs = p.optLong("lastActive", 0L).coerceAtLeast(0L),
            createdAtMs = p.optLong("createdAt", 0L).coerceAtLeast(0L),
            updatedAtMs = p.optLong("updatedAt", 0L).coerceAtLeast(0L),
          )
        )
      }
    }
    players.sortByDescending { it.createdAtMs }

    val roundBets = mutableListOf<AdminRoundBet>()
    val betsObj = root.optJSONObject("current_round_bets")
    if (betsObj != null) {
      val keys = betsObj.keys()
      while (keys.hasNext()) {
        val id = keys.next()
        val b = betsObj.optJSONObject(id) ?: continue
        roundBets.add(
          AdminRoundBet(
            id = id,
            playerId = b.optString("playerId", id),
            playerName = b.optString("playerName", "Player"),
            number = b.optInt("number", 0).coerceIn(0, 36),
            amount = b.optLong("amount", 0L).coerceAtLeast(0L),
            roundNumber = b.optLong("roundNumber", settings.roundNumber),
          )
        )
      }
    }

    val recentSpins = mutableListOf<AdminSpinRecord>()
    val spinsObj = root.optJSONObject("spins") ?: root.optJSONObject("recent_spins")
    if (spinsObj != null) {
      val keys = spinsObj.keys()
      while (keys.hasNext()) {
        val id = keys.next()
        val sp = spinsObj.optJSONObject(id) ?: continue
        recentSpins.add(
          AdminSpinRecord(
            id = id,
            winningNumber = sp.optInt("winningNumber", 0).coerceIn(0, 36),
            roundNumber = sp.optLong("roundNumber", 1L),
            totalBet = sp.optLong("totalBet", 0L).coerceAtLeast(0L),
            payoutWon = sp.optLong("payoutWon", 0L).coerceAtLeast(0L),
            playerName = sp.optString("playerName", "Player"),
            createdAtMs = sp.optLong("createdAt", 0L),
          )
        )
      }
    } else {
      val spinsArr = root.optJSONArray("recent_spins")
      if (spinsArr != null) {
        for (i in 0 until spinsArr.length()) {
          val sp = spinsArr.optJSONObject(i) ?: continue
          recentSpins.add(
            AdminSpinRecord(
              id = "spin_$i",
              winningNumber = sp.optInt("winningNumber", 0).coerceIn(0, 36),
              roundNumber = sp.optLong("roundNumber", 1L),
              totalBet = sp.optLong("totalBet", 0L).coerceAtLeast(0L),
              payoutWon = sp.optLong("payoutWon", 0L).coerceAtLeast(0L),
              playerName = sp.optString("playerName", "Player"),
              createdAtMs = sp.optLong("createdAt", 0L),
            )
          )
        }
      }
    }
    recentSpins.sortByDescending { it.createdAtMs }

    return AdminSnapshot(
      settings = settings,
      appRelease = release,
      players = players,
      roundBets = roundBets,
      recentSpins = recentSpins.take(20),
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
      put("liveBalance", p.liveBalance)
      put("balance", p.liveBalance)
      put("totalAddedBalance", p.totalAddedBalance)
      put("totalDeposited", p.totalAddedBalance)
      put("totalWithdrawn", p.totalWithdrawn)
      put("lastActive", p.lastActiveMs)
      put("createdAt", p.createdAtMs)
      put("updatedAt", p.updatedAtMs)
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
        } else {
          put("forcedWinningNumber", JSONObject.NULL)
        }
        put("roundNumber", snapshot.settings.roundNumber)
        put("roundStartedAt", snapshot.settings.roundStartedAtMs)
      }
    val appRelObj =
      JSONObject().apply {
        put("latestApkUrl", snapshot.appRelease.latestApkUrl)
        put("appVersion", snapshot.appRelease.appVersion)
      }
    root.put(
      "settings",
      JSONObject().apply {
        put("liveRound", liveRoundObj)
        put("appRelease", appRelObj)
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
    return root
  }
}
