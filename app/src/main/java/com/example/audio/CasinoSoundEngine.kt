package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Procedural synthesizer using Android AudioTrack to replicate Web Audio API-style sound effects
 * (chip clinks, roulette wheel ticks, win fanfares, and subtle table feedback) without bundled
 * audio assets.
 */
class CasinoSoundEngine {

  private val sampleRate = 22050
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile var isMuted: Boolean = false

  private val chipClickPcm: ShortArray by lazy { synthesizeChipClick() }
  private val wheelTickPcm: ShortArray by lazy { synthesizeWheelTick() }
  private val timerTickPcm: ShortArray by lazy { synthesizeTimerTick() }
  private val spinStartPcm: ShortArray by lazy { synthesizeSpinStart() }
  private val winFanfarePcm: ShortArray by lazy { synthesizeWinFanfare(big = false) }
  private val bigWinFanfarePcm: ShortArray by lazy { synthesizeWinFanfare(big = true) }
  private val resultRevealChimePcm: ShortArray by lazy { synthesizeResultRevealChime() }
  private val lossThudPcm: ShortArray by lazy { synthesizeLossThud() }

  fun playChipClick() {
    playAsync(chipClickPcm, volume = 0.65f)
  }

  fun playWheelTick() {
    playAsync(wheelTickPcm, volume = 0.55f)
  }

  fun playTimerTick() {
    playAsync(timerTickPcm, volume = 0.72f)
  }

  fun playSpinStart() {
    playAsync(spinStartPcm, volume = 0.6f)
  }

  fun playWinFanfare(isBigWin: Boolean) {
    playAsync(if (isBigWin) bigWinFanfarePcm else winFanfarePcm, volume = 0.85f)
  }

  fun playResultRevealChime() {
    playAsync(resultRevealChimePcm, volume = 0.72f)
  }

  fun playLossThud() {
    playAsync(lossThudPcm, volume = 0.45f)
  }

  private fun playAsync(pcm: ShortArray, volume: Float) {
    if (isMuted || pcm.isEmpty()) return
    scope.launch {
      var track: AudioTrack? = null
      try {
        val byteSize = pcm.size * 2
        track =
          AudioTrack.Builder()
            .setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            )
            .setAudioFormat(
              AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            )
            .setBufferSizeInBytes(byteSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.setVolume(volume)
        track.write(pcm, 0, pcm.size)
        track.play()
        val durationMs = (pcm.size * 1000L) / sampleRate + 60L
        kotlinx.coroutines.delay(durationMs)
      } catch (_: Throwable) {
        // Ignore audio hardware errors on emulators or test environments
      } finally {
        try {
          track?.stop()
          track?.release()
        } catch (_: Throwable) {}
      }
    }
  }

  private fun synthesizeChipClick(): ShortArray {
    val durationSec = 0.045
    val count = (sampleRate * durationSec).toInt()
    return ShortArray(count) { i ->
      val t = i.toDouble() / sampleRate
      val env = exp(-t * 95.0)
      val s = sin(2.0 * PI * 2450.0 * t) * 0.6 + sin(2.0 * PI * 3820.0 * t) * 0.4
      (s * env * Short.MAX_VALUE * 0.7).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
  }

  private fun synthesizeWheelTick(): ShortArray {
    val durationSec = 0.025
    val count = (sampleRate * durationSec).toInt()
    return ShortArray(count) { i ->
      val t = i.toDouble() / sampleRate
      val env = exp(-t * 160.0)
      val s = sin(2.0 * PI * 1150.0 * t) * 0.65 + sin(2.0 * PI * 2300.0 * t) * 0.35
      (s * env * Short.MAX_VALUE * 0.75).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
  }

  private fun synthesizeTimerTick(): ShortArray {
    val durationSec = 0.06
    val count = (sampleRate * durationSec).toInt()
    return ShortArray(count) { i ->
      val t = i.toDouble() / sampleRate
      val env = exp(-t * 58.0) * (1.0 - exp(-t * 220.0))
      val s = sin(2.0 * PI * 1480.0 * t) * 0.72 + sin(2.0 * PI * 2960.0 * t) * 0.28
      (s * env * Short.MAX_VALUE * 0.8).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
  }

  private fun synthesizeSpinStart(): ShortArray {
    val durationSec = 0.24
    val count = (sampleRate * durationSec).toInt()
    return ShortArray(count) { i ->
      val t = i.toDouble() / sampleRate
      val freq = 420.0 + 480.0 * (t / durationSec)
      val env = (1.0 - t / durationSec) * (1.0 - exp(-t * 80.0))
      val s = sin(2.0 * PI * freq * t)
      (s * env * Short.MAX_VALUE * 0.5).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
  }

  private fun synthesizeWinFanfare(big: Boolean): ShortArray {
    val notes =
      if (big) doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 1318.51, 1567.98)
      else doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 1318.51)
    val noteDur = if (big) 0.10 else 0.09
    val tailDur = 0.36
    val totalSamples = (sampleRate * (notes.size * noteDur + tailDur)).toInt()
    val buffer = DoubleArray(totalSamples)

    notes.forEachIndexed { idx, freq ->
      val startSample = (idx * noteDur * sampleRate).toInt()
      val len = ((noteDur + tailDur) * sampleRate).toInt()
      for (j in 0 until len) {
        val pos = startSample + j
        if (pos >= totalSamples) break
        val t = j.toDouble() / sampleRate
        val env = exp(-t * 5.0) * (1.0 - exp(-t * 160.0))
        val wave =
          sin(2.0 * PI * freq * t) * 0.65 +
            sin(2.0 * PI * freq * 2.0 * t) * 0.22 +
            sin(2.0 * PI * freq * 3.0 * t) * 0.10
        buffer[pos] += wave * env * 0.48
      }
    }

    return ShortArray(totalSamples) { i ->
      (buffer[i] * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
  }

  private fun synthesizeResultRevealChime(): ShortArray {
    val notes = doubleArrayOf(587.33, 783.99, 987.77, 1174.66)
    val noteDur = 0.07
    val tailDur = 0.28
    val totalSamples = (sampleRate * (notes.size * noteDur + tailDur)).toInt()
    val buffer = DoubleArray(totalSamples)
    notes.forEachIndexed { idx, freq ->
      val startSample = (idx * noteDur * sampleRate).toInt()
      val len = ((noteDur + tailDur) * sampleRate).toInt()
      for (j in 0 until len) {
        val pos = startSample + j
        if (pos >= totalSamples) break
        val t = j.toDouble() / sampleRate
        val env = exp(-t * 6.5) * (1.0 - exp(-t * 180.0))
        val wave = sin(2.0 * PI * freq * t) * 0.72 + sin(2.0 * PI * freq * 2.0 * t) * 0.22
        buffer[pos] += wave * env * 0.45
      }
    }
    return ShortArray(totalSamples) { i ->
      (buffer[i] * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
  }

  private fun synthesizeLossThud(): ShortArray {
    val durationSec = 0.14
    val count = (sampleRate * durationSec).toInt()
    return ShortArray(count) { i ->
      val t = i.toDouble() / sampleRate
      val env = exp(-t * 28.0)
      val freq = 165.0 - 55.0 * (t / durationSec)
      val s = sin(2.0 * PI * freq * t)
      (s * env * Short.MAX_VALUE * 0.6).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
  }

  fun release() {
    scope.cancel()
  }
}
