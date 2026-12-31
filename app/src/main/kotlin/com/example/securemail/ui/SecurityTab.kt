package com.example.securemail.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.securemail.R
import com.example.securemail.core.LocalProfile
import com.example.securemail.core.PROTOCOL_LABEL
import com.example.securemail.ui.theme.Accent
import com.example.securemail.ui.theme.Amber
import com.example.securemail.ui.theme.AmberContainer
import com.example.securemail.ui.theme.Control
import com.example.securemail.ui.theme.Ink
import com.example.securemail.ui.theme.Muted
import com.example.securemail.ui.theme.Success
import com.example.securemail.ui.theme.SuccessContainer

@Composable
fun SecurityTab(viewModel: SecureMailViewModel, profile: LocalProfile) {
  val context = LocalContext.current
  val vault = viewModel.vault
  val relay = viewModel.relay
  var showImportSheet by rememberSaveable { mutableStateOf(false) }
  var showRelaySheet by rememberSaveable { mutableStateOf(false) }
  val inboxCount = vault.inboxFor(profile.email).size
  val receivedReceipts = vault.sentFor(profile.email).count { it.hasVerifiedReceipt }
  val bundle = profile.toBundle()

  LazyColumn(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("security_screen"),
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 110.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "header") {
      SectionHeader(
        title = "安全中心",
        subtitle = "当前身份的密钥、协议与不可否认证据",
      )
    }
    item(key = "identity") {
      SecureCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(name = profile.displayName, email = profile.email, size = 46.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = profile.displayName,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, lineHeight = 24.sp),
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
            StatusPill("当前身份", Accent, Control, iconRes = R.drawable.ic_key)
          }
          Spacer(modifier = Modifier.height(16.dp))
          Text(
            text = "我的公钥指纹 · SHA-256",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(7.dp))
          MonoBlock(
            text = bundle.fingerprintText(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("identity_fingerprint"),
            fontSize = 11,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            SecondaryButton(
              text = "复制邀请码",
              onClick = {
                copyToClipboard(context, "密邮身份邀请码", bundle.encode())
                viewModel.showMessage("身份邀请码已复制")
              },
              modifier = Modifier
                .weight(1f)
                .testTag("security_copy_invite"),
              iconRes = R.drawable.ic_copy,
            )
            SecondaryButton(
              text = "复制指纹",
              onClick = {
                copyToClipboard(context, "密邮公钥指纹", bundle.fingerprintText())
                viewModel.showMessage("公钥指纹已复制")
              },
              modifier = Modifier
                .weight(1f)
                .testTag("security_copy_fingerprint"),
              iconRes = R.drawable.ic_copy,
            )
          }
          Spacer(modifier = Modifier.height(13.dp))
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Control,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "私钥由 Android Keystore 的 AES-256-GCM 密钥加密保护，不随系统备份导出。",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    item(key = "relay_header") {
      SectionHeader(
        title = "互联网中继",
        subtitle = "跨设备自动收发 · 中继不可信，端到端加密不变",
        modifier = Modifier.padding(top = 6.dp),
      )
    }
    item(key = "relay") {
      RelayCard(
        relay = relay,
        onSync = { viewModel.requestSync(silent = false) },
        onEdit = { showRelaySheet = true },
      )
    }

    item(key = "suite_header") {
      SectionHeader(
        title = "密码套件",
        subtitle = "$PROTOCOL_LABEL · 所有算法均为成熟标准",
        modifier = Modifier.padding(top = 6.dp),
      )
    }
    item(key = "suite") {
      SecureCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          InfoRow(
            iconRes = R.drawable.ic_verified,
            label = "签名与来源证明",
            value = "Ed25519 · 64 字节签名，覆盖完整信封",
            tint = Success,
          )
          InfoRow(
            iconRes = R.drawable.ic_key,
            label = "密钥协商",
            value = "X25519 · 每封邮件一枚临时密钥",
            tint = MaterialTheme.colorScheme.primary,
          )
          InfoRow(
            iconRes = R.drawable.ic_key,
            label = "密钥派生",
            value = "HKDF-SHA256 · 绑定发件人、收件人与邮件 ID",
            tint = MaterialTheme.colorScheme.primary,
          )
          InfoRow(
            iconRes = R.drawable.ic_lock,
            label = "内容加密",
            value = "AES-256-GCM · 主题与正文，附加认证数据绑定信封头",
            tint = Success,
          )
        }
      }
    }

    item(key = "nonrepudiation_header") {
      SectionHeader(
        title = "不可否认回执",
        subtitle = "来源不可否认与签收不可否认",
        modifier = Modifier.padding(top = 6.dp),
      )
    }
    item(key = "nonrepudiation") {
      SecureCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(
              iconRes = R.drawable.ic_receipt,
              size = 40.dp,
              iconSize = 20.dp,
              tint = Success,
              container = SuccessContainer,
              shape = RoundedCornerShape(13.dp),
            )
            Spacer(modifier = Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "双向不可否认",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "发件人不能否认签名，收件人不能否认签收",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = "发件端用 Ed25519 私钥签署整封邮件；收件端验证并解密后，用自己的 Ed25519 私钥签署回执。回执绑定完整信封摘要、双方地址与签收时间，发件端验签成功即持有可验证的签收证据。",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(14.dp))
          Row(modifier = Modifier.fillMaxWidth()) {
            ReceiptMetric(label = "已签发回执", value = inboxCount, modifier = Modifier.weight(1f))
            ReceiptMetric(label = "已获得回执", value = receivedReceipts, modifier = Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "验证方式：详情页 → 技术细节与证据；回执凭证可复制留存，用于后续复核。",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 17.sp),
            color = Muted,
          )
        }
      }
    }

    item(key = "external_header") {
      SectionHeader(
        title = "外部邮件",
        subtitle = "互联网不可用时的离线兜底",
        modifier = Modifier.padding(top = 6.dp),
      )
    }
    item(key = "external") {
      SecureCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(
              iconRes = R.drawable.ic_inbox,
              size = 40.dp,
              iconSize = 20.dp,
              tint = MaterialTheme.colorScheme.primary,
              container = Control,
              shape = RoundedCornerShape(13.dp),
            )
            Spacer(modifier = Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "通过任意不可信信道收发",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "剪贴板、聊天工具、U 盘都能作为离线“中继”",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "正常情况下无需手工交换：发送后信封会自动上传到互联网中继，收件端打开应用即自动验签、解密并回签，回执也会自动回传。中继不可用或离线时，仍可复制「加密信封」发给对方，对方导入后复制回执传回，再在发件详情导入。",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(13.dp))
          SecondaryButton(
            text = "导入加密信封",
            onClick = { showImportSheet = true },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("import_envelope_button"),
            iconRes = R.drawable.ic_inbox,
          )
        }
      }
    }

    item(key = "boundary_header") {
      SectionHeader(
        title = "安全边界",
        subtitle = "设计时明确不保护的威胁",
        modifier = Modifier.padding(top = 6.dp),
      )
    }
    item(key = "boundary") {
      SecureCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
          BoundaryLine("元数据可见：发件人、收件人、发送时间和密文长度不加密，中继仍可观察通信关系。")
          BoundaryLine("互联网中继仅转发密文分片；中继可丢弃或延迟消息，客户端会自动重试，也可以用离线信封/回执兜底。")
          BoundaryLine("公钥真实性：首次交换邀请码时依赖带外核对指纹；仅标记为 TOFU 时存在首次中间人风险。")
          BoundaryLine("不提供可信时间戳、密钥吊销、完整前向保密或账户恢复；密钥泄露后历史邮件可能被解密。")
          BoundaryLine("端点安全：设备被攻破或 Keystore 密钥被提取时，本机明文、私钥与回执可能泄露。")
        }
      }
    }
  }

  if (showImportSheet) {
    ImportEnvelopeSheet(
      viewModel = viewModel,
      onDismissRequest = { showImportSheet = false },
    )
  }

  if (showRelaySheet) {
    RelaySettingsSheet(
      viewModel = viewModel,
      onDismissRequest = { showRelaySheet = false },
    )
  }
}

@Composable
private fun RelayCard(
  relay: RelayState,
  onSync: () -> Unit,
  onEdit: () -> Unit,
) {
  val statusLabel: String
  val statusTint: Color
  val statusContainer: Color
  when {
    relay.syncing -> {
      statusLabel = "同步中"
      statusTint = Accent
      statusContainer = Control
    }

    relay.connected -> {
      statusLabel = "在线"
      statusTint = Success
      statusContainer = SuccessContainer
    }

    relay.lastError != null -> {
      statusLabel = "离线"
      statusTint = Amber
      statusContainer = AmberContainer
    }

    else -> {
      statusLabel = "待同步"
      statusTint = Accent
      statusContainer = Control
    }
  }

  SecureCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("relay_card"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(
          iconRes = R.drawable.ic_send,
          size = 40.dp,
          iconSize = 20.dp,
          tint = statusTint,
          container = statusContainer,
          shape = RoundedCornerShape(13.dp),
        )
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = "互联网投递",
              style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp),
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(7.dp))
            StatusPill(statusLabel, statusTint, statusContainer)
          }
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = "${relay.host}:${relay.port} · ${if (relay.tls) "TLS" else "明文"} · MQTT 3.1.1",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("relay_host"),
          )
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = "发送后自动把加密信封上传到中继；收件端打开应用后自动同步、验签、解密并回签，回执自动回传。中继只能看到密文分片与路由标签。",
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(11.dp))
      Row(modifier = Modifier.fillMaxWidth()) {
        ReceiptMetric(label = "本次新邮件", value = relay.lastEnvelopeCount, modifier = Modifier.weight(1f))
        ReceiptMetric(label = "本次回执", value = relay.lastReceiptCount, modifier = Modifier.weight(1f))
        Column(modifier = Modifier.weight(1.4f)) {
          Text(
            text = relay.lastSyncAt?.let { formatFullTimestamp(it) } ?: "尚未同步",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = "上次同步",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      if (relay.lastError != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = relay.lastError,
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
          color = Amber,
          modifier = Modifier.testTag("relay_error"),
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PrimaryButton(
          text = if (relay.syncing) "同步中…" else "立即同步",
          onClick = onSync,
          modifier = Modifier
            .weight(1.2f)
            .testTag("relay_sync_button"),
          enabled = !relay.syncing,
          iconRes = R.drawable.ic_inbox,
        )
        SecondaryButton(
          text = "修改中继",
          onClick = onEdit,
          modifier = Modifier
            .weight(1f)
            .testTag("relay_edit_button"),
          iconRes = R.drawable.ic_lock,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RelaySettingsSheet(viewModel: SecureMailViewModel, onDismissRequest: () -> Unit) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val current = viewModel.relay
  var host by rememberSaveable(current.host) { mutableStateOf(current.host) }
  var port by rememberSaveable(current.port) { mutableStateOf(current.port.toString()) }
  var tls by rememberSaveable(current.tls) { mutableStateOf(current.tls) }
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
        .testTag("relay_settings_sheet"),
    ) {
      Text(
        text = "互联网中继设置",
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
      )
      Spacer(modifier = Modifier.height(5.dp))
      Text(
        text = "默认使用公共 MQTT 中继 test.mosquitto.org:1883（仅转发端到端密文）。公共中继可能随时不可用，也可能清空保留消息；长期使用建议换成自己的 MQTT 3.1.1 中继（需支持 retained 消息，建议开启 TLS）。",
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
        color = colors.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(16.dp))
      OutlinedTextField(
        value = host,
        onValueChange = {
          host = it
          localError = null
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("relay_host_field"),
        label = { Text("中继主机名") },
        placeholder = { Text("test.mosquitto.org") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = secureTextFieldColors(),
        textStyle = MaterialTheme.typography.bodyMedium,
      )
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedTextField(
        value = port,
        onValueChange = {
          port = it.filter(Char::isDigit).take(5)
          localError = null
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("relay_port_field"),
        label = { Text("端口") },
        placeholder = { Text("1883") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = secureTextFieldColors(),
        textStyle = MaterialTheme.typography.bodyMedium,
      )
      Spacer(modifier = Modifier.height(10.dp))
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Control,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "使用 TLS 加密连接",
              style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
              color = colors.onSurface,
            )
            Text(
              text = "关闭后直接使用明文 MQTT；不推荐在公网使用",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 16.sp),
              color = colors.onSurfaceVariant,
            )
          }
          Switch(
            checked = tls,
            onCheckedChange = { tls = it },
            modifier = Modifier.testTag("relay_tls_switch"),
          )
        }
      }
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
          text = "保存并同步",
          onClick = {
            localError = null
            val portNumber = port.toIntOrNull()
            if (portNumber == null) {
              localError = "端口必须是 1–65535 的数字"
            } else {
              viewModel.saveRelaySettings(host, portNumber, tls)
                .onSuccess {
                  viewModel.showMessage("中继设置已保存，正在重新同步")
                  onDismissRequest()
                }
                .onFailure { localError = it.userMessage() }
            }
          },
          modifier = Modifier
            .weight(1.4f)
            .testTag("relay_settings_save"),
          enabled = host.isNotBlank() && port.isNotBlank(),
          iconRes = R.drawable.ic_verified,
        )
      }
    }
  }
}

@Composable
private fun ReceiptMetric(label: String, value: Int, modifier: Modifier = Modifier) {
  Column(modifier = modifier) {
    Text(
      text = value.toString(),
      style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 28.sp),
      fontWeight = FontWeight.SemiBold,
      color = Success,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun BoundaryLine(text: String) {
  Row(verticalAlignment = Alignment.Top) {
    Surface(
      modifier = Modifier
        .padding(top = 7.dp)
        .width(4.dp)
        .height(4.dp),
      shape = RoundedCornerShape(50),
      color = Amber,
    ) {}
    Spacer(modifier = Modifier.width(9.dp))
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportEnvelopeSheet(viewModel: SecureMailViewModel, onDismissRequest: () -> Unit) {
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
        .testTag("import_envelope_sheet"),
    ) {
      Text(
        text = "导入加密信封",
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
      )
      Spacer(modifier = Modifier.height(5.dp))
      Text(
        text = "粘贴发给当前身份的加密信封（SMENV1.…）。内容会先在本地验签、解密并保存，然后自动签发一份签收回执。",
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
          .testTag("envelope_code_field"),
        label = { Text("加密信封") },
        placeholder = { Text("SMENV1.…") },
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
          text = "验签并解密",
          onClick = {
            localError = null
            viewModel.importEnvelope(code.trim())
              .onSuccess { duplicate ->
                viewModel.showMessage(
                  if (duplicate) "这封邮件已在收件箱中，未重复处理" else "邮件已验签、解密并签发回执",
                )
                onDismissRequest()
              }
              .onFailure { localError = it.userMessage() }
          },
          modifier = Modifier
            .weight(1.4f)
            .testTag("import_envelope_submit"),
          enabled = code.isNotBlank(),
          iconRes = R.drawable.ic_lock,
        )
      }
    }
  }
}
