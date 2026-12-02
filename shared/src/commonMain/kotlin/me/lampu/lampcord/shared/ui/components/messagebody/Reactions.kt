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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.MessageApi
import me.lampu.lampcord.shared.model.Message
import me.lampu.lampcord.shared.model.MessageReaction
import me.lampu.lampcord.shared.model.User
import me.lampu.lampcord.shared.model.getDisplayUrl
import me.lampu.lampcord.shared.state.MessageStore
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.components.chat.ReactionPickerSheet
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.getPlatformName
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.components.ImageLoadState
import me.lampu.lampcord.shared.ui.kit.combinedClickableCursor

private fun reactionApiKey(reaction: MessageReaction): String =
    if (reaction.emoji.id != null) "${reaction.emoji.name}:${reaction.emoji.id}" else reaction.emoji.name ?: ""

private val isDesktopPlatform: Boolean
    get() = getPlatformName() != "android" && getPlatformName() != "ios"

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun ReactionsView(
    message: Message,
    messageStore: MessageStore = koinInject(),
    messageApi: MessageApi = koinInject(),
    onAddReaction: (() -> Unit)? = null
) {
    val reactions = message.reactions.orEmpty()
    var showReactionUsers by remember { mutableStateOf<MessageReaction?>(null) }
    var showAddReactionPicker by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val isDesktop = isDesktopPlatform
    val userCache = remember { mutableStateMapOf<String, List<User>>() }
    var preview by remember { mutableStateOf<MessageReaction?>(null) }
    var popupHovered by remember { mutableStateOf(false) }
    var hideJob by remember { mutableStateOf<Job?>(null) }

    fun scheduleHidePreview() {
        hideJob?.cancel()
        hideJob = scope.launch {
            delay(160)
            if (!popupHovered) preview = null
        }
    }

    val previewKey = preview?.let { reactionApiKey(it) }
    LaunchedEffect(previewKey) {
        val reaction = preview ?: return@LaunchedEffect
        val key = reactionApiKey(reaction)
        if (userCache.containsKey(key)) return@LaunchedEffect
        userCache[key] = messageApi.getReactionUsers(message.channel_id, message.id, key)
    }

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.padding(top = if (reactions.isEmpty()) 0.dp else 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            reactions.forEach { reaction ->
                val isMe = reaction.me
                val showPreview = isDesktop && preview?.emoji == reaction.emoji

                Box {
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
                                .then(
                                    if (isDesktop) {
                                        Modifier.pointerInput(reaction) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    when (awaitPointerEvent().type) {
                                                        PointerEventType.Enter -> {
                                                            hideJob?.cancel()
                                                            popupHovered = false
                                                            preview = reaction
                                                        }
                                                        PointerEventType.Exit -> scheduleHidePreview()
                                                    }
                                                }
                                            }
                                        }
                                    } else Modifier
                                )
                                .combinedClickableCursor(
                                    onClick = {
                                        preview = null
                                        messageStore.toggleReaction(message, reaction.emoji)
                                    },
                                    onLongClick = {
                                        preview = null
                                        showReactionUsers = reaction
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReactionEmoji(reaction = reaction, size = 16.dp)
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

                    if (showPreview) {
                        Popup(
                            popupPositionProvider = remember {
                                ReactionPreviewPositionProvider
                            },
                            properties = PopupProperties(focusable = false),
                        ) {
                            ReactionHoverPreview(
                                reaction = reaction,
                                users = userCache[reactionApiKey(reaction)],
                                onHoverChanged = { hovered ->
                                    popupHovered = hovered
                                    if (!hovered) scheduleHidePreview()
                                },
                                onClick = {
                                    preview = null
                                    showReactionUsers = reaction
                                }
                            )
                        }
                    }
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
            onToggleReaction = { messageStore.toggleReaction(message, it.emoji) },
            onAddReaction = {
                showReactionUsers = null
                if (onAddReaction != null) onAddReaction() else showAddReactionPicker = true
            },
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

@Composable
private fun ReactionEmoji(reaction: MessageReaction, size: androidx.compose.ui.unit.Dp) {
    val emojiUrl = reaction.emoji.getDisplayUrl()
    val isAnimated = reaction.emoji.animated == true
    var loadFailed by remember(emojiUrl) { mutableStateOf(false) }
    if (emojiUrl != null && !loadFailed) {
        AsyncImage(
            model = emojiUrl,
            contentDescription = reaction.emoji.name,
            modifier = Modifier.size(size),
            allowAnimation = isAnimated,
            showPlaceholder = false,
            onState = { state -> if (state is ImageLoadState.Error) loadFailed = true }
        )
    } else {
        Text(reaction.emoji.name ?: "", fontSize = size.value.sp)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ReactionHoverPreview(
    reaction: MessageReaction,
    users: List<User>?,
    onHoverChanged: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .widthIn(min = 170.dp, max = 260.dp)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        when (awaitPointerEvent().type) {
                            PointerEventType.Enter -> onHoverChanged(true)
                            PointerEventType.Exit -> onHoverChanged(false)
                        }
                    }
                }
            },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReactionEmoji(reaction = reaction, size = 18.dp)
                Text(
                    text = if (reaction.count == 1) "1 reaction" else "${reaction.count} reactions",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            when {
                users == null -> Text(
                    text = "Loading…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                users.isEmpty() -> Text(
                    text = "No one found",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> {
                    users.take(5).forEach { user ->
                        Text(
                            text = user.global_name ?: user.username ?: "Unknown",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1
                        )
                    }
                    if (users.size > 5) {
                        Text(
                            text = "and ${users.size - 5} others",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Places the hover preview above the reaction, or below it when there is not
 * enough room at the top of the window.
 */
private object ReactionPreviewPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val margin = 8
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val x = (anchorBounds.left + anchorBounds.width / 2 - popupContentSize.width / 2)
            .coerceIn(margin, maxX)
        val above = anchorBounds.top - popupContentSize.height - margin
        val y = if (above >= margin) above else anchorBounds.bottom + margin
        return IntOffset(x, y)
    }
}
