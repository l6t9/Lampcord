package me.lampu.lampcord.shared.ui.components.messagebody

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.add_reaction
import org.jetbrains.compose.resources.stringResource

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.MessageApi
import me.lampu.lampcord.shared.model.Message
import me.lampu.lampcord.shared.model.MessageReaction
import me.lampu.lampcord.shared.model.getDisplayUrl
import me.lampu.lampcord.shared.state.MessageStore
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.components.chat.ReactionPickerSheet
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.components.ImageLoadState
import me.lampu.lampcord.shared.ui.kit.combinedClickableCursor

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ReactionsView(
    message: Message,
    messageStore: MessageStore = koinInject()
) {
    val reactions = message.reactions.orEmpty()
    if (reactions.isEmpty()) return
    
    var showReactionUsers by remember { mutableStateOf<MessageReaction?>(null) }
    var showAddReactionPicker by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            reactions.forEach { reaction ->
                val isMe = reaction.me
                
                Surface(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    shape = RoundedCornerShape(8.dp),
                    color = if (isMe) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = if (isMe) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else null,
                ) {
                    Row(
                        modifier = Modifier
                            .combinedClickableCursor(
                                onClick = {
                                    messageStore.toggleReaction(message, reaction.emoji)
                                },
                                onLongClick = {
                                    showReactionUsers = reaction
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val emojiUrl = reaction.emoji.getDisplayUrl()
                        val isAnimated = reaction.emoji.animated == true
                        var loadFailed by remember(emojiUrl) { mutableStateOf(false) }
                        if (emojiUrl != null && !loadFailed) {
                            AsyncImage(
                                model = emojiUrl, 
                                contentDescription = reaction.emoji.name, 
                                modifier = Modifier.size(16.dp), 
                                allowAnimation = isAnimated,
                                showPlaceholder = false, 
                                onState = { state -> if (state is ImageLoadState.Error) loadFailed = true }
                            )
                        } else {
                            Text(reaction.emoji.name ?: "", fontSize = 14.sp)
                        }
                        AnimatedContent(
                            targetState = reaction.count,
                            contentAlignment = Alignment.CenterStart,
                            transitionSpec = {
                                if (targetState > initialState) {
                                    (slideInVertically { it } + fadeIn(tween(150)))
                                        .togetherWith(slideOutVertically { -it } + fadeOut(tween(150)))
                                } else {
                                    (slideInVertically { -it } + fadeIn(tween(150)))
                                        .togetherWith(slideOutVertically { it } + fadeOut(tween(150)))
                                }
                            }
                        ) { count ->
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = { showAddReactionPicker = true },
                modifier = Modifier
                    .size(width = 40.dp, height = 32.dp),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.AddReaction,
                        contentDescription = stringResource(Res.string.add_reaction),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showReactionUsers != null) {
        ReactionUsersDialog(
            channelId = message.channel_id,
            messageId = message.id,
            reactions = reactions,
            initialEmoji = showReactionUsers!!,
            onDismiss = { showReactionUsers = null }
        )
    }

    if (showAddReactionPicker) {
        ReactionPickerSheet(
            onDismiss = { showAddReactionPicker = false },
            onEmojiSelected = { emoji ->
                messageStore.toggleReaction(message, emoji)
            }
        )
    }
}
