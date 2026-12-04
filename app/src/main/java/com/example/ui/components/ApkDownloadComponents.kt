package com.example.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.model.ApkReleaseHelper
import com.example.model.AppReleaseInfo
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated
import java.util.Locale

/**
 * Triggers a Play-Policy-compliant browser/download intent using a timestamped cache-buster
 * (?t=<epochMs>) appended to the Admin's live latestApkUrl.
 */
fun triggerAntiCacheApkDownload(
  context: Context,
  appRelease: AppReleaseInfo,
  strings: LocalizedStrings,
  onFeedback: (String) -> Unit,
) {
  val cacheBustedUrl =
    ApkReleaseHelper.buildCacheBustedApkUrl(
      rawUrl = appRelease.latestApkUrl,
      epochMs = System.currentTimeMillis(),
    )
  if (cacheBustedUrl == null) {
    onFeedback(strings.apkLinkNotConfiguredMsg)
    return
  }

  val intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(cacheBustedUrl)).apply {
      addCategory(Intent.CATEGORY_BROWSABLE)
      if (context !is Activity) {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }

  try {
    context.startActivity(intent)
    val badge =
      String.format(
        Locale.US,
        strings.apkVersionBadgeTemplate,
        ApkReleaseHelper.normalizeVersion(appRelease.appVersion),
      )
    onFeedback(String.format(Locale.US, strings.apkDownloadStartedTemplate, badge))
  } catch (_: ActivityNotFoundException) {
    onFeedback(strings.apkLinkNotConfiguredMsg)
  }
}

@Composable
fun StickyApkDownloadBanner(
  appRelease: AppReleaseInfo,
  strings: LocalizedStrings,
  onDownloadClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val glowTransition = rememberInfiniteTransition(label = "apk_banner_glow")
  val glowAlpha by
    glowTransition.animateFloat(
      initialValue = 0.45f,
      targetValue = 0.95f,
      animationSpec = infiniteRepeatable(tween(1000), RepeatMode.Reverse),
      label = "apk_banner_alpha",
    )

  val versionBadge =
    String.format(
      Locale.US,
      strings.apkVersionBadgeTemplate,
      ApkReleaseHelper.normalizeVersion(appRelease.appVersion),
    )

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = EmeraldFeltDark,
    modifier =
      modifier
        .fillMaxWidth()
        .border(
          width = 1.4.dp,
          brush =
            Brush.horizontalGradient(
              listOf(
                EmeraldBright.copy(alpha = glowAlpha),
                GoldBright.copy(alpha = glowAlpha),
                EmeraldBright.copy(alpha = glowAlpha),
              )
            ),
          shape = RoundedCornerShape(14.dp),
        )
        .testTag("sticky_apk_download_banner"),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.horizontalGradient(
              listOf(EmeraldFeltDark, EmeraldFelt.copy(alpha = 0.9f), VelvetCard)
            )
          )
          .padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.size(34.dp)
            .clip(CircleShape)
            .background(EmeraldBright.copy(alpha = 0.18f))
            .border(1.dp, EmeraldBright.copy(alpha = 0.7f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.SystemUpdate,
          contentDescription = null,
          tint = EmeraldBright,
          modifier = Modifier.size(19.dp),
        )
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = strings.apkBannerTitle,
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontWeight = FontWeight.Bold,
              fontSize = 11.5.sp,
            ),
          color = CreamText,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = versionBadge,
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
            ),
          color = GoldBright,
          modifier =
            Modifier.clip(RoundedCornerShape(6.dp))
              .background(RoyalVelvetBlack.copy(alpha = 0.6f))
              .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
              .padding(horizontal = 6.dp, vertical = 2.dp)
              .testTag("sticky_apk_version_badge"),
        )
      }

      Button(
        onClick = onDownloadClick,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = EmeraldBright,
            contentColor = RoyalVelvetBlack,
          ),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .height(48.dp)
            .testTag("sticky_apk_download_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Download,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = strings.downloadApkNowButton,
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontWeight = FontWeight.ExtraBold,
              fontSize = 11.sp,
            ),
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
fun WelcomeApkDownloadModal(
  appRelease: AppReleaseInfo,
  strings: LocalizedStrings,
  onDownloadClick: () -> Unit,
  onDismiss: () -> Unit,
) {
  val versionBadge =
    String.format(
      Locale.US,
      strings.apkVersionBadgeTemplate,
      ApkReleaseHelper.normalizeVersion(appRelease.appVersion),
    )

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(
            1.6.dp,
            Brush.linearGradient(listOf(EmeraldBright, GoldBright, RoyalGold)),
            RoundedCornerShape(22.dp),
          )
          .testTag("welcome_apk_modal"),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .background(
              Brush.verticalGradient(listOf(EmeraldFeltDark.copy(alpha = 0.9f), VelvetCard))
            )
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("welcome_apk_close_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = stringResource(R.string.cd_dismiss_apk_popup),
              tint = MutedGoldText,
            )
          }
        }

        Box(
          modifier =
            Modifier.size(64.dp)
              .clip(CircleShape)
              .background(Brush.linearGradient(listOf(EmeraldBright, GoldBright)))
              .border(2.dp, CreamText.copy(alpha = 0.7f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.PhoneAndroid,
            contentDescription = null,
            tint = RoyalVelvetBlack,
            modifier = Modifier.size(34.dp),
          )
        }

        Text(
          text = strings.welcomePopupTitle,
          style =
            MaterialTheme.typography.titleLarge.copy(
              fontFamily = CinzelFontFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 19.sp,
            ),
          color = GoldBright,
          textAlign = TextAlign.Center,
        )

        Text(
          text = strings.welcomePopupSubtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = CreamText.copy(alpha = 0.9f),
          textAlign = TextAlign.Center,
        )

        Text(
          text = versionBadge,
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
            ),
          color = GoldBright,
          modifier =
            Modifier.clip(RoundedCornerShape(10.dp))
              .background(RoyalVelvetBlack.copy(alpha = 0.75f))
              .border(1.dp, GoldBright.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
              .padding(horizontal = 12.dp, vertical = 5.dp)
              .testTag("modal_apk_version_badge"),
        )

        Button(
          onClick = onDownloadClick,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = EmeraldBright,
              contentColor = RoyalVelvetBlack,
            ),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(52.dp)
              .testTag("modal_download_apk_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Download,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = strings.downloadLatestApkButton,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
          )
        }

        TextButton(
          onClick = onDismiss,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("modal_continue_browser_button"),
        ) {
          Text(
            text = strings.continueInBrowserLink,
            style =
              MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline,
              ),
            color = MutedGoldText,
          )
        }
      }
    }
  }
}

@Composable
fun AdminApkReleaseSettingsCard(
  appRelease: AppReleaseInfo,
  isBusy: Boolean,
  notice: String?,
  isError: Boolean,
  strings: LocalizedStrings,
  onSaveApkRelease: (apkUrl: String, appVersion: String) -> Unit,
  onDismissNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var apkUrlInput by remember(appRelease.latestApkUrl) { mutableStateOf(appRelease.latestApkUrl) }
  var versionInput by remember(appRelease.appVersion) { mutableStateOf(appRelease.appVersion) }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, EmeraldBright.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
        .testTag("admin_apk_settings_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = strings.apkSettingsTitle,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = EmeraldBright,
      )
      Text(
        text = strings.apkSettingsSub,
        style = MaterialTheme.typography.bodySmall,
        color = MutedGoldText,
      )

      if (!notice.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (isError) CrimsonTileDark else EmeraldFelt,
          modifier =
            Modifier.fillMaxWidth()
              .border(
                1.dp,
                if (isError) CrimsonBright else EmeraldBright,
                RoundedCornerShape(10.dp),
              )
              .testTag("apk_settings_notice_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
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
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }
      }

      OutlinedTextField(
        value = apkUrlInput,
        onValueChange = { if (it.length <= 512) apkUrlInput = it },
        singleLine = true,
        enabled = !isBusy,
        label = { Text(text = strings.apkUrlHint, color = MutedGoldText) },
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.Link,
            contentDescription = null,
            tint = EmeraldBright,
          )
        },
        keyboardOptions =
          KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = EmeraldBright,
            unfocusedBorderColor = RoyalGold.copy(alpha = 0.4f),
            focusedTextColor = CreamText,
            unfocusedTextColor = CreamText,
            cursorColor = EmeraldBright,
            focusedContainerColor = VelvetElevated,
            unfocusedContainerColor = VelvetElevated,
          ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("settings_apk_url_input"),
      )

      OutlinedTextField(
        value = versionInput,
        onValueChange = { if (it.length <= 32) versionInput = it },
        singleLine = true,
        enabled = !isBusy,
        label = { Text(text = strings.appVersionHint, color = MutedGoldText) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = EmeraldBright,
            unfocusedBorderColor = RoyalGold.copy(alpha = 0.4f),
            focusedTextColor = CreamText,
            unfocusedTextColor = CreamText,
            cursorColor = EmeraldBright,
            focusedContainerColor = VelvetElevated,
            unfocusedContainerColor = VelvetElevated,
          ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("settings_apk_version_input"),
      )

      Button(
        onClick = { onSaveApkRelease(apkUrlInput, versionInput) },
        enabled = !isBusy,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = EmeraldBright,
            contentColor = RoyalVelvetBlack,
          ),
        shape = RoundedCornerShape(12.dp),
        modifier =
          Modifier.fillMaxWidth()
            .height(48.dp)
            .testTag("save_apk_release_button"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = RoyalVelvetBlack,
            strokeWidth = 2.dp,
          )
        } else {
          Icon(
            imageVector = Icons.Filled.Save,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = strings.saveApkReleaseButton,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
          )
        }
      }
    }
  }
}
