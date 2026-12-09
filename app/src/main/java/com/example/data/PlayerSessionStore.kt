package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.ReferralInviteHelper
import com.example.model.RouletteRules
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val Context.playerSessionDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "lm_player_session_prefs")

data class PlayerSession(
  val playerId: String = "",
  val username: String = "",
  val sessionId: String = "",
  val loginTimestampMs: Long = 0L,
  val initialBalance: Long = 0L,
  val initialWinningCoins: Long = 0L,
  val initialAdded: Long = 0L,
  val initialWithdrawn: Long = 0L,
  val referralCode: String = "",
  val forcedLogoutNotice: String? = null,
) {
  val isLoggedIn: Boolean
    get() = playerId.isNotBlank() && sessionId.isNotBlank()
}

data class PlayerPreferences(
  val languageCode: String = AppLanguage.ENGLISH.code,
  val muted: Boolean = false,
)

object PlayerAuthRules {
  const val MISSING_FIELDS_MSG = "Please enter both Login ID / Username and Password."
  const val INVALID_CREDENTIALS_MSG = "Invalid User ID or Password. Contact Admin for an account."
  const val BLOCKED_ACCOUNT_MSG = "Account is Blocked/Inactive! Contact Admin to activate this User ID."

  val COINS_KEYS = arrayOf("coins", "liveBalance", "wallet_coins", "balance", "livePoints")
  val WINNING_COINS_KEYS = arrayOf("winningCoins", "totalWinningCoins", "winning_coins")

  fun derivePlayerId(rawUserId: String): String =
    rawUserId
      .trim()
      .lowercase(Locale.US)
      .replace(Regex("[^a-z0-9_-]+"), "_")
      .trim('_')
      .take(64)

  fun sha256Hex(password: String, saltHex: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest("$saltHex:$password".toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
  }

  fun verifyPassword(
    enteredPassword: String,
    storedPasswordHash: String,
    storedPasswordSalt: String,
    storedPlainPassword: String,
  ): Boolean {
    if (enteredPassword.isEmpty()) return false
    if (storedPasswordHash.isNotBlank()) {
      val candidate = sha256Hex(enteredPassword, storedPasswordSalt)
      if (candidate.equals(storedPasswordHash.trim(), ignoreCase = true)) {
        return true
      }
    }
    return storedPlainPassword.isNotEmpty() && storedPlainPassword == enteredPassword
  }

  fun verifyPlayerRecordPassword(record: JSONObject, enteredPassword: String): Boolean =
    verifyPassword(
      enteredPassword = enteredPassword,
      storedPasswordHash = record.optString("passwordHash", ""),
      storedPasswordSalt = record.optString("passwordSalt", ""),
      storedPlainPassword = record.optString("password", ""),
    )

  fun isFlagsBlocked(
    isBlocked: Boolean,
    hasIsActiveCamel: Boolean,
    isActiveCamel: Boolean,
    hasIsActiveSnake: Boolean,
    isActiveSnake: Boolean,
  ): Boolean {
    if (isBlocked) return true
    if (hasIsActiveSnake && !isActiveSnake) return true
    if (hasIsActiveCamel && !isActiveCamel) return true
    return false
  }

  fun isRecordBlocked(record: JSONObject): Boolean =
    isFlagsBlocked(
      isBlocked = record.optBoolean("isBlocked", false),
      hasIsActiveCamel = record.has("isActive"),
      isActiveCamel = record.optBoolean("isActive", true),
      hasIsActiveSnake = record.has("is_active"),
      isActiveSnake = record.optBoolean("is_active", true),
    )

  fun mergePlayerNodes(pObj: JSONObject?, uObj: JSONObject?): JSONObject? {
    if (pObj == null && uObj == null) return null
    if (uObj == null) return JSONObject(pObj.toString())
    if (pObj == null) return JSONObject(uObj.toString())
    val pUpdated = pObj.optLong("updatedAt", 0L)
    val uUpdated = uObj.optLong("updatedAt", 0L)
    // Prefer users/{userId} whenever timestamps tie or users is newer so direct coins updates apply immediately.
    val base = if (uUpdated >= pUpdated) pObj else uObj
    val overrideObj = if (uUpdated >= pUpdated) uObj else pObj
    val merged = JSONObject(base.toString())
    val keys = overrideObj.keys()
    while (keys.hasNext()) {
      val key = keys.next()
      merged.put(key, overrideObj.get(key))
    }
    return merged
  }

  fun readFirstLong(record: JSONObject, vararg keys: String): Long {
    for (key in keys) {
      if (record.has(key) && !record.isNull(key)) {
        return record.optLong(key, 0L).coerceAtLeast(0L)
      }
    }
    return 0L
  }

  fun readFirstLongOrNull(record: JSONObject?, vararg keys: String): Long? {
    if (record == null) return null
    for (key in keys) {
      if (record.has(key) && !record.isNull(key)) {
        return record.optLong(key, 0L).coerceAtLeast(0L)
      }
    }
    return null
  }

  fun resolveCoinsBalance(uObj: JSONObject?, pObj: JSONObject?): Long =
    (readFirstLongOrNull(uObj, *COINS_KEYS)
      ?: readFirstLongOrNull(pObj, *COINS_KEYS)
      ?: 0L)
      .coerceAtLeast(0L)

  fun resolveWinningCoinsBalance(uObj: JSONObject?, pObj: JSONObject?): Long =
    (readFirstLongOrNull(uObj, *WINNING_COINS_KEYS)
      ?: readFirstLongOrNull(pObj, *WINNING_COINS_KEYS)
      ?: 0L)
      .coerceAtLeast(0L)
}

class PlayerSessionStore(context: Context) {
  private val appContext = context.applicationContext
  private val dataStore = appContext.playerSessionDataStore
  private val random = SecureRandom()

  // Strict mandatory login: never auto-populate a saved logged-in session across app restarts.
  val sessionFlow: Flow<PlayerSession> =
    dataStore.data
      .catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
      }
      .map { prefs ->
        PlayerSession(
          forcedLogoutNotice = prefs[KEY_LOGOUT_NOTICE],
        )
      }

  val preferencesFlow: Flow<PlayerPreferences> =
    dataStore.data
      .catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
      }
      .map { prefs ->
        PlayerPreferences(
          languageCode = prefs[KEY_LANGUAGE_CODE] ?: AppLanguage.ENGLISH.code,
          muted = prefs[KEY_MUTED] ?: false,
        )
      }

  suspend fun authenticateWithAdminCreatedRecord(
    rawUserId: String,
    rawPassword: String,
  ): Result<PlayerSession> =
    withContext(Dispatchers.IO) {
      val trimmedId = rawUserId.trim()
      if (trimmedId.isEmpty() || rawPassword.isEmpty()) {
        return@withContext Result.failure(IllegalArgumentException(PlayerAuthRules.MISSING_FIELDS_MSG))
      }
      val derivedPid = PlayerAuthRules.derivePlayerId(trimmedId)
      if (derivedPid.isEmpty()) {
        return@withContext Result.failure(IllegalArgumentException(PlayerAuthRules.INVALID_CREDENTIALS_MSG))
      }

      var resolvedPid = derivedPid
      var pObj: JSONObject? = null
      var uObj: JSONObject? = null
      var pNetworkErr: Throwable? = null
      var uNetworkErr: Throwable? = null

      try {
        pObj = fetchJsonObject("${ReferralInviteHelper.RTDB_BASE_URL}/players/$derivedPid.json")
      } catch (e: Throwable) {
        pNetworkErr = e
      }
      try {
        uObj = fetchJsonObject("${ReferralInviteHelper.RTDB_BASE_URL}/users/$derivedPid.json")
      } catch (e: Throwable) {
        uNetworkErr = e
      }

      var merged = PlayerAuthRules.mergePlayerNodes(pObj, uObj)

      if (merged == null && (pNetworkErr == null || uNetworkErr == null)) {
        val fallbackMatch = findMatchingPlayerFallback(trimmedId, derivedPid)
        if (fallbackMatch != null) {
          resolvedPid = fallbackMatch.first
          merged = fallbackMatch.second
        }
      }

      if (merged == null) {
        if (pNetworkErr != null && uNetworkErr != null) {
          return@withContext Result.failure(
            IllegalStateException("Network error connecting to server. Please check your connection.")
          )
        }
        return@withContext Result.failure(IllegalArgumentException(PlayerAuthRules.INVALID_CREDENTIALS_MSG))
      }

      if (PlayerAuthRules.isRecordBlocked(merged)) {
        return@withContext Result.failure(IllegalStateException(PlayerAuthRules.BLOCKED_ACCOUNT_MSG))
      }

      if (!PlayerAuthRules.verifyPlayerRecordPassword(merged, rawPassword)) {
        return@withContext Result.failure(IllegalArgumentException(PlayerAuthRules.INVALID_CREDENTIALS_MSG))
      }

      val nowMs = System.currentTimeMillis()
      val newSessionId =
        RouletteRules.generateSessionId(
          playerId = resolvedPid,
          nowEpochMs = nowMs,
          suffix = (1000 + random.nextInt(9000)).toString(),
        )
      val oldSessionId = merged.optString("current_session_id", "").trim()
      if (oldSessionId.isNotBlank() && oldSessionId != newSessionId) {
        runCatching {
          val oldBetsRaw =
            httpGetRaw("${ReferralInviteHelper.RTDB_BASE_URL}/active_session_bets/$oldSessionId.json")
          if (oldBetsRaw.trim().startsWith("{")) {
            httpWriteRaw(
              method = "PATCH",
              urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/bet_history/$resolvedPid/$oldSessionId.json",
              body = oldBetsRaw,
            )
          }
          httpWriteRaw(
            method = "DELETE",
            urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/active_session_bets/$oldSessionId.json",
            body = null,
          )
        }
      }

      val displayName =
        merged.optString("username", merged.optString("name", trimmedId))
          .trim()
          .ifBlank { trimmedId }
      val effectiveUserNode = uObj ?: merged
      val liveBalance = PlayerAuthRules.resolveCoinsBalance(effectiveUserNode, pObj)
      val winningCoins = PlayerAuthRules.resolveWinningCoinsBalance(effectiveUserNode, pObj)
      val totalAdded =
        (PlayerAuthRules.readFirstLongOrNull(effectiveUserNode, "totalAddedBalance", "totalAddedPoints", "totalDeposited")
          ?: PlayerAuthRules.readFirstLongOrNull(pObj, "totalAddedBalance", "totalAddedPoints", "totalDeposited")
          ?: 0L)
          .coerceAtLeast(0L)
      val totalWithdrawn =
        (PlayerAuthRules.readFirstLongOrNull(effectiveUserNode, "totalWithdrawn", "totalWithdrawnPoints")
          ?: PlayerAuthRules.readFirstLongOrNull(pObj, "totalWithdrawn", "totalWithdrawnPoints")
          ?: 0L)
          .coerceAtLeast(0L)
      val referralCode =
        merged.optString("referral_code", merged.optString("referralCode", "")).trim()

      // Clear any stale locally cached wallet balance before starting the live session.
      clearCachedBalancesLocal()

      val sessionPatch =
        JSONObject().apply {
          put("userId", merged.optString("userId", resolvedPid).ifBlank { resolvedPid })
          put("name", merged.optString("name", displayName).ifBlank { displayName })
          put("username", displayName)
          put("coins", liveBalance)
          put("liveBalance", liveBalance)
          put("wallet_coins", liveBalance)
          put("balance", liveBalance)
          put("livePoints", liveBalance)
          put("winningCoins", winningCoins)
          put("totalWinningCoins", winningCoins)
          put("winning_coins", winningCoins)
          put("role", merged.optString("role", "user").ifBlank { "user" })
          put("is_active", true)
          put("isActive", true)
          put("current_session_id", newSessionId)
          put("login_timestamp", nowMs)
          put("isLoggedIn", true)
          put("lastActive", nowMs)
          put("updatedAt", nowMs)
        }.toString()

      runCatching {
        httpWriteRaw(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/players/$resolvedPid.json",
          body = sessionPatch,
        )
      }
      runCatching {
        httpWriteRaw(
          method = "PATCH",
          urlString = "${ReferralInviteHelper.RTDB_BASE_URL}/users/$resolvedPid.json",
          body = sessionPatch,
        )
      }

      val session =
        PlayerSession(
          playerId = resolvedPid,
          username = displayName,
          sessionId = newSessionId,
          loginTimestampMs = nowMs,
          initialBalance = liveBalance,
          initialWinningCoins = winningCoins,
          initialAdded = totalAdded,
          initialWithdrawn = totalWithdrawn,
          referralCode = referralCode,
          forcedLogoutNotice = null,
        )
      saveSession(session)
      Result.success(session)
    }

  suspend fun clearCachedBalancesLocal() {
    runCatching {
      dataStore.edit { prefs ->
        prefs.remove(KEY_LAST_LIVE_BALANCE)
        prefs.remove(KEY_LAST_TOTAL_ADDED)
        prefs.remove(KEY_LAST_TOTAL_WITHDRAWN)
      }
    }
    val prefNames = listOf(
      "${appContext.packageName}_preferences",
      "lm_prefs",
      "app_prefs",
      "user_prefs",
      "player_prefs",
      "auth_prefs",
      "wallet_prefs",
    )
    prefNames.forEach { prefName ->
      runCatching {
        appContext.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit().apply {
          remove("coins")
          remove("winningCoins")
          remove("winning_coins")
          remove("wallet_coins")
          remove("liveBalance")
          remove("livePoints")
          remove("balance")
          remove("walletBalance")
          remove("totalWinningCoins")
          remove("lm_last_live_balance")
          apply()
        }
      }
    }
  }

  // Do not persist player login tokens across app restarts; clear any old auto-login state.
  suspend fun saveSession(session: PlayerSession) {
    dataStore.edit { prefs ->
      prefs.remove(KEY_PLAYER_ID)
      prefs.remove(KEY_PLAYER_NAME)
      prefs.remove(KEY_SESSION_ID)
      prefs.remove(KEY_LOGIN_TIMESTAMP)
      prefs.remove(KEY_LAST_LIVE_BALANCE)
      prefs.remove(KEY_LAST_TOTAL_ADDED)
      prefs.remove(KEY_LAST_TOTAL_WITHDRAWN)
      prefs.remove(KEY_REFERRAL_CODE)
      prefs.remove(KEY_LOGOUT_NOTICE)
    }
  }

  suspend fun clearSavedAutoLoginOnLaunch(context: Context): String? {
    val appCtx = context.applicationContext
    val notice = runCatching { dataStore.data.first()[KEY_LOGOUT_NOTICE] }.getOrNull()
    dataStore.edit { prefs ->
      prefs.remove(KEY_PLAYER_ID)
      prefs.remove(KEY_PLAYER_NAME)
      prefs.remove(KEY_SESSION_ID)
      prefs.remove(KEY_LOGIN_TIMESTAMP)
      prefs.remove(KEY_LAST_LIVE_BALANCE)
      prefs.remove(KEY_LAST_TOTAL_ADDED)
      prefs.remove(KEY_LAST_TOTAL_WITHDRAWN)
      prefs.remove(KEY_REFERRAL_CODE)
    }
    val prefNames = listOf(
      "${appCtx.packageName}_preferences",
      "lm_prefs",
      "app_prefs",
      "user_prefs",
      "player_prefs",
      "auth_prefs",
      "wallet_prefs",
    )
    prefNames.forEach { prefName ->
      runCatching {
        appCtx.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit().clear().apply()
      }
    }
    runCatching { Firebase.auth.signOut() }
    return notice
  }

  suspend fun clearSession(notice: String? = null) {
    dataStore.edit { prefs ->
      prefs.remove(KEY_PLAYER_ID)
      prefs.remove(KEY_PLAYER_NAME)
      prefs.remove(KEY_SESSION_ID)
      prefs.remove(KEY_LOGIN_TIMESTAMP)
      prefs.remove(KEY_LAST_LIVE_BALANCE)
      prefs.remove(KEY_LAST_TOTAL_ADDED)
      prefs.remove(KEY_LAST_TOTAL_WITHDRAWN)
      prefs.remove(KEY_REFERRAL_CODE)
      if (!notice.isNullOrBlank()) {
        prefs[KEY_LOGOUT_NOTICE] = notice
      } else {
        prefs.remove(KEY_LOGOUT_NOTICE)
      }
    }
    clearCachedBalancesLocal()
    runCatching { Firebase.auth.signOut() }
  }

  suspend fun clearLogoutNotice() {
    dataStore.edit { prefs -> prefs.remove(KEY_LOGOUT_NOTICE) }
  }

  suspend fun savePreferences(language: AppLanguage, muted: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_LANGUAGE_CODE] = language.code
      prefs[KEY_MUTED] = muted
    }
  }

  private fun findMatchingPlayerFallback(
    rawUserId: String,
    derivedPid: String,
  ): Pair<String, JSONObject>? {
    val playersAll = runCatching { fetchJsonObject("${ReferralInviteHelper.RTDB_BASE_URL}/players.json") }.getOrNull()
    val usersAll = runCatching { fetchJsonObject("${ReferralInviteHelper.RTDB_BASE_URL}/users.json") }.getOrNull()
    val candidates = LinkedHashMap<String, JSONObject>()

    fun collectMatches(root: JSONObject?) {
      if (root == null) return
      val keys = root.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val obj = root.optJSONObject(k) ?: continue
        val uId = obj.optString("userId", "").trim()
        val uname = obj.optString("username", "").trim()
        val name = obj.optString("name", "").trim()
        val matches =
          k.equals(rawUserId, ignoreCase = true) ||
            k.equals(derivedPid, ignoreCase = true) ||
            uId.equals(rawUserId, ignoreCase = true) ||
            uId.equals(derivedPid, ignoreCase = true) ||
            uname.equals(rawUserId, ignoreCase = true) ||
            name.equals(rawUserId, ignoreCase = true)
        if (matches) {
          candidates[k] = PlayerAuthRules.mergePlayerNodes(candidates[k], obj) ?: obj
        }
      }
    }

    collectMatches(playersAll)
    collectMatches(usersAll)
    val first = candidates.entries.firstOrNull() ?: return null
    return first.key to first.value
  }

  private fun fetchJsonObject(urlString: String): JSONObject? {
    val raw = httpGetRaw(urlString).trim()
    if (raw.isEmpty() || raw == "null") return null
    return if (raw.startsWith("{")) JSONObject(raw) else null
  }

  private fun httpGetRaw(urlString: String): String {
    val conn = (URL(urlString).openConnection() as HttpURLConnection)
    return try {
      conn.requestMethod = "GET"
      conn.connectTimeout = 6000
      conn.readTimeout = 6000
      val code = conn.responseCode
      if (code !in 200..299) {
        throw IOException("HTTP $code")
      }
      BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
    } finally {
      conn.disconnect()
    }
  }

  private fun httpWriteRaw(method: String, urlString: String, body: String?) {
    val conn = (URL(urlString).openConnection() as HttpURLConnection)
    try {
      conn.connectTimeout = 6000
      conn.readTimeout = 6000
      if (method == "PATCH") {
        conn.requestMethod = "POST"
        conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
      } else {
        conn.requestMethod = method
      }
      if (body != null) {
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        conn.doOutput = true
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
          writer.write(body)
          writer.flush()
        }
      }
      conn.responseCode
    } finally {
      conn.disconnect()
    }
  }

  private companion object {
    val KEY_PLAYER_ID = stringPreferencesKey("lm_logged_player_id")
    val KEY_PLAYER_NAME = stringPreferencesKey("lm_logged_player_name")
    val KEY_SESSION_ID = stringPreferencesKey("lm_current_session_id")
    val KEY_LOGIN_TIMESTAMP = longPreferencesKey("lm_login_timestamp")
    val KEY_LAST_LIVE_BALANCE = longPreferencesKey("lm_last_live_balance")
    val KEY_LAST_TOTAL_ADDED = longPreferencesKey("lm_last_total_added")
    val KEY_LAST_TOTAL_WITHDRAWN = longPreferencesKey("lm_last_total_withdrawn")
    val KEY_REFERRAL_CODE = stringPreferencesKey("lm_referral_code")
    val KEY_LANGUAGE_CODE = stringPreferencesKey("lm_language_code")
    val KEY_MUTED = booleanPreferencesKey("lm_sound_muted")
    val KEY_LOGOUT_NOTICE = stringPreferencesKey("lm_logout_notice")
  }
}
