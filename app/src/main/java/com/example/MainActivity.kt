package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AdminAuthStore
import com.example.model.AppLanguage
import com.example.model.AppReleaseInfo
import com.example.model.GameStrings
import com.example.ui.AuthScreen
import com.example.ui.LocalMaharashtraScreen
import com.example.ui.components.WelcomeApkDownloadModal
import com.example.ui.components.triggerAntiCacheApkDownload
import com.example.ui.theme.LocalMaharashtraTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
  val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
  addAuthStateListener(listener)
  awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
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
}

@Composable
private fun AppContent(
  auth: FirebaseAuth = Firebase.auth,
) {
  val context = LocalContext.current
  val appReleaseStore = remember(context) { AdminAuthStore(context.applicationContext) }
  val cachedAppRelease by
    appReleaseStore.appReleaseState.collectAsStateWithLifecycle(initialValue = AppReleaseInfo())
  var hasDismissedWelcomeApkModal by rememberSaveable { mutableStateOf(false) }
  var preAuthApkFeedback by remember { mutableStateOf<String?>(null) }

  val currentUser by
    auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
  val user = currentUser
  if (user == null) {
    AuthScreen(
      appRelease = cachedAppRelease,
      apkFeedbackMessage = preAuthApkFeedback,
      onDownloadApkClick = {
        triggerAntiCacheApkDownload(
          context = context,
          appRelease = cachedAppRelease,
          strings = GameStrings.forLanguage(AppLanguage.ENGLISH),
          onFeedback = { preAuthApkFeedback = it },
        )
      },
      onAuthSuccess = {},
    )
  } else {
    key(user.uid) {
      LocalMaharashtraScreen(
        currentUserId = user.uid,
      )
    }
  }

  if (!hasDismissedWelcomeApkModal) {
    WelcomeApkDownloadModal(
      appRelease = cachedAppRelease,
      strings = GameStrings.forLanguage(AppLanguage.ENGLISH),
      onDownloadClick = {
        triggerAntiCacheApkDownload(
          context = context,
          appRelease = cachedAppRelease,
          strings = GameStrings.forLanguage(AppLanguage.ENGLISH),
          onFeedback = { preAuthApkFeedback = it },
        )
        hasDismissedWelcomeApkModal = true
      },
      onDismiss = { hasDismissedWelcomeApkModal = true },
    )
  }
}
