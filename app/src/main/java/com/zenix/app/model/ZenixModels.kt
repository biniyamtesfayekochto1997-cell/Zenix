package com.zenix.app.model

enum class ChatKind {
    DIRECT,
    GROUP,
    CHANNEL
}

data class ZenixUser(
    val uid: String = "",
    val email: String = "",
    val username: String = "",
    val displayName: String = "",
    val isOnline: Boolean = false,
    val lastSeenMs: Long = 0L,
    val twoFactorEnabled: Boolean = false,
    val autoDeleteSeconds: Int = 0,
    val readReceiptsEnabled: Boolean = true
)

data class ZenixInboxItem(
    val id: String = "",
    val peerUid: String = "",
    val displayName: String = "",
    val username: String = "",
    val lastMessage: String = "",
    val lastTimestampMs: Long = 0L,
    val unreadCount: Int = 0,
    val isRead: Boolean = true,
    val isOnline: Boolean = false,
    val kind: ChatKind = ChatKind.DIRECT,
    val autoDeleteSeconds: Int = 0
)

data class ZenixMessage(
    val id: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val senderDisplayName: String = "",
    val senderUsername: String = "",
    val text: String = "",
    val timestampMs: Long = 0L,
    val isRead: Boolean = false,
    val isDelivered: Boolean = true
)
