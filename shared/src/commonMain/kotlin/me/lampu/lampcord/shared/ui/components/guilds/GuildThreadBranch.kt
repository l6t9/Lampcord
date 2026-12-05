package me.lampu.lampcord.shared.ui.components.guilds

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.ReadStateStore
import me.lampu.lampcord.shared.state.UserGuildSettingsStore
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import org.koin.compose.koinInject

@Composable
internal fun ChannelThreadBranch(
    parentChannel: Channel,
    allChannels: List<Channel>,
    navigationStore: NavigationStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    readStateStore: ReadStateStore = koinInject(),
    userGuildSettingsStore: UserGuildSettingsStore = koinInject(),
) {
    val joinedThreadIds by guildStore.joinedThreadIds.collectAsState()
    val readStates by readStateStore.readStates.collectAsState()
    val selectedChannelId = navigationStore.selectedChannel?.id
    val selectedThreadId = navigationStore.selectedThread?.id
    val parentSelected = selectedChannelId == parentChannel.id || selectedThreadId?.let { tid ->
        allChannels.any { it.id == tid && it.parent_id == parentChannel.id }
    } == true

    val threads = remember(allChannels, parentChannel.id, joinedThreadIds, selectedChannelId, selectedThreadId, parentSelected, readStates) {
        val candidates = allChannels.filter { ch ->
            ch.parent_id == parentChannel.id && ch.type in listOf(10, 11, 12)
        }
        val filtered = candidates.filter { thread ->
            val isArchived = thread.thread_metadata?.archived == true
            if (isArchived) return@filter false
            val joined = thread.id in joinedThreadIds
            val selected = thread.id == selectedChannelId || thread.id == selectedThreadId
            if (selected) return@filter true
            if (parentSelected) return@filter joined
            joined && readStateStore.isUnread(thread)
        }
        filtered.sortedByDescending { it.lastMessageId()?.toLongOrNull() ?: it.id.toLongOrNull() ?: 0L }
    }

    if (threads.isEmpty()) return

    val spineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    Column(modifier = Modifier.fillMaxWidth().padding(start = 0.dp, bottom = 2.dp)) {
        threads.forEachIndexed { index, thread ->
            val isLast = index == threads.lastIndex
            val selected = thread.id == selectedChannelId || thread.id == selectedThreadId
            val isUnread = readStateStore.isUnread(thread)
            val isMuted = userGuildSettingsStore.isChannelMuted(thread.guild_id, thread.id)

            ThreadBranchRow(
                thread = thread,
                selected = selected,
                isUnread = isUnread && !isMuted,
                mentionCount = readStateStore.getMentionCount(thread.id),
                isLast = isLast,
                spineColor = spineColor,
                onClick = { navigationStore.selectChannel(thread, explicitlySelected = true) }
            )
        }
    }
}

@Composable
private fun ThreadBranchRow(
    thread: Channel,
    selected: Boolean,
    isUnread: Boolean,
    mentionCount: Int,
    isLast: Boolean,
    spineColor: Color,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val bg = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer
        hovered -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    val contentColor = when {
        selected -> MaterialTheme.colorScheme.onSecondaryContainer
        isUnread -> MaterialTheme.colorScheme.onSurface
        hovered -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    ThreadContextMenu(thread = thread) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        // Branch spine
        Box(modifier = Modifier.width(28.dp).height(32.dp)) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val x = 12.dp.toPx()
                val midY = size.height / 2f
                // vertical line
                drawLine(
                    color = spineColor,
                    start = Offset(x, 0f),
                    end = Offset(x, if (isLast) midY else size.height),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // horizontal branch
                drawLine(
                    color = spineColor,
                    start = Offset(x, midY),
                    end = Offset(size.width - 2.dp.toPx(), midY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(bg)
                .clickableCursor(interactionSource = interactionSource, indication = null, onClick = onClick)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.Icon(
                imageVector = Icons.Filled.Forum(),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = contentColor.copy(alpha = if (isUnread || selected) 1f else 0.7f)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = thread.name ?: "thread",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 18.sp),
                color = contentColor,
                fontWeight = if (isUnread && !selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (mentionCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.error)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (mentionCount > 99) "99+" else mentionCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onError,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        }
    }
}
