package me.lampu.lampcord.shared.state

import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.ChannelApi
import me.lampu.lampcord.shared.api.GuildApi
import me.lampu.lampcord.shared.api.MessageApi
import me.lampu.lampcord.shared.api.UserApi
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.model.Guild
import me.lampu.lampcord.shared.model.Invite
import me.lampu.lampcord.shared.model.Message
import me.lampu.lampcord.shared.model.Onboarding
import me.lampu.lampcord.shared.model.memberListId
import me.lampu.lampcord.shared.notifications.MessageNotifier
import me.lampu.lampcord.shared.ui.navigation.BackInterceptor
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.utils.Logging

class NavigationStore(
    private val channelApi: ChannelApi,
    private val guildApi: GuildApi,
    private val messageApi: MessageApi,
    private val userApi: UserApi,
    private val guildStore: GuildStore,
    private val memberListStore: MemberListStore,
    private val messageStore: MessageStore,
    private val userStore: UserStore,
    private val readStateStore: ReadStateStore,
    private val profileStore: ProfileStore,
    private val commandStore: CommandStore,
    private val selectionStore: SelectionStore,
    private val finderStore: FinderStore,
    private val notifier: MessageNotifier?,
    private val scope: CoroutineScope,
    private val gatewayManager: me.lampu.lampcord.shared.gateway.GatewayManager? = null,
    val onChannelSelected: () -> Unit = {}
) {
    val backInterceptor = BackInterceptor()

    private val _focusChatRequest = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val focusChatRequest = _focusChatRequest.asSharedFlow()

    private val _chatInteraction = MutableStateFlow<ChatInteraction?>(null)

    private val lastChannelRefreshMillis = mutableMapOf<String, Long>()

    val chatInteraction: StateFlow<ChatInteraction?> = _chatInteraction.asStateFlow()

    fun setChatInteraction(channelId: String, atBottom: Boolean) {
        val current = _chatInteraction.value
        if (current?.channelId == channelId && current.atBottom == atBottom) return
        _chatInteraction.value = ChatInteraction(channelId, atBottom)
    }

    fun clearChatInteraction(channelId: String) {
        if (_chatInteraction.value?.channelId == channelId) {
            _chatInteraction.value = null
        }
    }

    fun shouldAutoAcknowledge(channelId: String): Boolean {
        val interaction = _chatInteraction.value ?: return false
        return AppVisibilityStore.isVisibleNow &&
            interaction.channelId == channelId &&
            interaction.atBottom
    }

    private fun triggerFocusChat() {
        _focusChatRequest.tryEmit(Unit)
        onChannelSelected()
    }

    var lastSelectedGuild: me.lampu.lampcord.shared.model.Guild? by mutableStateOf(null)
    var pendingOpenServerList: Boolean by mutableStateOf(false)

    var selectedGuild: me.lampu.lampcord.shared.model.Guild?
        get() = selectionStore.selectedGuild
        set(value) {
            if (value != null) lastSelectedGuild = value
            selectionStore.selectedGuild = value
        }

    var selectedChannel: me.lampu.lampcord.shared.model.Channel?
        get() = selectionStore.selectedChannel
        set(value) { selectionStore.selectedChannel = value }

    var selectedThread: me.lampu.lampcord.shared.model.Channel?
        get() = selectionStore.selectedThread
        set(value) { selectionStore.selectedThread = value }

    var selectedGuildOnboarding by mutableStateOf<Onboarding?>(null)
    var pendingInvite by mutableStateOf<Invite?>(null)
    var isFriendsSelected by mutableStateOf(false)
    var isMentionsSelected by mutableStateOf(false)
    var isFavoritesSelected by mutableStateOf(false)

    var isConnected by mutableStateOf(false)
    var isConnecting by mutableStateOf(false)

    var isBubble by mutableStateOf(false)

    var isSettingsVisible by mutableStateOf(false)
    var isQuickSwitcherVisible by mutableStateOf(false)
    var isSearchVisible by mutableStateOf(false)
    var isFloatingSearchVisible by mutableStateOf(false)
    /** Requests the server-wide GlobalSearch screen (DM header search). */
    var requestGlobalSearch by mutableStateOf(false)
    /** When false, the channel search opens server-wide (no in:channel filter). */
    var searchScopeToChannel by mutableStateOf(true)
    var isServerMenuVisible by mutableStateOf(false)
    var isServerSettingsVisible by mutableStateOf(false)
    var isChannelsAndRolesVisible by mutableStateOf(false)
    var onboardingGuild by mutableStateOf<me.lampu.lampcord.shared.model.Guild?>(null)
    var onboardingInitial by mutableStateOf(false)
    private val dismissedOnboardingGuilds = mutableSetOf<String>()
    fun openOnboarding(guild: me.lampu.lampcord.shared.model.Guild, initial: Boolean = false) {
        onboardingInitial = initial
        onboardingGuild = guild
    }
    fun closeOnboarding(dismissed: Boolean = false) {
        val id = onboardingGuild?.id
        if (dismissed && id != null) dismissedOnboardingGuilds += id
        onboardingGuild = null
        onboardingInitial = false
    }
    fun isOnboardingDismissed(guildId: String) = guildId in dismissedOnboardingGuilds
    var isNotificationsSettingsVisible by mutableStateOf(false)
    var isMediaPickerVisible by mutableStateOf(false)
    var isEmojiPickerVisible by mutableStateOf(false)
    var emojiPickerInitialTab by mutableStateOf(0)

    /** Discord only learns a custom-keyboard height while a chat input is focused. */
    var isChatInputFocused by mutableStateOf(false)

    /** The expression and media pickers share one custom-keyboard surface. */
    val isCustomKeyboardPickerVisible: Boolean
        get() = isMediaPickerVisible || isEmojiPickerVisible

    fun openEmojiPicker() {
        isMediaPickerVisible = false
        isEmojiPickerVisible = true
    }

    fun openMediaPicker() {
        isEmojiPickerVisible = false
        isMediaPickerVisible = true
    }

    fun closeCustomKeyboardPicker() {
        isEmojiPickerVisible = false
        isMediaPickerVisible = false
    }

    var isAddFriendVisible by mutableStateOf(false)
    var isPinsVisible by mutableStateOf(false)
    var isThreadPanelVisible by mutableStateOf(false)
    var isProfilePanelVisible by mutableStateOf(true)
    var isMemberListModalVisible by mutableStateOf(false)

    var settingsCategory by mutableStateOf<String?>(null)

    fun navigateToSettings(category: String? = null) {
        settingsCategory = category
        isSettingsVisible = true
    }

    var channelSettingsChannel by mutableStateOf<Channel?>(null)

    fun openChannelSettings(channel: Channel) {
        channelSettingsChannel = channel
    }

    fun closeChannelSettings() {
        channelSettingsChannel = null
    }

    fun openDm(userId: String) {
        val existing = guildStore.privateChannels.value.find { channel ->
            channel.recipients?.any { it.id == userId } == true ||
                channel.recipient_ids?.contains(userId) == true
        }
        if (existing != null) {
            selectedGuild = null
            isFavoritesSelected = false
            Settings.shared.clearLastGuild()
            selectChannel(existing, explicitlySelected = true)
            return
        }
        scope.launch {
            val dm = channelApi.openDm(userId)
            if (dm != null) {
                guildStore.handleChannelCreateOrUpdate(dm)
                selectedGuild = null
                isFavoritesSelected = false
                Settings.shared.clearLastGuild()
                selectChannel(dm, explicitlySelected = true)
            }
        }
    }

    fun closeDm(channelId: String) {
        scope.launch {
            val closed = channelApi.deleteChannel(channelId)
            if (closed) {
                guildStore.handleChannelDelete(
                    guildStore.privateChannels.value.find { it.id == channelId }?.copy(type = 1)
                        ?: Channel(id = channelId, type = 1)
                )
                if (selectedChannel?.id == channelId) selectHome()
            }
        }
    }

    fun setDmPinned(channelId: String, pinned: Boolean) {
        scope.launch {
            val existing = guildStore.privateChannels.value.find { it.id == channelId } ?: return@launch
            val currentFlags = existing.flags ?: 0
            val newFlags = if (pinned) currentFlags or (1 shl 1) else currentFlags and (1 shl 1).inv()
            // Optimistic update
            guildStore.handleChannelCreateOrUpdate(existing.copy(flags = newFlags))

            val ok = if (pinned) channelApi.pinDmChannel(channelId) else channelApi.unpinDmChannel(channelId)
            if (!ok) {
                // Revert on failure
                guildStore.handleChannelCreateOrUpdate(existing.copy(flags = currentFlags))
            }
        }
    }

    var isAttachmentViewerVisible by mutableStateOf(false)
    var attachmentViewerItems by mutableStateOf<List<me.lampu.lampcord.shared.model.DiscordMedia>>(emptyList())
    var attachmentViewerIndex by mutableStateOf(0)

    fun openAttachmentViewer(items: List<me.lampu.lampcord.shared.model.DiscordMedia>, index: Int = 0) {
        attachmentViewerItems = items
        attachmentViewerIndex = index
        isAttachmentViewerVisible = true
    }

    fun closeAttachmentViewer() {
        isAttachmentViewerVisible = false
    }

    var forwardingMessage by mutableStateOf<me.lampu.lampcord.shared.model.Message?>(null)

    var isForumLoading by mutableStateOf(false)
    var isForumLoadingMore by mutableStateOf(false)
    var forumRecentMessages by mutableStateOf<Map<String, Message>>(emptyMap())
    var forumArchivedHasMore by mutableStateOf(false)
    private var forumArchivedOffset = 0
    var shouldMentionReply by mutableStateOf(true)

    fun startForwarding(message: me.lampu.lampcord.shared.model.Message) {
        forwardingMessage = message
        isQuickSwitcherVisible = true
    }

    private var guildLoadingJob: Job? = null
    private var channelLoadingJob: Job? = null
    private var prefetchJob: Job? = null
    private val prefetchedAtMillis = mutableMapOf<String, Long>()
    var lastRequestedKey: String? = null

    fun selectHome() {
        guildLoadingJob?.cancel()
        selectedGuild = null
        isFavoritesSelected = false
        isChannelsAndRolesVisible = false
        isServerSettingsVisible = false
        lastRequestedKey = null
        Settings.shared.clearLastGuild()

        scope.launch {
            val channels = if (guildStore.privateChannels.value.isEmpty()) {
                guildStore.privateChannels.first { it.isNotEmpty() }
            } else {
                guildStore.privateChannels.value
            }

            val lastDmId = Settings.shared.getLastChannel("home")
            if (lastDmId == "friends") {
                isFriendsSelected = true
                isMentionsSelected = false
                selectedChannel = null
            } else if (lastDmId == "mentions") {
                isFriendsSelected = false
                isMentionsSelected = true
                selectedChannel = null
            } else {
                val dmToSelect = if (lastDmId != null) channels.find { it.id == lastDmId } else channels.firstOrNull()
                if (dmToSelect != null) {
                    selectChannel(dmToSelect)
                } else {
                    isFriendsSelected = true
                    selectedChannel = null
                }
            }
            prefetchDms(channels)
        }
    }

    fun selectFavorites() {
        isFavoritesSelected = true
        isFriendsSelected = false
        isMentionsSelected = false
        isChannelsAndRolesVisible = false
        isServerSettingsVisible = false
        lastRequestedKey = null
        Settings.shared.setLastGuild("favorites")
    }

    fun selectFavoriteChannel(channel: Channel, subscribeCallback: (String) -> Unit) {
        val guild = channel.guild_id?.let { guildId ->
            guildStore.guilds.value.find { it.id == guildId }
        }

        if (guild == null) {
            selectedGuild = null
            isFavoritesSelected = false
            selectChannel(channel, explicitlySelected = true)
            return
        }

        if (selectedGuild?.id == guild.id) {
            selectChannel(channel, explicitlySelected = true)
        } else {
            selectGuild(guild, targetChannelId = channel.id, subscribeCallback = subscribeCallback)
        }
        isFavoritesSelected = true
    }

    fun selectFriends() {
        selectedGuild = null
        selectedChannel = null
        selectedThread = null
        isFriendsSelected = true
        isMentionsSelected = false
        isFavoritesSelected = false
        isChannelsAndRolesVisible = false
        isServerSettingsVisible = false
        Settings.shared.clearLastGuild()
        Settings.shared.setLastChannel("home", "friends")
    }

    fun selectMentions() {
        selectedGuild = null
        selectedChannel = null
        selectedThread = null
        isFriendsSelected = false
        isMentionsSelected = true
        isFavoritesSelected = false
        isChannelsAndRolesVisible = false
        isServerSettingsVisible = false
        Settings.shared.clearLastGuild()
        Settings.shared.setLastChannel("home", "mentions")
    }

    fun restoreLastState(subscribeCallback: (String) -> Unit) {
        val lastGuildId = Settings.shared.getLastGuild()
        if (lastGuildId == "favorites" && Settings.shared.favoritesServerEnabled) {
            selectFavorites()
            return
        }
        val guild = lastGuildId?.let { id -> guildStore.guilds.value.find { it.id == id } }
        if (guild != null) {
            selectGuild(guild, subscribeCallback = subscribeCallback)
        } else {
            selectHome()
        }
    }

    fun selectGuild(guild: Guild, targetChannelId: String? = null, subscribeCallback: (String) -> Unit) {
        if (selectedGuild?.id == guild.id && !isChannelsAndRolesVisible && !isFavoritesSelected) return

        guildLoadingJob?.cancel()

        selectedGuild = guild
        isFavoritesSelected = false
        isChannelsAndRolesVisible = false
        isServerSettingsVisible = false
        lastRequestedKey = null
        Settings.shared.setLastGuild(guild.id)

        val lastChannelId = targetChannelId ?: Settings.shared.getLastChannel(guild.id)
        val allChannels = guildStore.allGuildChannels.value.values
        val optimisticChannel = if (lastChannelId != null) {
            allChannels.find { it.guild_id == guild.id && it.id == lastChannelId }
        } else {
            allChannels.filter { it.guild_id == guild.id && it.type in listOf(0, 2, 5, 13, 15) }
                .minByOrNull { it.position ?: 0 }
        }

        if (optimisticChannel != null) {
            selectChannel(optimisticChannel, explicitlySelected = targetChannelId != null)
        } else {
            isFriendsSelected = false
            selectedChannel = null
            selectedThread = null
            memberListStore.memberListItems.clear()
            memberListStore.onlineCount = null
            memberListStore.memberCount = null
        }

        prefetchGuildChannels(guild.id, excludeChannelId = optimisticChannel?.id)

        guildLoadingJob = scope.launch {
            subscribeCallback(guild.id)
            val memberJob = launch {
                userStore.currentUser.value?.id?.let { userId ->
                    val member = guildApi.getGuildMember(guild.id, userId)
                    if (member != null) userStore.cacheMember(guild.id, userId, member)
                }
            }
            val onboardingJob = launch {
                selectedGuildOnboarding = null
                if (guild.features?.contains("ONBOARDING") == true ||
                    guild.features?.contains("COMMUNITY") == true
                ) {
                    selectedGuildOnboarding = channelApi.getGuildOnboarding(guild.id)
                }
            }
            val commandsJob = launch {
                try {
                    val index = guildApi.getCommandIndex(guild.id)
                    commandStore.clear()
                    index?.let {
                        commandStore.setCommands(it.application_commands, it.applications)
                    }
                } catch (_: Exception) { }
            }

            val guildChannels = channelApi.getGuildChannels(guild.id)
            if (guildChannels.isNotEmpty()) {
                val filtered = guildChannels.filter { it.type in listOf(0, 1, 2, 3, 4, 5, 13, 15, 16) }.sortedBy { it.position }
                filtered.forEach { guildStore.handleChannelCreateOrUpdate(it.copy(guild_id = guild.id)) }
            }

            val finalChannelToSelect = if (targetChannelId != null) {
                guildStore.allGuildChannels.value.values.find { it.guild_id == guild.id && it.id == targetChannelId }
                    ?: guildStore.allGuildChannels.value.values.find { it.guild_id == guild.id && it.type in listOf(0, 2, 5, 13, 15) }
            } else {
                val lastId = Settings.shared.getLastChannel(guild.id)
                guildStore.allGuildChannels.value.values.find { it.guild_id == guild.id && it.id == lastId }
                    ?: guildStore.allGuildChannels.value.values.find { it.guild_id == guild.id && it.type in listOf(0, 2, 5, 13, 15) }
            }

            if (finalChannelToSelect != null && finalChannelToSelect.id != selectedChannel?.id) {
                selectChannel(finalChannelToSelect, explicitlySelected = targetChannelId != null)
            }

            memberJob.join()
            onboardingJob.join()
            commandsJob.join()
            // Merge user-installed/global app commands after guild commands load.
            try {
                commandStore.loadUserCommandIndex()
            } catch (_: Exception) { }

        }
    }

    fun selectChannel(channel: Channel, explicitlySelected: Boolean = false) {
        val sameChannel = selectedChannel?.id == channel.id
        val hasMessages = messageStore.hasMessages(channel.id)

        if (sameChannel && selectedThread == null && hasMessages) {

            if (explicitlySelected) {
                isFriendsSelected = false
                notifier?.dismissChannelNotifications(channel.id)
                triggerFocusChat()

                refreshChannelMessages(channel)
            }
            return
        }

        isFriendsSelected = false

        channel.guild_id?.let { gid ->
            gatewayManager?.selectChannel(gid, channel.id)
        }

        // Refresh latest messages when reopening a channel with cached history so
        // missed gateway events don't leave the view stale until manual switching.
        if (hasMessages) {
            refreshChannelMessages(channel)
        }
        if (channel.guild_id == null) {
            isFavoritesSelected = false
            // Load user-installed + DM channel command indexes for app command discovery.
            scope.launch {
                try {
                    commandStore.loadUserCommandIndex()
                    commandStore.loadChannelCommandIndex(channel.id)
                } catch (_: Exception) {}
            }
        }
        isChannelsAndRolesVisible = false
        isServerSettingsVisible = false
        channelLoadingJob?.cancel()
        prefetchJob?.cancel()
        if (!sameChannel) {
            messageStore.replyingTo = null
            messageStore.editingMessage = null
            commandStore.clearActiveCommand()
        }
        selectedChannel = channel
        selectedThread = null
        // Restoring the last channel in the background must not clear its notifications.
        if (explicitlySelected || AppVisibilityStore.isVisibleNow) {
            notifier?.dismissChannelNotifications(channel.id)
        }
        if (explicitlySelected) triggerFocusChat()

        val guild = selectedGuild
        if (guild != null) {
            val expectedId = channel.member_list_id ?: channel.memberListId(guild)
            memberListStore.setExpectedId(guild.id, expectedId, guild.member_count ?: 0)
            if (memberListStore.memberListItems.none { it != null }) {
                memberListStore.requestMemberListRange(listOf(listOf(0, 99)))
            }
        }

        if (!sameChannel) {
            messageStore.loadLoggedMessages(channel.id)
        }
        lastRequestedKey = null
        Settings.shared.setLastChannel(selectedGuild?.id ?: "home", channel.id)
        finderStore.addRecent(channel.id)

        channelLoadingJob = scope.launch {
            if (channel.type == 1 || channel.type == 3) {
                val userId = channel.recipients?.firstOrNull()?.id ?: channel.recipient_ids?.firstOrNull()
                if (userId != null) {
                    val cachedSidebar = profileStore.getCachedProfile(userId, null)
                    profileStore.sidebarProfile = cachedSidebar
                    profileStore.isSidebarProfileLoading = cachedSidebar == null
                    launch {
                        try {
                            userApi.getUserProfile(userId)?.let { fetched ->
                                profileStore.cacheProfile(fetched, null)
                                if (selectedChannel?.id == channel.id) {
                                    profileStore.sidebarProfile = fetched
                                }
                            }
                        } finally {
                            profileStore.isSidebarProfileLoading = false
                        }
                    }
                } else {
                    profileStore.sidebarProfile = null
                    profileStore.isSidebarProfileLoading = false
                }
            } else {
                profileStore.sidebarProfile = null
                profileStore.isSidebarProfileLoading = false
            }

            if (channel.type == 15) {
                isForumLoading = true
                forumArchivedOffset = 0
                val recent = mutableMapOf<String, Message>()
                try {
                    fun ingest(page: me.lampu.lampcord.shared.model.ThreadListResponse?) {
                        page?.threads?.forEach {
                            guildStore.handleChannelCreateOrUpdate(it.copy(guild_id = channel.guild_id))
                        }
                        page?.most_recent_messages?.forEach { message ->
                            recent[message.channel_id] = message
                            message.author?.let { userStore.handleUserUpdate(it) }
                            val member = message.member
                            val author = message.author
                            if (member != null && author != null && channel.guild_id != null) {
                                userStore.cacheMember(channel.guild_id, author.id, member)
                            }
                        }
                    }
                    forumRecentMessages = emptyMap()
                    forumArchivedHasMore = false
                    val (active, searched, archived) = coroutineScope {
                        val activeDeferred = async { channelApi.getActiveThreads(channel.id) }
                        val searchedDeferred = async { channelApi.searchThreads(channel.id, limit = 25) }
                        val archivedDeferred = async { channelApi.searchThreads(channel.id, limit = 25, archived = true, offset = 0) }
                        Triple(activeDeferred.await(), searchedDeferred.await(), archivedDeferred.await())
                    }
                    ingest(active)
                    ingest(searched)
                    forumArchivedHasMore = archived?.has_more == true
                    ingest(archived)
                    forumRecentMessages = recent
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isForumLoading = false
                }
            } else {
                val channelMessages = messageApi.getChannelMessages(channel.id)
                channelMessages.forEach { msg ->
                    msg.author?.let { author ->
                        msg.member?.let { m -> userStore.cacheMember(channel.guild_id ?: selectedGuild?.id ?: "", author.id, m) }
                    }
                }
                messageStore.addMessages(channel.id, channelMessages)
                prefetchedAtMillis[channel.id] = Clock.System.now().toEpochMilliseconds()
            }
            scheduleContextualPrefetch(channel)
        }
    }

    private fun scheduleContextualPrefetch(activeChannel: Channel) {
        val guildId = activeChannel.guild_id
        if (guildId != null) {
            prefetchGuildChannels(guildId, excludeChannelId = activeChannel.id)
        } else {
            prefetchDms(guildStore.privateChannels.value, excludeChannelId = activeChannel.id)
        }
    }

    private fun prefetchDms(dms: List<Channel>, excludeChannelId: String? = null) {
        val targets = dms
            .filter { it.id != excludeChannelId && it.type in listOf(1, 3) }
            .sortedByDescending { it.lastMessageId()?.toLongOrNull() ?: 0L }
            .take(12)
        prefetchChannels(targets, warmProfiles = true)
    }

    private fun prefetchGuildChannels(guildId: String, excludeChannelId: String? = null) {
        val targets = guildStore.allGuildChannels.value.values
            .filter { it.guild_id == guildId && it.id != excludeChannelId && it.type in listOf(0, 5) }
            .sortedWith(
                compareByDescending<Channel> { it.lastMessageId()?.toLongOrNull() ?: 0L }
                    .thenBy { it.position ?: Int.MAX_VALUE }
            )
            .take(8)
        prefetchChannels(targets, warmProfiles = false)
    }

    private fun prefetchChannels(channels: List<Channel>, warmProfiles: Boolean) {
        val now = Clock.System.now().toEpochMilliseconds()
        val toFetch = channels.filter { ch ->
            messageStore.cachedMessages(ch.id).size < 20 &&
                now - (prefetchedAtMillis[ch.id] ?: 0L) > 60_000L
        }
        if (toFetch.isEmpty()) return

        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            val gate = Semaphore(3)
            coroutineScope {
                toFetch.mapIndexed { index, ch ->
                    async {
                        gate.withPermit {
                            prefetchedAtMillis[ch.id] = Clock.System.now().toEpochMilliseconds()
                            try {
                                val msgs = messageApi.getChannelMessages(ch.id)
                                if (msgs.isNotEmpty()) {
                                    msgs.forEach { msg ->
                                        msg.author?.let { author ->
                                            msg.member?.let { m ->
                                                userStore.cacheMember(ch.guild_id ?: "", author.id, m)
                                            }
                                        }
                                    }
                                    messageStore.addMessages(ch.id, msgs)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) { }

                            if (warmProfiles && index < 6 && ch.type == 1) {
                                val userId = ch.recipients?.firstOrNull()?.id ?: ch.recipient_ids?.firstOrNull()
                                if (userId != null && profileStore.getCachedProfile(userId, null) == null) {
                                    try {
                                        userApi.getUserProfile(userId)?.let { profileStore.cacheProfile(it, null) }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) { }
                                }
                            }
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private fun refreshChannelMessages(channel: Channel) {
        val now = Clock.System.now().toEpochMilliseconds()
        if (now - (lastChannelRefreshMillis[channel.id] ?: 0L) < 5_000L) return
        lastChannelRefreshMillis[channel.id] = now
        scope.launch {
            try {
                val latest = messageApi.getChannelMessages(channel.id)
                if (latest.isEmpty()) return@launch
                latest.forEach { msg ->
                    msg.author?.let { author ->
                        msg.member?.let { m ->
                            userStore.cacheMember(channel.guild_id ?: selectedGuild?.id ?: "", author.id, m)
                        }
                    }
                }
                messageStore.mergeMessages(channel.id, latest)
                if (selectedChannel?.id == channel.id) {
                    readStateStore.onHistory(channel.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logging.w("NavigationStore", "Channel refresh failed for ${channel.id}", e)
            }
        }
    }

    fun loadMoreForumThreads() {
        val channel = selectedChannel ?: return
        if (channel.type != 15 || isForumLoadingMore || !forumArchivedHasMore) return
        isForumLoadingMore = true
        scope.launch {
            try {
                forumArchivedOffset += 25
                val page = channelApi.searchThreads(
                    channel.id,
                    limit = 25,
                    archived = true,
                    offset = forumArchivedOffset
                )
                page?.threads?.forEach {
                    guildStore.handleChannelCreateOrUpdate(it.copy(guild_id = channel.guild_id))
                }
                val recent = forumRecentMessages.toMutableMap()
                page?.most_recent_messages?.forEach { message ->
                    recent[message.channel_id] = message
                    message.author?.let { userStore.handleUserUpdate(it) }
                    val member = message.member
                    val author = message.author
                    if (member != null && author != null && channel.guild_id != null) {
                        userStore.cacheMember(channel.guild_id, author.id, member)
                    }
                }
                forumRecentMessages = recent
                forumArchivedHasMore = page?.has_more == true
            } catch (_: Exception) {
                forumArchivedHasMore = false
            } finally {
                isForumLoadingMore = false
            }
        }
    }

    fun selectThread(channel: Channel, explicitlySelected: Boolean = false) {
        val sameThread = selectedThread?.id == channel.id
        val hasMessages = messageStore.hasMessages(channel.id)

        if (sameThread && hasMessages) {
            if (explicitlySelected) triggerFocusChat()
            return
        }

        isChannelsAndRolesVisible = false
        isServerSettingsVisible = false
        selectedThread = channel
        if (explicitlySelected) triggerFocusChat()

        val guild = selectedGuild
        if (guild != null) {
            val expectedId = channel.member_list_id ?: channel.id
            memberListStore.setExpectedId(guild.id, expectedId, channel.member_count ?: 0)
            if (memberListStore.memberListItems.none { it != null }) {
                memberListStore.requestMemberListRange(listOf(listOf(0, 99)))
            }
        }

        messageStore.loadLoggedMessages(channel.id)
        scope.launch {
            val channelMessages = messageApi.getChannelMessages(channel.id)
            channelMessages.forEach { msg ->
                msg.author?.let { author ->
                    msg.member?.let { m -> userStore.cacheMember(channel.guild_id ?: selectedGuild?.id ?: "", author.id, m) }
                }
            }
            messageStore.addMessages(channel.id, channelMessages)
            channelMessages.firstOrNull()?.let { readStateStore.ackMessage(channel.id, it.id) }
        }
    }

    fun closeThread() {
        selectedThread = null
    }

    fun selectChannelById(channelId: String, explicitlySelected: Boolean = false) {
        val existing = guildStore.allGuildChannels.value[channelId] ?: guildStore.privateChannels.value.find { it.id == channelId }
        if (existing != null) {
            if (existing.type in listOf(10, 11, 12)) {
                selectThread(existing, explicitlySelected = explicitlySelected)
            } else {
                selectChannel(existing, explicitlySelected = explicitlySelected)
            }
        } else {
            scope.launch {
                val fetched = channelApi.getChannel(channelId)
                if (fetched != null) {
                    guildStore.handleChannelCreateOrUpdate(fetched)
                    if (fetched.type in listOf(10, 11, 12)) {
                        selectThread(fetched, explicitlySelected = explicitlySelected)
                    } else {
                        selectChannel(fetched, explicitlySelected = explicitlySelected)
                    }
                }
            }
        }
    }

    fun clear() {
        selectedGuild = null
        selectedChannel = null
        selectedThread = null
        selectedGuildOnboarding = null
        isFriendsSelected = false
        isMentionsSelected = false
        isFavoritesSelected = false
        isConnected = false
        isConnecting = false
        isSettingsVisible = false
        settingsCategory = null
        isQuickSwitcherVisible = false
        isSearchVisible = false
        isServerSettingsVisible = false
        channelSettingsChannel = null
        isChannelsAndRolesVisible = false
        isNotificationsSettingsVisible = false
        isEmojiPickerVisible = false
        isAddFriendVisible = false
        isThreadPanelVisible = false
        isProfilePanelVisible = true
        isMemberListModalVisible = false
        isServerMenuVisible = false
        isMediaPickerVisible = false
        isPinsVisible = false
        isAttachmentViewerVisible = false
        attachmentViewerItems = emptyList()
        attachmentViewerIndex = 0
        forwardingMessage = null
        isForumLoading = false
        guildLoadingJob?.cancel()
        channelLoadingJob?.cancel()
        prefetchJob?.cancel()
        prefetchJob = null
        prefetchedAtMillis.clear()
        lastRequestedKey = null
    }
}
