package com.example.securemail.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.securemail.R
import com.example.securemail.core.Contact
import com.example.securemail.core.LocalProfile
import com.example.securemail.core.TrustLevel
import com.example.securemail.data.ReceivedMail
import com.example.securemail.data.SentMail
import com.example.securemail.ui.theme.Accent
import com.example.securemail.ui.theme.Amber
import com.example.securemail.ui.theme.AmberContainer
import com.example.securemail.ui.theme.Card
import com.example.securemail.ui.theme.Control
import com.example.securemail.ui.theme.Ink
import com.example.securemail.ui.theme.Muted
import com.example.securemail.ui.theme.Outline
import com.example.securemail.ui.theme.Success
import com.example.securemail.ui.theme.SuccessContainer

@Composable
fun InboxTab(
  profile: LocalProfile,
  mails: List<ReceivedMail>,
  contacts: List<Contact>,
  onOpenMail: (String) -> Unit,
) {
  val unread = mails.count { !it.isRead }
  val firstUseCount = mails.count { mail ->
    contacts.firstOrNull { it.email == mail.senderEmail }?.trust == TrustLevel.TOFU
  }
  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("inbox_list"),
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 120.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "overview") {
      InboxOverviewCard(total = mails.size, unread = unread, firstUse = firstUseCount, profile = profile)
    }
    item(key = "header") {
      SectionHeader(
        title = "收件箱",
        subtitle = "$unread 封未读 · 共 ${mails.size} 封已解密邮件",
        modifier = Modifier.padding(top = 6.dp),
      )
    }
    if (mails.isEmpty()) {
      item(key = "empty") {
        EmptyMailCard(
          iconRes = R.drawable.ic_inbox,
          title = "还没有收到邮件",
          hint = "当可信联系人给你发信，或导入一份加密信封后，邮件会在这里完成验签与解密。",
          testTag = "inbox_empty",
        )
      }
    } else {
      items(mails, key = { it.id }) { mail ->
        InboxMailCard(
          mail = mail,
          senderTrust = contacts.firstOrNull { it.email == mail.senderEmail }?.trust,
          onClick = { onOpenMail(mail.id) },
        )
      }
    }
  }
}

@Composable
private fun InboxOverviewCard(total: Int, unread: Int, firstUse: Int, profile: LocalProfile) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = CardShape,
    color = Color.Transparent,
    border = BorderStroke(1.dp, Outline),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.horizontalGradient(listOf(Color(0xFF1D2739), Color(0xFF191D25))),
          CardShape,
        ),
    ) {
      Column(modifier = Modifier.padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconTile(
            iconRes = R.drawable.ic_lock,
            size = 42.dp,
            iconSize = 21.dp,
            tint = Accent,
            container = Color(0xFF27334A),
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "通信安全",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
              fontWeight = FontWeight.Medium,
              color = Accent,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "端到端加密已开启",
              style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, lineHeight = 24.sp),
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "只有你与发件人持有解密密钥",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
          MetricCell(label = "已解密", value = total, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
          MetricCell(label = "未读", value = unread, tint = Accent, modifier = Modifier.weight(1f))
          MetricCell(
            label = "首次信任",
            value = firstUse,
            tint = if (firstUse > 0) Amber else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StatusPill("AES-256-GCM", Accent, Color(0xFF263248))
          StatusPill("Ed25519", Success, SuccessContainer)
          StatusPill("X25519", Success, SuccessContainer)
        }
      }
    }
  }
}

@Composable
private fun MetricCell(label: String, value: Int, tint: Color, modifier: Modifier = Modifier) {
  Column(modifier = modifier) {
    Text(
      text = value.toString(),
      style = MaterialTheme.typography.headlineSmall.copy(fontSize = 25.sp, lineHeight = 29.sp),
      fontWeight = FontWeight.SemiBold,
      color = tint,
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
private fun InboxMailCard(mail: ReceivedMail, senderTrust: TrustLevel?, onClick: () -> Unit) {
  SecureCard(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("inbox_mail_${mail.id}"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(name = mail.senderBundle.displayName, email = mail.senderEmail, size = 42.dp)
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = mail.senderBundle.displayName,
              style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(5.dp))
            TrustIndicator(senderTrust)
          }
          Spacer(modifier = Modifier.height(1.dp))
          Text(
            text = mail.senderEmail,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = formatShortTimestamp(mail.receivedAt),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (!mail.isRead) {
            Spacer(modifier = Modifier.height(5.dp))
            Box(
              modifier = Modifier
                .size(7.dp)
                .background(Accent, CircleShape),
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = mail.subject,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
        fontWeight = if (mail.isRead) FontWeight.Medium else FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (mail.body.isNotBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = snippet(mail.body),
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        StatusPill("已解密", Accent, Control, iconRes = R.drawable.ic_lock)
        StatusPill("签名有效", Success, SuccessContainer, iconRes = R.drawable.ic_verified)
        Spacer(modifier = Modifier.weight(1f))
        if (!mail.isRead) {
          StatusPill("未读", Ink, Accent)
        }
      }
    }
  }
}

@Composable
private fun TrustIndicator(trust: TrustLevel?) {
  when (trust) {
    TrustLevel.TOFU -> Icon(
      painter = painterResource(R.drawable.ic_warning),
      contentDescription = "首次信任",
      modifier = Modifier.size(13.dp),
      tint = Amber,
    )

    TrustLevel.LOCAL, TrustLevel.VERIFIED -> Icon(
      painter = painterResource(R.drawable.ic_verified),
      contentDescription = if (trust == TrustLevel.LOCAL) "本机身份" else "已核验",
      modifier = Modifier.size(13.dp),
      tint = Success,
    )

    null -> Unit
  }
}

@Composable
fun SentTab(
  profile: LocalProfile,
  mails: List<SentMail>,
  contacts: List<Contact>,
  onOpenMail: (String) -> Unit,
) {
  val withReceipts = mails.count { it.hasVerifiedReceipt }
  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("sent_list"),
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 120.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "summary") {
      SentSummaryCard(total = mails.size, withReceipts = withReceipts, profile = profile)
    }
    item(key = "header") {
      SectionHeader(
        title = "发件箱",
        subtitle = "$withReceipts 封已获签收回执 · 共 ${mails.size} 封",
        modifier = Modifier.padding(top = 6.dp),
      )
    }
    if (mails.isEmpty()) {
      item(key = "empty") {
        EmptyMailCard(
          iconRes = R.drawable.ic_send,
          title = "还没有发出的邮件",
          hint = "点击右下角「写邮件」，邮件会先用收件人公钥加密，再用你的私钥签名。",
          testTag = "sent_empty",
        )
      }
    } else {
      items(mails, key = { it.id }) { mail ->
        SentMailCard(
          mail = mail,
          recipientTrust = contacts.firstOrNull { it.email == mail.recipientEmail }?.trust,
          onClick = { onOpenMail(mail.id) },
        )
      }
    }
  }
}

@Composable
private fun SentSummaryCard(total: Int, withReceipts: Int, profile: LocalProfile) {
  val allSigned = total > 0 && withReceipts == total
  val title = when {
    total == 0 -> "还没有待签收的邮件"
    allSigned -> "全部 $total 封邮件已签收"
    withReceipts == 0 -> "等待对方签收回执"
    else -> "$withReceipts / $total 封邮件已获得签名回执"
  }
  SecureCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(18.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(
          iconRes = R.drawable.ic_receipt,
          size = 42.dp,
          iconSize = 21.dp,
          tint = if (allSigned) Success else Accent,
          container = if (allSigned) SuccessContainer else Control,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "不可否认签收",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
            fontWeight = FontWeight.Medium,
            color = if (allSigned) Success else Accent,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = "收件人验证并解密后，用其 Ed25519 私钥对邮件摘要签名。发件端验签成功后，收件人无法否认已经收到这封邮件。",
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun SentMailCard(mail: SentMail, recipientTrust: TrustLevel?, onClick: () -> Unit) {
  SecureCard(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("sent_mail_${mail.id}"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(name = mail.recipientBundle.displayName, email = mail.recipientEmail, size = 42.dp)
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "发给 ${mail.recipientBundle.displayName}",
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(1.dp))
          Text(
            text = mail.recipientEmail,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = formatShortTimestamp(mail.sentAt),
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = mail.subject,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (mail.body.isNotBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = snippet(mail.body),
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (mail.hasVerifiedReceipt) {
          StatusPill("已签收", Success, SuccessContainer, iconRes = R.drawable.ic_receipt)
          StatusPill("回执已验签", Success, SuccessContainer, iconRes = R.drawable.ic_verified)
        } else {
          StatusPill("等待签收", Amber, AmberContainer, iconRes = R.drawable.ic_info)
        }
        Spacer(modifier = Modifier.weight(1f))
        if (recipientTrust == TrustLevel.TOFU) {
          StatusPill("首次信任", Amber, AmberContainer)
        } else if (recipientTrust != null) {
          StatusPill("已加密", Accent, Control, iconRes = R.drawable.ic_lock)
        }
      }
    }
  }
}

@Composable
fun EmptyMailCard(iconRes: Int, title: String, hint: String, testTag: String) {
  SecureCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag(testTag),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      IconTile(
        iconRes = iconRes,
        size = 48.dp,
        iconSize = 23.dp,
        tint = MaterialTheme.colorScheme.primary,
        container = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
      )
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 23.sp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = hint,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}
