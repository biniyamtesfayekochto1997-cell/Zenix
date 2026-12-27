    fun sendDirectPhotos(photoBase64List: List<String>) {
        val cId = activeChatId ?: return
        val peerId = activePeerUid ?: return
        val capped = photoBase64List.filter { it.isNotBlank() }.take(6)
        if (capped.isEmpty() || currentUserId.isBlank()) return
        val nowMs = System.currentTimeMillis()

        capped.forEachIndexed { idx, encodedImg ->
            val msgTs = nowMs + idx
            db.collection("chats").document(cId).collection("messages").add(
                mapOf(
                    "chatId" to cId,
                    "senderId" to currentUserId,
                    "text" to "",
                    "imageUrl" to encodedImg,
                    "timestampMs" to msgTs,
                    "readBy" to listOf(currentUserId),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }

        val previewLabel = if (capped.size == 1) "Photo" else "${capped.size} photos"
        db.collection("chats").document(cId).set(
            mapOf(
                "chatId" to cId,
                "kind" to ChatKind.DIRECT.name,
                "participants" to listOf(currentUserId, peerId).sorted(),
                "lastMessageText" to previewLabel,
                "lastMessageSenderId" to currentUserId,
                "lastMessageTimestampMs" to (nowMs + capped.size - 1),
                "unreadBy.$peerId" to FieldValue.increment(capped.size.toLong()),
                "unreadBy.$currentUserId" to 0,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
    }

    fun sendDirectVoiceNote(audioBase64: String, durationSeconds: Int) {
        val cId = activeChatId ?: return
        val peerId = activePeerUid ?: return
        val cleanAudio = audioBase64.trim()
        val safeSec = durationSeconds.coerceIn(1, 90)
        if (cleanAudio.isEmpty() || currentUserId.isBlank()) return
        val nowMs = System.currentTimeMillis()
        val encodedText = "VOICE_B64:$safeSec:$cleanAudio"

        db.collection("chats").document(cId).collection("messages").add(
            mapOf(
                "chatId" to cId,
                "senderId" to currentUserId,
                "text" to encodedText,
                "imageUrl" to "",
                "timestampMs" to nowMs,
                "readBy" to listOf(currentUserId),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        db.collection("chats").document(cId).set(
            mapOf(
                "chatId" to cId,
                "kind" to ChatKind.DIRECT.name,
                "participants" to listOf(currentUserId, peerId).sorted(),
                "lastMessageText" to "Voice message",
                "lastMessageSenderId" to currentUserId,
                "lastMessageTimestampMs" to nowMs,
                "unreadBy.$peerId" to FieldValue.increment(1),
                "unreadBy.$currentUserId" to 0,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
    }
