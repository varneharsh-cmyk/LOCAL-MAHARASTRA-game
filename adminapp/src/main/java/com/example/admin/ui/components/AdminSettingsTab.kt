package com.example.admin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.admin.R
import com.example.admin.data.AdminAppRelease
import com.example.admin.data.AdminGameSettings
import com.example.admin.data.AdminPaymentInfo
import com.example.admin.ui.adminFieldColors
import com.example.admin.ui.theme.CreamText
import com.example.admin.ui.theme.CrimsonBright
import com.example.admin.ui.theme.CrimsonTileDark
import com.example.admin.ui.theme.EmeraldBright
import com.example.admin.ui.theme.EmeraldFelt
import com.example.admin.ui.theme.GoldBright
import com.example.admin.ui.theme.MutedGoldText
import com.example.admin.ui.theme.RoyalGold
import com.example.admin.ui.theme.RoyalVelvetBlack
import com.example.admin.ui.theme.SlateBorder
import com.example.admin.ui.theme.VelvetCard
import com.example.admin.ui.theme.VelvetElevated

private val ROUND_TIMER_OPTIONS = listOf(15, 30, 45, 60)

@Composable
fun AdminSettingsTab(
  firebaseDbUrl: String,
  firebaseAuthToken: String,
  isCloudConnected: Boolean,
  settings: AdminGameSettings,
  appRelease: AdminAppRelease,
  paymentInfo: AdminPaymentInfo,
  currentAdminId: String,
  onSaveFirebaseConfig: (dbUrl: String, token: String) -> Unit,
  onSaveGameSettings: (gameEnabled: Boolean, maintenanceMode: Boolean, maintenanceMessage: String, roundDurationSeconds: Int) -> Unit,
  onPublishAnnouncement: (String) -> Unit,
  onClearAnnouncement: () -> Unit,
  onSavePaymentAndAppInfo: (upiId: String, qrCodeUrl: String, apkUrl: String, version: String) -> Unit,
  onUpdateAdminCreds: (newId: String, newPassword: String) -> Unit,
) {
  var dbUrlInput by remember { mutableStateOf(firebaseDbUrl) }
  var tokenInput by remember { mutableStateOf(firebaseAuthToken) }
  var showSecretToken by remember { mutableStateOf(false) }

  var newAdminId by remember { mutableStateOf(currentAdminId) }
  var newAdminPass by remember { mutableStateOf("") }
  var showNewAdminPass by remember { mutableStateOf(false) }

  var upiIdInput by remember { mutableStateOf(paymentInfo.upiId) }
  var qrCodeUrlInput by remember { mutableStateOf(paymentInfo.qrCodeUrl) }
  var apkUrlInput by remember { mutableStateOf(appRelease.latestApkUrl) }
  var appVersionInput by remember { mutableStateOf(appRelease.appVersion) }

  var gameEnabled by remember { mutableStateOf(settings.gameEnabled) }
  var maintenanceMode by remember { mutableStateOf(settings.maintenanceMode) }
  var maintenanceMessage by remember { mutableStateOf(settings.maintenanceMessage) }
  var roundDuration by remember { mutableIntStateOf(settings.roundDurationSeconds) }
  var announcementInput by remember { mutableStateOf(settings.announcementText) }

  LaunchedEffect(firebaseDbUrl, firebaseAuthToken) {
    dbUrlInput = firebaseDbUrl
    tokenInput = firebaseAuthToken
  }
  LaunchedEffect(currentAdminId) {
    newAdminId = currentAdminId
  }
  LaunchedEffect(paymentInfo) {
    upiIdInput = paymentInfo.upiId
    qrCodeUrlInput = paymentInfo.qrCodeUrl
  }
  LaunchedEffect(appRelease) {
    apkUrlInput = appRelease.latestApkUrl
    appVersionInput = appRelease.appVersion
  }
  LaunchedEffect(settings) {
    gameEnabled = settings.gameEnabled
    maintenanceMode = settings.maintenanceMode
    maintenanceMessage = settings.maintenanceMessage
    roundDuration = settings.roundDurationSeconds
    announcementInput = settings.announcementText
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // 1. Permissions & Firebase Config
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.CloudSync,
            contentDescription = null,
            tint = if (isCloudConnected) EmeraldBright else GoldBright,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "1. Permissions & Firebase Config",
            style = MaterialTheme.typography.titleSmall,
            color = GoldBright,
          )
        }
        Text(
          text =
            "Save your Firebase RTDB Database Secret so Admin REST requests append ?auth=SECRET and never fail with 401/403 Permission Denied.",
          style = MaterialTheme.typography.bodySmall,
          color = MutedGoldText,
        )
        OutlinedTextField(
          value = dbUrlInput,
          onValueChange = { dbUrlInput = it },
          label = { Text("Firebase RTDB URL (https://...-default-rtdb.firebaseio.com)") },
          singleLine = true,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_rtdb_url_input"),
        )
        OutlinedTextField(
          value = tokenInput,
          onValueChange = { tokenInput = it },
          label = { Text("Firebase RTDB Database Secret (?auth=SECRET)") },
          singleLine = true,
          visualTransformation = if (showSecretToken) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(
              onClick = { showSecretToken = !showSecretToken },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = if (showSecretToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = stringResource(R.string.cd_toggle_password),
                tint = MutedGoldText,
              )
            }
          },
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_rtdb_token_input"),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = { onSaveFirebaseConfig(dbUrlInput, tokenInput) },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = EmeraldFelt,
                contentColor = CreamText,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .testTag("admin_save_rtdb_button"),
          ) {
            Text("Save Config & Secret", fontWeight = FontWeight.ExtraBold)
          }
          if (firebaseDbUrl.isNotBlank()) {
            OutlinedButton(
              onClick = {
                dbUrlInput = ""
                tokenInput = ""
                onSaveFirebaseConfig("", "")
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.minimumInteractiveComponentSize().height(48.dp),
            ) {
              Text("Local Only", color = MutedGoldText)
            }
          }
        }
      }
    }

    // 2. Admin Security (View & Update Username & Password)
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.Key,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "2. Admin Security",
            style = MaterialTheme.typography.titleSmall,
            color = GoldBright,
          )
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = VelvetElevated,
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, EmeraldBright.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
        ) {
          Text(
            text = "Current Admin Username: $currentAdminId",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = EmeraldBright,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
        OutlinedTextField(
          value = newAdminId,
          onValueChange = { if (it.length <= 64) newAdminId = it },
          label = { Text("Admin Username / ID (2+ chars)") },
          singleLine = true,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_security_username_input"),
        )
        OutlinedTextField(
          value = newAdminPass,
          onValueChange = { if (it.length <= 64) newAdminPass = it },
          label = { Text("New Admin Password (4+ chars)") },
          singleLine = true,
          visualTransformation = if (showNewAdminPass) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(
              onClick = { showNewAdminPass = !showNewAdminPass },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = if (showNewAdminPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = stringResource(R.string.cd_toggle_password),
                tint = MutedGoldText,
              )
            }
          },
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_security_password_input"),
        )
        Button(
          onClick = {
            onUpdateAdminCreds(newAdminId, newAdminPass)
            if (newAdminId.trim().length >= 2 && newAdminPass.length >= 4) {
              newAdminPass = ""
            }
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = RoyalVelvetBlack,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .height(48.dp)
              .testTag("admin_save_security_button"),
        ) {
          Text("Update Admin Security", fontWeight = FontWeight.ExtraBold)
        }
      }
    }

    // 3. Payment & App Info
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.AccountBalanceWallet,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "3. Payment & App Info",
            style = MaterialTheme.typography.titleSmall,
            color = GoldBright,
          )
        }
        Text(
          text = "Update UPI ID, Payment QR Code link, and Latest APK download link (saved to Firebase RTDB settings node & local storage).",
          style = MaterialTheme.typography.bodySmall,
          color = MutedGoldText,
        )
        OutlinedTextField(
          value = upiIdInput,
          onValueChange = { if (it.length <= 100) upiIdInput = it },
          label = { Text("UPI ID (e.g. merchant@upi)") },
          singleLine = true,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_upi_id_input"),
        )
        OutlinedTextField(
          value = qrCodeUrlInput,
          onValueChange = { if (it.length <= 512) qrCodeUrlInput = it },
          label = { Text("QR Code Link (https://...)") },
          singleLine = true,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_qr_code_input"),
        )
        OutlinedTextField(
          value = apkUrlInput,
          onValueChange = { if (it.length <= 512) apkUrlInput = it },
          label = { Text("App APK Download Link (https://...)") },
          singleLine = true,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_apk_url_input"),
        )
        OutlinedTextField(
          value = appVersionInput,
          onValueChange = { if (it.length <= 32) appVersionInput = it },
          label = { Text("App Version (e.g. v3.0)") },
          singleLine = true,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_app_version_input"),
        )
        Button(
          onClick = { onSavePaymentAndAppInfo(upiIdInput, qrCodeUrlInput, apkUrlInput, appVersionInput) },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = EmeraldFelt,
              contentColor = CreamText,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .height(48.dp)
              .testTag("admin_save_payment_app_button"),
        ) {
          Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Save Payment & App Info", fontWeight = FontWeight.ExtraBold)
        }
      }
    }

    // 4. Game ON/OFF, Maintenance Mode & Round Timer
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.Build,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "4. Game ON/OFF & Maintenance Controls",
            style = MaterialTheme.typography.titleSmall,
            color = GoldBright,
          )
        }

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(if (gameEnabled) VelvetElevated else CrimsonTileDark.copy(alpha = 0.45f))
              .border(
                1.dp,
                if (gameEnabled) EmeraldBright.copy(alpha = 0.5f) else CrimsonBright.copy(alpha = 0.7f),
                RoundedCornerShape(12.dp),
              )
              .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Filled.PowerSettingsNew,
              contentDescription = null,
              tint = if (gameEnabled) EmeraldBright else CrimsonBright,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                text = if (gameEnabled) "Game Active (ON)" else "Game Stopped (OFF)",
                style = MaterialTheme.typography.titleSmall,
                color = CreamText,
              )
              Text(
                text = "Turn OFF to pause betting in the User App",
                style = MaterialTheme.typography.bodySmall,
                color = MutedGoldText,
              )
            }
          }
          Switch(
            checked = gameEnabled,
            onCheckedChange = { gameEnabled = it },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = CreamText,
                checkedTrackColor = EmeraldBright,
                uncheckedThumbColor = CreamText,
                uncheckedTrackColor = CrimsonTileDark,
              ),
          )
        }

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(if (maintenanceMode) CrimsonTileDark.copy(alpha = 0.45f) else VelvetElevated)
              .border(
                1.dp,
                if (maintenanceMode) CrimsonBright.copy(alpha = 0.7f) else RoyalGold.copy(alpha = 0.3f),
                RoundedCornerShape(12.dp),
              )
              .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Maintenance Mode",
              style = MaterialTheme.typography.titleSmall,
              color = CreamText,
            )
            Text(
              text = "Shows maintenance lock screen to players",
              style = MaterialTheme.typography.bodySmall,
              color = MutedGoldText,
            )
          }
          Switch(
            checked = maintenanceMode,
            onCheckedChange = { maintenanceMode = it },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = CreamText,
                checkedTrackColor = CrimsonBright,
                uncheckedThumbColor = RoyalVelvetBlack,
                uncheckedTrackColor = MutedGoldText.copy(alpha = 0.4f),
              ),
          )
        }

        OutlinedTextField(
          value = maintenanceMessage,
          onValueChange = { if (it.length <= 200) maintenanceMessage = it },
          label = { Text("Maintenance Message (optional)") },
          singleLine = true,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        Text(
          text = "Round Spin Timer",
          style = MaterialTheme.typography.labelLarge,
          color = CreamText,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ROUND_TIMER_OPTIONS.forEach { sec ->
            val selected = roundDuration == sec
            Box(
              modifier =
                Modifier.weight(1f)
                  .height(44.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (selected) RoyalGold else VelvetElevated)
                  .border(1.dp, if (selected) GoldBright else SlateBorder, RoundedCornerShape(10.dp))
                  .clickable { roundDuration = sec },
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "${sec}s",
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) RoyalVelvetBlack else CreamText,
              )
            }
          }
        }

        Button(
          onClick = {
            onSaveGameSettings(gameEnabled, maintenanceMode, maintenanceMessage, roundDuration)
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = RoyalVelvetBlack,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .height(48.dp)
              .testTag("admin_save_game_settings_button"),
        ) {
          Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Save Game & Maintenance Settings", fontWeight = FontWeight.ExtraBold)
        }
      }
    }

    // 5. Live Scrolling Announcement / Notice Banner Control
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.Campaign,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Live Announcement / Notice Banner",
            style = MaterialTheme.typography.titleSmall,
            color = GoldBright,
          )
        }
        Text(
          text = "Shows as a scrolling marquee notice at the top of the User App & Web Panel.",
          style = MaterialTheme.typography.bodySmall,
          color = MutedGoldText,
        )
        OutlinedTextField(
          value = announcementInput,
          onValueChange = { if (it.length <= 240) announcementInput = it },
          label = { Text("Announcement Notice Text") },
          singleLine = true,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_announcement_input"),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = { onPublishAnnouncement(announcementInput) },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = EmeraldFelt,
                contentColor = CreamText,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.weight(1.3f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .testTag("admin_publish_announcement_button"),
          ) {
            Text("Publish Notice", fontWeight = FontWeight.ExtraBold)
          }
          OutlinedButton(
            onClick = {
              announcementInput = ""
              onClearAnnouncement()
            },
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .testTag("admin_clear_announcement_button"),
          ) {
            Text("Clear Notice", color = MutedGoldText, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
