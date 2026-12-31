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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsTab(viewModel: SecureMailViewModel, profile: LocalProfile) {
  val context = LocalContext.current
  val contacts = viewModel.vault.contactsFor(profile.email)
  var showAddSheet by rememberSaveable { mutableStateOf(false) }
  var selectedEmail by rememberSaveable { mutableStateOf<String?>(null) }
  val selectedContact = contacts.firstOrNull { it.email == selectedEmail }

  LazyColumn(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("contacts_list"),
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 110.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "header") {
      SectionHeader(
        title = "联系人",
        subtitle = "只信任你主动添加并核对过的公钥",
        action = {
          PillActionButton(
            text = "添加",
            onClick = { showAddSheet = true },
            iconRes = R.drawable.ic_add,
            modifier = Modifier.testTag("add_contact_button"),
          )
        },
      )
    }
    item(key = "invite") {
      InviteCard(
        profile = profile,
        onCopy = {
          copyToClipboard(context, "密邮身份邀请码", profile.toBundle().encode())
          viewModel.showMessage("身份邀请码已复制")
        },
      )
    }
    item(key = "contacts_label") {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "信任联系人",
          style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
          text = "${contacts.size} 位",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
          color = Muted,
        )
      }
    }
    if (contacts.isEmpty()) {
      item(key = "empty") {
        EmptyMailCard(
          iconRes = R.drawable.ic_people,
          title = "还没有可信联系人",
          hint = "没有固定的公钥，就不会向任何地址发送邮件。点击「添加」，粘贴对方通过可信渠道发来的身份邀请码。",
          testTag = "contacts_empty",
        )
      }
    } else {
      items(contacts, key = { it.email }) { contact ->
        ContactCard(contact = contact, onClick = { selectedEmail = contact.email })
      }
    }
  }

  if (showAddSheet) {
    AddContactSheet(viewModel = viewModel, onDismissRequest = { showAddSheet = false })
  }
  if (selectedContact != null) {
    ContactDetailSheet(
      viewModel = viewModel,
      contact = selectedContact,
      onDismissRequest = { selectedEmail = null },
    )
  }
}

@Composable
private fun InviteCard(profile: LocalProfile, onCopy: () -> Unit) {
  SecureCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(18.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(
          iconRes = R.drawable.ic_key,
          size = 40.dp,
          iconSize = 19.dp,
          tint = MaterialTheme.colorScheme.primary,
          container = Control,
        )
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "邀请对方添加你",
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = profile.email,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = "邀请码内含你的自签名公钥。请通过可信渠道发给对方，并通过电话或当面核对指纹，避免首次交换被中间人替换。",
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(12.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = "指纹",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
          color = Muted,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = profile.toBundle().shortFingerprint(),
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
      SecondaryButton(
        text = "复制身份邀请码",
        onClick = onCopy,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("copy_invite_button"),
        iconRes = R.drawable.ic_copy,
      )
    }
  }
}

@Composable
private fun ContactCard(contact: Contact, onClick: () -> Unit) {
  SecureCard(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("contact_card_${contact.email}"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(name = contact.displayName, email = contact.email, size = 42.dp)
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = contact.displayName,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(1.dp))
          Text(
            text = contact.email,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        TrustBadge(contact.trust)
      }
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = "公钥指纹  ${contact.toBundle().shortFingerprint()}",
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
        fontFamily = FontFamily.Monospace,
        color = Muted,
        maxLines = 1,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddContactSheet(viewModel: SecureMailViewModel, onDismissRequest: () -> Unit) {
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
        .testTag("add_contact_sheet"),
    ) {
      Text(
        text = "添加可信联系人",
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "粘贴对方通过可信渠道发来的身份邀请码（SMID1.…）。邀请码自带自签名公钥，添加后默认为「首次信任」，核对指纹后可升级为「已核验」。",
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
          .heightIn(min = 128.dp)
          .testTag("invite_code_field"),
        label = { Text("身份邀请码") },
        placeholder = { Text("SMID1.…") },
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
      Spacer(modifier = Modifier.height(14.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          androidx.compose.material3.Icon(
            painter = painterResource(R.drawable.ic_lock),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = Muted,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "公钥将固定在本地保险库中",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = Muted,
          )
        }
        SecondaryButton(
          text = "取消",
          onClick = onDismissRequest,
          modifier = Modifier.testTag("add_contact_cancel"),
        )
      }
      Spacer(modifier = Modifier.height(10.dp))
      PrimaryButton(
        text = "验证并添加",
        onClick = {
          localError = null
          viewModel.addContact(code.trim())
            .onSuccess {
              viewModel.showMessage("联系人已添加，核对指纹后可标记为已核验")
              onDismissRequest()
            }
            .onFailure { localError = it.userMessage() }
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("add_contact_submit"),
        enabled = code.isNotBlank(),
        iconRes = R.drawable.ic_verified,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactDetailSheet(
  viewModel: SecureMailViewModel,
  contact: Contact,
  onDismissRequest: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val context = LocalContext.current
  var localError by rememberSaveable { mutableStateOf<String?>(null) }
  val colors = MaterialTheme.colorScheme
  val bundle = contact.toBundle()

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
        .padding(bottom = 30.dp)
        .testTag("contact_detail_sheet"),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(name = contact.displayName, email = contact.email, size = 54.dp)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = contact.displayName,
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = contact.email,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
      TrustBadge(contact.trust)
      Spacer(modifier = Modifier.height(14.dp))

      TrustNote(contact.trust)
      Spacer(modifier = Modifier.height(18.dp))

      Text(
        text = "公钥指纹（SHA-256）",
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
        fontWeight = FontWeight.Medium,
        color = colors.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(8.dp))
      MonoBlock(
        text = bundle.fingerprintText(),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("contact_fingerprint"),
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "请通过电话、当面等带外方式与对方核对以上指纹。指纹一致，才能确认这个公钥确实属于对方。",
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
        color = colors.onSurfaceVariant,
      )

      if (localError != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = localError ?: "",
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
          color = colors.error,
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
      if (contact.trust == TrustLevel.TOFU) {
        PrimaryButton(
          text = "我已核对，标记为已核验",
          onClick = {
            localError = null
            viewModel.verifyContact(contact.email)
              .onSuccess {
                viewModel.showMessage("${contact.displayName} 已标记为已核验")
                onDismissRequest()
              }
              .onFailure { localError = it.userMessage() }
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("verify_contact_button"),
          iconRes = R.drawable.ic_verified,
        )
        Spacer(modifier = Modifier.height(10.dp))
      }
      SecondaryButton(
        text = "复制公钥指纹",
        onClick = {
          copyToClipboard(context, "密邮公钥指纹 ${contact.displayName}", bundle.fingerprintText())
          viewModel.showMessage("公钥指纹已复制")
        },
        modifier = Modifier.fillMaxWidth(),
        iconRes = R.drawable.ic_copy,
      )
    }
  }
}

@Composable
private fun TrustNote(trust: TrustLevel) {
  val (container, content) = when (trust) {
    TrustLevel.VERIFIED -> SuccessContainer to Success
    TrustLevel.LOCAL -> Control to MaterialTheme.colorScheme.primary
    TrustLevel.TOFU -> AmberContainer to Amber
  }
  val text = when (trust) {
    TrustLevel.VERIFIED -> "已核验：你已通过带外方式核对该公钥指纹，可以确认这个公钥属于对方。"
    TrustLevel.LOCAL -> "本机身份：该联系人对应本机保险库中的另一个身份，密钥已由本机 Keystore 保护。"
    TrustLevel.TOFU -> "首次信任：邀请码证明了公钥与身份自签名一致，但尚未排除首次交换时的中间人。请先核对指纹再升级为已核验。"
  }
  androidx.compose.material3.Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = container,
    contentColor = content,
  ) {
    Text(
      text = text,
      modifier = Modifier.padding(14.dp),
      style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 19.sp),
      color = content,
    )
  }
}
