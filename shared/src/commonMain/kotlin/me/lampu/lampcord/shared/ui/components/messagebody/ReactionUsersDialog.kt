package me.lampu.lampcord.shared.ui.components.messagebody

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import me.lampu.lampcord.shared.api.CdnUrls
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import me.lampu.lampcord.shared.api.MessageApi
import me.lampu.lampcord.shared.model.MessageReaction
import me.lampu.lampcord.shared.model.User
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.model.getDisplayUrl
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.components.rememberDiscordSheetState
import me.lampu.lampcord.shared.ui.components.ContainedLoadingIndicator
import me.lampu.lampcord.shared.utils.getPlatformName
import org.koin.compose.koinInject
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.ui.components.ImageLoadState
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.ProfileStore
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.icons.Icon
import me.lampu.lampcord.shared.ui.kit.handCursor

private val ReactionSheetOuterRadius = 20.dp
private val ReactionSheetInnerRadius = 6.dp

private fun tabShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(ReactionSheetOuterRadius)
    index == 0 -> RoundedCornerShape(
        topStart = ReactionSheetOuterRadius,
        bottomStart = ReactionSheetOuterRadius,
        topEnd = ReactionSheetInnerRadius,
        bottomEnd = ReactionSheetInnerRadius
    )
    index == count - 1 -> RoundedCornerShape(
        topStart = ReactionSheetInnerRadius,
        bottomStart = ReactionSheetInnerRadius,
        topEnd = ReactionSheetOuterRadius,
        bottomEnd = ReactionSheetOuterRadius
    )
    else -> RoundedCornerShape(ReactionSheetInnerRadius)
}

private fun rowShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(28.dp)
    index == 0 -> RoundedCornerShape(
        topStart = 28.dp,
        topEnd = 28.dp,
        bottomStart = ReactionSheetInnerRadius,
        bottomEnd = ReactionSheetInnerRadius
    )
    index == count - 1 -> RoundedCornerShape(
        topStart = ReactionSheetInnerRadius,
        topEnd = ReactionSheetInnerRadius,
        bottomStart = 28.dp,
        bottomEnd = 28.dp
    )
    else -> RoundedCornerShape(ReactionSheetInnerRadius)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ReactionUsersDialog(
    channelId: String,
    messageId: String,
    reactions: List<MessageReaction>,
    initialEmoji: MessageReaction,
    onDismiss: () -> Unit,
    onToggleReaction: (MessageReaction) -> Unit = {},
    messageApi: MessageApi = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    profileStore: ProfileStore = koinInject()
) {
    val isMobile = getPlatformName() == "android" || getPlatformName() == "ios"
    val pagerState = rememberPagerState(initialPage = reactions.indexOf(initialEmoji).coerceAtLeast(0)) { reactions.size }

    if (isMobile) {
        me.lampu.lampcord.shared.ui.components.DiscordBottomSheet(
            fillHeight = true,
            onDismissRequest = onDismiss,
            sheetState = rememberDiscordSheetState(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            ReactionUsersContent(
                channelId = channelId,
                messageId = messageId,
                reactions = reactions,
                pagerState = pagerState,
                messageApi = messageApi,
                navigationStore = navigationStore,
                profileStore = profileStore,
                onToggleReaction = onToggleReaction,
                onDismiss = onDismiss
            )
        }
    } else {
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                modifier = Modifier
                    .width(420.dp)
                    .heightIn(max = 560.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 0.dp
            ) {
                ReactionUsersContent(
                    channelId = channelId,
                    messageId = messageId,
                    reactions = reactions,
                    pagerState = pagerState,
                    messageApi = messageApi,
                    navigationStore = navigationStore,
                    profileStore = profileStore,
                    onToggleReaction = onToggleReaction,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun ReactionUsersContent(
    channelId: String,
    messageId: String,
    reactions: List<MessageReaction>,
    pagerState: PagerState,
    messageApi: MessageApi,
    navigationStore: NavigationStore,
    profileStore: ProfileStore,
    onToggleReaction: (MessageReaction) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val selectedReaction = reactions.getOrNull(pagerState.currentPage)

    Column(modifier = Modifier.fillMaxWidth()) {
        ReactionSheetHeader(
            reaction = selectedReaction,
            onToggleReaction = onToggleReaction
        )

        if (reactions.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                reactions.forEachIndexed { index, reaction ->
                    val selected = pagerState.currentPage == index
                    Surface(
                        onClick = {
                            scope.launch {
                                if (!Settings.shared.reduceMotion) pagerState.animateScrollToPage(index)
                                else pagerState.scrollToPage(index)
                            }
                        },
                        shape = tabShape(index, reactions.size),
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.height(40.dp).handCursor()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SheetReactionEmoji(reaction = reaction, size = 18.dp)
                            Text(
                                text = reaction.count.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) { page ->
            ReactionUserList(
                channelId = channelId,
                messageId = messageId,
                reaction = reactions[page],
                messageApi = messageApi,
                navigationStore = navigationStore,
                profileStore = profileStore,
                onDismiss = onDismiss
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReactionSheetHeader(
    reaction: MessageReaction?,
    onToggleReaction: (MessageReaction) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (reaction != null) {
                SheetReactionEmoji(reaction = reaction, size = 32.dp)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Reactions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (reaction != null) {
                Text(
                    text = if (reaction.count == 1) "1 reaction" else "${reaction.count} reactions",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (reaction != null) {
            FilledTonalIconToggleButton(
                checked = reaction.me,
                onCheckedChange = { onToggleReaction(reaction) },
                modifier = Modifier.size(44.dp).handCursor(),
                colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.AddReaction(),
                    contentDescription = if (reaction.me) "Remove your reaction" else "Add reaction",
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun SheetReactionEmoji(reaction: MessageReaction, size: androidx.compose.ui.unit.Dp) {
    val url = reaction.emoji.getDisplayUrl()
    var loadFailed by remember(url) { mutableStateOf(false) }
    if (url != null && !loadFailed) {
        AsyncImage(
            model = url,
            contentDescription = null,
            modifier = Modifier.size(size),
            showPlaceholder = false,
            onState = { state -> if (state is ImageLoadState.Error) loadFailed = true }
        )
    } else {
        Text(reaction.emoji.name ?: "", fontSize = size.value.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReactionUserList(
    channelId: String,
    messageId: String,
    reaction: MessageReaction,
    messageApi: MessageApi,
    navigationStore: NavigationStore,
    profileStore: ProfileStore,
    onDismiss: () -> Unit
) {
    var users by remember { mutableStateOf<List<User>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    val emojiStr = remember(reaction) {
        if (reaction.emoji.id != null) "${reaction.emoji.name}:${reaction.emoji.id}" else reaction.emoji.name ?: ""
    }

    LaunchedEffect(emojiStr) {
        isLoading = true
        users = messageApi.getReactionUsers(channelId, messageId, emojiStr)
        isLoading = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isLoading) {
            ContainedLoadingIndicator(modifier = Modifier.align(Alignment.Center))
        } else if (users.isEmpty()) {
            Text(
                text = "No reactions yet",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(users, key = { _, user -> user.id }) { index, user ->
                    val shape = rowShape(index, users.size)
                    Surface(
                        onClick = {
                            onDismiss()
                            profileStore.showProfile(user.id, navigationStore.selectedGuild?.id)
                        },
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().handCursor()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val avatarUrl = user.avatar?.let { CdnUrls.getUserAvatarUrl(user.id, user.avatar, 64) }
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp).clip(CircleShape)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.global_name ?: user.username ?: "Unknown",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                user.username?.takeIf { it.isNotBlank() }?.let { username ->
                                    Text(
                                        text = "@$username",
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
        }
    }
}
