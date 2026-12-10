package com.example.admin.ui

import android.widget.Toast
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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.admin.R
import com.example.admin.data.AdminCredentialDefaults
import com.example.admin.ui.theme.CinzelFontFamily
import com.example.admin.ui.theme.CreamText
import com.example.admin.ui.theme.CrimsonBright
import com.example.admin.ui.theme.EmeraldFelt
import com.example.admin.ui.theme.EmeraldFeltDark
import com.example.admin.ui.theme.GoldBright
import com.example.admin.ui.theme.GoldDeep
import com.example.admin.ui.theme.MutedGoldText
import com.example.admin.ui.theme.RoyalGold
import com.example.admin.ui.theme.RoyalVelvetBlack
import com.example.admin.ui.theme.SubtleText
import com.example.admin.ui.theme.VelvetCard
import com.example.admin.ui.theme.VelvetElevated

@Composable
fun AdminLoginScreen(
  isUsingDefaultCreds: Boolean,
  isBusy: Boolean,
  errorNotice: String?,
  errorToken: Long = 0L,
  onUnlock: (adminId: String, password: String) -> Unit,
  onForgotPass: (email: String) -> Unit,
  onClearNotice: () -> Unit,
) {
  var adminIdInput by remember { mutableStateOf("varneharsh@gmail.com") }
  var passwordInput by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }
  val context = LocalContext.current

  LaunchedEffect(errorNotice, errorToken) {
    if (!errorNotice.isNullOrBlank()) {
      Toast.makeText(context, errorNotice, Toast.LENGTH_LONG).show()
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(listOf(RoyalVelvetBlack, EmeraldFeltDark, RoyalVelvetBlack))
        )
        .safeDrawingPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp, vertical = 24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .widthIn(max = 460.dp)
          .border(
            1.5.dp,
            Brush.linearGradient(listOf(GoldBright, GoldDeep, RoyalGold)),
            RoundedCornerShape(24.dp),
          ),
    ) {
      Column(
        modifier =
          Modifier.background(
            Brush.verticalGradient(listOf(EmeraldFelt.copy(alpha = 0.5f), VelvetCard))
          )
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(
          modifier =
            Modifier.size(72.dp)
              .clip(CircleShape)
              .background(Brush.linearGradient(listOf(GoldBright, RoyalGold, GoldDeep)))
              .border(2.dp, CreamText.copy(alpha = 0.7f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.AdminPanelSettings,
            contentDescription = null,
            tint = RoyalVelvetBlack,
            modifier = Modifier.size(38.dp),
          )
        }

        Text(
          text = "LOCAL MAHARASHTRA",
          style =
            MaterialTheme.typography.displaySmall.copy(
              fontFamily = CinzelFontFamily,
              fontSize = 21.sp,
            ),
          color = GoldBright,
          textAlign = TextAlign.Center,
        )

        Text(
          text = "Super Admin Panel (Firebase Auth)",
          style = MaterialTheme.typography.titleMedium,
          color = CreamText,
          textAlign = TextAlign.Center,
        )

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = VelvetElevated,
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, RoyalGold.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
        ) {
          Text(
            text = "Authorized Admin: varneharsh@gmail.com",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = GoldBright,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }

        if (!errorNotice.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = VelvetElevated,
            modifier =
              Modifier.fillMaxWidth()
                .border(1.5.dp, CrimsonBright, RoundedCornerShape(10.dp))
                .testTag("admin_login_error"),
          ) {
            Text(
              text = errorNotice,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
              color = CrimsonBright,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
          }
        }

        OutlinedTextField(
          value = adminIdInput,
          onValueChange = {
            if (it.length <= 64) {
              adminIdInput = it
              if (errorNotice != null) onClearNotice()
            }
          },
          label = { Text("Admin Email (varneharsh@gmail.com)") },
          singleLine = true,
          enabled = !isBusy,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_login_id_input"),
        )

        OutlinedTextField(
          value = passwordInput,
          onValueChange = {
            if (it.length <= 64) {
              passwordInput = it
              if (errorNotice != null) onClearNotice()
            }
          },
          label = { Text("Password") },
          singleLine = true,
          enabled = !isBusy,
          visualTransformation =
            if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(
              onClick = { passwordVisible = !passwordVisible },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector =
                  if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = stringResource(R.string.cd_toggle_password),
                tint = MutedGoldText,
              )
            }
          },
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Password,
              imeAction = ImeAction.Done,
            ),
          keyboardActions = KeyboardActions(onDone = { onUnlock(adminIdInput, passwordInput) }),
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_login_pass_input"),
        )

        Button(
          onClick = { onUnlock(adminIdInput, passwordInput) },
          enabled = !isBusy,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = RoyalVelvetBlack,
            ),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .height(52.dp)
              .testTag("admin_unlock_button"),
        ) {
          if (isBusy) {
            CircularProgressIndicator(
              modifier = Modifier.size(22.dp),
              color = RoyalVelvetBlack,
              strokeWidth = 2.5.dp,
            )
          } else {
            Icon(
              imageVector = Icons.Filled.LockOpen,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "LOGIN TO ADMIN PANEL",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            )
          }
        }

        OutlinedButton(
          onClick = { onForgotPass(adminIdInput) },
          enabled = !isBusy,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(44.dp).testTag("admin_forgot_pass_button"),
        ) {
          Text(
            text = "Forgot Password?",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = GoldBright,
          )
        }

        Text(
          text = "Note: Only varneharsh@gmail.com is authorized to unlock the Super Admin Dashboard.",
          style = MaterialTheme.typography.bodySmall,
          color = SubtleText,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
internal fun adminFieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = GoldBright,
    unfocusedBorderColor = RoyalGold.copy(alpha = 0.4f),
    focusedLabelColor = GoldBright,
    unfocusedLabelColor = MutedGoldText,
    focusedTextColor = CreamText,
    unfocusedTextColor = CreamText,
    cursorColor = GoldBright,
    focusedContainerColor = VelvetElevated,
    unfocusedContainerColor = VelvetElevated,
  )
