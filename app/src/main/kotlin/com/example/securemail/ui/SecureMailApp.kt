package com.example.securemail.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.securemail.ui.theme.Accent
import com.example.securemail.ui.theme.Control
import com.example.securemail.ui.theme.Foreground
import com.example.securemail.ui.theme.Ink
import com.example.securemail.ui.theme.Muted
import com.example.securemail.ui.theme.SecureMailTheme

@Composable
fun SecureMailApp(viewModel: SecureMailViewModel = viewModel()) {
  SecureMailTheme {
    val vault = viewModel.vault
    val activeProfile = viewModel.activeProfile
    val snackbarHostState = remember { SnackbarHostState() }

    var homeTab by rememberSaveable { mutableStateOf(HomeTab.INBOX.name) }
    var detailRef by rememberSaveable { mutableStateOf<String?>(null) }
    var composeOpen by rememberSaveable { mutableStateOf(false) }
    var composeSession by rememberSaveable { mutableLongStateOf(0L) }
    var composeRecipient by rememberSaveable { mutableStateOf<String?>(null) }
    var composeSubject by rememberSaveable { mutableStateOf("") }

    val selectedTab = runCatching { HomeTab.valueOf(homeTab) }.getOrDefault(HomeTab.INBOX)
    val notice = viewModel.message

    LaunchedEffect(notice?.id) {
      val current = notice ?: return@LaunchedEffect
      snackbarHostState.showSnackbar(
        message = current.text,
        withDismissAction = true,
        duration = SnackbarDuration.Short,
      )
      viewModel.consumeMessage(current.id)
    }

    BackHandler(enabled = composeOpen || detailRef != null) {
      if (composeOpen) {
        composeOpen = false
      } else {
        detailRef = null
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Ink),
    ) {
      when {
        activeProfile == null -> OnboardingScreen(viewModel = viewModel)

        composeOpen -> key(composeSession) {
          ComposeScreen(
            viewModel = viewModel,
            profile = activeProfile,
            initialRecipient = composeRecipient,
            initialSubject = composeSubject,
            onBack = { composeOpen = false },
            onSent = { sentId ->
              composeOpen = false
              homeTab = HomeTab.SENT.name
              detailRef = "out:$sentId"
            },
          )
        }

        detailRef != null -> {
          val parts = detailRef!!.split(":", limit = 2)
          val kind = parts.getOrNull(0) ?: ""
          val messageId = parts.getOrNull(1) ?: ""
          MessageDetailScreen(
            viewModel = viewModel,
            profile = activeProfile,
            kind = kind,
            messageId = messageId,
            onBack = { detailRef = null },
            onReply = { recipientEmail, subject ->
              composeSession += 1
              composeRecipient = recipientEmail
              composeSubject = subject
              detailRef = null
              composeOpen = true
            },
          )
        }

        else -> HomeScreen(
          viewModel = viewModel,
          profile = activeProfile,
          tab = selectedTab,
          onTabSelected = { homeTab = it.name },
          onCompose = {
            composeSession += 1
            composeRecipient = null
            composeSubject = ""
            composeOpen = true
          },
          onOpenMail = { kind, id -> detailRef = "$kind:$id" },
        )
      }

      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .imePadding()
          .padding(horizontal = 20.dp)
          .padding(
            bottom = if (activeProfile != null && !composeOpen && detailRef == null) 150.dp else 18.dp,
          )
          .testTag("snackbar_host"),
      ) { data ->
        Snackbar(
          snackbarData = data,
          shape = RoundedCornerShape(16.dp),
          containerColor = Control,
          contentColor = Foreground,
          actionColor = Accent,
          actionContentColor = Accent,
          dismissActionContentColor = Muted,
        )
      }
    }
  }
}
