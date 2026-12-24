package com.zenix.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zenix.app.model.ChatKind
import com.zenix.app.model.ZenixInboxItem

@Composable
fun RoomsScreen(
    kind: ChatKind,
    rooms: List<ZenixInboxItem>,
    onRoomClick: (ZenixInboxItem) -> Unit,
    onCreateRoomClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isChannel = kind == ChatKind.CHANNEL
    val titleText = if (isChannel) "Channels" else "Groups"
    val subtitleText = if (isChannel) {
        "Broadcast updates and announcements"
    } else {
        "Group conversations and team spaces"
    }
    val emptyText = if (isChannel) {
        "No channels yet. Tap + to create or join one."
    } else {
        "No groups yet. Tap + to create or join one."
    }

    var query by remember { mutableStateOf("") }
    val filteredRooms = remember(rooms, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) rooms
        else rooms.filter {
            it.displayName.lowercase().contains(q) ||
                it.lastMessageText.lowercase().contains(q) ||
                it.lastMessage.lowercase().contains(q)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.White,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateRoomClick,
                containerColor = Color(0xFF16A34A),
                contentColor = Color.White
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "New $titleText"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF6B7280)
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search $titleText...") }
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (filteredRooms.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 48.dp),
                    verticalArrangement = Arrangement.Top
                ) {
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFF6B7280)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredRooms, key = { it.id.ifBlank { it.chatId } }) { item ->
                        Card(
                            onClick = { onRoomClick(item) },
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF9FAFB)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = item.displayName.ifBlank { titleText },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val preview = item.lastMessageText.ifBlank { item.lastMessage }
                                Text(
                                    text = preview.ifBlank { "No messages yet" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF4B5563),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
