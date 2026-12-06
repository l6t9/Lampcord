package me.lampu.lampcord.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.state.FinderResult
import me.lampu.lampcord.shared.state.PresenceStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.kit.UserAvatar
import org.koin.compose.koinInject

@Composable
fun FinderResultRow(
    result: FinderResult,
    onClick: () -> Unit,
    userStore: UserStore = koinInject(),
    presenceStore: PresenceStore = koinInject(),
    selected: Boolean = false
) {
    val user = when (result) {
        is FinderResult.UserResult -> result.user
        is FinderResult.DirectMessage -> result.recipient
        else -> null
    }
    val currentUser by userStore.currentUser.collectAsState()
    val presences by presenceStore.presences.collectAsState()

    val status = user?.let {
        presenceStore.getUserStatus(it.id, presences[it.id], currentUser?.id, "online")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            if (user != null) {
                UserAvatar(user = user, size = 40.dp)
                if (status != null) {
                    StatusIndicator(
                        status = status,
                        size = 14.dp,
                        borderColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (result) {
                            is FinderResult.Guild -> Icons.Filled.Dns()
                            is FinderResult.Channel -> when (result.channel.type) {
                                2, 13 -> Icons.Filled.VolumeUp()
                                5 -> Icons.Filled.Campaign()
                                else -> Icons.Filled.Tag()
                            }
                            else -> Icons.Filled.Tag()
                        },
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = result.title(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            result.subtitle()?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

fun FinderResult.targetChannelId(): String? = when (this) {
    is FinderResult.Channel -> channel.id
    is FinderResult.DirectMessage -> channel.id
    is FinderResult.UserResult -> dmChannelId
    is FinderResult.Guild -> null
}

private fun FinderResult.title(): String = when (this) {
    is FinderResult.Guild -> guild.name ?: "Unnamed Server"
    is FinderResult.Channel -> channel.name ?: "unnamed-channel"
    is FinderResult.UserResult -> nickname ?: user.global_name ?: user.username ?: "Unknown user"
    is FinderResult.DirectMessage -> recipient?.let { it.global_name ?: it.username }
        ?: channel.name?.takeIf { it.isNotBlank() }
        ?: "Direct Message"
}

private fun FinderResult.subtitle(): String? = when (this) {
    is FinderResult.Guild -> "Server"
    is FinderResult.Channel -> guild?.name ?: "Channel"
    is FinderResult.UserResult -> user.username
    is FinderResult.DirectMessage -> "Direct Message"
}
