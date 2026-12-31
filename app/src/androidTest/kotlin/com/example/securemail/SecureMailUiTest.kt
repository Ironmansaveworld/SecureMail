package com.example.securemail

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.securemail.data.VaultStore
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecureMailUiTest {

  @get:Rule
  val composeRule = createEmptyComposeRule()

  private fun clearVault(context: Context) {
    context.getSharedPreferences(VaultStore.PREFERENCES_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .commit()
  }

  @Before
  fun resetVault() {
    clearVault(ApplicationProvider.getApplicationContext())
  }

  @After
  fun cleanUp() {
    clearVault(ApplicationProvider.getApplicationContext())
  }

  @Test
  fun demoFlowEncryptsSendsAndShowsVerifiedReceipt() {
    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.onNodeWithTag("onboarding_screen").assertIsDisplayed()
      composeRule.onNodeWithTag("demo_button").performScrollTo().performClick()

      composeRule.waitUntil(timeoutMillis = 8_000) {
        composeRule.onAllNodesWithTag("home_screen").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("inbox_list").assertIsDisplayed()
      composeRule.onNodeWithText("端到端加密已开启").assertIsDisplayed()

      composeRule.onNodeWithTag("compose_fab").performClick()
      composeRule.onNodeWithTag("compose_screen").assertIsDisplayed()
      composeRule.onNodeWithTag("recipient_selector").performClick()
      composeRule.onNodeWithTag("recipient_option_zhouyuan@securemail.local").performClick()
      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithTag("recipient_picker").fetchSemanticsNodes().isEmpty()
      }

      composeRule.onNodeWithTag("subject_field").performTextInput("UI smoke subject")
      composeRule.onNodeWithTag("body_field").performTextInput("UI smoke body with encryption.")
      composeRule.onNodeWithTag("send_button").assertIsEnabled()
        .performSemanticsAction(SemanticsActions.OnClick)

      composeRule.waitUntil(timeoutMillis = 8_000) {
        composeRule.onAllNodesWithTag("message_detail").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText("UI smoke subject").assertIsDisplayed()
      composeRule.onNodeWithText("已签收 · 回执验签通过").assertIsDisplayed()
      composeRule.onNodeWithTag("copy_proof_button").assertIsDisplayed()
    }
  }

  @Test
  fun customIdentityCanBeCreatedFromOnboarding() {
    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.onNodeWithTag("onboarding_screen").assertIsDisplayed()
      composeRule.onNodeWithTag("name_field").performScrollTo().performTextInput("Alice")
      composeRule.onNodeWithTag("email_field").performScrollTo().performTextInput("alice@example.com")
      composeRule.onNodeWithTag("create_identity_button").performScrollTo().performClick()

      composeRule.waitUntil(timeoutMillis = 8_000) {
        composeRule.onAllNodesWithTag("home_screen").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("account_chip").assertIsDisplayed()
      composeRule.onNodeWithText("Alice").assertIsDisplayed()
    }
  }
}
