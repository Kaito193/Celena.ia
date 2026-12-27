package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CelenaDestination
import com.example.data.ChatSession
import com.example.ui.theme.CelenaGold
import com.example.ui.theme.CelenaGoldTint
import com.example.ui.theme.DangerRedSoft
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianDrawer
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHighlight
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CelenaDrawerContent(
    userEmail: String,
    userDisplayName: String,
    currentDestination: CelenaDestination,
    activeChatId: String?,
    chats: List<ChatSession>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onNavigate: (CelenaDestination) -> Unit,
    onSelectChat: (String) -> Unit,
    onNewChat: () -> Unit,
    onTogglePin: (ChatSession) -> Unit,
    onRequestRename: (ChatSession) -> Unit,
    onRequestDelete: (ChatSession) -> Unit,
    onSignOut: () -> Unit
) {
    var showSearch by remember { mutableStateOf(false) }

    val filteredChats = remember(chats, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) chats else chats.filter { it.title.lowercase().contains(q) }
    }
    val pinnedChats = remember(filteredChats) { filteredChats.filter { it.pinned } }
    val regularChats = remember(filteredChats) { filteredChats.filter { !it.pinned } }

    ModalDrawerSheet(
        drawerContainerColor = ObsidianDrawer,
        drawerContentColor = TextPrimary,
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(max = 336.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // Drawer Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.brand_celena),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = userDisplayName.ifBlank { userEmail },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    IconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) onSearchQueryChange("")
                        },
                        modifier = Modifier.testTag("drawer_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            tint = TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text(stringResource(R.string.search_chats_hint), style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianSurface,
                        unfocusedContainerColor = ObsidianSurface,
                        focusedBorderColor = CelenaGold,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .testTag("drawer_search_input")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item {
                    DrawerNavRow(
                        icon = Icons.Rounded.ChatBubbleOutline,
                        label = stringResource(R.string.nav_chat),
                        selected = currentDestination == CelenaDestination.CHAT,
                        onClick = { onNavigate(CelenaDestination.CHAT) },
                        testTag = "nav_chat"
                    )
                    DrawerNavRow(
                        icon = Icons.Rounded.Psychology,
                        label = stringResource(R.string.nav_memory),
                        selected = currentDestination == CelenaDestination.MEMORY,
                        onClick = { onNavigate(CelenaDestination.MEMORY) },
                        testTag = "nav_memory"
                    )
                    DrawerNavRow(
                        icon = Icons.Rounded.FolderOpen,
                        label = stringResource(R.string.nav_library),
                        selected = currentDestination == CelenaDestination.LIBRARY,
                        onClick = { onNavigate(CelenaDestination.LIBRARY) },
                        testTag = "nav_library"
                    )
                    DrawerNavRow(
                        icon = Icons.Rounded.Star,
                        label = stringResource(R.string.nav_premium),
                        selected = currentDestination == CelenaDestination.PREMIUM,
                        accentTint = CelenaGold,
                        onClick = { onNavigate(CelenaDestination.PREMIUM) },
                        testTag = "nav_premium"
                    )
                    DrawerNavRow(
                        icon = Icons.Rounded.Settings,
                        label = stringResource(R.string.nav_settings),
                        selected = currentDestination == CelenaDestination.SETTINGS,
                        onClick = { onNavigate(CelenaDestination.SETTINGS) },
                        testTag = "nav_settings"
                    )
                }

                if (pinnedChats.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.nav_pinned),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                    items(pinnedChats, key = { "pin_${it.id}" }) { chat ->
                        DrawerChatItem(
                            chat = chat,
                            isActive = chat.id == activeChatId && currentDestination == CelenaDestination.CHAT,
                            onSelect = { onSelectChat(chat.id) },
                            onTogglePin = { onTogglePin(chat) },
                            onRename = { onRequestRename(chat) },
                            onDelete = { onRequestDelete(chat) }
                        )
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.nav_history),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                items(regularChats, key = { it.id }) { chat ->
                    DrawerChatItem(
                        chat = chat,
                        isActive = chat.id == activeChatId && currentDestination == CelenaDestination.CHAT,
                        onSelect = { onSelectChat(chat.id) },
                        onTogglePin = { onTogglePin(chat) },
                        onRename = { onRequestRename(chat) },
                        onDelete = { onRequestDelete(chat) }
                    )
                }
            }

            HorizontalDivider(color = SubtleBorder, modifier = Modifier.padding(vertical = 10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onNewChat,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CelenaGold,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("drawer_new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "Chat",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onSignOut,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("drawer_logout_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = stringResource(R.string.nav_logout),
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerNavRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    accentTint: Color? = null,
    onClick: () -> Unit,
    testTag: String
) {
    val bg = if (selected) CelenaGoldTint else Color.Transparent
    val contentColor = accentTint ?: if (selected) CelenaGold else TextPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DrawerChatItem(
    chat: ChatSession,
    isActive: Boolean,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) ObsidianSurfaceHighlight else Color.Transparent)
            .clickable(onClick = onSelect)
            .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (chat.pinned) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = null,
                tint = CelenaGold,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(14.dp)
            )
        }
        Text(
            text = chat.title,
            style = MaterialTheme.typography.bodySmall,
            color = if (isActive) TextPrimary else TextSecondary,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp)
        )
        IconButton(onClick = onRename) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = stringResource(R.string.cd_rename),
                tint = TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(onClick = onTogglePin) {
            Icon(
                imageVector = if (chat.pinned) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = stringResource(R.string.cd_pin),
                tint = if (chat.pinned) CelenaGold else TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.cd_delete),
                tint = DangerRedSoft,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
