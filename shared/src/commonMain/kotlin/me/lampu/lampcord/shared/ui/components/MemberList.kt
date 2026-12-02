package me.lampu.lampcord.shared.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import me.lampu.lampcord.shared.model.Attachment
import me.lampu.lampcord.shared.model.Member
import me.lampu.lampcord.shared.model.Message
import me.lampu.lampcord.shared.model.User
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.MemberListStore
import me.lampu.lampcord.shared.state.MessageStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.PresenceStore
import me.lampu.lampcord.shared.state.RelationshipStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.ui.LocalCurrentUser
import me.lampu.lampcord.shared.ui.components.members.MemberGroupItem
import me.lampu.lampcord.shared.ui.components.members.MemberHeader
import me.lampu.lampcord.shared.ui.components.members.MemberItem
import me.lampu.lampcord.shared.ui.components.members.MemberRowEnv
import me.lampu.lampcord.shared.ui.components.members.MemberSkeleton
import me.lampu.lampcord.shared.ui.theme.RequiemColors
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import me.lampu.lampcord.shared.utils.getCurrentTimeMillis
import me.lampu.lampcord.shared.utils.getPlatformName
import org.koin.compose.koinInject
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MemberList(
    navigationStore: NavigationStore = koinInject(),
    memberListStore: MemberListStore = koinInject(),
    messageStore: MessageStore = koinInject(),
    userStore: UserStore = koinInject(),
    presenceStore: PresenceStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    relationshipStore: RelationshipStore = koinInject(),
    header: @Composable (() -> Unit)? = null,
    overlapping: Boolean = false,
    onBack: (() -> Unit)? = null
) {
    val scrollState = rememberLazyListState()
    var isHovered by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(MemberListTab.MEMBERS) }

    val activeChannel = navigationStore.selectedThread ?: navigationStore.selectedChannel
    val isDm = activeChannel?.type == 1 || activeChannel?.type == 3
    val channelMessages by messageStore.messages.collectAsState()
    LaunchedEffect(selectedTab, activeChannel?.id) {
        if (selectedTab == MemberListTab.PINS && activeChannel != null) {
            messageStore.showPinnedMessages()
        }
    }

    var loadImages by remember { mutableStateOf(true) }
    LaunchedEffect(scrollState) {
        var lastIndex = scrollState.firstVisibleItemIndex
        var lastTime = getCurrentTimeMillis()
        snapshotFlow { scrollState.firstVisibleItemIndex to scrollState.isScrollInProgress }
            .collect { (index, moving) ->
                val now = getCurrentTimeMillis()
                if (!moving) {
                    loadImages = true
                    lastIndex = index
                    lastTime = now
                    return@collect
                }
                val elapsed = now - lastTime
                if (elapsed < 100) return@collect
                loadImages = abs(index - lastIndex) * 1000L / elapsed < 12L
                lastIndex = index
                lastTime = now
            }
    }

    val relationshipTypes = relationshipStore.relationshipTypes.collectAsState()
    val currentUser = LocalCurrentUser.current
    val currentUserId = currentUser?.id
    val userSettings = settingsStore.userSettings
    val currentUserStatus = userSettings?.status
    val developerMode = userSettings?.developer_mode == true
    val selectedGuild = navigationStore.selectedGuild
    val isTouch = remember { getPlatformName().let { it == "android" || it == "ios" } }
    val reduceMotion = Settings.shared.reduceMotion
    val env = remember(selectedGuild, currentUserId, currentUserStatus, developerMode, reduceMotion, loadImages) {
        MemberRowEnv(
            guild = selectedGuild,
            currentUserId = currentUserId,
            currentUserStatus = currentUserStatus,
            developerMode = developerMode,
            presenceStore = presenceStore,
            relationshipTypes = relationshipTypes,
            animate = !isTouch && !reduceMotion,
            isTouch = isTouch,
            loadImages = loadImages
        )
    }

    if (isDm) {
        val allUsers by userStore.users.collectAsState()
        val privateChannels by koinInject<GuildStore>().privateChannels.collectAsState()
        val recipients = remember(activeChannel, privateChannels, allUsers, currentUser) {
            val channel = privateChannels.find { it.id == activeChannel.id } ?: activeChannel
            val list = mutableListOf<User>()
            currentUser?.let { list.add(it) }

            channel.recipients?.let { list.addAll(it) }

            if (channel.recipients.isNullOrEmpty() && !channel.recipient_ids.isNullOrEmpty()) {
                channel.recipient_ids.forEach { id ->
                    allUsers[id]?.let { list.add(it) }
                }
            }

            list.distinctBy { it.id }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(0.dp),
            tonalElevation = 0.dp
        ) {
            LazyColumn(
                state = scrollState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(top = if (isTouch) 8.dp else 0.dp, bottom = 72.dp)
            ) {
                stickyHeader {
                    MemberHeader(activeChannel, onBack = onBack, overlapping = overlapping)
                }
                item {
                    Text(
                        text = if (activeChannel.type == 3) "Group Members — ${recipients.size}" else "Members — ${recipients.size}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
                    )
                }
                itemsIndexed(recipients, key = { _, user -> user.id }) { index, user ->
                    MemberItem(
                        Member(user = user),
                        env,
                        roundedTop = index == 0,
                        roundedBottom = index == recipients.lastIndex
                    )
                }
            }
        }
        return
    }

    LaunchedEffect(activeChannel?.id) {
        scrollState.scrollToItem(0)
    }

    val block by remember { derivedStateOf { scrollState.firstVisibleItemIndex / 100 } }
    val settled by remember { derivedStateOf { !scrollState.isScrollInProgress } }
    val rowCount = memberListStore.memberListRowCount
    val ranges = remember(block, rowCount) {
        val start = block * 100
        val blocks = linkedSetOf(0, start, start + 100).filter { it == 0 || it < rowCount }
        blocks.map { listOf(it, it + 99) }
    }

    val channelId = navigationStore.selectedChannel?.id
    var lastRequestedChannelId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(ranges, channelId, settled) {
        if (channelId == null || !settled) return@LaunchedEffect
        if (channelId != lastRequestedChannelId) {
            memberListStore.requestMemberListRange(ranges)
            lastRequestedChannelId = channelId
        } else {
            delay(300.milliseconds)
            memberListStore.requestMemberListRange(ranges)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Enter -> isHovered = true
                            PointerEventType.Exit -> isHovered = false
                        }
                    }
                }
            }
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(0.dp),
            tonalElevation = 0.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = scrollState,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                    contentPadding = PaddingValues(bottom = 72.dp)
                ) {
                    if (overlapping) {
                        stickyHeader {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                activeChannel?.let { MemberHeader(it, onBack = onBack, overlapping = true) }
                                MemberListTabs(selectedTab) { selectedTab = it }
                            }
                        }
                    } else {
                        stickyHeader {
                            activeChannel?.let { MemberHeader(it, onBack = onBack, overlapping = false) }
                        }
                    }
                    if (header != null) {
                        stickyHeader {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                header()
                            }
                        }
                    }

                    if (overlapping && selectedTab != MemberListTab.MEMBERS) {
                        memberTabItems(
                            tab = selectedTab,
                            messages = channelMessages,
                            pins = messageStore.pinnedMessages.toList(),
                            onOpenThread = { navigationStore.selectThread(it, explicitlySelected = true) }
                        )
                    } else {
                        val rows = memberListStore.memberListItems
                        val liveCount = rows.size
                        if (liveCount == 0) {
                            items(20) {
                                MemberSkeleton()
                            }
                        } else {
                            items(
                                count = liveCount,
                                key = { index ->
                                    val item = rows.getOrNull(index)
                                    val baseId = item?.member?.userId() ?: item?.group?.id
                                    if (baseId != null) {
                                        baseId
                                    } else {

                                        "pending-$index"
                                    }
                                },
                                contentType = { index ->
                                    val item = rows.getOrNull(index)
                                    when {
                                        item?.member != null -> 0
                                        item?.group != null -> 1
                                        else -> 2
                                    }
                                }
                            ) { index ->
                                val item = rows.getOrNull(index)
                                val roundedTop = rows.getOrNull(index - 1)?.member == null
                                val roundedBottom = rows.getOrNull(index + 1)?.member == null
                                when {
                                    item?.member != null -> MemberItem(
                                        item.member,
                                        env,
                                        roundedTop = roundedTop,
                                        roundedBottom = roundedBottom
                                    )
                                    item?.group != null -> MemberGroupItem(item.group)
                                    else -> {
                                        MemberSkeleton()
                                    }
                                }
                            }
                        }
                    }
                }

                if (!overlapping) {
                    VerticalScrollbar(
                        state = scrollState,
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        isVisible = isHovered
                    )
                }
            }
        }
    }
}

private enum class MemberListTab(val label: String) {
    MEMBERS("Members"),
    MEDIA("Media"),
    PINS("Pins"),
    THREADS("Threads"),
    LINKS("Links"),
    FILES("Files")
}

@Composable
private fun MemberListTabs(selected: MemberListTab, onSelect: (MemberListTab) -> Unit) {
    PrimaryScrollableTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.primary,
        edgePadding = 12.dp,
        minTabWidth = 0.dp,
        divider = {}
    ) {
        MemberListTab.entries.forEach { tab ->
            Tab(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected == tab) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            )
        }
    }
}

private val MEDIA_TYPES = setOf("image", "video")

private fun Attachment.isMedia(): Boolean {
    val type = content_type?.substringBefore('/')?.lowercase()
    return type in MEDIA_TYPES || filename.substringAfterLast('.', "").lowercase() in
        setOf("png", "jpg", "jpeg", "gif", "webp", "mp4", "mov", "webm", "mkv")
}

private val URL_REGEX = Regex("""https?://\S+""")

private fun androidx.compose.foundation.lazy.LazyListScope.memberTabItems(
    tab: MemberListTab,
    messages: List<Message>,
    pins: List<Message>,
    onOpenThread: (me.lampu.lampcord.shared.model.Channel) -> Unit
) {
    val padding = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)

    when (tab) {
        MemberListTab.MEDIA -> {
            val media = messages.flatMap { it.attachments }.filter { it.isMedia() }.distinctBy { it.id }
            if (media.isEmpty()) {
                item { EmptyMemberTab(tab) }
            } else {
                items(media.chunked(2)) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        row.forEach { attachment ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                val isVideo = attachment.content_type?.startsWith("video") == true
                                if (!isVideo) {
                                    coil3.compose.AsyncImage(
                                        model = attachment.proxy_url,
                                        contentDescription = attachment.description ?: attachment.filename,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        me.lampu.lampcord.shared.ui.icons.Icons.Filled.PlayArrow(),
                                        contentDescription = "Video",
                                        modifier = Modifier.align(Alignment.Center).size(32.dp),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        MemberListTab.FILES -> {
            val files = messages.flatMap { it.attachments }.filterNot { it.isMedia() }.distinctBy { it.id }
            if (files.isEmpty()) {
                item { EmptyMemberTab(tab) }
            } else {
                items(files, key = { it.id }) { attachment ->
                    Row(modifier = padding, verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            me.lampu.lampcord.shared.ui.icons.Icons.Filled.Description(),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                attachment.filename,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                "${attachment.size / 1024} KB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        MemberListTab.LINKS -> {
            val links = messages.flatMap { m -> URL_REGEX.findAll(m.content).map { it.value }.toList() }
                .distinct()
            if (links.isEmpty()) {
                item { EmptyMemberTab(tab) }
            } else {
                items(links) { link ->
                    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                    Row(
                        modifier = padding.clickableCursor { uriHandler.openUri(link) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            me.lampu.lampcord.shared.ui.icons.Icons.Filled.Link(),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            link,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        MemberListTab.PINS -> {
            if (pins.isEmpty()) {
                item { EmptyMemberTab(tab) }
            } else {
                items(pins, key = { it.id }) { message ->
                    Row(modifier = padding, verticalAlignment = Alignment.Top) {
                        Icon(
                            me.lampu.lampcord.shared.ui.icons.Icons.Filled.PushPin(),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                message.author?.global_name ?: message.author?.username ?: "Unknown",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                message.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        MemberListTab.THREADS -> {
            val threads = messages.mapNotNull { it.thread }.distinctBy { it.id }
            if (threads.isEmpty()) {
                item { EmptyMemberTab(tab) }
            } else {
                items(threads, key = { it.id }) { thread ->
                    Row(
                        modifier = padding.clickableCursor { onOpenThread(thread) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            me.lampu.lampcord.shared.ui.icons.Icons.Rounded.Forum(),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            thread.name ?: "Thread",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        MemberListTab.MEMBERS -> Unit
    }
}

@Composable
private fun EmptyMemberTab(tab: MemberListTab) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "No ${tab.label.lowercase()} yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
