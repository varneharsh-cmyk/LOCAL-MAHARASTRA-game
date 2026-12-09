package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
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
import com.example.R
import com.example.model.LocalizedStrings
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonTileDark
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldFelt
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldDeep
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated

@Composable
fun AdminLoginGateCard(
  isBusy: Boolean,
  authNotice: String?,
  isAuthError: Boolean,
  authErrorToken: Long = 0L,
  strings: LocalizedStrings,
  onUnlock: (adminId: String, password: String) -> Unit,
  onDismissNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var adminIdInput by remember { mutableStateOf("") }
  var passwordInput by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }
  val context = LocalContext.current

  LaunchedEffect(authNotice, isAuthError, authErrorToken) {
    if (isAuthError && !authNotice.isNullOrBlank()) {
      Toast.makeText(context, authNotice, Toast.LENGTH_LONG).show()
    }
  }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(
          1.4.dp,
          Brush.linearGradient(listOf(GoldBright, GoldDeep, RoyalGold)),
          RoundedCornerShape(18.dp),
        )
        .testTag("admin_login_gate_card"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(Brush.verticalGradient(listOf(EmeraldFeltDark.copy(alpha = 0.65f), VelvetCard)))
          .padding(18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(56.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(GoldBright, RoyalGold, GoldDeep)))
            .border(1.5.dp, CreamText.copy(alpha = 0.65f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.AdminPanelSettings,
          contentDescription = null,
          tint = RoyalVelvetBlack,
          modifier = Modifier.size(30.dp),
        )
      }

      Text(
        text = strings.adminLoginTitle,
        style =
          MaterialTheme.typography.titleLarge.copy(
            fontFamily = CinzelFontFamily,
            fontWeight = FontWeight.Bold,
          ),
        color = GoldBright,
        textAlign = TextAlign.Center,
      )

      Text(
        text = strings.adminLoginSubtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MutedGoldText,
        textAlign = TextAlign.Center,
      )

      if (!authNotice.isNullOrBlank()) {
        AdminAuthNoticeBanner(
          notice = authNotice,
          isError = isAuthError,
          onDismiss = onDismissNotice,
        )
      }

      OutlinedTextField(
        value = adminIdInput,
        onValueChange = { if (it.length <= 64) adminIdInput = it },
        singleLine = true,
        enabled = !isBusy,
        label = { Text(text = strings.adminIdHint, color = MutedGoldText) },
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.AdminPanelSettings,
            contentDescription = null,
            tint = GoldBright,
          )
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = GoldBright,
            unfocusedBorderColor = RoyalGold.copy(alpha = 0.45f),
            focusedTextColor = CreamText,
            unfocusedTextColor = CreamText,
            cursorColor = GoldBright,
            focusedContainerColor = VelvetElevated,
            unfocusedContainerColor = VelvetElevated,
          ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("admin_id_input"),
      )

      OutlinedTextField(
        value = passwordInput,
        onValueChange = { if (it.length <= 64) passwordInput = it },
        singleLine = true,
        enabled = !isBusy,
        label = { Text(text = strings.adminPasswordHint, color = MutedGoldText) },
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.Key,
            contentDescription = null,
            tint = GoldBright,
          )
        },
        trailingIcon = {
          IconButton(
            onClick = { passwordVisible = !passwordVisible },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector =
                if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
              contentDescription = stringResource(R.string.cd_toggle_password_visibility),
              tint = MutedGoldText,
            )
          }
        },
        visualTransformation =
          if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions =
          KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions =
          KeyboardActions(onDone = { onUnlock(adminIdInput, passwordInput) }),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = GoldBright,
            unfocusedBorderColor = RoyalGold.copy(alpha = 0.45f),
            focusedTextColor = CreamText,
            unfocusedTextColor = CreamText,
            cursorColor = GoldBright,
            focusedContainerColor = VelvetElevated,
            unfocusedContainerColor = VelvetElevated,
          ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("admin_password_input"),
      )

      Button(
        onClick = { onUnlock(adminIdInput, passwordInput) },
        enabled = !isBusy,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = RoyalGold,
            contentColor = RoyalVelvetBlack,
          ),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier =
          Modifier.fillMaxWidth()
            .height(50.dp)
            .testTag("unlock_admin_button"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = RoyalVelvetBlack,
            strokeWidth = 2.5.dp,
          )
        } else {
          Icon(
            imageVector = Icons.Filled.LockOpen,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = strings.unlockAdminButton,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
          )
        }
      }

      Text(
        text = "ID: admin@gmail.com (or admin) | Pass: 123456 (or admin123)",
        style = MaterialTheme.typography.labelSmall,
        color = MutedGoldText,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
fun AdminCredentialsSettingsContent(
  currentAdminId: String,
  isUsingDefaultCreds: Boolean,
  isBusy: Boolean,
  authNotice: String?,
  isAuthError: Boolean,
  strings: LocalizedStrings,
  onSaveCredentials: (newAdminId: String, newPassword: String) -> Unit,
  onLockAdminPanel: () -> Unit,
  onDismissNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var newAdminId by remember(currentAdminId) { mutableStateOf(currentAdminId) }
  var newPassword by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (!authNotice.isNullOrBlank()) {
      AdminAuthNoticeBanner(
        notice = authNotice,
        isError = isAuthError,
        onDismiss = onDismissNotice,
      )
    }

    if (isUsingDefaultCreds) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GoldDeep.copy(alpha = 0.28f))
            .border(1.dp, GoldBright.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Warning,
          contentDescription = null,
          tint = GoldBright,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = strings.defaultCredsWarning,
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
          color = GoldBright,
        )
      }
    }

    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
          .testTag("admin_settings_card"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = strings.adminSettingsTitle,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = GoldBright,
        )
        Text(
          text = strings.adminSettingsSub,
          style = MaterialTheme.typography.bodySmall,
          color = MutedGoldText,
        )

        OutlinedTextField(
          value = newAdminId,
          onValueChange = { if (it.length <= 64) newAdminId = it },
          singleLine = true,
          enabled = !isBusy,
          label = { Text(text = strings.newAdminIdHint, color = MutedGoldText) },
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = GoldBright,
              unfocusedBorderColor = RoyalGold.copy(alpha = 0.4f),
              focusedTextColor = CreamText,
              unfocusedTextColor = CreamText,
              cursorColor = GoldBright,
              focusedContainerColor = VelvetElevated,
              unfocusedContainerColor = VelvetElevated,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("settings_admin_id_input"),
        )

        OutlinedTextField(
          value = newPassword,
          onValueChange = { if (it.length <= 64) newPassword = it },
          singleLine = true,
          enabled = !isBusy,
          label = { Text(text = strings.newAdminPassHint, color = MutedGoldText) },
          trailingIcon = {
            IconButton(
              onClick = { passwordVisible = !passwordVisible },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector =
                  if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = stringResource(R.string.cd_toggle_password_visibility),
                tint = MutedGoldText,
              )
            }
          },
          visualTransformation =
            if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = GoldBright,
              unfocusedBorderColor = RoyalGold.copy(alpha = 0.4f),
              focusedTextColor = CreamText,
              unfocusedTextColor = CreamText,
              cursorColor = GoldBright,
              focusedContainerColor = VelvetElevated,
              unfocusedContainerColor = VelvetElevated,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("settings_admin_password_input"),
        )

        Button(
          onClick = {
            onSaveCredentials(newAdminId, newPassword)
            if (newAdminId.trim().length in 2..32 && newPassword.length in 4..64) {
              newPassword = ""
            }
          },
          enabled = !isBusy,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = RoyalVelvetBlack,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(48.dp)
              .testTag("save_admin_creds_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Save,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = strings.saveAdminCredsButton,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
          )
        }
      }
    }

    OutlinedButton(
      onClick = onLockAdminPanel,
      colors =
        ButtonDefaults.outlinedButtonColors(
          containerColor = CrimsonTileDark.copy(alpha = 0.55f),
          contentColor = CreamText,
        ),
      shape = RoundedCornerShape(12.dp),
      modifier =
        Modifier.fillMaxWidth()
          .height(48.dp)
          .testTag("settings_lock_admin_button"),
    ) {
      Icon(
        imageVector = Icons.Filled.LockOpen,
        contentDescription = stringResource(R.string.cd_lock_admin),
        tint = EmeraldBright,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = strings.lockLogoutButton,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
      )
    }
  }
}

@Composable
private fun AdminAuthNoticeBanner(
  notice: String,
  isError: Boolean,
  onDismiss: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (isError) CrimsonTileDark else EmeraldFelt,
    modifier =
      Modifier.fillMaxWidth()
        .border(
          1.dp,
          if (isError) CrimsonBright else EmeraldBright,
          RoundedCornerShape(12.dp),
        )
        .testTag("admin_auth_notice_banner"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = notice,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = if (isError) CreamText else GoldBright,
        modifier = Modifier.weight(1f),
      )
      IconButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.Filled.Close,
          contentDescription = null,
          tint = MutedGoldText,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}
