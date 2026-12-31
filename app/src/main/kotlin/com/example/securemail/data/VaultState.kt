package com.example.securemail.data

import com.example.securemail.core.Contact
import com.example.securemail.core.IdentityBundle
import com.example.securemail.core.LocalProfile
import com.example.securemail.core.MessageEnvelope
import com.example.securemail.core.Receipt

/** A verified, decrypted message in the inbox of [ownerEmail]. */
data class ReceivedMail(
  val ownerEmail: String,
  val envelope: MessageEnvelope,
  val senderBundle: IdentityBundle,
  val subject: String,
  val body: String,
  val receivedAt: Long,
  val receipt: Receipt,
  val isRead: Boolean,
) {
  val id: String get() = envelope.id
  val senderEmail: String get() = envelope.from
}

/**
 * A sent message. [receipt] is stored only after the recipient's signature has been
 * verified against the exact envelope that was sent.
 */
data class SentMail(
  val ownerEmail: String,
  val envelope: MessageEnvelope,
  val recipientBundle: IdentityBundle,
  val subject: String,
  val body: String,
  val sentAt: Long,
  val receipt: Receipt?,
) {
  val id: String get() = envelope.id
  val recipientEmail: String get() = envelope.to
  val hasVerifiedReceipt: Boolean get() = receipt != null
}

data class VaultState(
  val activeProfileId: String? = null,
  val profiles: List<LocalProfile> = emptyList(),
  val contacts: List<Contact> = emptyList(),
  val inbox: List<ReceivedMail> = emptyList(),
  val sent: List<SentMail> = emptyList(),
) {
  val activeProfile: LocalProfile? get() = profiles.firstOrNull { it.id == activeProfileId }

  fun profileByEmail(email: String): LocalProfile? = profiles.firstOrNull { it.email == email }

  fun profileById(id: String): LocalProfile? = profiles.firstOrNull { it.id == id }

  fun contactFor(ownerEmail: String, contactEmail: String): Contact? =
    contacts.firstOrNull { it.ownerEmail == ownerEmail && it.email == contactEmail }

  fun contactsFor(ownerEmail: String): List<Contact> = contacts.filter { it.ownerEmail == ownerEmail }

  fun inboxFor(ownerEmail: String): List<ReceivedMail> =
    inbox.filter { it.ownerEmail == ownerEmail }.sortedByDescending { it.receivedAt }

  fun sentFor(ownerEmail: String): List<SentMail> =
    sent.filter { it.ownerEmail == ownerEmail }.sortedByDescending { it.sentAt }

  companion object {
    val EMPTY = VaultState()
  }
}
