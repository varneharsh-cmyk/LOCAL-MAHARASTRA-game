package com.example

import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.activity.ComponentActivity
import java.util.concurrent.atomic.AtomicBoolean
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.data.PlayerSession
import com.example.data.PlayerSessionStore
import com.example.ui.AuthScreen
import com.example.ui.LocalMaharashtraScreen
import com.example.ui.theme.GoldBright
import com.example.ui.theme.LocalMaharashtraTheme
import com.example.ui.theme.RoyalVelvetBlack
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    installSelfHealingThreadGuard()
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      LocalMaharashtraTheme {
        AppContent()
      }
    }
  }

  private fun installSelfHealingThreadGuard() {
    installProcessThreadGuard()
  }

  companion object {
    private val threadGuardInstalled = AtomicBoolean(false)

    internal fun installProcessThreadGuard() {
      if (!threadGuardInstalled.compareAndSet(false, true)) return
      val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
      lateinit var guardHandler: Thread.UncaughtExceptionHandler
      guardHandler =
        Thread.UncaughtExceptionHandler { thread, throwable ->
          val mainThread = runCatching { Looper.getMainLooper()?.thread }.getOrNull()
          val isRecoverableBackgroundError =
            throwable !is Error && mainThread != null && thread !== mainThread
          if (isRecoverableBackgroundError) {
            Log.e(
              "MainActivity",
              "Recovered background thread exception on ${thread.name}",
              throwable,
            )
          } else if (previousHandler != null && previousHandler !== guardHandler) {
            previousHandler.uncaughtException(thread, throwable)
          } else {
            thread.threadGroup?.uncaughtException(thread, throwable)
          }
        }
      Thread.setDefaultUncaughtExceptionHandler(guardHandler)
    }
  }
}

@Composable
private fun AppContent() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sessionStore = remember(context) { PlayerSessionStore(context.applicationContext) }

  // Mandatory login on every app launch: session lives strictly in memory and always starts null.
  var isStartupReady by remember { mutableStateOf(false) }
  var activeSession by remember { mutableStateOf<PlayerSession?>(null) }
  var loginNotice by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(sessionStore) {
    val persistedNotice = sessionStore.clearSavedAutoLoginOnLaunch(context.applicationContext)
    activeSession = null
    loginNotice = persistedNotice
    isStartupReady = true
  }

  if (!isStartupReady) {
    Box(
      modifier = Modifier.fillMaxSize().background(RoyalVelvetBlack),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator(color = GoldBright)
    }
  } else {
    val currentSession = activeSession
    if (currentSession == null || !currentSession.isLoggedIn) {
      AuthScreen(
        sessionStore = sessionStore,
        initialNotice = loginNotice,
        onClearNotice = {
          loginNotice = null
          scope.launch { sessionStore.clearLogoutNotice() }
        },
        onLoginSuccess = { verifiedSession ->
          loginNotice = null
          activeSession = verifiedSession
        },
      )
    } else {
      key(currentSession.playerId, currentSession.sessionId) {
        LocalMaharashtraScreen(
          playerSession = currentSession,
          sessionStore = sessionStore,
          onSessionInvalidated = { notice ->
            activeSession = null
            loginNotice = notice
            scope.launch { sessionStore.clearSession(notice) }
          },
        )
      }
    }
  }
}
