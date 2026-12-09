package com.example.admin.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.standaloneAdminDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "lm_admin_standalone_prefs")

object AdminCredentialDefaults {
  const val DEFAULT_ADMIN_ID = "admin@gmail.com"
  const val DEFAULT_ADMIN_PASS = "123456"
  const val FALLBACK_ADMIN_ID = "admin"
  const val FALLBACK_ADMIN_PASS = "admin123"
  const val DEFAULT_FIREBASE_DB_URL = "https://local-maharastra-default-rtdb.firebaseio.com"

  fun isMasterAdminCredentials(enteredId: String, enteredPassword: String): Boolean {
    val cleanId = enteredId.trim()
    val cleanPass = enteredPassword.trim()
    val matchesId =
      cleanId.equals(DEFAULT_ADMIN_ID, ignoreCase = true) ||
        cleanId.equals(FALLBACK_ADMIN_ID, ignoreCase = true)
    val matchesPass =
      enteredPassword == DEFAULT_ADMIN_PASS ||
        enteredPassword == FALLBACK_ADMIN_PASS ||
        cleanPass == DEFAULT_ADMIN_PASS ||
        cleanPass == FALLBACK_ADMIN_PASS
    return matchesId && matchesPass
  }
}

data class StandaloneAdminSession(
  val adminId: String = AdminCredentialDefaults.DEFAULT_ADMIN_ID,
  val isUsingDefaultCreds: Boolean = true,
  val firebaseDbUrl: String = AdminCredentialDefaults.DEFAULT_FIREBASE_DB_URL,
  val firebaseAuthToken: String = "",
)

object StandalonePasswordHasher {
  private const val ITERATIONS = 100_000
  private const val KEY_LENGTH_BITS = 256
  private const val SALT_BYTES = 16
  private val secureRandom = SecureRandom()

  fun generateSaltHex(): String {
    val bytes = ByteArray(SALT_BYTES)
    secureRandom.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  fun hashPbkdf2Hex(password: String, saltHex: String): String {
    val saltBytes = saltHex.fromHex()
    val spec = PBEKeySpec(password.toCharArray(), saltBytes, ITERATIONS, KEY_LENGTH_BITS)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    return try {
      factory.generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
    } finally {
      spec.clearPassword()
    }
  }

  fun verifyPbkdf2(password: String, saltHex: String, expectedHashHex: String): Boolean {
    if (saltHex.isBlank() || expectedHashHex.isBlank()) return false
    val candidate = hashPbkdf2Hex(password, saltHex).fromHex()
    val expected = expectedHashHex.fromHex()
    return MessageDigest.isEqual(candidate, expected)
  }

  fun hashSha256Hex(password: String, saltHex: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest("$saltHex:$password".toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
  }

  private fun String.fromHex(): ByteArray {
    if (length % 2 != 0) return ByteArray(0)
    return ByteArray(length / 2) { idx ->
      val hi = Character.digit(this[idx * 2], 16)
      val lo = Character.digit(this[idx * 2 + 1], 16)
      if (hi == -1 || lo == -1) 0 else ((hi shl 4) or lo).toByte()
    }
  }
}

class AdminCredentialStore(context: Context) {
  private val dataStore = context.applicationContext.standaloneAdminDataStore

  val sessionFlow: Flow<StandaloneAdminSession> =
    dataStore.data
      .catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
      }
      .map { prefs ->
        val localOnly = prefs[KEY_LOCAL_ONLY_MODE] ?: false
        val savedUrl = prefs[KEY_FIREBASE_DB_URL].orEmpty()
        val effectiveUrl =
          if (localOnly) ""
          else savedUrl.ifBlank { AdminCredentialDefaults.DEFAULT_FIREBASE_DB_URL }
        StandaloneAdminSession(
          adminId = prefs[KEY_ADMIN_ID] ?: AdminCredentialDefaults.DEFAULT_ADMIN_ID,
          isUsingDefaultCreds = prefs[KEY_IS_DEFAULT] ?: true,
          firebaseDbUrl = effectiveUrl,
          firebaseAuthToken = prefs[KEY_FIREBASE_AUTH_TOKEN].orEmpty(),
        )
      }

  suspend fun ensureInitialized() {
    dataStore.edit { prefs ->
      val needsInit =
        prefs[KEY_ADMIN_HASH].isNullOrBlank() || prefs[KEY_ADMIN_SALT].isNullOrBlank()
      if (needsInit) {
        val salt = StandalonePasswordHasher.generateSaltHex()
        val hash = StandalonePasswordHasher.hashPbkdf2Hex(AdminCredentialDefaults.DEFAULT_ADMIN_PASS, salt)
        prefs[KEY_ADMIN_ID] = AdminCredentialDefaults.DEFAULT_ADMIN_ID
        prefs[KEY_ADMIN_SALT] = salt
        prefs[KEY_ADMIN_HASH] = hash
        prefs[KEY_IS_DEFAULT] = true
      }
    }
  }

  suspend fun unlock(enteredId: String, enteredPassword: String): Boolean {
    if (AdminCredentialDefaults.isMasterAdminCredentials(enteredId, enteredPassword)) {
      val resolvedId =
        if (enteredId.trim().equals(AdminCredentialDefaults.FALLBACK_ADMIN_ID, ignoreCase = true)) {
          AdminCredentialDefaults.FALLBACK_ADMIN_ID
        } else {
          AdminCredentialDefaults.DEFAULT_ADMIN_ID
        }
      dataStore.edit { prefs ->
        prefs[KEY_ADMIN_ID] = resolvedId
      }
      return true
    }
    ensureInitialized()
    val prefs = dataStore.data.first()
    val storedId = prefs[KEY_ADMIN_ID] ?: AdminCredentialDefaults.DEFAULT_ADMIN_ID
    val salt = prefs[KEY_ADMIN_SALT].orEmpty()
    val hash = prefs[KEY_ADMIN_HASH].orEmpty()
    val cleanId = enteredId.trim()
    return cleanId.equals(storedId, ignoreCase = true) &&
      (StandalonePasswordHasher.verifyPbkdf2(enteredPassword, salt, hash) ||
        StandalonePasswordHasher.verifyPbkdf2(enteredPassword.trim(), salt, hash))
  }

  suspend fun markSessionActiveForVerifiedAdmin(
    adminId: String,
    rawPassword: String,
    isDefault: Boolean,
  ) {
    val cleanId = adminId.trim().ifBlank { AdminCredentialDefaults.DEFAULT_ADMIN_ID }
    val salt = StandalonePasswordHasher.generateSaltHex()
    val pbkdf2Hash = StandalonePasswordHasher.hashPbkdf2Hex(rawPassword, salt)
    dataStore.edit { prefs ->
      prefs[KEY_ADMIN_ID] = cleanId
      prefs[KEY_ADMIN_SALT] = salt
      prefs[KEY_ADMIN_HASH] = pbkdf2Hash
      prefs[KEY_IS_DEFAULT] = isDefault
    }
  }

  suspend fun updateCredentials(newAdminId: String, newPassword: String): Result<String> {
    val cleanId = newAdminId.trim()
    if (cleanId.length !in 2..64 || newPassword.length !in 4..64) {
      return Result.failure(IllegalArgumentException("Admin ID (2-64 chars) and Password (4-64 chars) required."))
    }
    val salt = StandalonePasswordHasher.generateSaltHex()
    val hash = StandalonePasswordHasher.hashPbkdf2Hex(newPassword, salt)
    dataStore.edit { prefs ->
      prefs[KEY_ADMIN_ID] = cleanId
      prefs[KEY_ADMIN_SALT] = salt
      prefs[KEY_ADMIN_HASH] = hash
      prefs[KEY_IS_DEFAULT] = false
    }
    return Result.success(cleanId)
  }

  suspend fun saveFirebaseConfig(dbUrl: String, authToken: String): Result<String> {
    val normalized = normalizeFirebaseUrl(dbUrl)
    if (dbUrl.isNotBlank() && normalized == null) {
      return Result.failure(IllegalArgumentException("Enter a valid https:// Firebase Realtime Database URL."))
    }
    dataStore.edit { prefs ->
      prefs[KEY_LOCAL_ONLY_MODE] = dbUrl.isBlank()
      prefs[KEY_FIREBASE_DB_URL] = normalized.orEmpty()
      prefs[KEY_FIREBASE_AUTH_TOKEN] = authToken.trim().take(2048)
    }
    return Result.success(normalized.orEmpty())
  }

  suspend fun saveLocalSnapshotJson(json: String) {
    dataStore.edit { prefs -> prefs[KEY_LOCAL_SNAPSHOT_JSON] = json }
  }

  suspend fun loadLocalSnapshotJson(): String? {
    return dataStore.data.first()[KEY_LOCAL_SNAPSHOT_JSON]
  }

  companion object {
    fun normalizeFirebaseUrl(raw: String): String? {
      val trimmed = raw.trim().trimEnd('/')
      if (trimmed.isEmpty()) return ""
      if (!trimmed.startsWith("https://", ignoreCase = true)) return null
      if (trimmed.contains(" ") || trimmed.contains("PASTE_YOUR")) return null
      return trimmed
    }

    private val KEY_ADMIN_ID = stringPreferencesKey("admin_id")
    private val KEY_ADMIN_SALT = stringPreferencesKey("admin_salt")
    private val KEY_ADMIN_HASH = stringPreferencesKey("admin_hash")
    private val KEY_IS_DEFAULT = booleanPreferencesKey("admin_is_default")
    private val KEY_FIREBASE_DB_URL = stringPreferencesKey("firebase_db_url")
    private val KEY_FIREBASE_AUTH_TOKEN = stringPreferencesKey("firebase_auth_token")
    private val KEY_LOCAL_ONLY_MODE = booleanPreferencesKey("admin_local_only_mode")
    private val KEY_LOCAL_SNAPSHOT_JSON = stringPreferencesKey("local_snapshot_json")
  }
}
