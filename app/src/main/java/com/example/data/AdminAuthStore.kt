package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ApkReleaseHelper
import com.example.model.AppReleaseInfo
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.adminAuthDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "lm_admin_prefs")

data class AdminSessionState(
  val isUnlocked: Boolean = false,
  val adminId: String = AdminAuthDefaults.DEFAULT_ADMIN_ID,
  val isUsingDefaultCreds: Boolean = true,
)

object AdminAuthDefaults {
  const val DEFAULT_ADMIN_ID = "admin@gmail.com"
  const val DEFAULT_ADMIN_PASS = "123456"
  const val DEFAULT_CREDS_VERSION = 3
  const val SESSION_ACTIVE = "active"
  const val SESSION_LOCKED = "locked"
}

object AdminPasswordHasher {
  private const val ITERATIONS = 100_000
  private const val KEY_LENGTH_BITS = 256
  private const val SALT_BYTES = 16
  private val secureRandom = SecureRandom()

  fun generateSaltHex(): String {
    val bytes = ByteArray(SALT_BYTES)
    secureRandom.nextBytes(bytes)
    return bytes.toHex()
  }

  fun hashPasswordHex(password: String, saltHex: String): String {
    val saltBytes = saltHex.fromHex()
    val spec = PBEKeySpec(password.toCharArray(), saltBytes, ITERATIONS, KEY_LENGTH_BITS)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    return try {
      factory.generateSecret(spec).encoded.toHex()
    } finally {
      spec.clearPassword()
    }
  }

  fun verifyPassword(password: String, saltHex: String, expectedHashHex: String): Boolean {
    if (saltHex.isBlank() || expectedHashHex.isBlank()) return false
    val candidateBytes = hashPasswordHex(password, saltHex).fromHex()
    val expectedBytes = expectedHashHex.fromHex()
    return MessageDigest.isEqual(candidateBytes, expectedBytes)
  }

  private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

  private fun String.fromHex(): ByteArray {
    if (length % 2 != 0) return ByteArray(0)
    return ByteArray(length / 2) { idx ->
      val hi = Character.digit(this[idx * 2], 16)
      val lo = Character.digit(this[idx * 2 + 1], 16)
      if (hi == -1 || lo == -1) 0 else ((hi shl 4) or lo).toByte()
    }
  }
}

interface AdminAuthRepository {
  val sessionState: Flow<AdminSessionState>
  val appReleaseState: Flow<AppReleaseInfo>
  suspend fun ensureInitialized()
  suspend fun unlockAdmin(enteredId: String, enteredPassword: String): Boolean
  suspend fun lockAdmin()
  suspend fun updateCredentials(newAdminId: String, newPassword: String): Result<String>
  suspend fun cacheAppRelease(latestApkUrl: String, appVersion: String)
}

class AdminAuthStore(context: Context) : AdminAuthRepository {
  private val dataStore = context.applicationContext.adminAuthDataStore

  override val sessionState: Flow<AdminSessionState> =
    dataStore.data
      .catch { error ->
        if (error is IOException) {
          emit(emptyPreferences())
        } else {
          throw error
        }
      }
      .map { prefs ->
        val sessionValue = prefs[KEY_ADMIN_SESSION] ?: AdminAuthDefaults.SESSION_LOCKED
        val adminId = prefs[KEY_ADMIN_ID] ?: AdminAuthDefaults.DEFAULT_ADMIN_ID
        val isDefault = prefs[KEY_IS_DEFAULT_CREDS] ?: true
        AdminSessionState(
          isUnlocked = sessionValue == AdminAuthDefaults.SESSION_ACTIVE,
          adminId = adminId,
          isUsingDefaultCreds = isDefault,
        )
      }

  override val appReleaseState: Flow<AppReleaseInfo> =
    dataStore.data
      .catch { error ->
        if (error is IOException) {
          emit(emptyPreferences())
        } else {
          throw error
        }
      }
      .map { prefs ->
        AppReleaseInfo(
          latestApkUrl = prefs[KEY_APK_URL].orEmpty(),
          appVersion = ApkReleaseHelper.normalizeVersion(prefs[KEY_APP_VERSION].orEmpty()),
        )
      }

  override suspend fun ensureInitialized() {
    dataStore.edit { prefs ->
      val needsInit =
        prefs[KEY_ADMIN_HASH].isNullOrBlank() || prefs[KEY_ADMIN_SALT].isNullOrBlank()
      val isDefaultStillActive = prefs[KEY_IS_DEFAULT_CREDS] ?: true
      val defaultVer = prefs[KEY_DEFAULT_CREDS_VER]?.toIntOrNull() ?: 1
      if (needsInit || (isDefaultStillActive && defaultVer < AdminAuthDefaults.DEFAULT_CREDS_VERSION)) {
        val salt = AdminPasswordHasher.generateSaltHex()
        val hash = AdminPasswordHasher.hashPasswordHex(AdminAuthDefaults.DEFAULT_ADMIN_PASS, salt)
        prefs[KEY_ADMIN_ID] = AdminAuthDefaults.DEFAULT_ADMIN_ID
        prefs[KEY_ADMIN_SALT] = salt
        prefs[KEY_ADMIN_HASH] = hash
        prefs[KEY_IS_DEFAULT_CREDS] = true
        prefs[KEY_DEFAULT_CREDS_VER] = AdminAuthDefaults.DEFAULT_CREDS_VERSION.toString()
        if (prefs[KEY_ADMIN_SESSION] == null) {
          prefs[KEY_ADMIN_SESSION] = AdminAuthDefaults.SESSION_LOCKED
        }
      }
    }
  }

  override suspend fun unlockAdmin(enteredId: String, enteredPassword: String): Boolean {
    ensureInitialized()
    val prefs = dataStore.data.first()
    val storedId = prefs[KEY_ADMIN_ID] ?: AdminAuthDefaults.DEFAULT_ADMIN_ID
    val salt = prefs[KEY_ADMIN_SALT].orEmpty()
    val hash = prefs[KEY_ADMIN_HASH].orEmpty()
    val isDefaultActive = prefs[KEY_IS_DEFAULT_CREDS] ?: true
    val cleanId = enteredId.trim()

    val valid =
      (cleanId.equals(storedId, ignoreCase = true) &&
        AdminPasswordHasher.verifyPassword(enteredPassword, salt, hash)) ||
        (isDefaultActive && cleanId.equals("admin", ignoreCase = true) && enteredPassword == "admin123")

    if (valid) {
      dataStore.edit { mutable ->
        mutable[KEY_ADMIN_SESSION] = AdminAuthDefaults.SESSION_ACTIVE
      }
    }
    return valid
  }

  override suspend fun lockAdmin() {
    dataStore.edit { prefs ->
      prefs[KEY_ADMIN_SESSION] = AdminAuthDefaults.SESSION_LOCKED
    }
  }

  override suspend fun updateCredentials(newAdminId: String, newPassword: String): Result<String> {
    val trimmedId = newAdminId.trim()
    if (trimmedId.length !in 2..64) {
      return Result.failure(IllegalArgumentException("INVALID_ADMIN_CREDS_FORMAT"))
    }
    if (newPassword.length !in 4..64) {
      return Result.failure(IllegalArgumentException("INVALID_ADMIN_CREDS_FORMAT"))
    }
    val salt = AdminPasswordHasher.generateSaltHex()
    val hash = AdminPasswordHasher.hashPasswordHex(newPassword, salt)
    dataStore.edit { prefs ->
      prefs[KEY_ADMIN_ID] = trimmedId
      prefs[KEY_ADMIN_SALT] = salt
      prefs[KEY_ADMIN_HASH] = hash
      prefs[KEY_IS_DEFAULT_CREDS] = false
      prefs[KEY_ADMIN_SESSION] = AdminAuthDefaults.SESSION_ACTIVE
    }
    return Result.success(trimmedId)
  }

  override suspend fun cacheAppRelease(latestApkUrl: String, appVersion: String) {
    val cleanUrl = latestApkUrl.trim().take(512)
    val safeVersion = ApkReleaseHelper.normalizeVersion(appVersion)
    dataStore.edit { prefs ->
      prefs[KEY_APK_URL] = cleanUrl
      prefs[KEY_APP_VERSION] = safeVersion
    }
  }

  private companion object {
    val KEY_ADMIN_ID = stringPreferencesKey("lm_admin_id")
    val KEY_ADMIN_SALT = stringPreferencesKey("lm_admin_pass_salt")
    val KEY_ADMIN_HASH = stringPreferencesKey("lm_admin_pass_hash")
    val KEY_ADMIN_SESSION = stringPreferencesKey("lm_admin_session")
    val KEY_IS_DEFAULT_CREDS = booleanPreferencesKey("lm_admin_is_default")
    val KEY_DEFAULT_CREDS_VER = stringPreferencesKey("lm_admin_default_ver")
    val KEY_APK_URL = stringPreferencesKey("lm_latest_apk_url")
    val KEY_APP_VERSION = stringPreferencesKey("lm_app_version")
  }
}
