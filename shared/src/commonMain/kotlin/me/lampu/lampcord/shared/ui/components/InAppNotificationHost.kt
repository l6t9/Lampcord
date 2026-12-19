package me.lampu.lampcord.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.statusBarsPadding
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.model.previewText
import me.lampu.lampcord.shared.state.ChannelNavigator
import me.lampu.lampcord.shared.state.NotificationStore
import me.lampu.lampcord.shared.state.SessionManager
import me.lampu.lampcord.shared.state.TokenStore
import me.lampu.lampcord.shared.state.UserStore
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.kit.clickableCursor

@Composable
fun InAppNotificationHost(
    modifier: Modifier = Modifier,
    notificationStore: NotificationStore = koinInject(),
    channelNavigator: ChannelNavigator = koinInject(),
    sessionManager: SessionManager = koinInject(),
    userStore: UserStore = koinInject(),
    tokenStore: TokenStore = koinInject()
) {
    val toasts by notificationStore.toasts.collectAsState()
    val currentUser by userStore.currentUser.collectAsState()

    Column(
        modifier = modifier
            .statusBarsPadding()
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        toasts.forEach { toast ->
            val data = toast.data
            val targetAccountId = data.receivingUserId
            val isOtherAccount = !targetAccountId.isNullOrBlank() &&
                currentUser?.id != null &&
                targetAccountId != currentUser?.id
            val targetAccountLabel = if (isOtherAccount) {
                data.receivingAccountName ?: tokenStore.findAccount(targetAccountId)?.displayName
            } else {
                null
            }
            AnimatedVisibility(
                visible = true,
                enter = if (Settings.shared.reduceMotion) EnterTransition.None else slideInVertically { -it } + fadeIn(),
                exit = if (Settings.shared.reduceMotion) ExitTransition.None else slideOutVertically { -it } + fadeOut()
            ) {
                val preview = when {
                    data.message.previewText.isNotBlank() -> data.message.previewText
                    data.message.attachments.isNotEmpty() -> "Sent an attachment"
                    data.message.sticker_items?.isNotEmpty() == true -> "Sent a sticker"
                    data.message.embeds.isNotEmpty() -> data.message.embeds.first().title ?: "Sent an embed"
                    else -> "New message"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(16.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickableCursor {
                            notificationStore.dismiss(toast.id)
                            if (isOtherAccount && targetAccountId != null) {
                                if (sessionManager.switchAccountById(targetAccountId)) {
                                    channelNavigator.navigateToChannel(data.message.channel_id, data.message.guild_id)
                                }
                            } else {
                                channelNavigator.navigateToChannel(data.message.channel_id, data.message.guild_id)
                            }
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AsyncImage(
                        model = data.authorAvatarUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape),
                        showPlaceholder = false
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val title = buildString {
                                append(data.authorDisplayName)
                                data.channelLabel?.let { append("  ·  $it") }
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!targetAccountLabel.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = targetAccountLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (Settings.shared.showMessagePreview) preview else "New message",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
