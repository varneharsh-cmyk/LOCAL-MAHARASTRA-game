package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LiveRoundSettings
import com.example.model.LocalizedStrings
import com.example.model.RouletteRules
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonTileDark
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldFelt
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldDeep
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated

private val ROUND_TIMER_PRESETS = listOf(15, 30, 45, 60)

@Composable
fun AdminGameSettingsCard(
  liveRoundSettings: LiveRoundSettings?,
  isBusy: Boolean,
  notice: String?,
  isError: Boolean,
  strings: LocalizedStrings,
  onSaveGameSettings: (maintenanceMode: Boolean, maintenanceMessage: String, roundDurationSeconds: Int) -> Unit,
  onDismissNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val remoteMaintenance = liveRoundSettings?.maintenanceMode ?: false
  val remoteMessage = liveRoundSettings?.maintenanceMessage.orEmpty()
  val remoteDuration =
    (liveRoundSettings?.roundDurationSeconds ?: RouletteRules.DEFAULT_ROUND_DURATION_SECONDS)
      .coerceIn(10, 300)

  var maintenanceEnabled by remember { mutableStateOf(remoteMaintenance) }
  var maintenanceMessage by remember { mutableStateOf(remoteMessage) }
  var selectedDuration by remember { mutableIntStateOf(remoteDuration) }

  LaunchedEffect(remoteMaintenance, remoteMessage, remoteDuration) {
    maintenanceEnabled = remoteMaintenance
    maintenanceMessage = remoteMessage
    selectedDuration = remoteDuration
  }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
        .testTag("admin_game_settings_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Tune,
          contentDescription = null,
          tint = GoldBright,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = strings.adminGameSettingsTitle,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = GoldBright,
        )
      }

      Text(
        text = strings.adminGameSettingsSub,
        style = MaterialTheme.typography.bodySmall,
        color = MutedGoldText,
      )

      if (!notice.isNullOrBlank()) {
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
              .testTag("game_settings_notice_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = notice,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = if (isError) CreamText else GoldBright,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onDismissNotice,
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

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (maintenanceEnabled) CrimsonTileDark.copy(alpha = 0.45f) else VelvetElevated)
            .border(
              1.dp,
              if (maintenanceEnabled) CrimsonBright.copy(alpha = 0.7f) else RoyalGold.copy(alpha = 0.35f),
              RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.Build,
            contentDescription = null,
            tint = if (maintenanceEnabled) CrimsonBright else GoldBright,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = strings.maintenanceModeToggleLabel,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = CreamText,
          )
        }
        Switch(
          checked = maintenanceEnabled,
          onCheckedChange = { maintenanceEnabled = it },
          enabled = !isBusy,
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = RoyalVelvetBlack,
              checkedTrackColor = CrimsonBright,
              uncheckedThumbColor = GoldBright,
              uncheckedTrackColor = VelvetCard,
            ),
          modifier = Modifier.testTag("maintenance_mode_switch"),
        )
      }

      OutlinedTextField(
        value = maintenanceMessage,
        onValueChange = { if (it.length <= 200) maintenanceMessage = it },
        singleLine = false,
        maxLines = 2,
        enabled = !isBusy,
        label = { Text(text = strings.maintenanceMessageHint, color = MutedGoldText) },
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
        modifier = Modifier.fillMaxWidth().testTag("maintenance_message_input"),
      )

      Text(
        text = strings.roundDurationLabel,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MutedGoldText,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ROUND_TIMER_PRESETS.forEach { seconds ->
          val selected = selectedDuration == seconds
          Box(
            modifier =
              Modifier.weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                  if (selected) Brush.horizontalGradient(listOf(RoyalGold, GoldBright))
                  else Brush.horizontalGradient(listOf(VelvetElevated, VelvetElevated))
                )
                .border(
                  1.dp,
                  if (selected) GoldBright else RoyalGold.copy(alpha = 0.35f),
                  RoundedCornerShape(10.dp),
                )
                .clickable(enabled = !isBusy) { selectedDuration = seconds }
                .testTag("round_duration_${seconds}s"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "${seconds}s",
              style =
                MaterialTheme.typography.labelLarge.copy(
                  fontFamily = JetBrainsMonoFontFamily,
                  fontWeight = FontWeight.ExtraBold,
                ),
              color = if (selected) RoyalVelvetBlack else CreamText,
            )
          }
        }
      }

      Button(
        onClick = {
          onSaveGameSettings(maintenanceEnabled, maintenanceMessage, selectedDuration)
        },
        enabled = !isBusy,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = RoyalGold,
            contentColor = RoyalVelvetBlack,
          ),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_game_settings_button"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = RoyalVelvetBlack,
            strokeWidth = 2.5.dp,
          )
        } else {
          Icon(
            imageVector = Icons.Filled.Save,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = strings.saveGameSettingsButton,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
          )
        }
      }
    }
  }
}

@Composable
fun MaintenanceModeOverlay(
  customMessage: String,
  strings: LocalizedStrings,
  onOpenHiddenAdmin: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val displayMessage = customMessage.trim().ifEmpty { strings.defaultMaintenanceMessage }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(RoyalVelvetBlack.copy(alpha = 0.90f))
        .clickable(enabled = true, onClick = {})
        .padding(24.dp)
        .testTag("maintenance_mode_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .widthIn(max = 460.dp)
          .border(
            1.5.dp,
            Brush.linearGradient(listOf(CrimsonBright, GoldBright, RoyalGold)),
            RoundedCornerShape(22.dp),
          ),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .background(
              Brush.verticalGradient(
                listOf(CrimsonTileDark.copy(alpha = 0.45f), EmeraldFeltDark.copy(alpha = 0.35f), VelvetCard)
              )
            )
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier =
            Modifier.size(64.dp)
              .clip(CircleShape)
              .background(Brush.linearGradient(listOf(GoldBright, RoyalGold, GoldDeep)))
              .border(1.5.dp, CreamText.copy(alpha = 0.65f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Build,
            contentDescription = null,
            tint = RoyalVelvetBlack,
            modifier = Modifier.size(32.dp),
          )
        }

        Text(
          text = strings.maintenanceBannerTitle,
          style =
            MaterialTheme.typography.titleLarge.copy(
              fontFamily = CinzelFontFamily,
              fontWeight = FontWeight.ExtraBold,
            ),
          color = GoldBright,
          textAlign = TextAlign.Center,
        )

        Text(
          text = displayMessage,
          style = MaterialTheme.typography.bodyMedium,
          color = CreamText,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(4.dp))

        TextButton(
          onClick = onOpenHiddenAdmin,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("maintenance_admin_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.AdminPanelSettings,
            contentDescription = null,
            tint = MutedGoldText,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = strings.maintenanceOpenAdminLink,
            style = MaterialTheme.typography.labelLarge,
            color = GoldBright,
          )
        }
      }
    }
  }
}
