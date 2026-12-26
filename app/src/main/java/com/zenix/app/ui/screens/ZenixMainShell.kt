package com.zenix.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.zenix.app.model.ChatKind
import com.zenix.app.model.ZenixInboxItem
import com.zenix.app.model.ZenixUser
import com.zenix.app.ui.components.ZenixBottomBar
import com.zenix.app.ui.components.ZenixTab

@Composable
fun ZenixMainShell(
    currentUser: ZenixUser,
    rooms: List<ZenixInboxItem>,
    takenUsernames: Set<String> = emptySet(),
    chatsContent: @Composable (Modifier) -> Unit,
    onRoomClick: (ZenixInboxItem) -> Unit,
    onCreateRoomClick: (ChatKind) -> Unit,
    onToggleTwoFactor: (Boolean) -> Unit,
    onToggleReadReceipts: (Boolean) -> Unit,
    onSaveUsername: (String) -> Unit = {},
    onSignOut: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(ZenixTab.CHATS) }

    Scaffold(
        containerColor = Color.White,
        bottomBar = {
            ZenixBottomBar(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it }
            )
        }
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        Box(modifier = contentModifier) {
            when (selectedTab) {
                ZenixTab.CHATS -> chatsContent(Modifier)
                ZenixTab.GROUPS -> {
                    val groups = remember(rooms) {
                        rooms.filter { it.kind == ChatKind.GROUP }
                    }
                    RoomsScreen(
                        kind = ChatKind.GROUP,
                        rooms = groups,
                        onRoomClick = onRoomClick,
                        onCreateRoomClick = { onCreateRoomClick(ChatKind.GROUP) }
                    )
                }
                ZenixTab.CHANNELS -> {
                    val channels = remember(rooms) {
                        rooms.filter { it.kind == ChatKind.CHANNEL }
                    }
                    RoomsScreen(
                        kind = ChatKind.CHANNEL,
                        rooms = channels,
                        onRoomClick = onRoomClick,
                        onCreateRoomClick = { onCreateRoomClick(ChatKind.CHANNEL) }
                    )
                }
                ZenixTab.PROFILE -> {
                    ProfileScreen(
                        currentUser = currentUser,
                        takenUsernames = takenUsernames,
                        onToggleTwoFactor = onToggleTwoFactor,
                        onToggleReadReceipts = onToggleReadReceipts,
                        onSaveUsername = onSaveUsername,
                        onSignOut = onSignOut
                    )
                }
            }
        }
    }
}
