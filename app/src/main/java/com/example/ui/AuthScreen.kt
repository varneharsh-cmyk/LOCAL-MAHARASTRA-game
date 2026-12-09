package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PlayerAuthRules
import com.example.data.PlayerSession
import com.example.data.PlayerSessionStore
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonTile
import com.example.ui.theme.EmeraldFelt
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldDeep
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
  sessionStore: PlayerSessionStore,
  initialNotice: String? = null,
  onClearNotice: () -> Unit = {},
  onLoginSuccess: (PlayerSession) -> Unit,
) {
  val scope = rememberCoroutineScope()
  val focusManager = LocalFocusManager.current

  var userId by rememberSaveable { mutableStateOf("") }
  var password by rememberSaveable { mutableStateOf("") }
  var showPassword by rememberSaveable { mutableStateOf(false) }
  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(initialNotice) }

  LaunchedEffect(initialNotice) {
    if (!initialNotice.isNullOrBlank()) {
      errorMessage = initialNotice
    }
  }

  fun submitLogin() {
    if (isLoading) return
    focusManager.clearFocus()
    onClearNotice()
    val cleanId = userId.trim()
    if (cleanId.isEmpty() || password.isEmpty()) {
      errorMessage = PlayerAuthRules.MISSING_FIELDS_MSG
      return
    }
    errorMessage = null
    isLoading = true
    scope.launch {
      sessionStore
        .authenticateWithAdminCreatedRecord(cleanId, password)
        .onSuccess { session ->
          isLoading = false
          onLoginSuccess(session)
        }
        .onFailure { err ->
          isLoading = false
          errorMessage = err.message?.takeIf { it.isNotBlank() } ?: PlayerAuthRules.INVALID_CREDENTIALS_MSG
        }
    }
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(RoyalVelvetBlack, EmeraldFeltDark, RoyalVelvetBlack)
          )
        )
        .safeDrawingPadding()
        .padding(horizontal = 16.dp, vertical = 16.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = VelvetCard,
      modifier =
        Modifier
          .fillMaxWidth()
          .widthIn(max = 440.dp)
          .verticalScroll(rememberScrollState())
          .border(
            1.5.dp,
            Brush.linearGradient(listOf(GoldBright, GoldDeep, RoyalGold)),
            RoundedCornerShape(24.dp),
          ),
    ) {
      Column(
        modifier =
          Modifier
            .background(
              Brush.verticalGradient(listOf(EmeraldFelt.copy(alpha = 0.55f), VelvetCard))
            )
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_local_maharashtra_logo),
          contentDescription = "Local Maharashtra Circular Logo",
          contentScale = ContentScale.Crop,
          modifier =
            Modifier
              .size(92.dp)
              .shadow(12.dp, CircleShape)
              .clip(CircleShape)
              .border(
                2.5.dp,
                Brush.linearGradient(listOf(GoldBright, RoyalGold, GoldDeep)),
                CircleShape,
              )
              .testTag("login_brand_logo"),
        )

        Text(
          text = "LOCAL MAHARASHTRA",
          style =
            MaterialTheme.typography.displaySmall.copy(
              fontFamily = CinzelFontFamily,
              fontSize = 22.sp,
            ),
          color = GoldBright,
          textAlign = TextAlign.Center,
        )

        Text(
          text = "Royal Casino Roulette",
          style = MaterialTheme.typography.titleMedium,
          color = CreamText,
          textAlign = TextAlign.Center,
        )

        if (!errorMessage.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = CrimsonTile.copy(alpha = 0.22f),
            modifier =
              Modifier
                .fillMaxWidth()
                .border(1.dp, CrimsonBright.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
          ) {
            Text(
              text = errorMessage!!,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              color = CrimsonBright,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp).testTag("login_error_text"),
            )
          }
        }

        OutlinedTextField(
          value = userId,
          onValueChange = {
            userId = it
            if (errorMessage != null) errorMessage = null
          },
          label = { Text("Login ID / Username") },
          placeholder = { Text("Enter Login ID or Username") },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.Person,
              contentDescription = null,
              tint = GoldBright,
            )
          },
          singleLine = true,
          enabled = !isLoading,
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Text,
              imeAction = ImeAction.Next,
            ),
          keyboardActions =
            KeyboardActions(
              onNext = { focusManager.moveFocus(FocusDirection.Down) }
            ),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = GoldBright,
              unfocusedBorderColor = RoyalGold.copy(alpha = 0.5f),
              focusedLabelColor = GoldBright,
              unfocusedLabelColor = MutedGoldText,
              focusedTextColor = CreamText,
              unfocusedTextColor = CreamText,
              cursorColor = GoldBright,
              focusedContainerColor = VelvetElevated.copy(alpha = 0.7f),
              unfocusedContainerColor = VelvetElevated.copy(alpha = 0.5f),
            ),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("user_id_input"),
        )

        OutlinedTextField(
          value = password,
          onValueChange = {
            password = it
            if (errorMessage != null) errorMessage = null
          },
          label = { Text("Password") },
          placeholder = { Text("Enter Password") },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = GoldBright,
            )
          },
          trailingIcon = {
            IconButton(
              onClick = { showPassword = !showPassword },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector =
                  if (showPassword) Icons.Filled.VisibilityOff
                  else Icons.Filled.Visibility,
                contentDescription = stringResource(R.string.cd_toggle_password_visibility),
                tint = MutedGoldText,
              )
            }
          },
          visualTransformation =
            if (showPassword) VisualTransformation.None
            else PasswordVisualTransformation(),
          singleLine = true,
          enabled = !isLoading,
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Password,
              imeAction = ImeAction.Done,
            ),
          keyboardActions =
            KeyboardActions(
              onDone = { submitLogin() }
            ),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = GoldBright,
              unfocusedBorderColor = RoyalGold.copy(alpha = 0.5f),
              focusedLabelColor = GoldBright,
              unfocusedLabelColor = MutedGoldText,
              focusedTextColor = CreamText,
              unfocusedTextColor = CreamText,
              cursorColor = GoldBright,
              focusedContainerColor = VelvetElevated.copy(alpha = 0.7f),
              unfocusedContainerColor = VelvetElevated.copy(alpha = 0.5f),
            ),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("password_input"),
        )

        Spacer(modifier = Modifier.height(2.dp))

        Button(
          onClick = { submitLogin() },
          enabled = !isLoading,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = RoyalVelvetBlack,
            ),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .height(52.dp)
              .testTag("login_button"),
        ) {
          if (isLoading) {
            CircularProgressIndicator(
              modifier = Modifier.size(22.dp),
              color = RoyalVelvetBlack,
              strokeWidth = 2.5.dp,
            )
          } else {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Login,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Login",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.ExtraBold,
            )
          }
        }
      }
    }
  }
}
