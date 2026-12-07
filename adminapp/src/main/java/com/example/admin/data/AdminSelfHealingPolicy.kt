package com.example.admin.data

data class PendingAdminWrite(
  val id: String,
  val label: String,
  val method: String,
  val path: String,
  val jsonBody: String?,
  val enqueuedAtMs: Long,
)

object AdminSelfHealingPolicy {
  const val SPIN_ANIM_MS = 3_600L
  const val WATCHDOG_POST_SPIN_GRACE_MS = 5_000L
  const val PHASE2_WATCHDOG_TIMEOUT_MS = SPIN_ANIM_MS + WATCHDOG_POST_SPIN_GRACE_MS // 8,600ms
  const val WATCHDOG_COUNTDOWN_STALL_MS = 2_500L
  const val HEALTH_CHECK_INTERVAL_MS = 10_000L
  const val STUCK_BUSY_TIMEOUT_MS = 12_000L
  const val STUCK_SYNC_TIMEOUT_MS = 8_000L
  const val BASE_BACKOFF_MS = 1_000L
  const val MAX_BACKOFF_MS = 30_000L
  const val MAX_QUEUE_SIZE = 150

  fun computeBackoffDelayMs(
    attempt: Int,
    baseMs: Long = BASE_BACKOFF_MS,
    maxMs: Long = MAX_BACKOFF_MS,
  ): Long {
    val safeAttempt = attempt.coerceIn(0, 10)
    var delay = baseMs
    repeat(safeAttempt) {
      delay = (delay * 2L).coerceAtMost(maxMs)
    }
    return delay.coerceIn(baseMs, maxMs)
  }

  fun isPhase2SpinWatchdogTriggered(
    posInCycleMs: Long,
    betDurationMs: Long,
    effectiveRound: Long,
    lastSettledRound: Long,
  ): Boolean {
    if (effectiveRound <= lastSettledRound) return false
    return posInCycleMs >= (betDurationMs + PHASE2_WATCHDOG_TIMEOUT_MS)
  }

  fun isFlagStuck(isActiveFlag: Boolean, startedAtMs: Long, nowMs: Long, timeoutMs: Long): Boolean {
    if (!isActiveFlag || startedAtMs <= 0L) return false
    return (nowMs - startedAtMs) >= timeoutMs
  }

  fun enqueueWriteDeduplicated(
    queue: MutableList<PendingAdminWrite>,
    write: PendingAdminWrite,
    maxSize: Int = MAX_QUEUE_SIZE,
  ) {
    if (write.path.isBlank()) return
    if (write.method.equals("PUT", ignoreCase = true) ||
      write.method.equals("PATCH", ignoreCase = true) ||
      write.method.equals("DELETE", ignoreCase = true)
    ) {
      queue.removeAll {
        it.path == write.path && it.method.equals(write.method, ignoreCase = true)
      }
    }
    queue.add(write)
    while (queue.size > maxSize.coerceAtLeast(1)) {
      queue.removeAt(0)
    }
  }
}
