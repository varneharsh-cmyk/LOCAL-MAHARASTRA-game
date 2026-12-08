package com.example.admin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.admin.data.AdminDomainRules
import com.example.admin.data.AdminPlayer
import com.example.admin.data.PlayerStatusFilter
import com.example.admin.data.UserStatusCounts
import com.example.admin.ui.adminFieldColors
import com.example.admin.ui.theme.CreamText
import com.example.admin.ui.theme.CrimsonBright
import com.example.admin.ui.theme.CrimsonTile
import com.example.admin.ui.theme.CrimsonTileDark
import com.example.admin.ui.theme.EmeraldBright
import com.example.admin.ui.theme.EmeraldFelt
import com.example.admin.ui.theme.EmeraldFeltDark
import com.example.admin.ui.theme.GoldBright
import com.example.admin.ui.theme.JetBrainsMonoFontFamily
import com.example.admin.ui.theme.MutedGoldText
import com.example.admin.ui.theme.RoyalGold
import com.example.admin.ui.theme.RoyalVelvetBlack
import com.example.admin.ui.theme.SlateBorder
import com.example.admin.ui.theme.VelvetCard
import com.example.admin.ui.theme.VelvetElevated

@Composable
fun AdminPlayersTab(
  players: List<AdminPlayer>,
  counts: UserStatusCounts,
  filter: PlayerStatusFilter,
  searchQuery: String,
  evaluationEpochMs: Long,
  isCreateUserDialogOpen: Boolean,
  isCreatingUser: Boolean,
  createUserDialogError: String?,
  createUserSuccessMessage: String?,
  passwordResetPlayer: AdminPlayer?,
  isResettingPassword: Boolean,
  passwordResetError: String?,
  deleteConfirmPlayer: AdminPlayer?,
  isDeletingUser: Boolean,
  deleteUserError: String?,
  onSelectFilter: (PlayerStatusFilter) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onOpenCreateUserDialog: () -> Unit,
  onDismissCreateUserDialog: () -> Unit,
  onCreatePlayer: (username: String, password: String, initialCoins: String, isActive: Boolean) -> Unit,
  onTogglePlayerStatus: (playerId: String) -> Unit,
  onOpenResetPassword: (AdminPlayer) -> Unit,
  onDismissResetPassword: () -> Unit,
  onConfirmResetPassword: (playerId: String, newPassword: String) -> Unit,
  onForceLogoutUser: (playerId: String) -> Unit,
  onRequestDeletePlayer: (AdminPlayer) -> Unit,
  onDismissDeletePlayer: () -> Unit,
  onConfirmDeletePlayer: () -> Unit,
  onDeposit: (playerId: String, amount: String) -> Unit,
  onWithdraw: (playerId: String, amount: String) -> Unit,
  onSettleToZero: (playerId: String) -> Unit,
) {
  val amountInputs = remember { mutableStateMapOf<String, String>() }
  val passwordVisibility = remember { mutableStateMapOf<String, Boolean>() }

  var inlineUsername by remember { mutableStateOf("") }
  var inlinePassword by remember { mutableStateOf("") }
  var inlineShowPassword by remember { mutableStateOf(false) }
  var inlineCoins by remember { mutableStateOf("0") }
  var inlineActive by remember { mutableStateOf(true) }

  LaunchedEffect(createUserSuccessMessage) {
    if (!createUserSuccessMessage.isNullOrBlank()) {
      inlineUsername = ""
      inlinePassword = ""
      inlineCoins = "0"
      inlineActive = true
    }
  }

  if (isCreateUserDialogOpen) {
    CreateNewUserModalDialog(
      isBusy = isCreatingUser,
      errorMessage = createUserDialogError,
      onDismiss = onDismissCreateUserDialog,
      onSubmit = onCreatePlayer,
    )
  }

  if (passwordResetPlayer != null) {
    ResetUserPasswordDialog(
      player = passwordResetPlayer,
      isBusy = isResettingPassword,
      errorMessage = passwordResetError,
      onDismiss = onDismissResetPassword,
      onSubmit = { newPass -> onConfirmResetPassword(passwordResetPlayer.id, newPass) },
    )
  }

  if (deleteConfirmPlayer != null) {
    DeleteUserConfirmationDialog(
      player = deleteConfirmPlayer,
      isBusy = isDeletingUser,
      errorMessage = deleteUserError,
      onDismiss = onDismissDeletePlayer,
      onConfirm = onConfirmDeletePlayer,
    )
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Always-visible Create New User Form Card
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.5.dp, RoyalGold.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
          .testTag("admin_inline_create_user_card"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Create New User",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
              color = GoldBright,
            )
            val derivedId = AdminDomainRules.derivePlayerId(inlineUsername)
            Text(
              text = if (derivedId.isNotEmpty()) "User ID: $derivedId" else "Enter Username/User ID, Password & Starting Points",
              style = MaterialTheme.typography.bodySmall,
              color = MutedGoldText,
            )
          }
          OutlinedButton(
            onClick = onOpenCreateUserDialog,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_open_create_user_modal"),
          ) {
            Text("Modal", style = MaterialTheme.typography.labelMedium, color = GoldBright)
          }
        }

        if (!createUserDialogError.isNullOrBlank()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CrimsonTileDark)
                .border(1.dp, CrimsonBright, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = createUserDialogError,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = CreamText,
            )
          }
        } else if (!createUserSuccessMessage.isNullOrBlank()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(EmeraldFeltDark)
                .border(1.dp, EmeraldBright, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = createUserSuccessMessage,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = CreamText,
            )
          }
        }

        OutlinedTextField(
          value = inlineUsername,
          onValueChange = { if (it.length <= 32) inlineUsername = it },
          label = { Text("Username / User ID (e.g. Rahul99)") },
          singleLine = true,
          enabled = !isCreatingUser,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_inline_new_player_name"),
        )

        OutlinedTextField(
          value = inlinePassword,
          onValueChange = { if (it.length <= 64) inlinePassword = it },
          label = { Text("Password (4+ chars)") },
          singleLine = true,
          enabled = !isCreatingUser,
          visualTransformation =
            if (inlineShowPassword) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(
              onClick = { inlineShowPassword = !inlineShowPassword },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = if (inlineShowPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = if (inlineShowPassword) "Hide password" else "Show password",
                tint = GoldBright,
              )
            }
          },
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_inline_new_player_pass"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = inlineCoins,
            onValueChange = { raw -> inlineCoins = raw.filter { it.isDigit() }.take(8) },
            label = { Text("Initial Points / Balance") },
            singleLine = true,
            enabled = !isCreatingUser,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = adminFieldColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1.3f).testTag("admin_inline_new_player_coins"),
          )
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
              Modifier.weight(0.7f)
                .clip(RoundedCornerShape(12.dp))
                .background(VelvetElevated)
                .border(1.dp, SlateBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
          ) {
            Text(
              text = if (inlineActive) "Active" else "Inactive",
              style = MaterialTheme.typography.labelSmall,
              color = if (inlineActive) EmeraldBright else CrimsonBright,
            )
            Switch(
              checked = inlineActive,
              onCheckedChange = { inlineActive = it },
              enabled = !isCreatingUser,
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = RoyalVelvetBlack,
                  checkedTrackColor = EmeraldBright,
                  uncheckedThumbColor = CreamText,
                  uncheckedTrackColor = CrimsonTileDark,
                ),
            )
          }
        }

        Button(
          onClick = {
            onCreatePlayer(
              inlineUsername,
              inlinePassword,
              inlineCoins.ifBlank { "0" },
              inlineActive,
            )
          },
          enabled = !isCreatingUser,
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
              .testTag("admin_inline_create_player_button"),
        ) {
          if (isCreatingUser) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = RoyalVelvetBlack,
              strokeWidth = 2.dp,
            )
          } else {
            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Create User", fontWeight = FontWeight.ExtraBold, maxLines = 1)
          }
        }
      }
    }

    // Search Bar at top of User Management Table
    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchQueryChange,
      label = { Text("Search users by Name or User ID") },
      singleLine = true,
      leadingIcon = {
        Icon(
          imageVector = Icons.Filled.Search,
          contentDescription = null,
          tint = GoldBright,
        )
      },
      trailingIcon = {
        if (searchQuery.isNotEmpty()) {
          IconButton(
            onClick = { onSearchQueryChange("") },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Clear search",
              tint = MutedGoldText,
            )
          }
        }
      },
      colors = adminFieldColors(),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("admin_player_search_input"),
    )

    // Filter Pills
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilterChipButton(
        label = "All (${counts.totalIds})",
        selected = filter == PlayerStatusFilter.ALL,
        onClick = { onSelectFilter(PlayerStatusFilter.ALL) },
        modifier = Modifier.weight(1f),
      )
      FilterChipButton(
        label = "Live (${counts.liveOnline})",
        selected = filter == PlayerStatusFilter.LIVE_ONLY,
        onClick = { onSelectFilter(PlayerStatusFilter.LIVE_ONLY) },
        modifier = Modifier.weight(1f),
      )
      FilterChipButton(
        label = "Offline (${counts.offline})",
        selected = filter == PlayerStatusFilter.OFFLINE_ONLY,
        onClick = { onSelectFilter(PlayerStatusFilter.OFFLINE_ONLY) },
        modifier = Modifier.weight(1f),
      )
    }

    val filtered =
      remember(players, filter, searchQuery, evaluationEpochMs) {
        AdminDomainRules.filterPlayers(players, filter, searchQuery, evaluationEpochMs)
      }

    if (filtered.isEmpty()) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(VelvetElevated)
            .border(1.dp, RoyalGold.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
            .padding(20.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text =
            when {
              players.isEmpty() -> "No registered user IDs yet."
              searchQuery.isNotBlank() -> "No users match \"${searchQuery.trim()}\"."
              else -> "No users match the selected filter."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MutedGoldText,
        )
      }
    } else {
      filtered.forEach { player ->
        val isLive = AdminDomainRules.isPlayerLive(player.lastActiveMs, evaluationEpochMs)
        val lastSeen = AdminDomainRules.formatLastSeen(player.lastActiveMs, evaluationEpochMs)
        val amountText = amountInputs[player.id] ?: ""
        val showPassword = passwordVisibility[player.id] == true

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = VelvetCard,
          modifier =
            Modifier.fillMaxWidth()
              .border(
                1.dp,
                if (isLive) EmeraldBright.copy(alpha = 0.5f) else RoyalGold.copy(alpha = 0.35f),
                RoundedCornerShape(14.dp),
              ),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            // Header: User Name / User ID + Live Badge
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = player.name.ifBlank { player.username },
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = CreamText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "User ID: ${player.userId.ifBlank { player.id }}" +
                    (if (player.referralCode.isNotBlank()) " • Ref: ${player.referralCode}" else ""),
                  style = MaterialTheme.typography.bodySmall,
                  color = MutedGoldText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = if (player.isActive) EmeraldFeltDark else CrimsonTileDark,
                  modifier =
                    Modifier.border(
                      1.dp,
                      if (player.isActive) EmeraldBright else CrimsonBright,
                      RoundedCornerShape(999.dp),
                    )
                      .clickable { onTogglePlayerStatus(player.id) }
                      .testTag("admin_player_status_toggle_${player.id}"),
                ) {
                  Text(
                    text = if (player.isActive) "Active" else "Inactive",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (player.isActive) EmeraldBright else CrimsonBright,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = if (isLive) EmeraldFeltDark else VelvetElevated,
                  modifier =
                    Modifier.border(
                      1.dp,
                      if (isLive) EmeraldBright else SlateBorder,
                      RoundedCornerShape(999.dp),
                    ),
                ) {
                  Text(
                    text = if (isLive) "🟢 LIVE" else "⚫ OFFLINE ($lastSeen)",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isLive) EmeraldBright else MutedGoldText,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            }

            // Password Row with Show / Hide Toggle
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(VelvetElevated)
                  .border(1.dp, SlateBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                  .padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Saved Password",
                  style = MaterialTheme.typography.labelSmall,
                  color = MutedGoldText,
                )
                Text(
                  text =
                    when {
                      player.password.isEmpty() -> "Hashed Only"
                      showPassword -> player.password
                      else -> "••••••"
                    },
                  style =
                    MaterialTheme.typography.bodyMedium.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.SemiBold,
                    ),
                  color = CreamText,
                )
              }
              if (player.password.isNotEmpty()) {
                IconButton(
                  onClick = { passwordVisibility[player.id] = !showPassword },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(
                    imageVector =
                      if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (showPassword) "Hide password" else "Show password",
                    tint = GoldBright,
                  )
                }
              }
            }

            // 3 Points Metrics: Total Added | Total Withdrawn | Live Balance
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              BalanceStatCell(
                label = "Total Added",
                value = AdminDomainRules.formatRupees(player.totalAddedBalance),
                valueColor = EmeraldBright,
                modifier = Modifier.weight(1f),
              )
              BalanceStatCell(
                label = "Total Withdrawn",
                value = AdminDomainRules.formatRupees(player.totalWithdrawn),
                valueColor = CrimsonBright,
                modifier = Modifier.weight(1f),
              )
              BalanceStatCell(
                label = "Live Balance",
                value = AdminDomainRules.formatRupees(player.liveBalance),
                valueColor = GoldBright,
                modifier = Modifier.weight(1f),
              )
            }

            // 3 Bet & Winning Metrics: Total Coins Bet | Winning Coins | All-Time Won
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              BalanceStatCell(
                label = "Total Coins Bet",
                value = AdminDomainRules.formatPts(player.totalCoinsBet),
                valueColor = CreamText,
                modifier = Modifier.weight(1f).testTag("player_total_bet_${player.id}"),
              )
              val lastWin = player.lastSpinWinningCoins
              val winText =
                when {
                  lastWin != null && lastWin > 0L -> "+${AdminDomainRules.formatPts(lastWin)}"
                  player.lastSpinRoundId > 0L || lastWin != null -> "0 Pts"
                  else -> "0 Pts"
                }
              val winColor =
                when {
                  lastWin != null && lastWin > 0L -> EmeraldBright
                  player.lastSpinRoundId > 0L -> CrimsonBright
                  else -> MutedGoldText
                }
              BalanceStatCell(
                label = "Winning Coins",
                value = winText,
                valueColor = winColor,
                modifier = Modifier.weight(1f).testTag("player_winning_coins_${player.id}"),
              )
              BalanceStatCell(
                label = "All-Time Won",
                value = AdminDomainRules.formatPts(player.totalWinningCoins),
                valueColor = if (player.totalWinningCoins > 0L) EmeraldBright else MutedGoldText,
                modifier = Modifier.weight(1f).testTag("player_all_time_won_${player.id}"),
              )
            }

            // Quick Coin Presets (+100, +500, +1000)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(100L, 500L, 1000L).forEach { preset ->
                OutlinedButton(
                  onClick = {
                    val current = amountText.toLongOrNull() ?: 0L
                    amountInputs[player.id] = (current + preset).coerceAtMost(99_999_999L).toString()
                  },
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                  modifier =
                    Modifier.weight(1f)
                      .minimumInteractiveComponentSize()
                      .height(40.dp)
                      .testTag("admin_preset_${preset}_${player.id}"),
                ) {
                  Text(
                    text = "+$preset",
                    color = GoldBright,
                    style = MaterialTheme.typography.labelMedium.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.ExtraBold,
                    ),
                    maxLines = 1,
                  )
                }
              }
            }

            OutlinedTextField(
              value = amountText,
              onValueChange = { raw ->
                amountInputs[player.id] = raw.filter { it.isDigit() }.take(8)
              },
              label = { Text("Points Amount") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              colors = adminFieldColors(),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().testTag("admin_amount_input_${player.id}"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  onDeposit(player.id, amountText)
                  if ((amountText.toLongOrNull() ?: 0L) > 0L) {
                    amountInputs[player.id] = ""
                  }
                },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = EmeraldFelt,
                    contentColor = CreamText,
                  ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .testTag("admin_add_coins_${player.id}"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("+ Add Points", fontWeight = FontWeight.Bold, maxLines = 1)
              }
              Button(
                onClick = {
                  onWithdraw(player.id, amountText)
                  if ((amountText.toLongOrNull() ?: 0L) in 1L..player.liveBalance) {
                    amountInputs[player.id] = ""
                  }
                },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = CrimsonTile,
                    contentColor = CreamText,
                  ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .testTag("admin_deduct_coins_${player.id}"),
              ) {
                Icon(Icons.Filled.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("- Withdraw Points", fontWeight = FontWeight.Bold, maxLines = 1)
              }
              OutlinedButton(
                onClick = { onSettleToZero(player.id) },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(0.65f).minimumInteractiveComponentSize().height(48.dp),
              ) {
                Icon(
                  Icons.Filled.DoneAll,
                  contentDescription = null,
                  tint = GoldBright,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("₹0", color = GoldBright, fontWeight = FontWeight.Bold)
              }
            }

            // Account Security Controls: Block/Unblock, Reset Password, Force Logout
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { onTogglePlayerStatus(player.id) },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(44.dp)
                    .testTag("admin_block_user_${player.id}"),
              ) {
                Icon(
                  imageVector = if (player.isActive) Icons.Filled.Block else Icons.Filled.CheckCircle,
                  contentDescription = null,
                  tint = if (player.isActive) CrimsonBright else EmeraldBright,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = if (player.isActive) "Block User" else "Unblock",
                  color = if (player.isActive) CrimsonBright else EmeraldBright,
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  maxLines = 1,
                )
              }
              OutlinedButton(
                onClick = { onOpenResetPassword(player) },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(44.dp)
                    .testTag("admin_reset_pass_${player.id}"),
              ) {
                Icon(
                  imageVector = Icons.Filled.LockReset,
                  contentDescription = null,
                  tint = GoldBright,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Reset Pass",
                  color = GoldBright,
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  maxLines = 1,
                )
              }
              OutlinedButton(
                onClick = { onForceLogoutUser(player.id) },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(44.dp)
                    .testTag("admin_force_logout_${player.id}"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Logout,
                  contentDescription = null,
                  tint = MutedGoldText,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Force Out",
                  color = CreamText,
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  maxLines = 1,
                )
              }
            }

            Button(
              onClick = { onRequestDeletePlayer(player) },
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = CrimsonTile,
                  contentColor = CreamText,
                ),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .height(44.dp)
                  .testTag("admin_delete_user_${player.id}"),
            ) {
              Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Delete",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                maxLines = 1,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DeleteUserConfirmationDialog(
  player: AdminPlayer,
  isBusy: Boolean,
  errorMessage: String?,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.5.dp, CrimsonBright, RoundedCornerShape(20.dp))
          .testTag("admin_delete_user_dialog"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Delete User",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = CrimsonBright,
          )
          IconButton(
            onClick = onDismiss,
            enabled = !isBusy,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close dialog",
              tint = MutedGoldText,
            )
          }
        }

        Text(
          text = "Are you sure you want to delete this user?",
          style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
          color = CreamText,
        )
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(VelvetElevated)
              .border(1.dp, SlateBorder, RoundedCornerShape(10.dp))
              .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Text(
            text =
              "${player.name.ifBlank { player.username }} • User ID: ${player.userId.ifBlank { player.id }}\nLive Points: ${AdminDomainRules.formatRupees(player.liveBalance)}",
            style = MaterialTheme.typography.bodySmall,
            color = MutedGoldText,
          )
        }

        if (!errorMessage.isNullOrBlank()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CrimsonTileDark)
                .border(1.dp, CrimsonBright, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = errorMessage,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = CreamText,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .testTag("admin_cancel_delete_user_button"),
          ) {
            Text("Cancel", color = CreamText, fontWeight = FontWeight.Bold)
          }
          Button(
            onClick = onConfirm,
            enabled = !isBusy,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = CrimsonTile,
                contentColor = CreamText,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.weight(1.2f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .testTag("admin_confirm_delete_user_button"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = CreamText,
                strokeWidth = 2.dp,
              )
            } else {
              Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Delete", fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ResetUserPasswordDialog(
  player: AdminPlayer,
  isBusy: Boolean,
  errorMessage: String?,
  onDismiss: () -> Unit,
  onSubmit: (newPassword: String) -> Unit,
) {
  var newPasswordInput by remember(player.id) { mutableStateOf("") }
  var showPassword by remember(player.id) { mutableStateOf(false) }

  Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.5.dp, RoyalGold, RoundedCornerShape(20.dp))
          .testTag("admin_reset_password_dialog"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Reset User Password",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
              color = GoldBright,
            )
            Text(
              text = "${player.name.ifBlank { player.username }} (ID: ${player.userId.ifBlank { player.id }})",
              style = MaterialTheme.typography.bodySmall,
              color = MutedGoldText,
            )
          }
          IconButton(
            onClick = onDismiss,
            enabled = !isBusy,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close dialog",
              tint = MutedGoldText,
            )
          }
        }

        if (!errorMessage.isNullOrBlank()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CrimsonTileDark)
                .border(1.dp, CrimsonBright, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = errorMessage,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = CreamText,
            )
          }
        }

        OutlinedTextField(
          value = newPasswordInput,
          onValueChange = { if (it.length <= 64) newPasswordInput = it },
          label = { Text("New Password (4+ chars)") },
          singleLine = true,
          enabled = !isBusy,
          visualTransformation =
            if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(
              onClick = { showPassword = !showPassword },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = if (showPassword) "Hide password" else "Show password",
                tint = GoldBright,
              )
            }
          },
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_reset_password_input"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().height(48.dp),
          ) {
            Text("Cancel", color = CreamText, fontWeight = FontWeight.Bold)
          }
          Button(
            onClick = { onSubmit(newPasswordInput) },
            enabled = !isBusy,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = RoyalGold,
                contentColor = RoyalVelvetBlack,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.weight(1.3f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .testTag("admin_confirm_reset_password_button"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = RoyalVelvetBlack,
                strokeWidth = 2.dp,
              )
            } else {
              Icon(Icons.Filled.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save Password", fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BalanceStatCell(
  label: String,
  value: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(VelvetElevated)
        .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
        .padding(horizontal = 8.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MutedGoldText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = value,
      style =
        MaterialTheme.typography.titleSmall.copy(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.ExtraBold,
        ),
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun FilterChipButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .height(48.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(if (selected) RoyalGold else VelvetElevated)
        .border(1.dp, if (selected) GoldBright else SlateBorder, RoundedCornerShape(10.dp))
        .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
      color = if (selected) RoyalVelvetBlack else CreamText,
    )
  }
}

@Composable
private fun CreateNewUserModalDialog(
  isBusy: Boolean,
  errorMessage: String?,
  onDismiss: () -> Unit,
  onSubmit: (username: String, password: String, initialCoins: String, isActive: Boolean) -> Unit,
) {
  var usernameInput by remember { mutableStateOf("") }
  var passwordInput by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }
  var initialCoinsInput by remember { mutableStateOf("0") }
  var isActiveStatus by remember { mutableStateOf(true) }

  LaunchedEffect(Unit) {
    usernameInput = ""
    passwordInput = ""
    initialCoinsInput = "0"
    isActiveStatus = true
  }

  Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.5.dp, RoyalGold, RoundedCornerShape(20.dp))
          .testTag("admin_create_user_dialog"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Create New User",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = GoldBright,
          )
          IconButton(
            onClick = onDismiss,
            enabled = !isBusy,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close dialog",
              tint = MutedGoldText,
            )
          }
        }

        if (!errorMessage.isNullOrBlank()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CrimsonTileDark)
                .border(1.dp, CrimsonBright, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = errorMessage,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = CreamText,
            )
          }
        }

        OutlinedTextField(
          value = usernameInput,
          onValueChange = { if (it.length <= 32) usernameInput = it },
          label = { Text("Username / User ID (e.g. Rahul99)") },
          singleLine = true,
          enabled = !isBusy,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_new_player_name"),
        )

        OutlinedTextField(
          value = passwordInput,
          onValueChange = { if (it.length <= 64) passwordInput = it },
          label = { Text("Password (4+ chars)") },
          singleLine = true,
          enabled = !isBusy,
          visualTransformation =
            if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(
              onClick = { showPassword = !showPassword },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_new_player_pass_toggle"),
            ) {
              Icon(
                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = if (showPassword) "Hide password" else "Show password",
                tint = GoldBright,
              )
            }
          },
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_new_player_pass"),
        )

        OutlinedTextField(
          value = initialCoinsInput,
          onValueChange = { raw ->
            initialCoinsInput = raw.filter { it.isDigit() }.take(8)
          },
          label = { Text("Initial Coins Balance (Default 0)") },
          singleLine = true,
          enabled = !isBusy,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_new_player_coins"),
        )

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(VelvetElevated)
              .border(1.dp, SlateBorder, RoundedCornerShape(12.dp))
              .padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Account Status",
              style = MaterialTheme.typography.labelMedium,
              color = GoldBright,
            )
            Text(
              text = if (isActiveStatus) "Active (Can log in immediately)" else "Inactive (Disabled)",
              style = MaterialTheme.typography.bodySmall,
              color = if (isActiveStatus) EmeraldBright else CrimsonBright,
            )
          }
          Switch(
            checked = isActiveStatus,
            onCheckedChange = { isActiveStatus = it },
            enabled = !isBusy,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = RoyalVelvetBlack,
                checkedTrackColor = EmeraldBright,
                uncheckedThumbColor = CreamText,
                uncheckedTrackColor = CrimsonTileDark,
              ),
            modifier = Modifier.testTag("admin_new_player_status_switch"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .testTag("admin_cancel_create_user_button"),
          ) {
            Text("Cancel", color = CreamText, fontWeight = FontWeight.Bold)
          }
          Button(
            onClick = {
              onSubmit(
                usernameInput,
                passwordInput,
                initialCoinsInput.ifBlank { "0" },
                isActiveStatus,
              )
            },
            enabled = !isBusy,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = RoyalGold,
                contentColor = RoyalVelvetBlack,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.weight(1.3f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .testTag("admin_create_player_button"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = RoyalVelvetBlack,
                strokeWidth = 2.dp,
              )
            } else {
              Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Create User", fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
          }
        }
      }
    }
  }
}
