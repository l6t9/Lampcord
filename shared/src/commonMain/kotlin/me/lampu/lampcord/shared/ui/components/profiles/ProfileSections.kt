package me.lampu.lampcord.shared.ui.components.profiles

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.friends
import me.lampu.lampcord.shared.generated.resources.manage_user
import me.lampu.lampcord.shared.generated.resources.mutual_friends
import me.lampu.lampcord.shared.generated.resources.mutual_guilds
import org.jetbrains.compose.resources.stringResource

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.model.Member
import me.lampu.lampcord.shared.model.UserProfile
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.*
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.components.DiscordMarkdownText
import me.lampu.lampcord.shared.ui.components.rememberActivitiesWithButtonUrls
import me.lampu.lampcord.shared.ui.components.UserActivity
import me.lampu.lampcord.shared.ui.components.settings.Material3SettingsGroup
import me.lampu.lampcord.shared.ui.components.settings.Material3SettingsItem
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.utils.Permission
import me.lampu.lampcord.shared.utils.PermissionHelper
import me.lampu.lampcord.shared.utils.setClipboardText
import me.lampu.lampcord.shared.utils.showToast
import org.koin.compose.koinInject
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

@Composable
private fun ProfileSectionHeader(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Normal,
        color = color,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
fun ProfileSections(
    profile: UserProfile,
    theme: ProfileTheme,
    isExpanded: Boolean,
    showMemberSince: Boolean = false,
    showMutualsInConnections: Boolean = true,
    onOpenFriends: (() -> Unit)? = null,
    onExpand: (() -> Unit)? = null,
    showActivity: Boolean = true,
    guildStore: GuildStore = koinInject(),
    presenceStore: PresenceStore = koinInject(),
    userStore: UserStore = koinInject(),
    profileStore: ProfileStore = koinInject()
) {
    val user = profile.user
    val userMeta = profile.user_profile
    val guildMeta = profile.guild_member_profile
    val guilds by guildStore.guilds.collectAsState()
    val guild = profile.guild_id?.let { gid -> guilds.find { it.id == gid } }
    val currentUser by userStore.currentUser.collectAsState()
    val uriHandler = LocalUriHandler.current

    val profileTextColor = theme.customTextColor ?: theme.contentColor
    val profileSecondaryTextColor = theme.customTextColor ?: theme.secondaryTextColor

    val bio = (guildMeta?.bio?.takeIf { it.isNotBlank() }
        ?: userMeta?.bio?.takeIf { it.isNotBlank() }
        ?: user.bio?.takeIf { it.isNotBlank() })?.let { Profile3y3.strip(it) }

    val presences by presenceStore.presences.collectAsState()
    val presence = profile.guild_member?.presence ?: profile.presence ?: presences[user.id]
    val activities = rememberActivitiesWithButtonUrls(
        activities = (profile.activities.ifEmpty { presence?.activities ?: emptyList() })
            .filter { it.type != 4 },
        userId = user.id
    )

    val roles = profile.guild_member?.roles
    val me = currentUser
    val myMember = remember(isExpanded, guild?.id, me?.id) {
        if (isExpanded) guild?.let { g -> me?.id?.let { userStore.getMember(g.id, it) } } else null
    }
    val manageRolesGuild = guild?.takeIf { g ->
        isExpanded && profile.guild_member != null && me != null && profile.user.id != me.id &&
            PermissionHelper.hasPermission(
                myMember ?: Member(user = me),
                g,
                null,
                Permission.MANAGE_ROLES,
                me.id
            )
    }
    val canManageRoles = manageRolesGuild != null
    val isOwnProfile = user.id == me?.id
    val mutualFriendsCount = profile.mutual_friends_count ?: profile.mutual_friends?.size ?: 0
    val hasMutuals = !isOwnProfile && (mutualFriendsCount > 0 || !profile.mutual_guilds.isNullOrEmpty())
    val hasAnySection = !bio.isNullOrBlank() ||
        (isExpanded || showMemberSince) ||
        activities.isNotEmpty() ||
        (isExpanded && !roles.isNullOrEmpty() && guild != null) ||
        canManageRoles ||
        (isExpanded && (profile.connected_accounts.isNotEmpty() || hasMutuals)) ||
        (isExpanded && onOpenFriends != null)

    var showMutualFriends by remember { mutableStateOf(false) }
    var showMutualServers by remember { mutableStateOf(false) }

    if (showMutualFriends) {
        MutualFriendsBottomSheet(
            userId = user.id,
            username = user.username ?: "",
            initialFriends = profile.mutual_friends,
            onDismiss = { showMutualFriends = false }
        )
    }

    if (showMutualServers) {
        MutualServersBottomSheet(
            userId = user.id,
            username = user.username ?: "",
            mutualGuilds = profile.mutual_guilds ?: emptyList(),
            onDismiss = { showMutualServers = false }
        )
    }

    Column(
        modifier = if (hasAnySection) Modifier.padding(bottom = 12.dp) else Modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!bio.isNullOrBlank()) {
            Column {
                ProfileSectionHeader("About Me", color = profileTextColor)
                DiscordMarkdownText(content = bio, style = MaterialTheme.typography.bodyMedium, color = profileTextColor)
            }
        }

        if (isExpanded || showMemberSince) {
            Column {
                ProfileSectionHeader("Member Since", color = profileTextColor)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), shape = CircleShape) {
                        Icon(Icons.Brand.Discord(), null, modifier = Modifier.padding(2.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(formatDate(user.id), style = MaterialTheme.typography.bodyMedium, color = profileTextColor)

                    profile.guild_member?.joined_at?.let { joinedAt ->
                        Text(" • ", style = MaterialTheme.typography.bodyMedium, color = profileSecondaryTextColor)
                        val guildIcon = guild?.let { g ->
                            if (g.icon != null) "https://cdn.discordapp.com/icons/${g.id}/${g.icon}.png?size=32" else null
                        }
                        if (guildIcon != null) {
                            AsyncImage(model = guildIcon, contentDescription = null, modifier = Modifier.size(16.dp).clip(CircleShape))
                        } else {
                            Surface(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f), shape = CircleShape) {}
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(formatJoinDate(joinedAt), style = MaterialTheme.typography.bodyMedium, color = profileTextColor)
                    }
                }
            }
        }

        if (showActivity && activities.isNotEmpty()) {
            Column {
                ProfileSectionHeader("Activity", profileTextColor)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activities.forEach { activity ->
                        UserActivity(
                            activity = activity,
                            compact = false,
                            buttonColor = theme.buttonColor,
                            buttonTextColor = theme.buttonTextColor,
                            cardColor = theme.cardColor.copy(alpha = 0.3f)
                        )
                    }
                }
            }
        }

        if (isExpanded) {
            if (!roles.isNullOrEmpty() && guild != null) {
                Column {
                    ProfileSectionHeader("Roles", profileTextColor)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        roles.mapNotNull { id -> guild.roles.find { it.id == id } }
                            .sortedByDescending { it.position }
                            .forEach { role ->
                                RoleBadge(role, containerColor = theme.chipColor, contentColor = theme.chipTextColor)
                            }
                    }
                }
            }

            if (manageRolesGuild != null) {
                var showManageRoles by remember(profile.user.id, manageRolesGuild.id) { mutableStateOf(false) }
                Button(
                    onClick = { showManageRoles = true },
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.buttonColor,
                        contentColor = theme.buttonTextColor
                    ),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text(stringResource(Res.string.manage_user), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                }
                if (showManageRoles) {
                    ManageRolesSheet(profile = profile, guild = manageRolesGuild, onDismiss = { showManageRoles = false })
                }
            }

            if (profile.connected_accounts.isNotEmpty() || hasMutuals) {
                Column {
                    ProfileSectionHeader("Connections", profileTextColor)
                    Material3SettingsGroup(
                        horizontalPadding = 0.dp,
                        items = buildList {
                            if (showMutualsInConnections && !isOwnProfile && mutualFriendsCount > 0) {
                                add(
                                    Material3SettingsItem(
                                        icon = { Icons.Rounded.Person() },
                                        iconTint = profileTextColor,
                                        containerColor = theme.primaryAccent.copy(alpha = 0.14f),
                                        title = { Text(stringResource(Res.string.mutual_friends), color = profileTextColor) },
                                        description = { Text("$mutualFriendsCount Mutual Friends", color = profileSecondaryTextColor) },
                                        onClick = { showMutualFriends = true },
                                        trailingContent = {
                                            Icon(Icons.Rounded.KeyboardArrowRight(), contentDescription = null, tint = profileSecondaryTextColor)
                                        }
                                    )
                                )
                            }

                            if (showMutualsInConnections && !isOwnProfile) profile.mutual_guilds?.takeIf { it.isNotEmpty() }?.let { guilds ->
                                add(
                                    Material3SettingsItem(
                                        icon = { Icons.Rounded.Group() },
                                        iconTint = profileTextColor,
                                        containerColor = theme.primaryAccent.copy(alpha = 0.14f),
                                        title = { Text(stringResource(Res.string.mutual_guilds), color = profileTextColor) },
                                        description = { Text("${guilds.size} Mutual Servers", color = profileSecondaryTextColor) },
                                        onClick = { showMutualServers = true },
                                        trailingContent = {
                                            Icon(Icons.Rounded.KeyboardArrowRight(), contentDescription = null, tint = profileSecondaryTextColor)
                                        }
                                    )
                                )
                            }

                            profile.connected_accounts.forEach { account ->
                                add(
                                    Material3SettingsItem(
                                        icon = { getConnectionIcon(account.type, account.name) },
                                        iconTint = profileTextColor,
                                        containerColor = theme.primaryAccent.copy(alpha = 0.14f),
                                        title = { Text(account.name, color = profileTextColor) },
                                        description = if (account.type == "facebook" || account.type == "contacts") {
                                            { Text("Mutual Friend", color = profileSecondaryTextColor) }
                                        } else null,
                                        trailingContent = if (account.verified) {
                                            {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.OpenInNew(),
                                                    contentDescription = "Open Link",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = profileSecondaryTextColor
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            val url = getConnectionUrl(account.type, account.name, account.id)
                                            if (url != null) {
                                                uriHandler.openUri(url)
                                            } else {
                                                setClipboardText(account.name)
                                                showToast("Copied ${account.name} to clipboard")
                                            }
                                        }
                                    )
                                )
                            }
                        }
                    )
                }
            }

            onOpenFriends?.let { openFriends ->
                Column {
                    ProfileSectionHeader("Friends", profileTextColor)
                    Material3SettingsGroup(
                        horizontalPadding = 0.dp,
                        items = listOf(
                            Material3SettingsItem(
                                icon = { Icons.Rounded.Person() },
                                iconTint = profileTextColor,
                                containerColor = theme.primaryAccent.copy(alpha = 0.14f),
                                title = { Text(stringResource(Res.string.friends), color = profileTextColor) },
                                onClick = openFriends,
                                trailingContent = {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowRight(),
                                        contentDescription = null,
                                        tint = profileSecondaryTextColor
                                    )
                                }
                            )
                        )
                    )
                }
            }
        }

        if (!isExpanded && !roles.isNullOrEmpty() && guild != null && getPlatformName() !in setOf("android", "ios")) {
            val sortedRoles = roles.mapNotNull { id -> guild.roles.find { it.id == id } }.sortedByDescending { it.position }
            if (sortedRoles.isNotEmpty()) {
                Column {
                    ProfileSectionHeader("Roles", profileTextColor)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        sortedRoles.take(3).forEach { role ->
                            RoleBadge(role, containerColor = theme.chipColor, contentColor = theme.chipTextColor)
                        }
                        val remaining = sortedRoles.size - 3
                        if (remaining > 0) {
                            Surface(
                                color = theme.chipColor,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { profileStore.openFullProfile() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "+$remaining",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = theme.chipTextColor,
                                        maxLines = 1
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoleBadge(
    role: me.lampu.lampcord.shared.model.Role,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val roleColors = remember<List<Color>?>(role) {
        val c = role.colors
        if (c?.secondary_color != null) {
            val p = c.primary_color ?: role.color
            listOfNotNull(
                Color(p or -0x1000000),
                Color(c.secondary_color or -0x1000000),
                c.tertiary_color?.let { Color(it or -0x1000000) }
            )
        } else null
    }

    val animateGradient = !Settings.shared.reduceMotion &&
        getPlatformName() != "windows" && roleColors != null && roleColors.size > 1
    val animValue = if (animateGradient) {
        val infiniteTransition = rememberInfiniteTransition(label = "roleGradient")
        val value by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(4000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gradientOffset"
        )
        value
    } else {
        0f
    }

    val pInt = role.colors?.primary_color ?: role.color
    val baseColor = if (pInt != 0) Color(pInt or -0x1000000) else MaterialTheme.colorScheme.primary
    val brush = remember(roleColors, animValue) {
        val rc = roleColors
        if (rc != null && rc.size > 1) {
            val animatedColors = when {
                rc.size >= 3 -> listOf(rc[0], rc[1], rc[2], rc[0])
                rc.size == 2 -> listOf(rc[0], rc[1], rc[0])
                else -> rc
            }
            val offset = animValue * 100f
            Brush.linearGradient(
                colors = animatedColors,
                start = Offset(offset - 100f, 0f),
                end = Offset(offset, 0f),
                tileMode = TileMode.Repeated
            )
        } else null
    }
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        setClipboardText(role.id)
                        showToast("Copied role ID")
                    }
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .then(
                        if (brush != null) Modifier.background(brush)
                        else Modifier.background(baseColor)
                    )
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = role.name,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                modifier = if (!Settings.shared.marqueeEnabled) Modifier else Modifier.basicMarquee(
                    iterations = if (getPlatformName() == "windows") 1 else Int.MAX_VALUE,
                    initialDelayMillis = 3000,
                    velocity = 30.dp
                )
            )
            if (role.icon != null || role.unicode_emoji != null) {
                Spacer(Modifier.width(6.dp))
                me.lampu.lampcord.shared.ui.components.RoleIcon(role, size = 14.dp)
            }
        }
    }
}

private fun formatDate(userId: String): String {
    val timestamp = (userId.toLong() shr 22) + 1420070400000L
    val instant = Instant.fromEpochMilliseconds(timestamp)
    val date = instant.toLocalDateTime(TimeZone.currentSystemDefault())
    val month = date.month.name.lowercase().take(3).replaceFirstChar { it.uppercase() }
    return "$month ${date.day}, ${date.year}"
}

private fun formatJoinDate(iso: String): String {
    try {
        val instant = Instant.parse(iso)
        val date = instant.toLocalDateTime(TimeZone.currentSystemDefault())
        val month = date.month.name.lowercase().take(3).replaceFirstChar { it.uppercase() }
        return "$month ${date.day}, ${date.year}"
    } catch (e: Exception) {
        return iso
    }
}
