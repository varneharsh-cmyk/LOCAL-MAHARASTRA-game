package com.example.admin

import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.activity.ComponentActivity
import java.util.concurrent.atomic.AtomicBoolean
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.admin.data.AdminCredentialStore
import com.example.admin.data.AdminRealtimeRepository
import com.example.admin.ui.AdminDashboardScreen
import com.example.admin.ui.AdminLoginScreen
import com.example.admin.ui.theme.LocalMaharashtraAdminTheme
import com.example.admin.viewmodel.AdminViewModel

class AdminMainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    installSelfHealingThreadGuard()
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      LocalMaharashtraAdminTheme {
        val viewModel: AdminViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer {
                  val app =
                    checkNotNull(this[APPLICATION_KEY]) {
                      "APPLICATION_KEY missing from CreationExtras"
                    }
                  val store = AdminCredentialStore(app.applicationContext)
                  AdminViewModel(
                    credentialStore = store,
                    repository = AdminRealtimeRepository(store),
                  )
                }
              }
          )
        val state by viewModel.uiState.collectAsStateWithLifecycle()

        if (!state.isUnlocked) {
          AdminLoginScreen(
            isUsingDefaultCreds = state.isUsingDefaultCreds,
            isBusy = state.isAuthBusy,
            errorNotice = state.loginNotice,
            errorToken = state.loginErrorToken,
            onUnlock = viewModel::unlock,
            onForgotPass = viewModel::sendPasswordResetEmail,
            onClearNotice = viewModel::clearLoginNotice,
          )
        } else {
          AdminDashboardScreen(
            state = state,
            viewModel = viewModel,
          )
        }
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
              "AdminMainActivity",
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
