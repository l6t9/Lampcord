package me.lampu.lampcord.shared.ui.components.guilds

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.ChannelApi
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.state.AppErrorStore
import me.lampu.lampcord.shared.state.EntityStore
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.ui.components.ContextMenu
import me.lampu.lampcord.shared.ui.components.ContextMenuItem
import me.lampu.lampcord.shared.ui.icons.Icon
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.Permission
import me.lampu.lampcord.shared.utils.PermissionHelper
import me.lampu.lampcord.shared.utils.setClipboardText
import org.koin.compose.koinInject

private data class ThreadActions(
    val joined: Boolean,
    val archived: Boolean,
    val canManage: Boolean,
    val toggleFollow: () -> Unit,
    val setArchived: (Boolean, Boolean) -> Unit,
    val openParent: () -> Unit
)

@Composable
private fun rememberThreadActions(
    thread: Channel,
    guildStore: GuildStore,
    navigationStore: NavigationStore,
    channelApi: ChannelApi,
    entityStore: EntityStore,
    userStore: UserStore,
    errorStore: AppErrorStore
): ThreadActions {
    val joinedThreadIds by guildStore.joinedThreadIds.collectAsState()
    val guilds by guildStore.guilds.collectAsState()
    val currentUser by userStore.currentUser.collectAsState()
    val scope = rememberCoroutineScope()
    val joined = thread.id in joinedThreadIds
    val archived = thread.thread_metadata?.archived == true
    val guild = thread.guild_id?.let { guildId -> guilds.find { it.id == guildId } }
    val member = if (guild != null && currentUser != null) {
        userStore.getMember(guild.id, currentUser!!.id)
    } else null
    val canManage = guild != null && member != null &&
        PermissionHelper.hasPermission(member, guild, thread, Permission.MANAGE_THREADS, currentUser?.id)

    fun toggleFollow() {
        scope.launch {
            val succeeded = if (joined) channelApi.leaveThread(thread.id) else channelApi.joinThread(thread.id)
            if (succeeded) {
                if (joined) guildStore.removeJoinedThreads(listOf(thread.id))
                else guildStore.setJoinedThreads(listOf(thread.id))
            } else {
                errorStore.pushError(
                    if (joined) "Failed to unfollow thread." else "Failed to follow thread."
                )
            }
        }
    }

    fun setArchived(newArchived: Boolean, locked: Boolean) {
        scope.launch {
            val updated = channelApi.updateThread(thread.id, archived = newArchived, locked = locked)
            if (updated != null) {
                entityStore.updateChannel(updated)
            } else {
                errorStore.pushError("Failed to update thread.")
            }
        }
    }

    fun openParent() {
        val parentId = thread.parent_id ?: return
        guildStore.allGuildChannels.value[parentId]?.let { parent ->
            navigationStore.selectChannel(parent, explicitlySelected = true)
        }
    }

    return ThreadActions(
        joined = joined,
        archived = archived,
        canManage = canManage,
        toggleFollow = ::toggleFollow,
        setArchived = ::setArchived,
        openParent = ::openParent
    )
}

@Composable
fun ThreadContextMenu(
    thread: Channel,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val guildStore: GuildStore = koinInject()
    val navigationStore: NavigationStore = koinInject()
    val channelApi: ChannelApi = koinInject()
    val entityStore: EntityStore = koinInject()
    val userStore: UserStore = koinInject()
    val errorStore: AppErrorStore = koinInject()
    val actions = rememberThreadActions(
        thread, guildStore, navigationStore, channelApi, entityStore, userStore, errorStore
    )

    val items = buildList {
        add(
            ContextMenuItem(
                label = if (actions.joined) "Unfollow Thread" else "Follow Thread",
                icon = { if (actions.joined) Icons.Filled.Remove() else Icons.Filled.Notifications() },
                onClick = actions.toggleFollow,
                group = "Thread"
            )
        )
        if (thread.parent_id != null) {
            add(
                ContextMenuItem(
                    label = "Open Parent Channel",
                    icon = { Icons.Filled.Tag() },
                    onClick = actions.openParent,
                    group = "Thread"
                )
            )
        }
        if (actions.canManage) {
            if (actions.archived) {
                add(
                    ContextMenuItem(
                        label = "Reopen Thread",
                        icon = { Icons.Filled.LockOpen() },
                        onClick = { actions.setArchived(false, false) },
                        group = "Manage"
                    )
                )
            } else {
                add(
                    ContextMenuItem(
                        label = "Close Thread",
                        icon = { Icons.Filled.Lock() },
                        onClick = { actions.setArchived(true, false) },
                        group = "Manage"
                    )
                )
                add(
                    ContextMenuItem(
                        label = "Close and Lock Thread",
                        icon = { Icons.Filled.Lock() },
                        onClick = { actions.setArchived(true, true) },
                        group = "Manage"
                    )
                )
            }
        }
        add(
            ContextMenuItem(
                label = "Copy Link",
                icon = { Icons.Filled.Link() },
                onClick = {
                    val guildId = thread.guild_id ?: "@me"
                    setClipboardText("https://discord.com/channels/$guildId/${thread.id}")
                },
                group = "Utilities"
            )
        )
    }

    ContextMenu(
        items = items,
        modifier = modifier,
        header = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Forum(),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = thread.name ?: "Unnamed thread",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    ) {
        content()
    }
}

@Composable
fun ThreadFollowButton(thread: Channel, modifier: Modifier = Modifier) {
    val guildStore: GuildStore = koinInject()
    val navigationStore: NavigationStore = koinInject()
    val channelApi: ChannelApi = koinInject()
    val entityStore: EntityStore = koinInject()
    val userStore: UserStore = koinInject()
    val errorStore: AppErrorStore = koinInject()
    val actions = rememberThreadActions(
        thread, guildStore, navigationStore, channelApi, entityStore, userStore, errorStore
    )

    IconButton(
        onClick = actions.toggleFollow,
        modifier = modifier.size(32.dp)
    ) {
        Icon(
            imageVector = if (actions.joined) Icons.Filled.Notifications() else Icons.Rounded.Notifications(),
            contentDescription = if (actions.joined) "Unfollow thread" else "Follow thread",
            modifier = Modifier.size(18.dp),
            tint = if (actions.joined) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
