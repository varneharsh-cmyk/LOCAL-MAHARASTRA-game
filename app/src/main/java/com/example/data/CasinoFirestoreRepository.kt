package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.model.ApkReleaseHelper
import com.example.model.AppLanguage
import com.example.model.AppReleaseInfo
import com.example.model.ParityType
import com.example.model.RangeGroup
import com.example.model.RouletteRules
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class UserWalletProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val walletBalance: Long = 0L,
  val totalSpins: Long = 0L,
  val totalWon: Long = 0L,
  val languageCode: String = AppLanguage.ENGLISH.code,
  val muted: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SpinRecord(
  @DocumentId val id: String = "",
  val userId: String = "",
  val winningNumber: Int = 0,
  val parity: String = ParityType.ZERO.name,
  val winningRange: String = "NONE",
  val totalBet: Long = 0L,
  val payoutWon: Long = 0L,
  val numberWin: Long = 0L,
  val parityWin: Long = 0L,
  val rangeWin: Long = 0L,
  val colorWin: Long = 0L,
  val roundNumber: Long = 1L,
  val playerName: String = "Main Wallet",
  val betSummary: String = "No Bets (Auto Watch)",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LmPlayer(
  @DocumentId val id: String = "",
  val userId: String = "",
  val username: String = "",
  val balance: Long = 0L,
  val totalDeposited: Long = 0L,
  val totalWithdrawn: Long = 0L,
  @ServerTimestamp val lastActive: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LiveRoundSettings(
  @DocumentId val id: String = "",
  val userId: String = "",
  val mode: String = "AUTO",
  val forcedWinningNumber: Int? = null,
  val roundNumber: Long = 1L,
  val roundDurationSeconds: Int = RouletteRules.DEFAULT_ROUND_DURATION_SECONDS,
  val maintenanceMode: Boolean = false,
  val maintenanceMessage: String = "",
  @ServerTimestamp val roundStartedAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RoundBetEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val playerId: String = "",
  val playerName: String = "",
  val number: Int = 0,
  val amount: Long = 0L,
  val roundNumber: Long = 1L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppReleaseSettings(
  @DocumentId val id: String = "",
  val userId: String = "",
  val latestApkUrl: String = "",
  val appVersion: String = AppReleaseInfo.DEFAULT_APP_VERSION,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

class CasinoFirestoreRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(expectedUserId: String): String {
    val uid =
      auth.currentUser?.uid
        ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
    return uid
  }

  fun observeWalletProfile(userId: String): Flow<UserWalletProfile?> = flow {
    val uid = requireUserId(userId)
    val docPath = "users/$uid"
    emitAll(
      db.collection("users")
        .document(uid)
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) null
          else
            snapshot.toObject(
              UserWalletProfile::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
          }
          throw error
        }
    )
  }

  fun observeRecentSpins(userId: String): Flow<List<SpinRecord>> = flow {
    val uid = requireUserId(userId)
    val path = "users/$uid/spins"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("spins")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(RouletteRules.MAX_HISTORY_SIZE.toLong())
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            SpinRecord::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun ensureUserProfileExists(userId: String): Result<Unit> {
    val docPath = "users/$userId"
    return try {
      val uid = requireUserId(userId)
      val userRef = db.collection("users").document(uid)
      val existingSnap = userRef.get().await()
      if (!existingSnap.exists()) {
        val payload =
          mapOf(
            "userId" to uid,
            "walletBalance" to 0L,
            "totalSpins" to 0L,
            "totalWon" to 0L,
            "languageCode" to AppLanguage.ENGLISH.code,
            "muted" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        userRef.set(payload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun recordSpinResult(
    userId: String,
    activePlayerId: String?,
    playerName: String,
    newBalance: Long,
    winningNumber: Int,
    parity: ParityType,
    winningRange: RangeGroup?,
    totalBet: Long,
    payoutWon: Long,
    numberWin: Long,
    parityWin: Long,
    rangeWin: Long,
    colorWin: Long,
    currentRoundNumber: Long,
    betSummary: String,
    nextRoundNumber: Long,
  ): Result<Unit> {
    val userPath = "users/$userId"
    return try {
      val uid = requireUserId(userId)
      require(newBalance in 0L..MAX_LEDGER_LIMIT) { "Balance out of bounds" }
      require(winningNumber in 0..36) { "Winning number must be 0..36" }
      require(totalBet in 0L..MAX_LEDGER_LIMIT) { "Total bet out of bounds" }
      require(currentRoundNumber in 1L..100_000_000L) { "Round number out of bounds" }
      require(nextRoundNumber in 1L..100_000_000L) { "Round number out of bounds" }
      val safePlayerName = playerName.trim().ifEmpty { "Main Wallet" }.take(40)
      val safeBetSummary = betSummary.trim().ifEmpty { "No Bets (Auto Watch)" }.take(240)

      val userRef = db.collection("users").document(uid)
      if (!userRef.get().await().exists()) {
        ensureUserProfileExists(uid).getOrThrow()
      }
      val liveRoundRef = userRef.collection("settings").document(LIVE_ROUND_DOC_ID)
      if (!liveRoundRef.get().await().exists()) {
        ensureLiveRoundSettingsExists(uid).getOrThrow()
      }
      val activeRoundBets = userRef.collection("current_round_bets").get().await()

      val spinRef = userRef.collection("spins").document()
      val batch = db.batch()
      if (!activePlayerId.isNullOrBlank() && totalBet > 0L) {
        val playerRef = userRef.collection("lm_players").document(activePlayerId)
        batch.update(
          playerRef,
          mapOf(
            "balance" to newBalance,
            "lastActive" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
        batch.update(
          userRef,
          mapOf(
            "totalSpins" to FieldValue.increment(1L),
            "totalWon" to FieldValue.increment(payoutWon),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      } else if (totalBet > 0L) {
        batch.update(
          userRef,
          mapOf(
            "walletBalance" to newBalance,
            "totalSpins" to FieldValue.increment(1L),
            "totalWon" to FieldValue.increment(payoutWon),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      } else {
        batch.update(
          userRef,
          mapOf(
            "totalSpins" to FieldValue.increment(1L),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.set(
        spinRef,
        mapOf(
          "userId" to uid,
          "winningNumber" to winningNumber,
          "parity" to parity.name,
          "winningRange" to (winningRange?.name ?: "NONE"),
          "totalBet" to totalBet,
          "payoutWon" to payoutWon,
          "numberWin" to numberWin,
          "parityWin" to parityWin,
          "rangeWin" to rangeWin,
          "colorWin" to colorWin,
          "roundNumber" to currentRoundNumber,
          "playerName" to safePlayerName,
          "betSummary" to safeBetSummary,
          "createdAt" to FieldValue.serverTimestamp(),
        ),
      )
      // Automatically reset back to 24/7 AUTO mode and advance round after spin
      batch.update(
        liveRoundRef,
        mapOf(
          "mode" to "AUTO",
          "forcedWinningNumber" to null,
          "roundNumber" to nextRoundNumber,
          "roundStartedAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      activeRoundBets.documents.forEach { doc -> batch.delete(doc.reference) }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, userPath)
      Result.failure(e)
    }
  }

  suspend fun updatePreferences(
    userId: String,
    language: AppLanguage,
    muted: Boolean,
  ): Result<Unit> {
    val docPath = "users/$userId"
    return try {
      val uid = requireUserId(userId)
      val userRef = db.collection("users").document(uid)
      if (!userRef.get().await().exists()) {
        ensureUserProfileExists(uid).getOrThrow()
      }
      userRef
        .update(
          mapOf(
            "languageCode" to language.code,
            "muted" to muted,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  fun observeLmPlayers(userId: String): Flow<List<LmPlayer>> = flow {
    val uid = requireUserId(userId)
    val path = "users/$uid/lm_players"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("lm_players")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            LmPlayer::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun createPlayerInLedger(userId: String, rawUsername: String): Result<String> {
    val trimmed = rawUsername.trim()
    val playerId = derivePlayerId(trimmed)
    val docPath = "users/$userId/lm_players/$playerId"
    return try {
      val uid = requireUserId(userId)
      require(trimmed.length in 2..32) { "INVALID_USERNAME" }
      val playerRef = db.collection("users").document(uid).collection("lm_players").document(playerId)
      db.runTransaction { transaction ->
        val existingSnap = transaction.get(playerRef)
        if (existingSnap.exists()) {
          throw IllegalStateException("DUPLICATE_PLAYER")
        }
        transaction.set(
          playerRef,
          mapOf(
            "userId" to uid,
            "username" to trimmed,
            "balance" to 0L,
            "totalDeposited" to 0L,
            "totalWithdrawn" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }.await()
      Result.success(trimmed)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun adjustPlayerBalance(
    userId: String,
    playerId: String,
    amount: Long,
    isDeposit: Boolean,
  ): Result<Pair<String, Long>> {
    val docPath = "users/$userId/lm_players/$playerId"
    return try {
      val uid = requireUserId(userId)
      require(amount in 1L..MAX_LEDGER_LIMIT) { "INVALID_AMOUNT" }
      val playerRef = db.collection("users").document(uid).collection("lm_players").document(playerId)
      val result =
        db.runTransaction { transaction ->
          val snap = transaction.get(playerRef)
          if (!snap.exists()) {
            throw IllegalStateException("PLAYER_NOT_FOUND")
          }
          val existingBalance = snap.getLong("balance") ?: 0L
          val existingDeposited = snap.getLong("totalDeposited") ?: 0L
          val existingWithdrawn = snap.getLong("totalWithdrawn") ?: 0L
          val username = snap.getString("username") ?: playerId

          if (isDeposit) {
            val newBalance = existingBalance + amount
            val newDeposited = existingDeposited + amount
            require(newBalance in 0L..MAX_LEDGER_LIMIT && newDeposited in 0L..MAX_LEDGER_LIMIT) {
              "LEDGER_LIMIT_EXCEEDED"
            }
            transaction.update(
              playerRef,
              mapOf(
                "balance" to newBalance,
                "totalDeposited" to newDeposited,
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
            username to newBalance
          } else {
            if (existingBalance < amount) {
              throw IllegalStateException("INSUFFICIENT_PLAYER_BALANCE")
            }
            val newBalance = existingBalance - amount
            val newWithdrawn = existingWithdrawn + amount
            require(newWithdrawn in 0L..MAX_LEDGER_LIMIT) { "LEDGER_LIMIT_EXCEEDED" }
            transaction.update(
              playerRef,
              mapOf(
                "balance" to newBalance,
                "totalWithdrawn" to newWithdrawn,
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
            username to newBalance
          }
        }.await()
      Result.success(result)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun clearAndSettleToZero(userId: String, playerId: String): Result<Pair<String, Long>> {
    val docPath = "users/$userId/lm_players/$playerId"
    return try {
      val uid = requireUserId(userId)
      val playerRef = db.collection("users").document(uid).collection("lm_players").document(playerId)
      val settled =
        db.runTransaction { transaction ->
          val snap = transaction.get(playerRef)
          if (!snap.exists()) {
            throw IllegalStateException("PLAYER_NOT_FOUND")
          }
          val remainingBalance = snap.getLong("balance") ?: 0L
          if (remainingBalance <= 0L) {
            throw IllegalStateException("ALREADY_ZERO_BALANCE")
          }
          val existingWithdrawn = snap.getLong("totalWithdrawn") ?: 0L
          val newWithdrawn = existingWithdrawn + remainingBalance
          require(newWithdrawn in 0L..MAX_LEDGER_LIMIT) { "LEDGER_LIMIT_EXCEEDED" }
          val username = snap.getString("username") ?: playerId

          transaction.update(
            playerRef,
            mapOf(
              "balance" to 0L,
              "totalWithdrawn" to newWithdrawn,
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          username to remainingBalance
        }.await()
      Result.success(settled)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun touchPlayerHeartbeat(userId: String, playerId: String): Result<Unit> {
    val docPath = "users/$userId/lm_players/$playerId"
    return try {
      val uid = requireUserId(userId)
      if (playerId.isBlank()) return Result.success(Unit)
      db.collection("users")
        .document(uid)
        .collection("lm_players")
        .document(playerId)
        .update(
          mapOf(
            "lastActive" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun ensureLiveRoundSettingsExists(userId: String): Result<Unit> {
    val docPath = "users/$userId/settings/$LIVE_ROUND_DOC_ID"
    return try {
      val uid = requireUserId(userId)
      val ref = db.collection("users").document(uid).collection("settings").document(LIVE_ROUND_DOC_ID)
      if (!ref.get().await().exists()) {
        ref
          .set(
            mapOf(
              "userId" to uid,
              "mode" to "AUTO",
              "roundNumber" to 1L,
              "roundDurationSeconds" to RouletteRules.DEFAULT_ROUND_DURATION_SECONDS,
              "maintenanceMode" to false,
              "maintenanceMessage" to "",
              "roundStartedAt" to FieldValue.serverTimestamp(),
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  fun observeLiveRoundSettings(userId: String): Flow<LiveRoundSettings?> = flow {
    val uid = requireUserId(userId)
    val path = "users/$uid/settings/$LIVE_ROUND_DOC_ID"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("settings")
        .document(LIVE_ROUND_DOC_ID)
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) null
          else
            snapshot.toObject(
              LiveRoundSettings::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  fun observeCurrentRoundBets(userId: String): Flow<List<RoundBetEntry>> = flow {
    val uid = requireUserId(userId)
    val path = "users/$uid/current_round_bets"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("current_round_bets")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            RoundBetEntry::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun lockNextWinningNumber(userId: String, winningNumber: Int): Result<Int> {
    val docPath = "users/$userId/settings/$LIVE_ROUND_DOC_ID"
    return try {
      val uid = requireUserId(userId)
      require(winningNumber in 0..36) { "INVALID_WINNING_NUMBER" }
      ensureLiveRoundSettingsExists(uid).getOrThrow()
      db.collection("users")
        .document(uid)
        .collection("settings")
        .document(LIVE_ROUND_DOC_ID)
        .update(
          mapOf(
            "mode" to "LOCKED",
            "forcedWinningNumber" to winningNumber,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(winningNumber)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun resetToAutoMode(userId: String): Result<Unit> {
    val docPath = "users/$userId/settings/$LIVE_ROUND_DOC_ID"
    return try {
      val uid = requireUserId(userId)
      ensureLiveRoundSettingsExists(uid).getOrThrow()
      db.collection("users")
        .document(uid)
        .collection("settings")
        .document(LIVE_ROUND_DOC_ID)
        .update(
          mapOf(
            "mode" to "AUTO",
            "forcedWinningNumber" to null,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateGameControlSettings(
    userId: String,
    maintenanceMode: Boolean,
    maintenanceMessage: String,
    roundDurationSeconds: Int,
  ): Result<Unit> {
    val docPath = "users/$userId/settings/$LIVE_ROUND_DOC_ID"
    return try {
      val uid = requireUserId(userId)
      val safeDuration = roundDurationSeconds.coerceIn(10, 300)
      val safeMessage = maintenanceMessage.trim().take(200)
      ensureLiveRoundSettingsExists(uid).getOrThrow()
      db.collection("users")
        .document(uid)
        .collection("settings")
        .document(LIVE_ROUND_DOC_ID)
        .update(
          mapOf(
            "maintenanceMode" to maintenanceMode,
            "maintenanceMessage" to safeMessage,
            "roundDurationSeconds" to safeDuration,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun ensureAppReleaseSettingsExists(userId: String): Result<Unit> {
    val docPath = "users/$userId/settings/$APP_RELEASE_DOC_ID"
    return try {
      val uid = requireUserId(userId)
      val ref = db.collection("users").document(uid).collection("settings").document(APP_RELEASE_DOC_ID)
      if (!ref.get().await().exists()) {
        ref
          .set(
            mapOf(
              "userId" to uid,
              "latestApkUrl" to "",
              "appVersion" to AppReleaseInfo.DEFAULT_APP_VERSION,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  fun observeAppReleaseSettings(userId: String): Flow<AppReleaseSettings?> = flow {
    val uid = requireUserId(userId)
    val path = "users/$uid/settings/$APP_RELEASE_DOC_ID"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("settings")
        .document(APP_RELEASE_DOC_ID)
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) null
          else
            snapshot.toObject(
              AppReleaseSettings::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  suspend fun updateAppReleaseSettings(
    userId: String,
    rawApkUrl: String,
    rawVersion: String,
  ): Result<AppReleaseInfo> {
    val docPath = "users/$userId/settings/$APP_RELEASE_DOC_ID"
    return try {
      val uid = requireUserId(userId)
      val trimmedUrl = rawApkUrl.trim()
      if (trimmedUrl.isNotEmpty()) {
        requireNotNull(ApkReleaseHelper.normalizeValidApkUrl(trimmedUrl)) { "INVALID_APK_URL" }
      }
      val trimmedVersion = rawVersion.trim()
      require(trimmedVersion.length in 1..32) { "INVALID_APP_VERSION" }
      ensureAppReleaseSettingsExists(uid).getOrThrow()
      db.collection("users")
        .document(uid)
        .collection("settings")
        .document(APP_RELEASE_DOC_ID)
        .update(
          mapOf(
            "latestApkUrl" to trimmedUrl,
            "appVersion" to trimmedVersion,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(AppReleaseInfo(latestApkUrl = trimmedUrl, appVersion = trimmedVersion))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun advanceRoundTimer(userId: String, nextRoundNumber: Long): Result<Unit> {
    val docPath = "users/$userId/settings/$LIVE_ROUND_DOC_ID"
    return try {
      val uid = requireUserId(userId)
      require(nextRoundNumber in 1L..100_000_000L) { "Round number out of bounds" }
      ensureLiveRoundSettingsExists(uid).getOrThrow()
      db.collection("users")
        .document(uid)
        .collection("settings")
        .document(LIVE_ROUND_DOC_ID)
        .update(
          mapOf(
            "roundNumber" to nextRoundNumber,
            "roundStartedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun syncCurrentRoundNumberBets(
    userId: String,
    playerId: String?,
    playerName: String,
    roundNumber: Long,
    numberBets: Map<Int, Long>,
  ): Result<Unit> {
    val collectionPath = "users/$userId/current_round_bets"
    return try {
      val uid = requireUserId(userId)
      val safePlayerId =
        (playerId?.takeIf { it.isNotBlank() } ?: "main")
          .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
          .take(64)
          .ifEmpty { "main" }
      val safePlayerName = playerName.trim().ifEmpty { "Player" }.take(40)
      val safeRound = roundNumber.coerceIn(1L, 100_000_000L)
      val colRef = db.collection("users").document(uid).collection("current_round_bets")
      val existingDocs = colRef.get().await().documents
      val existingForPlayer =
        existingDocs.associateBy { doc -> doc.id }
          .filterKeys { id -> id.startsWith("${safePlayerId}_num_") }

      val batch = db.batch()
      val activeDocIds = mutableSetOf<String>()
      numberBets.forEach { (number, amount) ->
        if (number in 0..36 && amount in 1L..MAX_LEDGER_LIMIT) {
          val docId = "${safePlayerId}_num_$number"
          activeDocIds += docId
          val docRef = colRef.document(docId)
          if (existingForPlayer.containsKey(docId)) {
            batch.update(
              docRef,
              mapOf(
                "amount" to amount,
                "roundNumber" to safeRound,
                "playerName" to safePlayerName,
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          } else {
            batch.set(
              docRef,
              mapOf(
                "userId" to uid,
                "playerId" to safePlayerId,
                "playerName" to safePlayerName,
                "number" to number,
                "amount" to amount,
                "roundNumber" to safeRound,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
        }
      }

      existingForPlayer.forEach { (docId, snap) ->
        if (!activeDocIds.contains(docId)) {
          batch.delete(snap.reference)
        }
      }

      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, collectionPath)
      Result.failure(e)
    }
  }

  fun computePlayerDocId(rawUsername: String): String = derivePlayerId(rawUsername.trim())

  private fun derivePlayerId(trimmedUsername: String): String {
    val lower = trimmedUsername.lowercase()
    if (lower.matches(Regex("^[a-z0-9_-]{1,100}$"))) {
      return lower
    }
    val asciiBase =
      lower
        .replace(Regex("[^a-z0-9_-]+"), "_")
        .trim('_')
        .take(40)
        .ifEmpty { "player" }
    val digest =
      MessageDigest.getInstance("SHA-256")
        .digest(lower.toByteArray(Charsets.UTF_8))
        .take(4)
        .joinToString("") { "%02x".format(it) }
    return "${asciiBase}_$digest"
  }

  private companion object {
    const val MAX_LEDGER_LIMIT = 1_000_000_000L
    const val LIVE_ROUND_DOC_ID = "liveRound"
    const val APP_RELEASE_DOC_ID = "appRelease"
  }
}
