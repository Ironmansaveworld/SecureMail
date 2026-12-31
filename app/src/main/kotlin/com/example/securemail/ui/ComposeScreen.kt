package com.example.securemail.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.securemail.R
import com.example.securemail.core.Contact
import com.example.securemail.core.LocalProfile
import com.example.securemail.core.TrustLevel
import com.example.securemail.ui.theme.Amber
import com.example.securemail.ui.theme.AmberContainer
import com.example.securemail.ui.theme.Control
import com.example.securemail.ui.theme.Ink
import com.example.securemail.ui.theme.Muted
import com.example.securemail.ui.theme.Success
import com.example.securemail.ui.theme.SuccessContainer

@Composable
fun ComposeScreen(
  viewModel: SecureMailViewModel,
  profile: LocalProfile,
  initialRecipient: String?,
  initialSubject: String,
  onBack: () -> Unit,
  onSent: (String) -> Unit,
) {
  val contacts = viewModel.vault.contactsFor(profile.email)
  var recipientEmail by rememberSaveable { mutableStateOf(initialRecipient ?: "") }
  var subject by rememberSaveable { mutableStateOf(initialSubject) }
  var body by rememberSaveable { mutableStateOf("") }
  var localError by rememberSaveable { mutableStateOf<String?>(null) }
  var showPicker by rememberSaveable { mutableStateOf(false) }
  val recipient = contacts.firstOrNull { it.email == recipientEmail }
  val fieldColors = secureTextFieldColors()

  Scaffold(
    modifier = Modifier
      .fillMaxSize()
      .testTag("compose_screen"),
    containerColor = Ink,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      SecureTopBar(
        title = "写邮件",
        subtitle = "端到端加密 · 只有收件人能解密",
        onBack = onBack,
        modifier = Modifier.statusBarsPadding(),
      )
    },
    bottomBar = {
      Surface(color = Ink) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
          if (localError != null) {
            Text(
              text = localError ?: "",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.padding(bottom = 8.dp),
            )
          }
          PrimaryButton(
            text = "加密并发送",
            onClick = {
              val contact = recipient
              if (contact == null) {
                localError = "请先选择一位可信联系人"
              } else {
                localError = null
                viewModel.sendMail(contact.email, subject, body)
                  .onSuccess { sentId ->
                    viewModel.showMessage("邮件已加密、签名并发出")
                    onSent(sentId)
                  }
                  .onFailure { localError = it.userMessage() }
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("send_button"),
            enabled = recipient != null,
            iconRes = R.drawable.ic_lock,
          )
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(top = 6.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "发件人",
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Avatar(name = profile.displayName, email = profile.email, size = 40.dp)
          Spacer(modifier = Modifier.width(11.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = profile.displayName,
              style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = profile.email,
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          StatusPill("本机身份", MaterialTheme.colorScheme.primary, Control, iconRes = R.drawable.ic_key)
        }
      }

      Text(
        text = "收件人",
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Surface(
        onClick = { showPicker = true },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("recipient_selector"),
        shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
          1.dp,
          if (localError != null && recipient == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
        ),
        contentColor = MaterialTheme.colorScheme.onSurface,
      ) {
        if (recipient == null) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_people),
              contentDescription = null,
              modifier = Modifier.size(19.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(11.dp))
            Text(
              text = "选择一位可信联系人",
              style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "选择",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        } else {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Avatar(name = recipient.displayName, email = recipient.email, size = 40.dp)
            Spacer(modifier = Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = recipient.displayName,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = recipient.email,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TrustBadge(recipient.trust)
          }
        }
      }

      if (recipient?.trust == TrustLevel.TOFU) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = AmberContainer,
          contentColor = Amber,
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(
              painter = painterResource(R.drawable.ic_warning),
              contentDescription = null,
              modifier = Modifier.size(15.dp),
              tint = Amber,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "该联系人尚未核对指纹，当前为「首次信任」。邮件仍会加密，但请先确认对方身份。",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
              color = Amber,
            )
          }
        }
      }

      OutlinedTextField(
        value = subject,
        onValueChange = {
          subject = it
          localError = null
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("subject_field"),
        label = { Text("主题") },
        placeholder = { Text("邮件主题") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = fieldColors,
        textStyle = MaterialTheme.typography.bodyLarge,
      )
      OutlinedTextField(
        value = body,
        onValueChange = {
          body = it
          localError = null
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("body_field"),
        label = { Text("正文") },
        placeholder = { Text("写点什么…") },
        minLines = 8,
        maxLines = 14,
        shape = RoundedCornerShape(16.dp),
        colors = fieldColors,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 23.sp),
      )
      Spacer(modifier = Modifier.height(2.dp))
      SecureCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              painter = painterResource(R.drawable.ic_lock),
              contentDescription = null,
              modifier = Modifier.size(16.dp),
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
              text = "发送前自动完成",
              style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          SecurityBullet("每封邮件生成新的临时 X25519 密钥，协商 AES-256-GCM 会话密钥")
          SecurityBullet("主题与正文只以密文形式进入信封，中继或导出信道无法读取")
          SecurityBullet("用你的 Ed25519 私钥签名，收件人可验证来源与完整性")
          SecurityBullet("收件端验签并解密后自动签发回执；本机立即回传，跨设备经互联网中继自动回传")
          SecurityBullet("发往其他设备时信封自动经互联网中继投递；中继不可用时可复制信封离线发送")
        }
      }
    }
  }

  if (showPicker) {
    RecipientPickerSheet(
      contacts = contacts,
      selectedEmail = recipientEmail,
      onSelect = {
        recipientEmail = it.email
        localError = null
        showPicker = false
      },
      onDismissRequest = { showPicker = false },
    )
  }
}

@Composable
private fun SecurityBullet(text: String) {
  Row(
    modifier = Modifier.padding(bottom = 7.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Surface(
      modifier = Modifier
        .padding(top = 6.dp)
        .width(5.dp)
        .height(5.dp),
      shape = RoundedCornerShape(50),
      color = MaterialTheme.colorScheme.primary,
    ) {}
    Spacer(modifier = Modifier.width(9.dp))
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecipientPickerSheet(
  contacts: List<Contact>,
  selectedEmail: String,
  onSelect: (Contact) -> Unit,
  onDismissRequest: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = MaterialTheme.colorScheme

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
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp)
        .padding(bottom = 28.dp)
        .testTag("recipient_picker"),
    ) {
      Text(
        text = "选择收件人",
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "只能发给已固定在联系人列表中的公钥。点击选择一位可信联系人。",
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
        color = colors.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(14.dp))
      if (contacts.isEmpty()) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          color = colors.surfaceVariant,
        ) {
          Text(
            text = "还没有可信联系人。请先返回「联系人」页，粘贴对方的身份邀请码。",
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
            color = colors.onSurfaceVariant,
          )
        }
      } else {
        contacts.forEach { contact ->
          val selected = contact.email == selectedEmail
          Surface(
            onClick = { onSelect(contact) },
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 9.dp)
              .testTag("recipient_option_${contact.email}"),
            shape = RoundedCornerShape(17.dp),
            color = if (selected) Control else Ink,
            border = BorderStroke(1.dp, if (selected) colors.primary.copy(alpha = 0.6f) else colors.outline),
            contentColor = colors.onSurface,
          ) {
            Row(
              modifier = Modifier.padding(13.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Avatar(name = contact.displayName, email = contact.email, size = 40.dp)
              Spacer(modifier = Modifier.width(11.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = contact.displayName,
                  style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                  fontWeight = FontWeight.SemiBold,
                  color = colors.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = contact.email,
                  style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                  color = colors.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              TrustBadge(contact.trust)
            }
          }
        }
      }
    }
  }
}
