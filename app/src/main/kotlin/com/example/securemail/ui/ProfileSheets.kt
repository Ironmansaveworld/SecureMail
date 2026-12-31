package com.example.securemail.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.securemail.R
import com.example.securemail.core.LocalProfile
import com.example.securemail.data.SecureMailEngine
import com.example.securemail.ui.theme.Accent
import com.example.securemail.ui.theme.Control
import com.example.securemail.ui.theme.Muted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSheet(
  viewModel: SecureMailViewModel,
  activeProfile: LocalProfile,
  onDismissRequest: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var showNewForm by rememberSaveable { mutableStateOf(false) }
  var localError by rememberSaveable { mutableStateOf<String?>(null) }
  val colors = MaterialTheme.colorScheme
  val profiles = viewModel.vault.profiles
  val demoLoaded = profiles.any { it.email == SecureMailEngine.DEMO_LIN_EMAIL } &&
    profiles.any { it.email == SecureMailEngine.DEMO_ZHOU_EMAIL }

  ModalBottomSheet(
    onDismissRequest = onDismissRequest,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = colors.surface,
    contentColor = colors.onSurface,
    scrimColor = Color.Black.copy(alpha = 0.72f),
    dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outline) },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp)
        .padding(bottom = 28.dp)
        .testTag("account_sheet"),
    ) {
      if (!showNewForm) {
        Text(
          text = "身份与账户",
          style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
          fontWeight = FontWeight.SemiBold,
          color = colors.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "每个身份都有独立的 Ed25519 签名密钥、X25519 加密密钥与收件箱。切换身份即可在单机体验完整收发与回执流程。",
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
          color = colors.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        profiles.forEach { profile ->
          val selected = profile.id == activeProfile.id
          Surface(
            onClick = {
              if (!selected) {
                localError = null
                viewModel.switchProfile(profile.id)
                  .onSuccess {
                    viewModel.showMessage("已切换为 ${profile.displayName}")
                    onDismissRequest()
                  }
                  .onFailure { localError = it.userMessage() }
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 10.dp)
              .testTag("profile_option_${profile.email}"),
            shape = RoundedCornerShape(17.dp),
            color = if (selected) Control else colors.surface,
            border = BorderStroke(1.dp, if (selected) Accent.copy(alpha = 0.55f) else colors.outline),
            contentColor = colors.onSurface,
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Avatar(name = profile.displayName, email = profile.email, size = 40.dp)
              Spacer(modifier = Modifier.width(11.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = profile.displayName,
                  style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                  fontWeight = FontWeight.SemiBold,
                  color = colors.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = profile.email,
                  style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                  color = colors.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              if (selected) {
                StatusPill("当前", Accent, Color(0xFF283246))
              } else {
                Icon(
                  painter = painterResource(R.drawable.ic_chevron_right),
                  contentDescription = "切换至该身份",
                  modifier = Modifier.size(18.dp),
                  tint = Muted,
                )
              }
            }
          }
        }
        if (localError != null) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = localError ?: "",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
            color = colors.error,
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          SecondaryButton(
            text = "新建身份",
            onClick = {
              localError = null
              showNewForm = true
            },
            modifier = Modifier
              .weight(1f)
              .testTag("new_identity_button"),
            iconRes = R.drawable.ic_add,
          )
          if (!demoLoaded) {
            SecondaryButton(
              text = "载入演示",
              onClick = {
                localError = null
                viewModel.loadDemo()
                  .onSuccess {
                    viewModel.showMessage("演示身份已载入：林夏与周远")
                    onDismissRequest()
                  }
                  .onFailure { localError = it.userMessage() }
              },
              modifier = Modifier
                .weight(1f)
                .testTag("load_demo_button"),
              iconRes = R.drawable.ic_shield,
            )
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = "身份私钥只保存在本机加密保险库，不提供云端同步或账户恢复。",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 17.sp),
          color = Muted,
        )
      } else {
        NewIdentityForm(
          viewModel = viewModel,
          onBack = {
            localError = null
            showNewForm = false
          },
          onCreated = {
            viewModel.showMessage("新身份已创建并切换")
            onDismissRequest()
          },
        )
      }
    }
  }
}

@Composable
private fun NewIdentityForm(
  viewModel: SecureMailViewModel,
  onBack: () -> Unit,
  onCreated: () -> Unit,
) {
  var name by rememberSaveable { mutableStateOf("") }
  var email by rememberSaveable { mutableStateOf("") }
  var localError by rememberSaveable { mutableStateOf<String?>(null) }
  val colors = MaterialTheme.colorScheme
  val fieldColors = secureTextFieldColors()

  Text(
    text = "新建身份",
    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
    fontWeight = FontWeight.SemiBold,
    color = colors.onSurface,
  )
  Spacer(modifier = Modifier.height(4.dp))
  Text(
    text = "将在本机生成一对新的 Ed25519 签名密钥和 X25519 加密密钥。",
    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
    color = colors.onSurfaceVariant,
  )
  Spacer(modifier = Modifier.height(16.dp))
  OutlinedTextField(
    value = name,
    onValueChange = {
      name = it
      localError = null
    },
    modifier = Modifier
      .fillMaxWidth()
      .testTag("new_identity_name_field"),
    label = { Text("显示名称") },
    placeholder = { Text("例如：陈默") },
    singleLine = true,
    shape = RoundedCornerShape(16.dp),
    colors = fieldColors,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
    textStyle = MaterialTheme.typography.bodyLarge,
  )
  Spacer(modifier = Modifier.height(12.dp))
  OutlinedTextField(
    value = email,
    onValueChange = {
      email = it
      localError = null
    },
    modifier = Modifier
      .fillMaxWidth()
      .testTag("new_identity_email_field"),
    label = { Text("邮箱地址") },
    placeholder = { Text("name@securemail.local") },
    singleLine = true,
    shape = RoundedCornerShape(16.dp),
    colors = fieldColors,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
    textStyle = MaterialTheme.typography.bodyLarge,
  )
  if (localError != null) {
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = localError ?: "",
      style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
      color = colors.error,
    )
  }
  Spacer(modifier = Modifier.height(18.dp))
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SecondaryButton(
      text = "返回",
      onClick = onBack,
      modifier = Modifier.weight(1f),
    )
    PrimaryButton(
      text = "创建身份",
      onClick = {
        localError = null
        viewModel.createIdentity(name.trim(), email.trim())
          .onSuccess { onCreated() }
          .onFailure { localError = it.userMessage() }
      },
      modifier = Modifier
        .weight(1f)
        .testTag("create_identity_submit"),
      enabled = name.isNotBlank() && email.isNotBlank(),
      iconRes = R.drawable.ic_key,
    )
  }
}
