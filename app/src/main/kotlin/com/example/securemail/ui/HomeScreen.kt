package com.example.securemail.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.securemail.R
import com.example.securemail.core.LocalProfile
import com.example.securemail.ui.theme.Accent
import com.example.securemail.ui.theme.Ink
import com.example.securemail.ui.theme.Muted
import com.example.securemail.ui.theme.Outline

enum class HomeTab(val label: String, val iconRes: Int) {
  INBOX("收件箱", R.drawable.ic_inbox),
  SENT("发件箱", R.drawable.ic_send),
  CONTACTS("联系人", R.drawable.ic_people),
  SECURITY("安全", R.drawable.ic_shield),
}

@Composable
fun HomeScreen(
  viewModel: SecureMailViewModel,
  profile: LocalProfile,
  tab: HomeTab,
  onTabSelected: (HomeTab) -> Unit,
  onCompose: () -> Unit,
  onOpenMail: (String, String) -> Unit,
) {
  var showAccountSheet by rememberSaveable { mutableStateOf(false) }
  val vault = viewModel.vault
  val inbox = vault.inboxFor(profile.email)
  val sent = vault.sentFor(profile.email)
  val contacts = vault.contactsFor(profile.email)

  Scaffold(
    modifier = Modifier
      .fillMaxSize()
      .testTag("home_screen"),
    containerColor = Ink,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = { HomeTopBar(profile = profile, onAccountClick = { showAccountSheet = true }) },
    bottomBar = { HomeBottomBar(selected = tab, onSelected = onTabSelected) },
    floatingActionButton = {
      if (tab == HomeTab.INBOX || tab == HomeTab.SENT) {
        ExtendedFloatingActionButton(
          onClick = onCompose,
          modifier = Modifier.testTag("compose_fab"),
          shape = RoundedCornerShape(18.dp),
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          icon = {
            Icon(
              painter = painterResource(R.drawable.ic_add),
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          text = { Text("写邮件", fontSize = 14.sp, fontWeight = FontWeight.Medium) },
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      when (tab) {
        HomeTab.INBOX -> InboxTab(
          profile = profile,
          mails = inbox,
          contacts = contacts,
          onOpenMail = { id -> onOpenMail("in", id) },
        )

        HomeTab.SENT -> SentTab(
          profile = profile,
          mails = sent,
          contacts = contacts,
          onOpenMail = { id -> onOpenMail("out", id) },
        )

        HomeTab.CONTACTS -> ContactsTab(viewModel = viewModel, profile = profile)
        HomeTab.SECURITY -> SecurityTab(viewModel = viewModel, profile = profile)
      }
    }
  }

  if (showAccountSheet) {
    AccountSheet(
      viewModel = viewModel,
      activeProfile = profile,
      onDismissRequest = { showAccountSheet = false },
    )
  }
}

@Composable
private fun HomeTopBar(profile: LocalProfile, onAccountClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 20.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    BrandMark(size = 40.dp)
    Spacer(modifier = Modifier.width(11.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = "密邮",
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 25.sp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = "SECURE MAIL",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.5.sp),
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
      )
    }
    Spacer(modifier = Modifier.width(10.dp))
    Surface(
      onClick = onAccountClick,
      modifier = Modifier.testTag("account_chip"),
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surfaceVariant,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
      Row(
        modifier = Modifier.padding(start = 7.dp, end = 11.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Avatar(name = profile.displayName, email = profile.email, size = 26.dp)
        Spacer(modifier = Modifier.width(8.dp))
        Column {
          Text(
            text = profile.displayName,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 15.sp),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "切换身份",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 13.sp),
            color = Muted,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun HomeBottomBar(selected: HomeTab, onSelected: (HomeTab) -> Unit) {
  NavigationBar(
    modifier = Modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .testTag("bottom_nav"),
    containerColor = Color(0xFF12151B),
    tonalElevation = 0.dp,
    windowInsets = WindowInsets(0, 0, 0, 0),
  ) {
    HomeTab.entries.forEach { tab ->
      NavigationBarItem(
        selected = tab == selected,
        onClick = { onSelected(tab) },
        modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
        icon = {
          Icon(
            painter = painterResource(tab.iconRes),
            contentDescription = tab.label,
            modifier = Modifier.size(22.dp),
          )
        },
        label = {
          Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            fontWeight = if (tab == selected) FontWeight.Medium else FontWeight.Normal,
          )
        },
        colors = NavigationBarItemDefaults.colors(
          selectedIconColor = Accent,
          selectedTextColor = Accent,
          indicatorColor = Color(0xFF232C3F),
          unselectedIconColor = Muted,
          unselectedTextColor = Muted,
        ),
      )
    }
  }
}
