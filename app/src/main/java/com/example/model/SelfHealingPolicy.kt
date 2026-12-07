package com.example.model

data class PendingRtdbWrite(
  val id: String,
  val method: String,
  val urlString: String,
  val jsonBody: String?,
  val enqueuedAtMs: Long,
)

object SelfHealingPolicy {
  const val SPIN_ANIM_MS = 4_000L
  const val WATCHDOG_POST_SPIN_GRACE_MS = 5_000L
  const val SPIN_WATCHDOG_TIMEOUT_MS = SPIN_ANIM_MS + WATCHDOG_POST_SPIN_GRACE_MS // 9,000ms
  const val WATCHDOG_COUNTDOWN_STALL_MS = 2_500L
  const val HEALTH_CHECK_INTERVAL_MS = 10_000L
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

  fun isSpinWatchdogTriggered(
    isSpinning: Boolean,
    spinStartedAtMs: Long,
    nowMs: Long,
  ): Boolean {
    if (!isSpinning || spinStartedAtMs <= 0L) return false
    return (nowMs - spinStartedAtMs) >= SPIN_WATCHDOG_TIMEOUT_MS
  }

  fun isCountdownStalled(
    lastHeartbeatMs: Long,
    nowMs: Long,
    isSpinning: Boolean,
    isMaintenanceActive: Boolean,
  ): Boolean {
    if (isSpinning || isMaintenanceActive || lastHeartbeatMs <= 0L) return false
    return (nowMs - lastHeartbeatMs) >= WATCHDOG_COUNTDOWN_STALL_MS
  }

  fun enqueueWriteDeduplicated(
    queue: MutableList<PendingRtdbWrite>,
    write: PendingRtdbWrite,
    maxSize: Int = MAX_QUEUE_SIZE,
  ) {
    if (write.urlString.isBlank()) return
    if (write.method.equals("PUT", ignoreCase = true) ||
      write.method.equals("PATCH", ignoreCase = true) ||
      write.method.equals("DELETE", ignoreCase = true)
    ) {
      queue.removeAll {
        it.urlString == write.urlString && it.method.equals(write.method, ignoreCase = true)
      }
    }
    queue.add(write)
    while (queue.size > maxSize.coerceAtLeast(1)) {
      queue.removeAt(0)
    }
  }
}
