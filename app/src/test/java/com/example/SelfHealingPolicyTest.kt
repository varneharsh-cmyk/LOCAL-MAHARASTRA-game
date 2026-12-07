package com.example

import com.example.model.PendingRtdbWrite
import com.example.model.SelfHealingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfHealingPolicyTest {

  @Test
  fun computeBackoffDelayMs_scalesExponentiallyAndCapsAt30Seconds() {
    assertEquals(1_000L, SelfHealingPolicy.computeBackoffDelayMs(0))
    assertEquals(2_000L, SelfHealingPolicy.computeBackoffDelayMs(1))
    assertEquals(4_000L, SelfHealingPolicy.computeBackoffDelayMs(2))
    assertEquals(8_000L, SelfHealingPolicy.computeBackoffDelayMs(3))
    assertEquals(16_000L, SelfHealingPolicy.computeBackoffDelayMs(4))
    assertEquals(30_000L, SelfHealingPolicy.computeBackoffDelayMs(5))
    assertEquals(30_000L, SelfHealingPolicy.computeBackoffDelayMs(12))
  }

  @Test
  fun isSpinWatchdogTriggered_firesFiveSecondsAfterSpinCompletes() {
    val start = 100_000L
    assertFalse(SelfHealingPolicy.isSpinWatchdogTriggered(isSpinning = false, spinStartedAtMs = start, nowMs = start + 20_000L))
    assertFalse(SelfHealingPolicy.isSpinWatchdogTriggered(isSpinning = true, spinStartedAtMs = start, nowMs = start + 8_999L))
    assertTrue(SelfHealingPolicy.isSpinWatchdogTriggered(isSpinning = true, spinStartedAtMs = start, nowMs = start + 9_000L))
  }

  @Test
  fun isCountdownStalled_respectsMaintenanceAndSpinningStates() {
    val hb = 50_000L
    assertFalse(SelfHealingPolicy.isCountdownStalled(hb, hb + 2_499L, isSpinning = false, isMaintenanceActive = false))
    assertTrue(SelfHealingPolicy.isCountdownStalled(hb, hb + 2_500L, isSpinning = false, isMaintenanceActive = false))
    assertFalse(SelfHealingPolicy.isCountdownStalled(hb, hb + 5_000L, isSpinning = true, isMaintenanceActive = false))
    assertFalse(SelfHealingPolicy.isCountdownStalled(hb, hb + 5_000L, isSpinning = false, isMaintenanceActive = true))
  }

  @Test
  fun enqueueWriteDeduplicated_replacesLatestPutAndBoundsQueueSize() {
    val queue = mutableListOf<PendingRtdbWrite>()
    SelfHealingPolicy.enqueueWriteDeduplicated(
      queue,
      PendingRtdbWrite("1", "PATCH", "https://db/users/u1.json", """{"liveBalance":100}""", 1L),
      maxSize = 3,
    )
    SelfHealingPolicy.enqueueWriteDeduplicated(
      queue,
      PendingRtdbWrite("2", "PATCH", "https://db/users/u1.json", """{"liveBalance":200}""", 2L),
      maxSize = 3,
    )
    assertEquals(1, queue.size)
    assertEquals("2", queue.first().id)

    SelfHealingPolicy.enqueueWriteDeduplicated(
      queue,
      PendingRtdbWrite("3", "POST", "https://db/liveBets/r1.json", """{"amount":50}""", 3L),
      maxSize = 3,
    )
    SelfHealingPolicy.enqueueWriteDeduplicated(
      queue,
      PendingRtdbWrite("4", "POST", "https://db/liveBets/r1.json", """{"amount":100}""", 4L),
      maxSize = 3,
    )
    SelfHealingPolicy.enqueueWriteDeduplicated(
      queue,
      PendingRtdbWrite("5", "PUT", "https://db/users/u2.json", """{"liveBalance":50}""", 5L),
      maxSize = 3,
    )
    assertEquals(3, queue.size)
    assertEquals(listOf("3", "4", "5"), queue.map { it.id })
  }
}
