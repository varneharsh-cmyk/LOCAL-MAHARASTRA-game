package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class NetworkConnectivityMonitor(context: Context) {
  private val appContext = context.applicationContext
  private val connectivityManager =
    appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

  private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
  val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

  private var registered = false

  private val networkCallback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        _isOnline.value = checkCurrentConnectivity()
      }

      override fun onCapabilitiesChanged(
        network: Network,
        networkCapabilities: NetworkCapabilities,
      ) {
        _isOnline.value =
          networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      }

      override fun onLost(network: Network) {
        _isOnline.value = checkCurrentConnectivity()
      }
    }

  fun start() {
    if (registered || connectivityManager == null) return
    try {
      val request =
        NetworkRequest.Builder()
          .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
          .build()
      connectivityManager.registerNetworkCallback(request, networkCallback)
      registered = true
      _isOnline.value = checkCurrentConnectivity()
    } catch (_: Throwable) {
      _isOnline.value = true
    }
  }

  fun stop() {
    if (!registered || connectivityManager == null) return
    try {
      connectivityManager.unregisterNetworkCallback(networkCallback)
    } catch (_: Throwable) {
    } finally {
      registered = false
    }
  }

  private fun checkCurrentConnectivity(): Boolean {
    val cm = connectivityManager ?: return true
    return try {
      val network = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(network) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Throwable) {
      true
    }
  }
}

object CasinoHaptics {
  fun triggerTimerTick(context: Context) {
    vibrateMillis(context, durationMs = 24L, amplitude = 110)
  }

  fun triggerWinCelebration(context: Context) {
    val vibrator = resolveVibrator(context) ?: return
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val pattern = longArrayOf(0L, 65L, 55L, 90L, 55L, 120L)
        val amplitudes = intArrayOf(0, 180, 0, 220, 0, 255)
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, amplitudes, -1))
      } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(180L)
      }
    } catch (_: Throwable) {
    }
  }

  fun triggerChipPulse(context: Context) {
    vibrateMillis(context, durationMs = 16L, amplitude = 85)
  }

  private fun vibrateMillis(context: Context, durationMs: Long, amplitude: Int) {
    val vibrator = resolveVibrator(context) ?: return
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
      } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(durationMs)
      }
    } catch (_: Throwable) {
    }
  }

  private fun resolveVibrator(context: Context): Vibrator? {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
      } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
      }
    } catch (_: Throwable) {
      null
    }
  }
}
