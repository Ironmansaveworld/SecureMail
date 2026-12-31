package com.example.securemail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.securemail.R
import com.example.securemail.ui.theme.Accent
import com.example.securemail.ui.theme.Control
import com.example.securemail.ui.theme.Danger
import com.example.securemail.ui.theme.Ink
import com.example.securemail.ui.theme.Muted
import com.example.securemail.ui.theme.Outline

@Composable
fun OnboardingScreen(viewModel: SecureMailViewModel) {
  var name by rememberSaveable { mutableStateOf("") }
  var email by rememberSaveable { mutableStateOf("") }
  var localError by rememberSaveable { mutableStateOf<String?>(null) }

  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor = Ink,
    unfocusedContainerColor = Ink,
    cursorColor = Accent,
    focusedBorderColor = Accent,
    unfocusedBorderColor = Outline,
    focusedLabelColor = Accent,
    unfocusedLabelColor = Muted,
    focusedPlaceholderColor = Muted,
    unfocusedPlaceholderColor = Muted,
    focusedSupportingTextColor = Muted,
    unfocusedSupportingTextColor = Muted,
    errorSupportingTextColor = Danger,
    errorBorderColor = Danger,
    errorLabelColor = Danger,
  )

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Ink)
      .verticalScroll(rememberScrollState())
      .statusBarsPadding()
      .navigationBarsPadding()
      .imePadding()
      .padding(horizontal = 24.dp)
      .padding(top = 22.dp, bottom = 28.dp)
      .testTag("onboarding_screen"),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      BrandMark(size = 42.dp)
      Spacer(modifier = Modifier.width(11.dp))
      Column {
        Text(
          text = "密邮",
          style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 25.sp),
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "SECURE MAIL",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.6.sp),
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Medium,
        )
      }
    }

    Spacer(modifier = Modifier.height(30.dp))
    Text(
      text = buildAnnotatedString {
        append("只有收发双方，\n")
        withStyle(SpanStyle(color = Accent)) { append("才能读到彼此。") }
      },
      style = MaterialTheme.typography.displaySmall.copy(
        fontSize = 34.sp,
        lineHeight = 43.sp,
        letterSpacing = (-0.6).sp,
      ),
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
      text = "端到端加密 · 来源可验证 · 签收不可否认",
      style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(24.dp))
    SecureCard(modifier = Modifier.fillMaxWidth()) {
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(17.dp)) {
        OnboardingFeature(
          iconRes = R.drawable.ic_lock,
          title = "端到端加密",
          body = "每封邮件用临时 X25519 密钥协商，AES-256-GCM 加密。主题与正文只有收件人能解密。",
          tint = Accent,
          container = Control,
        )
        OnboardingFeature(
          iconRes = R.drawable.ic_verified,
          title = "来源可验证",
          body = "发件人用 Ed25519 私钥签名，收件人固定并核对公钥指纹，任何篡改都无法通过验证。",
          tint = MaterialTheme.colorScheme.tertiary,
          container = MaterialTheme.colorScheme.tertiaryContainer,
        )
        OnboardingFeature(
          iconRes = R.drawable.ic_receipt,
          title = "签收不可否认",
          body = "收件端验签并解密后自动签发回执；发件端验证回执后，收件人无法否认已经收到。",
          tint = MaterialTheme.colorScheme.tertiary,
          container = MaterialTheme.colorScheme.tertiaryContainer,
        )
      }
    }

    Spacer(modifier = Modifier.height(24.dp))
    Text(
      text = "创建安全身份",
      style = MaterialTheme.typography.headlineSmall.copy(fontSize = 21.sp, lineHeight = 27.sp),
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = "密钥只在本机生成。地址用于标识身份；跨设备时只有端到端密文会经过互联网中继。",
      style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(14.dp))

    SecureCard(modifier = Modifier.fillMaxWidth()) {
      Column(modifier = Modifier.padding(18.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it
            localError = null
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("name_field"),
          label = { Text("显示名称") },
          placeholder = { Text("例如：林夏") },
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
            .testTag("email_field"),
          label = { Text("邮箱地址") },
          placeholder = { Text("name@securemail.local") },
          supportingText = { Text("此地址是密码学身份标识，不是可收发公网邮件的邮箱账号") },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          colors = fieldColors,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
          textStyle = MaterialTheme.typography.bodyLarge,
        )
        if (localError != null) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = localError ?: "",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.error,
          )
        }
        Spacer(modifier = Modifier.height(16.dp))
        PrimaryButton(
          text = "创建身份并生成密钥",
          onClick = {
            localError = null
            viewModel.createIdentity(name.trim(), email.trim())
              .onSuccess { viewModel.showMessage("安全身份已创建，密钥已保存到本机保险库") }
              .onFailure { localError = it.userMessage() }
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("create_identity_button"),
          enabled = name.isNotBlank() && email.isNotBlank(),
          iconRes = R.drawable.ic_key,
        )
      }
    }

    Spacer(modifier = Modifier.height(14.dp))
    SecondaryButton(
      text = "先体验演示身份",
      onClick = {
        localError = null
        viewModel.loadDemo()
          .onSuccess { viewModel.showMessage("演示身份已载入：林夏与周远") }
          .onFailure { localError = it.userMessage() }
      },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("demo_button"),
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = "一键载入「林夏」和「周远」，立即查看加密、验签与回执的完整流程。",
      modifier = Modifier.fillMaxWidth(),
      style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(22.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        painter = painterResource(R.drawable.ic_lock),
        contentDescription = null,
        modifier = Modifier.size(13.dp),
        tint = Muted,
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = "私钥由 Android Keystore 加密保护",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
        color = Muted,
      )
    }
  }
}

@Composable
private fun OnboardingFeature(
  iconRes: Int,
  title: String,
  body: String,
  tint: Color,
  container: Color,
) {
  Row(verticalAlignment = Alignment.Top) {
    IconTile(
      iconRes = iconRes,
      size = 38.dp,
      iconSize = 19.dp,
      tint = tint,
      container = container,
      shape = RoundedCornerShape(12.dp),
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = body,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
