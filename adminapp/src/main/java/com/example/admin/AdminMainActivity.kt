package com.example.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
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
            onUnlock = viewModel::unlock,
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
}
