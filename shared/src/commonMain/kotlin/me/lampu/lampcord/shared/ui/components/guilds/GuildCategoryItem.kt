package me.lampu.lampcord.shared.ui.components.guilds

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.ui.LocalCurrentUser
import me.lampu.lampcord.shared.ui.components.ChannelItem
import me.lampu.lampcord.shared.ui.components.ContextMenu
import me.lampu.lampcord.shared.ui.components.ContextMenuItem
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.PermissionHelper
import me.lampu.lampcord.shared.utils.setClipboardText
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.kit.clickableCursor

@Composable
fun GuildCategoryItem(
    category: Channel,
    channels: List<Channel>,
    userStore: UserStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    userGuildSettingsStore: me.lampu.lampcord.shared.state.UserGuildSettingsStore = koinInject()
) {
    var collapsed by remember { mutableStateOf(false) }
    val userGuildSettings by userGuildSettingsStore.userGuildSettings.collectAsState()
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val guild = navigationStore.selectedGuild
    val currentUser = LocalCurrentUser.current
    val currentUserId = currentUser?.id
    val memberState = remember(guild?.id, currentUserId) {
        val guildId = guild?.id
        val userId = currentUserId
        if (guildId == null || userId == null) null else userStore.memberState(guildId, userId)
    }
    val member = memberState?.value
    val showHidden = settingsStore.showHiddenChannels

    val categoryChannels = remember(channels, category.id, guild, member, showHidden, currentUserId) {
        val g = guild
        val u = currentUser
        channels.filter { channel ->
            if (channel.parent_id != category.id) return@filter false
            if (showHidden) return@filter true
            if (g == null) return@filter true

            val currentMember = member
            if (currentMember == null) return@filter true
            PermissionHelper.canViewChannel(currentMember, g, channel, currentUserId)
        }.sortedWith(compareBy<Channel> { 
            if (it.type == 2 || it.type == 13) 1 else 0 
        }.thenBy { it.position ?: 0 })
    }

    if (categoryChannels.isEmpty() && !showHidden) return

    val guildId = guild?.id
    val followed = guildId?.let { guildStore.isChannelOptedIn(it, category.id) } ?: true
    val categoryContextMenuItems = remember(category, settingsStore.userSettings, guildId, followed, userGuildSettings) {
        val items = mutableListOf<ContextMenuItem>()
        items.add(
            ContextMenuItem(
                label = if (followed) "Unfollow Category" else "Follow Category",
                icon = { if (followed) Icons.Rounded.VisibilityOff() else Icons.Rounded.Visibility() },
                onClick = { guildId?.let { guildStore.setChannelOptIn(it, category.id, !followed) } },
                group = "Primary"
            )
        )
        items.add(ContextMenuItem("Mark As Read", { Icons.Filled.Check() }, onClick = { guildStore.markCategoryAsRead(category.id) }, group = "Primary"))
        if (settingsStore.userSettings?.developer_mode == true) {
            items.add(ContextMenuItem("Copy ID", { Icons.Filled.Dns() }, onClick = { setClipboardText(category.id) }, group = "Developer"))
        }
        items
    }

    Column(modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
        ContextMenu(items = categoryContextMenuItems) {
            val contentColor = if (isHovered) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickableCursor(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { collapsed = !collapsed }
                    )
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = me.lampu.lampcord.shared.utils.CleanUtils.cleanChannelName(category.name ?: "Category", isCategory = true),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.24.sp
                    ),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (collapsed) Icons.Filled.ChevronRight() else Icons.Filled.KeyboardArrowDown(),
                    contentDescription = if (collapsed) "Expand" else "Collapse",
                    tint = contentColor,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        if (!collapsed) {
            Column {
                categoryChannels.forEach { channel ->
                    ChannelItem(channel)
                    ChannelThreadBranch(channel, channels)
                }
            }
        }
    }
}
