package com.example.admin

import com.example.admin.data.AdminSelfHealingPolicy
import com.example.admin.data.PendingAdminWrite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminSelfHealingPolicyTest {

  @Test
  fun computeBackoffDelayMs_doublesUntilThirtySecondCap() {
    assertEquals(1_000L, AdminSelfHealingPolicy.computeBackoffDelayMs(0))
    assertEquals(2_000L, AdminSelfHealingPolicy.computeBackoffDelayMs(1))
    assertEquals(4_000L, AdminSelfHealingPolicy.computeBackoffDelayMs(2))
    assertEquals(8_000L, AdminSelfHealingPolicy.computeBackoffDelayMs(3))
    assertEquals(16_000L, AdminSelfHealingPolicy.computeBackoffDelayMs(4))
    assertEquals(30_000L, AdminSelfHealingPolicy.computeBackoffDelayMs(5))
  }

  @Test
  fun isPhase2SpinWatchdogTriggered_firesAfterSpinPlusFiveSecondsWhenUnsettled() {
    val betDurationMs = 30_000L
    assertFalse(
      AdminSelfHealingPolicy.isPhase2SpinWatchdogTriggered(
        posInCycleMs = 38_599L,
        betDurationMs = betDurationMs,
        effectiveRound = 12L,
        lastSettledRound = 11L,
      )
    )
    assertTrue(
      AdminSelfHealingPolicy.isPhase2SpinWatchdogTriggered(
        posInCycleMs = 38_600L,
        betDurationMs = betDurationMs,
        effectiveRound = 12L,
        lastSettledRound = 11L,
      )
    )
    assertFalse(
      AdminSelfHealingPolicy.isPhase2SpinWatchdogTriggered(
        posInCycleMs = 45_000L,
        betDurationMs = betDurationMs,
        effectiveRound = 12L,
        lastSettledRound = 12L,
      )
    )
  }

  @Test
  fun isFlagStuck_detectsHungBusyFlags() {
    assertFalse(AdminSelfHealingPolicy.isFlagStuck(false, 1_000L, 20_000L, 12_000L))
    assertFalse(AdminSelfHealingPolicy.isFlagStuck(true, 10_000L, 21_999L, 12_000L))
    assertTrue(AdminSelfHealingPolicy.isFlagStuck(true, 10_000L, 22_000L, 12_000L))
  }

  @Test
  fun enqueueWriteDeduplicated_dedupesPatchedPathsAndCapsSize() {
    val queue = mutableListOf<PendingAdminWrite>()
    AdminSelfHealingPolicy.enqueueWriteDeduplicated(
      queue,
      PendingAdminWrite("a1", "Lock", "PUT", "settings/forcedWinningNumber", "17", 1L),
      maxSize = 2,
    )
    AdminSelfHealingPolicy.enqueueWriteDeduplicated(
      queue,
      PendingAdminWrite("a2", "Lock", "PUT", "settings/forcedWinningNumber", "23", 2L),
      maxSize = 2,
    )
    assertEquals(1, queue.size)
    assertEquals("23", queue.first().jsonBody)

    AdminSelfHealingPolicy.enqueueWriteDeduplicated(
      queue,
      PendingAdminWrite("a3", "Tx", "POST", "adminTransactions", "{}", 3L),
      maxSize = 2,
    )
    AdminSelfHealingPolicy.enqueueWriteDeduplicated(
      queue,
      PendingAdminWrite("a4", "Balance", "PATCH", "users/u1", "{}", 4L),
      maxSize = 2,
    )
    assertEquals(2, queue.size)
    assertEquals(listOf("a3", "a4"), queue.map { it.id })
  }
}
