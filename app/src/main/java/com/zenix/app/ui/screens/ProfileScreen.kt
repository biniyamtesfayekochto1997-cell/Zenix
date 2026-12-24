package com.zenix.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zenix.app.model.ZenixUser

private fun sanitizeUsernameInput(raw: String): String {
    return raw.trim()
        .removePrefix("@")
        .lowercase()
        .replace(Regex("[^a-z0-9._]"), "")
        .take(20)
}

private fun buildUsernameSuggestions(displayName: String, takenSet: Set<String>): List<String> {
    val base = displayName
        .lowercase()
        .replace(Regex("[^a-z0-9]"), "")
        .take(12)
        .ifBlank { "zenix" }

    val candidates = listOf(
        base,
        "${base}_z",
        "${base}.zenix",
        "${base}01",
        "im_$base"
    ).map { sanitizeUsernameInput(it) }
        .filter { it.length >= 3 }
        .distinct()

    val available = candidates.filterNot { takenSet.contains(it) }
    return if (available.isNotEmpty()) available.take(3) else candidates.take(3)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileScreen(
    currentUser: ZenixUser,
    takenUsernames: Set<String> = emptySet(),
    onToggleTwoFactor: (Boolean) -> Unit,
    onToggleReadReceipts: (Boolean) -> Unit,
    onSaveUsername: (String) -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSignOutDialog by remember { mutableStateOf(false) }
    var usernameDraft by remember(currentUser.uid, currentUser.username) {
        mutableStateOf(currentUser.username.removePrefix("@"))
    }
    var usernameSavedNotice by remember { mutableStateOf(false) }

    LaunchedEffect(usernameSavedNotice) {
        if (usernameSavedNotice) {
            kotlinx.coroutines.delay(2000L)
            usernameSavedNotice = false
        }
    }

    val cleanDisplayName = currentUser.displayName.trim().ifBlank { "Zenix User" }
    val activeUsername = sanitizeUsernameInput(currentUser.username)
    val initialChar = cleanDisplayName.firstOrNull()?.uppercaseChar()?.toString() ?: "Z"

    val normalizedDraft = sanitizeUsernameInput(usernameDraft)
    val otherTaken = remember(takenUsernames, activeUsername) {
        takenUsernames.map { sanitizeUsernameInput(it) }
            .filter { it.isNotBlank() && it != activeUsername }
            .toSet()
    }
    val isTakenByOther = normalizedDraft.isNotBlank() && otherTaken.contains(normalizedDraft)
    val isTooShort = normalizedDraft.isNotEmpty() && normalizedDraft.length < 3
    val canSave = normalizedDraft.length >= 3 && !isTakenByOther

    val suggestions = remember(cleanDisplayName, otherTaken) {
        buildUsernameSuggestions(cleanDisplayName, otherTaken)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Profile & Security",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF111827)
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(Color(0xFF16A34A), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initialChar,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cleanDisplayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (activeUsername.isNotBlank()) "@$activeUsername" else "No username set yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (activeUsername.isNotBlank()) Color(0xFF15803D) else Color(0xFF6B7280)
                    )
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = Color(0xFF16A34A)
                    )
                    Text(
                        text = "Username",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF111827)
                    )
                }

                OutlinedTextField(
                    value = usernameDraft,
                    onValueChange = {
                        usernameDraft = sanitizeUsernameInput(it)
                        usernameSavedNotice = false
                    },
                    singleLine = true,
                    isError = isTakenByOther || isTooShort,
                    prefix = { Text("@") },
                    placeholder = { Text("your_username") },
                    supportingText = {
                        when {
                            isTakenByOther -> Text(
                                text = "@$normalizedDraft is already taken",
                                color = Color(0xFFDC2626)
                            )
                            isTooShort -> Text(
                                text = "At least 3 characters required",
                                color = Color(0xFFDC2626)
                            )
                            normalizedDraft.isNotBlank() -> Text(
                                text = "@$normalizedDraft is available",
                                color = Color(0xFF16A34A)
                            )
                            else -> Text(
                                text = "Choose a unique username or tap a suggestion below",
                                color = Color(0xFF6B7280)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestions.forEach { suggestion ->
                        AssistChip(
                            onClick = {
                                usernameDraft = suggestion
                                usernameSavedNotice = false
                            },
                            label = { Text("@$suggestion") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isTakenByOther) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Already taken",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFDC2626),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (usernameSavedNotice) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Saved",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF16A34A),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Button(
                        onClick = {
                            if (canSave) {
                                usernameDraft = normalizedDraft
                                onSaveUsername(normalizedDraft)
                                usernameSavedNotice = true
                            }
                        },
                        enabled = canSave,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save Username")
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Privacy & Security",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF111827)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = Color(0xFF16A34A),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Two-Step Verification",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF111827)
                        )
                        Text(
                            text = "Extra verification layer for account protection",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF6B7280)
                        )
                    }
                    Switch(
                        checked = currentUser.twoFactorEnabled,
                        onCheckedChange = onToggleTwoFactor,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF16A34A)
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = Color(0xFF16A34A),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Read Receipts",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF111827)
                        )
                        Text(
                            text = "Show when messages are read",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF6B7280)
                        )
                    }
                    Switch(
                        checked = currentUser.readReceiptsEnabled,
                        onCheckedChange = onToggleReadReceipts,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF16A34A)
                        )
                    )
                }
            }
        }

        OutlinedButton(
            onClick = { showSignOutDialog = true },
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = null,
                tint = Color(0xFFDC2626)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Sign Out",
                color = Color(0xFFDC2626),
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Sign Out") },
            text = { Text("Are you sure you want to sign out of your Zenix account?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    }
                ) {
                    Text("Sign Out", color = Color(0xFFDC2626))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
