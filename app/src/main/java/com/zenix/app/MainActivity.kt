package com.zenix.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.zenix.app.auth.ZenixRootHost
import com.zenix.app.model.ChatKind
import com.zenix.app.model.ZenixInboxItem
import com.zenix.app.model.ZenixMessage
import com.zenix.app.model.ZenixUser
import com.zenix.app.ui.ZenixDirectChatScreen
import com.zenix.app.ui.ZenixInboxScreen
import com.zenix.app.ui.screens.ZenixMainShell

private fun directChatIdForPair(uidA: String, uidB: String): String {
    val sorted = listOf(uidA.trim(), uidB.trim()).sorted()
    return "dm_${sorted[0]}_${sorted[1]}"
}

private fun normalizeUsernameValue(raw: String): String {
    return raw.trim()
        .removePrefix("@")
        .lowercase()
        .replace(Regex("[^a-z0-9._]"), "")
        .take(20)
}

private fun extractUnreadForUser(rawMap: Map<*, *>?, targetUid: String): Int {
    if (rawMap == null || targetUid.isBlank()) return 0
    val directVal = rawMap[targetUid]
    if (directVal is Number) return directVal.toInt().coerceAtLeast(0)
    val matchedEntry = rawMap.entries.firstOrNull { it.key?.toString() == targetUid }
    val num = matchedEntry?.value as? Number
    return (num?.toInt() ?: 0).coerceAtLeast(0)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = FirebaseFirestore.getInstance()
        val auth = FirebaseAuth.getInstance()

        val zenixLightColors = lightColorScheme(
            primary = Color(0xFF16A34A),
            background = Color(0xFFFFFFFF),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFF1F5F9),
            onBackground = Color(0xFF111827),
            onSurface = Color(0xFF111827),
            onSurfaceVariant = Color(0xFF4B5563)
        )

        setContent {
            val context = LocalContext.current
            val notifPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            MaterialTheme(colorScheme = zenixLightColors) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ZenixRootHost(db = db, auth = auth) { currentUid, onSignOut ->
                        key(currentUid) {
                            ZenixInboxAndDirectHost(
                                db = db,
                                currentUserId = currentUid,
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZenixInboxAndDirectHost(
    db: FirebaseFirestore,
    currentUserId: String,
    onSignOut: () -> Unit
) {
    val usersByUid = remember(currentUserId) { mutableStateMapOf<String, ZenixUser>() }
    val inboxList = remember(currentUserId) { mutableStateListOf<ZenixInboxItem>() }
    val lastMessageReadByPeer = remember(currentUserId) { mutableStateMapOf<String, Boolean>() }
    val activeMessages = remember(currentUserId) { mutableStateListOf<ZenixMessage>() }

    var activePeerUid by remember(currentUserId) { mutableStateOf<String?>(null) }
    var activeChatId by remember(currentUserId) { mutableStateOf<String?>(null) }
    var showNewChatPicker by remember(currentUserId) { mutableStateOf(false) }
    var pickerFilter by remember(currentUserId) { mutableStateOf("") }

    DisposableEffect(currentUserId) {
        if (currentUserId.isBlank()) {
            onDispose { }
        } else {
            val usersReg = db.collection("users").limit(200).addSnapshotListener { snap, _ ->
                if (snap != null) {
                    usersByUid.clear()
                    snap.documents.forEach { doc ->
                        val d = doc.data.orEmpty()
                        val uid = doc.id
                        val email = (d["email"] as? String).orEmpty()
                        val cleanUsername = normalizeUsernameValue((d["username"] as? String).orEmpty())
                        val displayName = (d["displayName"] as? String).orEmpty()
                            .ifBlank { cleanUsername }
                            .ifBlank { "Zenix User" }
                        usersByUid[uid] = ZenixUser(
                            uid = uid,
                            displayName = displayName,
                            username = cleanUsername,
                            email = email,
                            bio = (d["bio"] as? String).orEmpty(),
                            isOnline = (d["isOnline"] as? Boolean) ?: false,
                            twoFactorEnabled = (d["twoFactorEnabled"] as? Boolean) ?: false,
                            twoFactorCode = (d["twoFactorCode"] as? String).orEmpty(),
                            readReceiptsEnabled = (d["readReceiptsEnabled"] as? Boolean) ?: true
                        )
                    }
                }
            }

            val chatsReg = db.collection("chats").whereArrayContains("participants", currentUserId)
                .addSnapshotListener { snap, _ ->
                    if (snap != null) {
                        val items = snap.documents.mapNotNull { doc ->
                            val d = doc.data.orEmpty()
                            @Suppress("UNCHECKED_CAST")
                            val participants = (d["participants"] as? List<*>)
                                ?.mapNotNull { it?.toString()?.trim() }
                                ?.filter { it.isNotEmpty() }
                                .orEmpty()
                            val peer = participants.firstOrNull { it != currentUserId }.orEmpty()
                            if (peer.isBlank()) return@mapNotNull null

                            val kindRaw = (d["kind"] as? String).orEmpty()
                            val resolvedKind = when (kindRaw.uppercase()) {
                                ChatKind.GROUP.name -> ChatKind.GROUP
                                ChatKind.CHANNEL.name -> ChatKind.CHANNEL
                                else -> ChatKind.DIRECT
                            }

                            val tsMs = (d["updatedAt"] as? Timestamp)?.toDate()?.time
                                ?: (d["lastMessageTimestampMs"] as? Number)?.toLong()
                                ?: 0L
                            val unreadMap = d["unreadBy"] as? Map<*, *>
                            val unread = extractUnreadForUser(unreadMap, currentUserId)

                            @Suppress("UNCHECKED_CAST")
                            val pinnedBy = (d["pinnedBy"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
                            @Suppress("UNCHECKED_CAST")
                            val mutedBy = (d["mutedBy"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()

                            val peerUser = usersByUid[peer]
                            val peerLabel = peerUser?.displayName?.trim()?.takeIf { it.isNotEmpty() }
                                ?: peerUser?.username?.trim()?.takeIf { it.isNotEmpty() }?.let { "@$it" }
                                ?: "Zenix User"
                            val roomTitle = (d["title"] as? String).orEmpty()
                                .ifBlank { (d["name"] as? String).orEmpty() }
                                .ifBlank { peerLabel }

                            ZenixInboxItem(
                                id = doc.id,
                                chatId = doc.id,
                                peerUid = peer,
                                displayName = roomTitle,
                                kind = resolvedKind,
                                lastMessageText = (d["lastMessageText"] as? String).orEmpty(),
                                lastMessage = (d["lastMessageText"] as? String).orEmpty(),
                                lastMessageSenderId = (d["lastMessageSenderId"] as? String).orEmpty(),
                                lastMessageTimestampMs = tsMs,
                                unreadCount = if (activeChatId == doc.id) 0 else unread,
                                isPinned = pinnedBy.contains(currentUserId),
                                isMuted = mutedBy.contains(currentUserId)
                            )
                        }
                        inboxList.clear()
                        inboxList.addAll(items)
                    }
                }

            onDispose {
                usersReg.remove()
                chatsReg.remove()
            }
        }
    }

    DisposableEffect(currentUserId, activeChatId, activePeerUid) {
        val chatId = activeChatId
        val peerId = activePeerUid
        if (chatId == null || peerId == null || currentUserId.isBlank()) {
            onDispose { }
        } else {
            db.collection("chats").document(chatId).set(
                mapOf("unreadBy.$currentUserId" to 0),
                SetOptions.merge()
            )

            val msgReg = db.collection("chats").document(chatId).collection("messages")
                .orderBy("timestampMs", Query.Direction.ASCENDING)
                .addSnapshotListener { snap, _ ->
                    if (snap != null) {
                        val msgs = snap.documents.map { doc ->
                            val d = doc.data.orEmpty()
                            val senderId = (d["senderId"] as? String).orEmpty()
                            @Suppress("UNCHECKED_CAST")
                            val readBy = (d["readBy"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
                            if (senderId.isNotBlank() && senderId != currentUserId && !readBy.contains(currentUserId)) {
                                doc.reference.set(
                                    mapOf("readBy" to FieldValue.arrayUnion(currentUserId)),
                                    SetOptions.merge()
                                )
                            }
                            val tsMs = (d["timestampMs"] as? Number)?.toLong()
                                ?: (d["createdAt"] as? Timestamp)?.toDate()?.time
                                ?: 0L
                            val isReadByPeer = if (senderId == currentUserId) {
                                peerId.isNotBlank() && readBy.contains(peerId)
                            } else {
                                readBy.contains(currentUserId)
                            }
                            ZenixMessage(
                                id = doc.id,
                                chatId = chatId,
                                senderId = senderId,
                                text = (d["text"] as? String).orEmpty(),
                                imageUrl = (d["imageUrl"] as? String).orEmpty(),
                                timestampMs = tsMs,
                                isDelivered = true,
                                isRead = isReadByPeer
                            )
                        }
                        activeMessages.clear()
                        activeMessages.addAll(msgs)
                        lastMessageReadByPeer[chatId] = msgs.lastOrNull()?.isRead == true
                    }
                }

            onDispose {
                msgReg.remove()
            }
        }
    }

    fun openDirectWithPeer(peerId: String) {
        if (peerId.isBlank() || peerId == currentUserId) return
        val cId = directChatIdForPair(currentUserId, peerId)
        db.collection("chats").document(cId).set(
            mapOf(
                "chatId" to cId,
                "kind" to ChatKind.DIRECT.name,
                "participants" to listOf(currentUserId, peerId).sorted(),
                "unreadBy.$currentUserId" to 0,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
        activePeerUid = peerId
        activeChatId = cId
    }

    fun sendDirectMessage(text: String) {
        val cId = activeChatId ?: return
        val peerId = activePeerUid ?: return
        val clean = text.trim()
        if (clean.isEmpty() || currentUserId.isBlank()) return
        val nowMs = System.currentTimeMillis()

        db.collection("chats").document(cId).collection("messages").add(
            mapOf(
                "chatId" to cId,
                "senderId" to currentUserId,
                "text" to clean,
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
                "lastMessageText" to clean,
                "lastMessageSenderId" to currentUserId,
                "lastMessageTimestampMs" to nowMs,
                "unreadBy.$peerId" to FieldValue.increment(1),
                "unreadBy.$currentUserId" to 0,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
    }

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
                "unreadBy.$peerId" to FieldValue.increment(1),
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

    val currentPeer = activePeerUid
    if (currentPeer != null && activeChatId != null) {
        ZenixDirectChatScreen(
            currentUserId = currentUserId,
            peerUid = currentPeer,
            usersByUid = usersByUid.toMap(),
            messages = activeMessages.toList(),
            onBackClick = {
                activePeerUid = null
                activeChatId = null
                activeMessages.clear()
            },
            onSendMessage = { sendDirectMessage(it) },
            onSendPhotos = { sendDirectPhotos(it) },
            onSendVoiceNote = { b64, sec -> sendDirectVoiceNote(b64, sec) }
        )
    } else {
        val currentUserObj = usersByUid[currentUserId] ?: ZenixUser(uid = currentUserId)
        val directInbox = inboxList.filter { it.kind == ChatKind.DIRECT }
        val roomInbox = inboxList.filter { it.kind == ChatKind.GROUP || it.kind == ChatKind.CHANNEL }
        val takenUsernamesSet = remember(usersByUid.values.map { it.username }) {
            usersByUid.values.mapNotNull { normalizeUsernameValue(it.username).takeIf { u -> u.isNotBlank() } }.toSet()
        }

        ZenixMainShell(
            currentUser = currentUserObj,
            rooms = roomInbox,
            takenUsernames = takenUsernamesSet,
            chatsContent = { _ ->
                ZenixInboxScreen(
                    currentUserId = currentUserId,
                    currentUserName = currentUserObj.displayName,
                    inboxItems = directInbox,
                    usersByUid = usersByUid.toMap(),
                    lastMessageReadByPeer = lastMessageReadByPeer.toMap(),
                    onOpenDirectChat = { peerId, cId ->
                        activePeerUid = peerId
                        activeChatId = cId
                    },
                    onNewDirectChatClick = {
                        pickerFilter = ""
                        showNewChatPicker = true
                    },
                    onSignOutClick = onSignOut
                )
            },
            onRoomClick = { room ->
                if (room.peerUid.isNotBlank() && room.peerUid != currentUserId) {
                    activePeerUid = room.peerUid
                    activeChatId = room.chatId
                }
            },
            onCreateRoomClick = {
                pickerFilter = ""
                showNewChatPicker = true
            },
            onToggleTwoFactor = { enabled ->
                if (currentUserId.isNotBlank()) {
                    db.collection("users").document(currentUserId).set(
                        mapOf("twoFactorEnabled" to enabled),
                        SetOptions.merge()
                    )
                }
            },
            onToggleReadReceipts = { enabled ->
                if (currentUserId.isNotBlank()) {
                    db.collection("users").document(currentUserId).set(
                        mapOf("readReceiptsEnabled" to enabled),
                        SetOptions.merge()
                    )
                }
            },
            onSaveUsername = { newUsername ->
                val cleanUser = normalizeUsernameValue(newUsername)
                if (currentUserId.isNotBlank() && cleanUser.length >= 3) {
                    usersByUid[currentUserId]?.let { existing ->
                        usersByUid[currentUserId] = existing.copy(username = cleanUser)
                    }
                    db.collection("users").document(currentUserId).set(
                        mapOf("username" to cleanUser),
                        SetOptions.merge()
                    )
                }
            },
            onSignOut = onSignOut
        )
    }

    if (showNewChatPicker) {
        val candidates = usersByUid.values
            .filter { it.uid.isNotBlank() && it.uid != currentUserId }
            .filter { u ->
                val f = pickerFilter.trim().lowercase().removePrefix("@")
                f.isBlank() ||
                    u.displayName.lowercase().contains(f) ||
                    u.username.lowercase().contains(f)
            }

        AlertDialog(
            onDismissRequest = { showNewChatPicker = false },
            title = { Text("New Direct Chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pickerFilter,
                        onValueChange = { pickerFilter = it },
                        placeholder = { Text("Search @username or name...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                        items(candidates, key = { it.uid }) { user ->
                            val cleanName = user.displayName.trim().ifBlank { "Zenix User" }
                            val cleanHandle = normalizeUsernameValue(user.username)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showNewChatPicker = false
                                        openDirectWithPeer(user.uid)
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp)
                            ) {
                                Column {
                                    Text(
                                        text = cleanName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (cleanHandle.isNotBlank()) {
                                        Text(
                                            text = "@$cleanHandle",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewChatPicker = false }) { Text("Close") }
            }
        )
    }
}
