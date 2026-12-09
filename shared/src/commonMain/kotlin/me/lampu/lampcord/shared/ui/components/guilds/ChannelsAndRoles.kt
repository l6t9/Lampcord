package me.lampu.lampcord.shared.ui.components.guilds

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.roles
import me.lampu.lampcord.shared.generated.resources.save
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import me.lampu.lampcord.shared.api.ChannelApi
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.model.Emoji
import me.lampu.lampcord.shared.model.Onboarding
import me.lampu.lampcord.shared.model.OnboardingPrompt
import me.lampu.lampcord.shared.model.OnboardingPromptOption
import me.lampu.lampcord.shared.model.customEmojiCdnUrl
import me.lampu.lampcord.shared.state.*
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.components.ExpressiveSwitch
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.PermissionHelper
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.components.ContainedLoadingIndicator

private const val CATEGORY = 4
private val VOICE_TYPES = setOf(2, 13)
private val FORUM_TYPES = setOf(15, 16)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsAndRoles(
    navigationStore: NavigationStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    userStore: UserStore = koinInject(),
    channelApi: ChannelApi = koinInject(),
) {
    var selectedTab by remember { mutableStateOf(0) }
    val guild = navigationStore.selectedGuild
    val onboarding by remember(guild?.id) {
        derivedStateOf { guild?.let { navigationStore.selectedGuildOnboarding } }
    }
    LaunchedEffect(guild?.id) {
        val g = guild ?: return@LaunchedEffect
        if (navigationStore.selectedGuildOnboarding == null) {
            navigationStore.selectedGuildOnboarding = withContext(Dispatchers.IO) {
                runCatching { channelApi.getGuildOnboarding(g.id) }.getOrNull()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // Profile-style pill tabs: one rounded track, the selected tab grows
        // into a filled primary pill with icon + label.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(40.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(40.dp))
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChannelsRolesPillTab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                icon = { Icons.Rounded.Tune() },
                label = "Customize",
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            ChannelsRolesPillTab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                icon = { Icons.Rounded.List() },
                label = "All Channels",
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            val onboardingPrompts = onboarding?.prompts ?: emptyList()
            when (selectedTab) {
                0 -> CustomizeTab(
                    guild = guild,
                    onboarding = onboarding,
                    onSave = { optionIds ->
                        val id = guild?.id ?: return@CustomizeTab false
                        channelApi.saveOnboardingResponses(id, optionIds, onboardingPrompts, initial = true)
                    }
                )

                1 -> BrowseChannelsTab(guildId = guild?.id, channelApi = channelApi)
            }
        }
    }
}

@Composable
private fun CustomizeTab(
    guild: me.lampu.lampcord.shared.model.Guild?,
    onboarding: Onboarding?,
    onSave: suspend (Set<String>) -> Boolean
) {
    val prompts = onboarding?.prompts.orEmpty()
    val userStore: UserStore = koinInject()
    val currentUser = userStore.currentUser.collectAsState().value
    val member = remember(guild?.id, currentUser) {
        if (guild?.id != null && currentUser != null) userStore.getMember(guild.id, currentUser.id) else null
    }
    val guildStore: GuildStore = koinInject()
    // Discord stores onboarding choices as role grants / channel visibility; derive
    // the current selection from the member instead of assuming everything is on.
    var selected by remember(onboarding, member) {
        mutableStateOf(
            prompts.flatMap { it.options }.filter { option ->
                val memberRoles = member?.roles.orEmpty()
                val rolesApply = option.role_ids.isEmpty() || option.role_ids.all { it in memberRoles }
                val channelsApply = option.channel_ids.isEmpty() ||
                    option.channel_ids.any { cid -> guild?.id?.let { guildStore.isChannelOptedIn(it, cid) } == true }
                (option.role_ids.isNotEmpty() || option.channel_ids.isNotEmpty()) && rolesApply && channelsApply
            }.map { it.id }.toMutableSet()
        )
    }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    if (prompts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = if (onboarding?.enabled == true) {
                    "This server has no customization prompts."
                } else {
                    "Onboarding is not set up for this server."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            items(prompts, key = { it.id }) { prompt ->
                Column {
                    Text(
                        text = prompt.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (prompt.required) {
                        Text(
                            text = "Required",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        prompt.options.forEach { option ->
                            val isOn = option.id in selected
                            OnboardingOptionItem(
                                option = option,
                                checked = isOn,
                                onCheckedChange = { wanted ->
                                    selected = selected.toggle(option, prompt, wanted)
                                }
                            )
                        }
                    }
                }
            }
        }

        Surface(tonalElevation = 3.dp) {
            Column(Modifier.padding(16.dp)) {
                status?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
                Button(
                    onClick = {
                        saving = true
                        status = null
                        scope.launch {
                            val guildName = guild?.name
                            val ok = onSave(selected)
                            saving = false
                            status = if (ok) {
                                "Saved. You may need to restart to see the changes in $guildName."
                            } else {
                                "Could not save your answers."
                            }
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (saving) {
                        ContainedLoadingIndicator(Modifier.size(18.dp))
                    } else {
                        Text(stringResource(Res.string.save))
                    }
                }
            }
        }
    }
}

private fun MutableSet<String>.toggle(
    option: OnboardingPromptOption,
    prompt: OnboardingPrompt,
    wanted: Boolean
): MutableSet<String> {
    val next = toMutableSet()
    if (wanted) {
        if (prompt.single_select) {
            val siblings = prompt.options.map { it.id }
            next.removeAll(siblings.toSet())
        }
        next.add(option.id)
    } else {
        if (prompt.required) {
            val remaining = prompt.options.count { it.id in next }
            if (remaining <= 1) return this
        }
        next.remove(option.id)
    }
    return next
}

@Composable
private fun OnboardingOptionItem(
    option: OnboardingPromptOption,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = RoundedCornerShape(12.dp),
        color = if (checked) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (checked) {
            androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OptionEmoji(option.emoji)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(option.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                if (!option.description.isNullOrBlank()) {
                    Text(
                        option.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun OptionEmoji(emoji: Emoji?) {
    val name = emoji?.name
    val id = emoji?.id
    when {
        !name.isNullOrBlank() -> Text(name, style = MaterialTheme.typography.headlineSmall)
        !id.isNullOrBlank() -> AsyncEmojiImage(id, size = 24)
        else -> Box(Modifier.size(24.dp).background(Color.Gray, CircleShape))
    }
}

@Composable
private fun AsyncEmojiImage(id: String, size: Int) {
    val animated = id.startsWith("a_")
    val numeric = id.removePrefix("a_")
    AsyncImage(
        model = customEmojiCdnUrl(numeric, animated, size = size * 2),
        contentDescription = null,
        modifier = Modifier.size(size.dp),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
        allowAnimation = animated,
        showPlaceholder = false
    )
}@Composable
private fun BrowseChannelsTab(
    guildId: String?,
    channelApi: ChannelApi = koinInject(),
    guildStore: GuildStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    userGuildSettingsStore: UserGuildSettingsStore = koinInject(),
    userStore: UserStore = koinInject()
) {
    val guildSettings by userGuildSettingsStore.userGuildSettings.collectAsState()
    val channels by remember(guildId) {
        if (guildId == null) kotlinx.coroutines.flow.MutableStateFlow(emptyList<Channel>())
        else guildStore.channelsForGuild(guildId)
    }.collectAsState()
    val currentUser by userStore.currentUser.collectAsState()

    if (guildId == null || channels.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ContainedLoadingIndicator()
        }
        return
    }

    val guild = navigationStore.selectedGuild?.takeIf { it.id == guildId }
    val member = remember(guildId, currentUser?.id) {
        val uid = currentUser?.id ?: return@remember null
        userStore.getMember(guildId, uid)
    }
    val scope = rememberCoroutineScope()
    var savingCategoryId by remember { mutableStateOf<String?>(null) }
    var categoryError by remember { mutableStateOf<String?>(null) }
    val showAllChannels = !guildStore.isOptInChannelsEnabled(guildId)
    val browsable = channels.filter { channel ->
        if (channel.type == CATEGORY || channel.type == 1 || channel.type == 3) return@filter false
        if (channel.name.equals("server-hub", ignoreCase = true)) return@filter false
        val g = guild ?: return@filter true
        val m = member ?: return@filter true
        PermissionHelper.canViewChannel(m, g, channel, currentUser?.id)
    }
    val order = compareBy<Channel>(
        { if (it.type in VOICE_TYPES || it.type in FORUM_TYPES) 1 else 0 },
        { it.position ?: 0 }
    )
    val rows = buildList {
        val roots = browsable.filter { it.parent_id == null }.sortedWith(order)
        if (roots.isNotEmpty()) {
            add(Row.Header("Channels", "root"))
            roots.forEach { add(Row.ChannelRow(it)) }
        }
        channels.filter { it.type == CATEGORY }
            .sortedBy { it.position ?: 0 }
            .forEach { category ->
                val children = browsable.filter { it.parent_id == category.id }.sortedWith(order)
                if (children.isNotEmpty()) {
                    add(Row.CategoryHeader(category))
                    children.forEach { add(Row.ChannelRow(it)) }
                }
            }
    }

    fun setFollowed(channel: Channel, wanted: Boolean) {
        guildStore.setChannelOptIn(guildId, channel.id, wanted)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "show_all_channels") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show all channels", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "When off, only followed channels appear in the server sidebar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ExpressiveSwitch(
                        checked = showAllChannels,
                        onCheckedChange = { guildStore.setShowAllChannels(guildId, it) }
                    )
                }
            }
        }

        categoryError?.let { message ->
            item(key = "category_error") {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        items(rows, key = { it.id }) { row ->
            when (row) {
                is Row.Header -> ChannelGroupHeader(row.title)
                is Row.CategoryHeader -> {
                    val category = row.category
                    BrowseCategoryHeader(
                        category = category,
                        checked = guildStore.isChannelOptedIn(guildId, category.id),
                        enabled = savingCategoryId == null,
                        onCheckedChange = { wanted ->
                            if (savingCategoryId == null) {
                                savingCategoryId = category.id
                                categoryError = null
                                scope.launch {
                                    val ok = guildStore.setCategoryFollowed(guildId, category.id, wanted)
                                    savingCategoryId = null
                                    if (!ok) {
                                        categoryError = "Discord rejected the category update. Check the debug logs for the response."
                                    }
                                }
                            }
                        }
                    )
                }
                is Row.ChannelRow -> {
                    val channel = row.channel
                    val categoryFollowed = channel.parent_id?.let {
                        guildStore.isChannelOptedIn(guildId, it)
                    } == true
                    BrowseChannelItem(
                        channel = channel,
                        checked = categoryFollowed || guildStore.isChannelOptedIn(guildId, channel.id, channel.parent_id),
                        enabled = !categoryFollowed,
                        onCheckedChange = { wanted -> setFollowed(channel, wanted) }
                    )
                }
            }
        }
    }
}

private sealed interface Row {
    val id: String

    data class Header(val title: String, val key: String = title) : Row {
        override val id: String get() = "header:$key"
    }

    data class CategoryHeader(val category: Channel) : Row {
        override val id: String get() = "category:${category.id}"
    }

    data class ChannelRow(val channel: Channel) : Row {
        override val id: String get() = "channel:${channel.id}"
    }
}

@Composable
private fun ChannelGroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun BrowseCategoryHeader(
    category: Channel,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = category.name ?: "Category",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    }
}

@Composable
private fun BrowseChannelItem(
    channel: Channel,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        onClick = { if (enabled) onCheckedChange(!checked) },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when (channel.type) {
                    in VOICE_TYPES -> Icons.AutoMirrored.Filled.VolumeUp()
                    in FORUM_TYPES -> Icons.Rounded.Forum()
                    else -> Icons.Filled.Tag()
                },
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    channel.name ?: "unnamed",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
                if (!channel.topic.isNullOrBlank()) {
                    Text(
                        channel.topic,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
            Checkbox(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    }
}

@Composable
private fun RolesTab(
    guild: me.lampu.lampcord.shared.model.Guild?,
    navigationStore: NavigationStore = koinInject()
) {
    val guildId = guild?.id
    val roles = remember(guildId) { guild?.roles.orEmpty() }
    val assignable = roles
        .filter { role -> role.permissions.isBlank() || !role.permissions.managesRoles() }
        .sortedByDescending { it.position }

    if (assignable.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "This server has no roles you can assign to yourself.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(assignable, key = { it.id }) { role ->
            RoleRow(role = role, navigationStore = navigationStore)
        }
    }
}

@Composable
private fun RoleRow(role: me.lampu.lampcord.shared.model.Role, navigationStore: NavigationStore) {
    val color = if (role.color != 0) Color(role.color) else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(16.dp).background(color, CircleShape))
            Spacer(Modifier.width(12.dp))
            Text(role.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun String.managesRoles(): Boolean = toLongOrNull()?.let { (it and (1L shl 28)) != 0L } == true

@Composable
private fun ChannelsRolesPillTab(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (me.lampu.lampcord.shared.settings.Settings.shared.reduceMotion) {
            androidx.compose.animation.core.snap()
        } else {
            androidx.compose.animation.core.tween(durationMillis = 200)
        },
        label = "ChannelsRolesTabIndicator"
    )
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(40.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    alpha = progress
                    scaleX = 0.32f + 0.68f * progress
                }
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(40.dp))
        )
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon(),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = contentColor
            )
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
