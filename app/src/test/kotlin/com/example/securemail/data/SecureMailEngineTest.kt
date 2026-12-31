package com.example.securemail.data

import com.example.securemail.core.LocalProfile
import com.example.securemail.core.SecureMailException
import com.example.securemail.core.SecureMailProtocol
import com.example.securemail.core.TrustLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureMailEngineTest {
  private val base = 1_800_000_000_000L
  private val engine = SecureMailEngine { base }

  private fun stateWithTwoLocalProfiles(): VaultState {
    var state = engine.createProfile(VaultState.EMPTY, "林夏", "linxia@securemail.local", base - 10_000, "lin")
    state = engine.createProfile(state, "周远", "zhouyuan@securemail.local", base - 9_000, "zhou")
    return state
  }

  private fun localSend(state: VaultState, subject: String = "联调通知", body: String = "正文"): SendOutcome =
    engine.send(state, "linxia@securemail.local", "zhouyuan@securemail.local", subject, body, base + 1_000)

  @Test
  fun creatingTwoLocalIdentitiesPinsEachOtherAsLocalContacts() {
    val state = stateWithTwoLocalProfiles()
    assertEquals(2, state.profiles.size)
    assertEquals(2, state.contacts.size)
    assertEquals(TrustLevel.LOCAL, state.contactFor("linxia@securemail.local", "zhouyuan@securemail.local")?.trust)
    assertEquals(TrustLevel.LOCAL, state.contactFor("zhouyuan@securemail.local", "linxia@securemail.local")?.trust)
    assertEquals("zhou", state.activeProfileId)
    assertTrue(state.contactFor("linxia@securemail.local", "zhouyuan@securemail.local")!!.hasSameKeysAs(state.profileByEmail("zhouyuan@securemail.local")!!.toBundle()))
  }

  @Test
  fun duplicateOrConflictingIdentityEmailsAreRejected() {
    val state = stateWithTwoLocalProfiles()
    assertThrows(SecureMailException::class.java) {
      engine.createProfile(state, "Another Lin", "linxia@securemail.local", base)
    }
    var externalState = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 1000, "a")
    val bob = LocalProfile.create("Bob", "bob@example.com", base - 500, "b")
    externalState = engine.addContact(externalState, "alice@example.com", bob.toBundle().encode(), base)
    assertThrows(SecureMailException::class.java) {
      engine.createProfile(externalState, "Bob local", "bob@example.com", base)
    }
  }

  @Test
  fun addContactFromInviteIsFirstUseTrustAndKeepsPinnedKeys() {
    var state = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 1000, "a")
    val bob = LocalProfile.create("Bob", "bob@example.com", base - 500, "b")
    state = engine.addContact(state, "alice@example.com", bob.toBundle().encode(), base)
    val contact = state.contactFor("alice@example.com", "bob@example.com")!!
    assertEquals(TrustLevel.TOFU, contact.trust)
    assertTrue(contact.hasSameKeysAs(bob.toBundle()))

    assertThrows(SecureMailException::class.java) {
      engine.addContact(state, "alice@example.com", bob.toBundle().encode(), base)
    }

    val replacementBob = LocalProfile.create("Bob", "bob@example.com", base - 400, "b2")
    val keyChange = assertThrows(SecureMailException::class.java) {
      engine.addContact(state, "alice@example.com", replacementBob.toBundle().encode(), base)
    }
    assertTrue(keyChange.message!!.contains("公钥发生变化"))

    val verified = engine.verifyContact(state, "alice@example.com", "bob@example.com")
    assertEquals(TrustLevel.VERIFIED, verified.contactFor("alice@example.com", "bob@example.com")!!.trust)
  }

  @Test
  fun addingSelfAsContactIsRejected() {
    val state = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 1000, "a")
    val error = assertThrows(SecureMailException::class.java) {
      engine.addContact(state, "alice@example.com", state.profiles.single().toBundle().encode(), base)
    }
    assertTrue(error.message!!.contains("不能把自己"))
  }

  @Test
  fun localSendDeliversDecryptsAndReturnsVerifiedReceipt() {
    val state = stateWithTwoLocalProfiles()
    val outcome = localSend(state)
    assertEquals(1, outcome.state.inboxFor("zhouyuan@securemail.local").size)
    assertEquals(0, outcome.state.inboxFor("linxia@securemail.local").size)
    assertEquals(1, outcome.state.sentFor("linxia@securemail.local").size)

    val inbox = outcome.state.inboxFor("zhouyuan@securemail.local").single()
    val sent = outcome.state.sentFor("linxia@securemail.local").single()
    assertEquals("联调通知", inbox.subject)
    assertEquals("正文", inbox.body)
    assertFalse(inbox.isRead)
    assertTrue(inbox.receipt.messageId == sent.envelope.id)
    assertEquals(sent.envelope.id, sent.receipt?.messageId)
    assertTrue(sent.hasVerifiedReceipt)
    assertTrue(SecureMailProtocol.verifyReceipt(sent.receipt!!, sent.envelope, sent.recipientBundle, "linxia@securemail.local"))
    assertTrue(SecureMailProtocol.verifyReceipt(inbox.receipt, sent.envelope, outcome.state.profileByEmail("zhouyuan@securemail.local")!!.toBundle(), "linxia@securemail.local"))
    assertEquals(TrustLevel.LOCAL, outcome.state.contactFor("zhouyuan@securemail.local", "linxia@securemail.local")?.trust)
    assertTrue(inbox.receipt.receivedAt > 0)
  }

  @Test
  fun sendToNonContactIsRejected() {
    val state = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 1000, "a")
    val error = assertThrows(SecureMailException::class.java) {
      engine.send(state, "alice@example.com", "nobody@example.com", "Hi", "Body", base)
    }
    assertTrue(error.message!!.contains("可信联系人"))
  }

  @Test
  fun markingMailReadIsIdempotent() {
    val state = stateWithTwoLocalProfiles()
    val afterSend = localSend(state).state
    val inbox = afterSend.inboxFor("zhouyuan@securemail.local").single()
    val read = engine.markRead(afterSend, "zhouyuan@securemail.local", inbox.id)
    assertTrue(read.inboxFor("zhouyuan@securemail.local").single().isRead)
    val again = engine.markRead(read, "zhouyuan@securemail.local", inbox.id)
    assertTrue(again === read)
    val unchangedForOtherOwner = engine.markRead(read, "linxia@securemail.local", inbox.id)
    assertTrue(unchangedForOtherOwner.inboxFor("zhouyuan@securemail.local").single().isRead)
  }

  @Test
  fun externalEnvelopeAndReceiptFlowWorksAcrossTwoUntrustedChannels() {
    var aliceState = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 5_000, "alice")
    val bobProfile = LocalProfile.create("Bob", "bob@example.com", base - 4_000, "bob")
    aliceState = engine.addContact(aliceState, "alice@example.com", bobProfile.toBundle().encode(), base - 3_000)

    val sent = engine.send(
      aliceState,
      "alice@example.com",
      "bob@example.com",
      "跨设备测试",
      "只有 Bob 能读到。",
      base + 1_000,
      "external-001",
    )
    assertNull(sent.state.sent.single().receipt)
    val envelopeCode = sent.state.sent.single().envelope.encode()

    var bobState = VaultState(profiles = listOf(bobProfile), activeProfileId = bobProfile.id)
    val imported = engine.importEnvelope(bobState, "bob@example.com", envelopeCode, base + 2_000)
    assertFalse(imported.duplicate)
    bobState = imported.state
    val inbox = bobState.inbox.single()
    assertEquals("只有 Bob 能读到。", inbox.body)
    assertEquals(TrustLevel.TOFU, bobState.contactFor("bob@example.com", "alice@example.com")?.trust)
    assertNotNull(inbox.receipt)

    val receiptCode = inbox.receipt.encode()
    val sentWithReceipt = engine.importReceipt(sent.state, "alice@example.com", sent.sentId, receiptCode)
    val storedSent = sentWithReceipt.sent.single()
    val storedReceipt = storedSent.receipt!!
    assertTrue(storedSent.hasVerifiedReceipt)
    assertEquals(base + 2_000, storedReceipt.receivedAt)
    assertTrue(SecureMailProtocol.verifyReceipt(storedReceipt, storedSent.envelope, storedSent.recipientBundle, "alice@example.com"))
  }

  @Test
  fun envelopesAreBoundToTheActiveRecipient() {
    val state = stateWithTwoLocalProfiles()
    val outcome = localSend(state)
    val code = outcome.state.sent.single().envelope.encode()
    val error = assertThrows(SecureMailException::class.java) {
      engine.importEnvelope(state, "linxia@securemail.local", code, base + 2_000)
    }
    assertTrue(error.message!!.contains("不是当前身份"))
  }

  @Test
  fun duplicateEnvelopeImportIsIdempotentAndCreatesOnlyOneReceipt() {
    var aliceState = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 5_000, "alice")
    val bobProfile = LocalProfile.create("Bob", "bob@example.com", base - 4_000, "bob")
    aliceState = engine.addContact(aliceState, "alice@example.com", bobProfile.toBundle().encode(), base)
    val outcome = engine.send(aliceState, "alice@example.com", "bob@example.com", "S", "B", base + 1_000, "dup-001")
    val code = outcome.state.sent.single().envelope.encode()
    val bobState = VaultState(profiles = listOf(bobProfile), activeProfileId = bobProfile.id)

    val first = engine.importEnvelope(bobState, "bob@example.com", code, base + 2_000)
    val second = engine.importEnvelope(first.state, "bob@example.com", code, base + 3_000)
    assertFalse(first.duplicate)
    assertTrue(second.duplicate)
    assertEquals(1, second.state.inbox.size)
    assertEquals(first.state.inbox.single().receipt.encode(), second.state.inbox.single().receipt.encode())
    assertEquals(1, second.state.contacts.size)
  }

  @Test
  fun conflictingEnvelopeWithSameMessageIdIsRejected() {
    var aliceState = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 5_000, "alice")
    val bobProfile = LocalProfile.create("Bob", "bob@example.com", base - 4_000, "bob")
    aliceState = engine.addContact(aliceState, "alice@example.com", bobProfile.toBundle().encode(), base)
    val first = engine.send(aliceState, "alice@example.com", "bob@example.com", "S1", "B1", base + 1_000, "same-id")
    val second = engine.send(first.state, "alice@example.com", "bob@example.com", "S2", "B2", base + 2_000, "same-id")
    val bobState = VaultState(profiles = listOf(bobProfile), activeProfileId = bobProfile.id)
    val imported = engine.importEnvelope(bobState, "bob@example.com", first.state.sent.single().envelope.encode(), base + 3_000)
    val error = assertThrows(SecureMailException::class.java) {
      engine.importEnvelope(imported.state, "bob@example.com", second.state.sent.last().envelope.encode(), base + 4_000)
    }
    assertTrue(error.message!!.contains("标识冲突"))
  }

  @Test
  fun tamperedEnvelopeCannotBeImported() {
    val state = stateWithTwoLocalProfiles()
    val outcome = localSend(state, subject = "标题", body = "正文")
    val envelope = outcome.state.sent.single().envelope
    val tampered = envelope.copy(ciphertext = envelope.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 0x01).toByte() })
    val code = tampered.encode()
    val bobState = VaultState(profiles = listOf(state.profileByEmail("zhouyuan@securemail.local")!!), activeProfileId = "zhou")
    assertThrows(SecureMailException::class.java) {
      engine.importEnvelope(bobState, "zhouyuan@securemail.local", code, base + 5_000)
    }
  }

  @Test
  fun forgedReceiptIsRejectedAndValidReceiptCannotBeReplaced() {
    var aliceState = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 5_000, "alice")
    val bobProfile = LocalProfile.create("Bob", "bob@example.com", base - 4_000, "bob")
    aliceState = engine.addContact(aliceState, "alice@example.com", bobProfile.toBundle().encode(), base)
    val outcome = engine.send(aliceState, "alice@example.com", "bob@example.com", "S", "B", base + 1_000, "r-001")
    val envelope = outcome.state.sent.single().envelope
    val receipt = SecureMailProtocol.issueReceipt(envelope, bobProfile, base + 2_000)
    val forged = receipt.copy(receivedAt = receipt.receivedAt + 5_000)

    val error = assertThrows(SecureMailException::class.java) {
      engine.importReceipt(outcome.state, "alice@example.com", outcome.sentId, forged.encode())
    }
    assertTrue(error.message!!.contains("回执签名校验失败"))

    val accepted = engine.importReceipt(outcome.state, "alice@example.com", outcome.sentId, receipt.encode())
    assertNotNull(accepted.sent.single().receipt)
    val sameAgain = engine.importReceipt(accepted, "alice@example.com", outcome.sentId, receipt.encode())
    assertTrue(sameAgain === accepted)

    val anotherEnvelope = outcome.state.sent.single().envelope.copy(id = "other")
    val anotherReceipt = SecureMailProtocol.issueReceipt(anotherEnvelope, bobProfile, base + 3_000)
    assertThrows(SecureMailException::class.java) {
      engine.importReceipt(accepted, "alice@example.com", outcome.sentId, anotherReceipt.encode())
    }
  }

  @Test
  fun receiptFetchedByMessageIdIsBoundToItsSenderAndExactEnvelope() {
    var aliceState = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 5_000, "alice")
    val bobProfile = LocalProfile.create("Bob", "bob@example.com", base - 4_000, "bob")
    aliceState = engine.addContact(aliceState, "alice@example.com", bobProfile.toBundle().encode(), base)
    val outcome = engine.send(
      aliceState,
      "alice@example.com",
      "bob@example.com",
      "中继回执测试",
      "正文",
      base + 1_000,
      "relay-receipt-001",
    )
    val receipt = SecureMailProtocol.issueReceipt(outcome.state.sent.single().envelope, bobProfile, base + 2_000)

    val accepted = engine.importReceipt(outcome.state, "alice@example.com", receipt.encode())
    assertEquals(receipt.messageId, accepted.sent.single().receipt?.messageId)

    val unknownMessage = receipt.copy(messageId = "not-our-mail")
    assertThrows(SecureMailException::class.java) {
      engine.importReceipt(outcome.state, "alice@example.com", unknownMessage.encode())
    }
    assertThrows(SecureMailException::class.java) {
      engine.importReceipt(outcome.state, "bob@example.com", receipt.encode())
    }
  }

  @Test
  fun demoDataIsIdempotentAndEverySeededReceiptVerifies() {
    var state = engine.loadDemo(VaultState.EMPTY, now = base)
    assertEquals(SecureMailEngine.DEMO_LIN_EMAIL, state.activeProfile?.email)
    assertEquals(2, state.profiles.size)
    assertEquals(2, state.contacts.size)
    assertEquals(2, state.inboxFor(SecureMailEngine.DEMO_LIN_EMAIL).size)
    assertEquals(2, state.sentFor(SecureMailEngine.DEMO_LIN_EMAIL).size)
    assertEquals(2, state.inboxFor(SecureMailEngine.DEMO_ZHOU_EMAIL).size)
    assertEquals(2, state.sentFor(SecureMailEngine.DEMO_ZHOU_EMAIL).size)
    val linInbox = state.inboxFor(SecureMailEngine.DEMO_LIN_EMAIL)
    assertEquals(1, linInbox.count { !it.isRead })
    assertTrue(state.sentFor(SecureMailEngine.DEMO_LIN_EMAIL).all { it.hasVerifiedReceipt })
    assertTrue(state.sentFor(SecureMailEngine.DEMO_ZHOU_EMAIL).all { it.hasVerifiedReceipt })
    state.inbox.forEach { mail ->
      val ownerBundle = state.profileByEmail(mail.ownerEmail)!!.toBundle()
      val senderIsLin = mail.senderEmail == SecureMailEngine.DEMO_LIN_EMAIL
      val senderEmail = if (senderIsLin) SecureMailEngine.DEMO_LIN_EMAIL else SecureMailEngine.DEMO_ZHOU_EMAIL
      assertTrue(SecureMailProtocol.verifyReceipt(mail.receipt, mail.envelope, ownerBundle, senderEmail))
      assertTrue(
        SecureMailProtocol.open(mail.envelope, state.profileByEmail(mail.ownerEmail)!!, state.profileByEmail(senderEmail)!!.toBundle())
          .payload.body.isNotBlank(),
      )
    }
    state.sent.forEach { mail ->
      assertTrue(SecureMailProtocol.verifyReceipt(mail.receipt!!, mail.envelope, mail.recipientBundle, mail.ownerEmail))
    }
    val counts = listOf(state.profiles.size, state.contacts.size, state.inbox.size, state.sent.size)
    val reloaded = engine.loadDemo(state, now = base + 60_000)
    assertEquals(counts, listOf(reloaded.profiles.size, reloaded.contacts.size, reloaded.inbox.size, reloaded.sent.size))
    assertEquals(SecureMailEngine.DEMO_LIN_EMAIL, reloaded.activeProfile?.email)
  }

  @Test
  fun demoCanBeLoadedAlongsideAnExistingCustomIdentity() {
    val custom = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 2_000, "alice")
    val state = engine.loadDemo(custom, now = base)
    assertEquals(3, state.profiles.size)
    assertEquals(6, state.contacts.size)
    assertEquals(SecureMailEngine.DEMO_LIN_EMAIL, state.activeProfile?.email)
    assertEquals(2, state.inboxFor(SecureMailEngine.DEMO_LIN_EMAIL).size)
    assertEquals(2, state.sentFor(SecureMailEngine.DEMO_LIN_EMAIL).size)
    assertEquals(
      TrustLevel.LOCAL,
      state.contactFor("alice@example.com", SecureMailEngine.DEMO_LIN_EMAIL)?.trust,
    )
    assertEquals(
      TrustLevel.LOCAL,
      state.contactFor(SecureMailEngine.DEMO_ZHOU_EMAIL, "alice@example.com")?.trust,
    )
  }

  @Test
  fun switchingIdentityKeepsMailboxesIsolated() {
    var state = engine.loadDemo(VaultState.EMPTY, now = base)
    val zhouId = state.profileByEmail(SecureMailEngine.DEMO_ZHOU_EMAIL)!!.id
    state = engine.setActive(state, zhouId)
    assertEquals(SecureMailEngine.DEMO_ZHOU_EMAIL, state.activeProfile?.email)
    assertEquals(2, state.inboxFor(state.activeProfile!!.email).size)
    assertThrows(SecureMailException::class.java) { engine.setActive(state, "missing") }
  }

  @Test
  fun localDeliveryRejectsKeyMismatchBetweenPinnedContactAndLocalIdentity() {
    // Construct a state where Alice's pinned contact for Bob no longer matches the local "bob" identity.
    var state = engine.createProfile(VaultState.EMPTY, "Alice", "alice@example.com", base - 1000, "alice")
    val rogueBob = LocalProfile.create("Bob", "bob@example.com", base - 900, "bob-rogue")
    state = engine.addContact(state, "alice@example.com", rogueBob.toBundle().encode(), base - 800)
    state = state.copy(
      profiles = state.profiles + LocalProfile.create("Bob", "bob@example.com", base - 700, "bob-local"),
    )
    val error = assertThrows(SecureMailException::class.java) {
      engine.send(state, "alice@example.com", "bob@example.com", "S", "B", base)
    }
    assertTrue(error.message!!.contains("密钥不一致") || error.message!!.contains("公钥包校验失败"))
  }
}
