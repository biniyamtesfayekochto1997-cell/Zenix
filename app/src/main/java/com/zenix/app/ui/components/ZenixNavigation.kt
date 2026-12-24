package com.zenix.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

enum class ZenixTab(
    val label: String,
    val icon: ImageVector
) {
    CHATS("Chats", Icons.Filled.Chat),
    GROUPS("Groups", Icons.Filled.Groups),
    CHANNELS("Channels", Icons.Filled.Campaign),
    PROFILE("Profile", Icons.Filled.Person)
}

@Composable
fun ZenixBottomBar(
    selectedTab: ZenixTab,
    onTabSelected: (ZenixTab) -> Unit
) {
    NavigationBar(
        containerColor = Color.White
    ) {
        ZenixTab.entries.forEach { tab ->
            val isSelected = tab == selectedTab
            NavigationBarItem(
                selected = isSelected,
                onClick = { onTabSelected(tab) },
                icon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label
                    )
                },
                label = { Text(text = tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color(0xFF16A34A),
                    selectedTextColor = Color(0xFF16A34A),
                    indicatorColor = Color(0xFFDCFCE7),
                    unselectedIconColor = Color(0xFF6B7280),
                    unselectedTextColor = Color(0xFF6B7280)
                )
            )
        }
    }
}
