package com.example.securemail.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.securemail.R
import com.example.securemail.core.Crypto
import com.example.securemail.core.LocalProfile
import com.example.securemail.core.MessageEnvelope
import com.example.securemail.core.PROTOCOL_LABEL
import com.example.securemail.core.Receipt
import com.example.securemail.core.SecureMailException
import com.example.securemail.core.TrustLevel
import com.example.securemail.data.ReceivedMail
import com.example.securemail.data.SentMail
import com.example.securemail.data.VaultState
import com.example.securemail.ui.theme.Accent
import com.example.securemail.ui.theme.Amber
import com.example.securemail.ui.theme.AmberContainer
import com.example.securemail.ui.theme.Control
import com.example.securemail.ui.theme.Ink
import com.example.securemail.ui.theme.Muted
import com.example.securemail.ui.theme.Outline
import com.example.securemail.ui.theme.Success
import com.example.securemail.ui.theme.SuccessContainer

@Composable
fun MessageDetailScreen(
  viewModel: SecureMailViewModel,
  profile: LocalProfile,
  kind: String,
  messageId: String,
  onBack: () -> Unit,
  onReply: (recipientEmail: String, subject: String) -> Unit,
) {
  val vault = viewModel.vault
  val relay = viewModel.relay
  val context = LocalContext.current
  val received = if (kind == "in") {
    vault.inbox.firstOrNull { it.ownerEmail == profile.email && it.id == messageId }
  } else {
    null
  }
  val sent = if (kind == "out") {
    vault.sent.firstOrNull { it.ownerEmail == profile.email && it.id == messageId }
  } else {
    null
  }
  var detailsExpanded by rememberSaveable(messageId) { mutableStateOf(false) }
  var showImportReceiptSheet by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(messageId, kind) {
    if (received != null && !received.isRead) viewModel.markRead(messageId)
  }

  Scaffold(
    modifier = Modifier
      .fillMaxSize()
      .testTag("message_detail"),
    containerColor = Ink,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      SecureTopBar(
        title = "邮件详情",
        subtitle = if (received != null) "收件 · 已解密并验证签名" else "发件 · 已加密并签名",
        onBack = onBack,
        modifier = Modifier.statusBarsPadding(),
      )
    },
  ) { innerPadding ->
    if (received == null && sent == null) {
      MissingMessage(onBack = onBack, modifier = Modifier.padding(innerPadding))
      return@Scaffold
    }
    val envelope = received?.envelope ?: sent!!.envelope
    val subject = received?.subject ?: sent!!.subject
    val body = received?.body ?: sent!!.body
    val trust = vault.contactFor(
      profile.email,
      if (received != null) received.senderEmail else sent!!.recipientEmail,
    )?.trust
    val receipt = received?.receipt ?: sent?.receipt

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(top = 8.dp, bottom = 32.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = subject,
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 25.sp, lineHeight = 32.sp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
      )

      if (received != null) {
        PartyCard(
          label = "发件人",
          name = received.senderBundle.displayName,
          email = received.senderEmail,
          trust = trust,
          timestampLabel = "发送时间",
          timestamp = received.envelope.sentAt,
        )
      } else if (sent != null) {
        PartyCard(
          label = "收件人",
          name = sent.recipientBundle.displayName,
          email = sent.recipientEmail,
          trust = trust,
          timestampLabel = "发送时间",
          timestamp = sent.sentAt,
        )
      }

      StatusSummaryCard(
        received = received,
        sent = sent,
        trust = trust,
      )

      if (received != null) {
        val senderLocal = vault.profileByEmail(received.senderEmail) != null
        ReceiptCard(
          receipt = received.receipt,
          title = "不可否认回执",
          subtitle = if (senderLocal) {
            "已由你签发并自动送达本机发件人，发件端已验签保存。"
          } else {
            "已由你签发。复制后回传给发件人，对方即可验证这封邮件的签收证据。"
          },
          footnote = "回执绑定本邮件的完整信封摘要；收件人无法否认已收到。",
          buttonText = if (senderLocal) "复制回执凭证" else "复制回执 · 回传给发件人",
          testTag = "copy_receipt_button",
          onCopy = {
            copyToClipboard(context, "密邮签收回执", received.receipt.encode())
            viewModel.showMessage("签收回执已复制")
          },
        )
      } else if (sent != null) {
        val storedReceipt = sent.receipt
        if (storedReceipt != null) {
          ReceiptCard(
            receipt = storedReceipt,
            title = "对方已签收",
            subtitle = "回执签名验证通过，收件人无法否认已经收到这封邮件。",
            footnote = "回执由收件人的 Ed25519 私钥签发，并绑定这封邮件的完整信封摘要。",
            buttonText = "复制回执凭证",
            testTag = "copy_proof_button",
            onCopy = {
              copyToClipboard(context, "密邮签收回执", storedReceipt.encode())
              viewModel.showMessage("签收回执凭证已复制")
            },
          )
        } else {
          PendingReceiptCard(
            relay = relay,
            onCopyEnvelope = {
              copyToClipboard(context, "密邮加密信封", sent.envelope.encode())
              viewModel.showMessage("加密信封已复制，可通过任意不可信信道发送")
            },
            onImportReceipt = { showImportReceiptSheet = true },
          )
        }
      }

      BodyCard(body = body)

      if (received != null) {
        PrimaryButton(
          text = "回复 ${received.senderBundle.displayName}",
          onClick = {
            val cleanSubject = received.subject.trim()
            val replySubject = if (cleanSubject.startsWith("Re:", ignoreCase = true)) cleanSubject else "Re: $cleanSubject"
            onReply(received.senderEmail, replySubject)
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("reply_button"),
          iconRes = R.drawable.ic_send,
        )
      }

      TechnicalDetailsCard(
        envelope = envelope,
        receipt = receipt,
        received = received,
        sent = sent,
        expanded = detailsExpanded,
        onToggle = { detailsExpanded = !detailsExpanded },
      )
    }
  }

  if (showImportReceiptSheet && sent != null) {
    ImportReceiptSheet(
      viewModel = viewModel,
      sentId = sent.id,
      onDismissRequest = { showImportReceiptSheet = false },
    )
  }
}

@Composable
private fun PartyCard(
  label: String,
  name: String,
  email: String,
  trust: TrustLevel?,
  timestampLabel: String,
  timestamp: Long,
) {
  SecureCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(name = name, email = email, size = 44.dp)
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = name,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = email,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (trust != null) TrustBadge(trust)
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = "$timestampLabel  ${formatFullTimestamp(timestamp)}",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun StatusSummaryCard(received: ReceivedMail?, sent: SentMail?, trust: TrustLevel?) {
  val container: Color
  val content: Color
  val iconRes: Int
  val title: String
  val body: String

  when {
    received != null -> {
      if (trust == TrustLevel.TOFU) {
        container = AmberContainer
        content = Amber
        iconRes = R.drawable.ic_warning
        title = "签名有效 · 首次信任"
        body = "发件人签名与邮件完整性已验证，但该公钥尚未人工核对。请通过可信渠道核对指纹，再在联系人详情中升级为已核验。"
      } else {
        container = SuccessContainer
        content = Success
        iconRes = R.drawable.ic_verified
        title = "签名有效 · 来源可信"
        body = if (trust == TrustLevel.LOCAL) {
          "发件人身份对应本机保险库中的另一个身份，Ed25519 签名验证通过，正文未被篡改。"
        } else {
          "已核验发件人公钥指纹，Ed25519 签名验证通过，正文未被篡改。"
        }
      }
    }

    sent != null && sent.hasVerifiedReceipt -> {
      container = SuccessContainer
      content = Success
      iconRes = R.drawable.ic_receipt
      title = "已签收 · 回执验签通过"
      body = "收件人已用其 Ed25519 私钥对邮件摘要签名。发件端完成验签，收件人无法否认收到这封邮件。"
    }

    else -> {
      container = Control
      content = Accent
      iconRes = R.drawable.ic_lock
      title = "已加密签名 · 等待签收"
      body = "邮件已经端到端加密并签名，会自动通过互联网中继投递。收件端上线后自动验签、解密并回签；中继不可用时仍可复制加密信封离线交换。"
    }
  }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = container,
    contentColor = content,
  ) {
    Row(modifier = Modifier.padding(15.dp), verticalAlignment = Alignment.Top) {
      IconTile(
        iconRes = iconRes,
        size = 36.dp,
        iconSize = 18.dp,
        tint = content,
        container = Color(0x22FFFFFF),
        shape = RoundedCornerShape(12.dp),
      )
      Spacer(modifier = Modifier.width(11.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
          fontWeight = FontWeight.SemiBold,
          color = content,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = body,
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
          color = content,
        )
      }
    }
  }
}

@Composable
private fun ReceiptCard(
  receipt: Receipt,
  title: String,
  subtitle: String,
  footnote: String,
  buttonText: String,
  testTag: String,
  onCopy: () -> Unit,
) {
  SecureCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(
          iconRes = R.drawable.ic_receipt,
          size = 38.dp,
          iconSize = 19.dp,
          tint = Success,
          container = SuccessContainer,
          shape = RoundedCornerShape(12.dp),
        )
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp),
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(7.dp))
            StatusPill("已验签", Success, SuccessContainer, iconRes = R.drawable.ic_verified)
          }
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Spacer(modifier = Modifier.height(12.dp))
      ReceiptDataRow("签收时间", formatFullTimestamp(receipt.receivedAt))
      Spacer(modifier = Modifier.height(6.dp))
      ReceiptDataRow("签收人", receipt.recipientEmail)
      Spacer(modifier = Modifier.height(6.dp))
      ReceiptDataRow("回执绑定摘要", receipt.envelopeDigest.take(16) + "…")
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = footnote,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 17.sp),
        color = Muted,
      )
      Spacer(modifier = Modifier.height(12.dp))
      SecondaryButton(
        text = buttonText,
        onClick = onCopy,
        modifier = Modifier
          .fillMaxWidth()
          .testTag(testTag),
        iconRes = R.drawable.ic_copy,
      )
    }
  }
}

@Composable
private fun ReceiptDataRow(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
    Text(
      text = label,
      modifier = Modifier.width(92.dp),
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 17.sp),
      color = Muted,
    )
    Text(
      text = value,
      modifier = Modifier.weight(1f),
      style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun PendingReceiptCard(
  relay: RelayState,
  onCopyEnvelope: () -> Unit,
  onImportReceipt: () -> Unit,
) {
  SecureCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(
          iconRes = R.drawable.ic_info,
          size = 38.dp,
          iconSize = 19.dp,
          tint = Amber,
          container = AmberContainer,
          shape = RoundedCornerShape(12.dp),
        )
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = "等待对方签收",
              style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp),
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(7.dp))
            StatusPill("互联网投递", Accent, Control, iconRes = R.drawable.ic_send)
          }
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = "信封已自动上传到中继并会持续重试；收件端上线后自动验签、解密并回签，回执自动回传。中继无法读取内容或伪造回执。",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      if (relay.lastError != null) {
        Spacer(modifier = Modifier.height(9.dp))
        Text(
          text = "中继暂不可用，将自动重试：${relay.lastError}",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 16.sp),
          color = Amber,
        )
      }
      Spacer(modifier = Modifier.height(13.dp))
      PrimaryButton(
        text = "复制加密信封",
        onClick = onCopyEnvelope,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("copy_envelope_button"),
        iconRes = R.drawable.ic_copy,
      )
      Spacer(modifier = Modifier.height(9.dp))
      SecondaryButton(
        text = "导入对方回执",
        onClick = onImportReceipt,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("import_receipt_button"),
        iconRes = R.drawable.ic_receipt,
      )
    }
  }
}

@Composable
private fun BodyCard(body: String) {
  SecureCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(18.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = "邮件正文",
          style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.weight(1f))
        StatusPill("AES-256-GCM", Accent, Control, iconRes = R.drawable.ic_lock)
      }
      Spacer(modifier = Modifier.height(10.dp))
      SubtleDivider()
      Spacer(modifier = Modifier.height(14.dp))
      SelectionContainer {
        Text(
          text = body.ifBlank { "（无正文）" },
          style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 24.sp),
          color = if (body.isBlank()) Muted else MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun TechnicalDetailsCard(
  envelope: MessageEnvelope,
  receipt: Receipt?,
  received: ReceivedMail?,
  sent: SentMail?,
  expanded: Boolean,
  onToggle: () -> Unit,
) {
  SecureCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = onToggle)
          .padding(16.dp)
          .testTag("technical_details_toggle"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_info),
          contentDescription = null,
          modifier = Modifier.size(17.dp),
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "技术细节与证据",
          modifier = Modifier.weight(1f),
          style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = if (expanded) "收起" else "展开",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      if (expanded) {
        SubtleDivider()
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          DetailLine("协议", PROTOCOL_LABEL)
          DetailLine("邮件标识", envelope.id, mono = true)
          DetailLine("信封摘要 · SHA-256", envelope.digestHex(), mono = true)
          DetailLine("发件人公钥指纹", envelope.senderBundle.fingerprintText(), mono = true)
          DetailLine("密文长度", "${envelope.ciphertext.size} 字节")
          DetailLine("发件人 Ed25519 签名", Crypto.b64(envelope.signature), mono = true)
          if (receipt != null) {
            DetailLine("回执编号", receipt.receiptId, mono = true)
            DetailLine("回执 Ed25519 签名", Crypto.b64(receipt.signature), mono = true)
          }
          if (received != null) {
            DetailLine("收件端验证", "签名有效 · 密文完整 · 载荷解析成功")
          }
          if (sent != null) {
            DetailLine("收件端回执", if (sent.hasVerifiedReceipt) "已验签并保存" else "尚未取得")
          }
        }
      }
    }
  }
}

@Composable
private fun DetailLine(label: String, value: String, mono: Boolean = false) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
      color = Muted,
    )
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      text = value,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("detail_${label}"),
      style = MaterialTheme.typography.bodySmall.copy(
        fontSize = if (mono) 11.sp else 12.sp,
        lineHeight = 17.sp,
      ),
      fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun MissingMessage(onBack: () -> Unit, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    IconTile(
      iconRes = R.drawable.ic_inbox,
      size = 52.dp,
      iconSize = 25.dp,
      tint = MaterialTheme.colorScheme.primary,
      container = MaterialTheme.colorScheme.surfaceVariant,
      shape = RoundedCornerShape(17.dp),
    )
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = "找不到这封邮件",
      style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "当前身份下没有这封邮件，可能已经切换身份。",
      style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(18.dp))
    SecondaryButton(text = "返回", onClick = onBack, modifier = Modifier.fillMaxWidth())
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportReceiptSheet(
  viewModel: SecureMailViewModel,
  sentId: String,
  onDismissRequest: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var code by rememberSaveable { mutableStateOf("") }
  var localError by rememberSaveable { mutableStateOf<String?>(null) }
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
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp)
        .padding(bottom = 28.dp)
        .testTag("import_receipt_sheet"),
    ) {
      Text(
        text = "导入签收回执",
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
      )
      Spacer(modifier = Modifier.height(5.dp))
      Text(
        text = "粘贴收件人回传的签收回执（SMRCPT1.…）。只有收件人对这封邮件摘要的有效签名才会被接受。",
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
        color = colors.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(16.dp))
      OutlinedTextField(
        value = code,
        onValueChange = {
          code = it
          localError = null
        },
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 120.dp)
          .testTag("receipt_code_field"),
        label = { Text("签收回执") },
        placeholder = { Text("SMRCPT1.…") },
        minLines = 4,
        maxLines = 7,
        shape = RoundedCornerShape(16.dp),
        colors = secureTextFieldColors(),
        textStyle = MaterialTheme.typography.bodySmall.copy(
          fontFamily = FontFamily.Monospace,
          fontSize = 12.sp,
          lineHeight = 18.sp,
        ),
      )
      if (localError != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = localError ?: "",
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
          color = colors.error,
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SecondaryButton(
          text = "取消",
          onClick = onDismissRequest,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(10.dp))
        PrimaryButton(
          text = "验签并导入",
          onClick = {
            localError = null
            viewModel.importReceipt(sentId, code.trim())
              .onSuccess {
                viewModel.showMessage("回执验证通过：发件端已获得签收证据")
                onDismissRequest()
              }
              .onFailure { localError = it.userMessage() }
          },
          modifier = Modifier
            .weight(1.4f)
            .testTag("import_receipt_submit"),
          enabled = code.isNotBlank(),
          iconRes = R.drawable.ic_verified,
        )
      }
    }
  }
}
