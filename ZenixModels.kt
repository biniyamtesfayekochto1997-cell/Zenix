package com.zenix.app.model

enum class ChatKind {
    DIRECT
}

enum class PrivacyAudience {
    EVERYBODY,
    CONTACTS,
    NOBODY
}

enum class AutoDeleteOption(val label: String, val seconds: Long) {
    OFF("Off", 0L),
    HOURS_24("24 Hours", 86_400L),
    DAYS_7("7 Days", 604_800L),
    DAYS_30("30 Days", 2_592_000L)
}

data class ZenixUser(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val email: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val isOnline: Boolean = false,
    val lastSeenEpochMs: Long = 0L,
    val twoFactorEnabled: Boolean = false,
    val twoFactorCode: String = "",
    val readReceiptsEnabled: Boolean = true,
    val lastSeenAudience: PrivacyAudience = PrivacyAudience.EVERYBODY,
    val profilePhotoBioAudience: PrivacyAudience = PrivacyAudience.EVERYBODY,
    val autoDeleteOption: AutoDeleteOption = AutoDeleteOption.OFF
)

data class ZenixInboxItem(
    val chatId: String = "",
    val peerUid: String = "",
    val kind: ChatKind = ChatKind.DIRECT,
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageTimestampMs: Long = 0L,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false
)

data class ZenixMessage(
    val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val text: String = "",
    val imageUrl: String = "",
    val timestampMs: Long = 0L,
    val editedTimestampMs: Long? = null,
    val isPinned: Boolean = false,
    val isDelivered: Boolean = true,
    val isRead: Boolean = false,
    val replyToMessageId: String? = null,
    val replyToSenderId: String? = null,
    val replyToPreview: String? = null,
    val reactions: Map<String, List<String>> = emptyMap(),
    val expiresAtMs: Long? = null
)
