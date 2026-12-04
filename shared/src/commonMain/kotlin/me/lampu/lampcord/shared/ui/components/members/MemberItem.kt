package me.lampu.lampcord.shared.ui.components.members

import me.lampu.lampcord.shared.settings.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.model.Member
import me.lampu.lampcord.shared.model.User
import me.lampu.lampcord.shared.api.CdnUrls
import me.lampu.lampcord.shared.state.MessageStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.PresenceStore
import me.lampu.lampcord.shared.state.ProfileStore
import me.lampu.lampcord.shared.state.RelationshipStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.components.AvatarWithDecoration
import me.lampu.lampcord.shared.ui.components.ClanTagView
import me.lampu.lampcord.shared.ui.components.ContextMenu
import me.lampu.lampcord.shared.ui.components.ContextMenuItem
import me.lampu.lampcord.shared.ui.components.UserActivity
import me.lampu.lampcord.shared.ui.components.UserTagView
import me.lampu.lampcord.shared.ui.components.UsernameView
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.setClipboardText
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.kit.handCursor

@Composable
fun MemberItem(
    member: Member,
    env: MemberRowEnv,
    roundedTop: Boolean = true,
    roundedBottom: Boolean = true,
    userStore: UserStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    profileStore: ProfileStore = koinInject(),
    messageStore: MessageStore = koinInject(),
    presenceStore: PresenceStore = koinInject(),
    relationshipStore: RelationshipStore = koinInject()
) {
    val user = remember(member, userStore) {
        member.user ?: member.userId()?.let { userStore.getUser(it) }
    }

    val displayUser = user ?: member.user ?: User(id = member.userId() ?: return)
    val userId = displayUser.id

    val guild = env.guild
    val guildId = guild?.id
    val avatarSizePx = with(LocalDensity.current) { 32.dp.roundToPx() }
    val avatarUrl = remember(member.avatar, guildId, userId, displayUser.avatar, env.animate, avatarSizePx) {
        if (guildId != null && member.avatar != null) {
            CdnUrls.getMemberAvatarUrl(guildId, userId, member.avatar, displayUser.avatar, avatarSizePx)
        } else {
            CdnUrls.getUserAvatarUrl(userId, displayUser.avatar, avatarSizePx)
        }
    }

    val roleData = remember(member.roles, guild) {
        val colorRole = member.getRoleColorRole(guild ?: return@remember null)

        if (colorRole != null) {
            val primaryInt = colorRole.colors?.primary_color ?: colorRole.color
            val gradient = if (colorRole.colors?.secondary_color != null) {
                listOfNotNull(
                    Color(primaryInt or 0xFF000000.toInt()),
                    Color(colorRole.colors.secondary_color or 0xFF000000.toInt()),
                    colorRole.colors.tertiary_color?.let { Color(it or 0xFF000000.toInt()) }
                )
            } else null
            val color = if (primaryInt != 0) Color(primaryInt or 0xFF000000.toInt()) else Color.Unspecified
            color to gradient
        } else null
    }

    val roleColor = roleData?.first ?: Color.Unspecified
    val roleGradient = roleData?.second

    val relationshipType = remember(userId, env) { env.relationshipTypes.value[userId] }
    val presenceState = remember(userId, env) { env.presenceStore.presenceState(userId) }
    val presence = member.presence ?: presenceState.value

    val errorColor = MaterialTheme.colorScheme.error
    val contextMenuItems = remember(displayUser, env.developerMode, relationshipType, env.currentUserId, errorColor) {
        val isMe = userId == env.currentUserId
        val items = mutableListOf<ContextMenuItem>()
        items.add(ContextMenuItem("Profile", { Icons.Filled.AccountCircle() }, onClick = { profileStore.showProfile(userId, guildId) }, group = "Primary"))
        items.add(ContextMenuItem("Mention", { Icons.Rounded.AlternateEmail() }, onClick = {
            val channelId = navigationStore.selectedChannel?.id ?: return@ContextMenuItem
            val current = messageStore.draftMessages[channelId] ?: ""
            messageStore.draftMessages[channelId] = "$current <@$userId> "
        }, group = "Primary"))
        items.add(ContextMenuItem("Message", { Icons.Filled.Chat() }, onClick = { navigationStore.openDm(userId) }, group = "Primary"))

        if (!isMe) {
            when (relationshipType) {
                1 -> items.add(ContextMenuItem("Remove Friend", { Icons.Filled.PersonRemove() }, onClick = {
                    relationshipStore.removeFriend(userId)
                }, group = "Social"))
                2 -> items.add(ContextMenuItem("Unblock", { Icons.Filled.Block() }, onClick = {
                    relationshipStore.unblockUser(userId)
                }, group = "Social"))
                3 -> items.add(ContextMenuItem("Accept Friend Request", { Icons.Filled.PersonAdd() }, onClick = {
                    relationshipStore.addFriend(userId)
                }, group = "Social"))
                else -> items.add(ContextMenuItem("Add Friend", { Icons.Filled.PersonAdd() }, onClick = {
                    relationshipStore.addFriend(userId)
                }, group = "Social"))
            }
            items.add(ContextMenuItem("Block", { Icons.Filled.Block() }, onClick = {
                relationshipStore.blockUser(userId)
            }, color = errorColor, group = "Destructive"))
        }
        if (env.developerMode) {
            items.add(ContextMenuItem("Copy User ID", { Icons.Filled.Dns() }, onClick = { setClipboardText(userId) }, group = "Developer"))
        }
        items
    }

    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var isHovered by remember { mutableStateOf(false) }

    val isListening = presence?.activities?.any { it.type == 2 } == true
    val isStatusVisible = presenceStore.isStatusVisible(displayUser, presence)

    val isOffline = !isStatusVisible && !isListening

    val nameplate = if (Settings.shared.showNameplates) member.collectibles?.nameplate ?: displayUser.collectibles?.nameplate else null

    val hoverModifier = if (env.isTouch) Modifier else Modifier.pointerInput(Unit) {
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

    ContextMenu(
        items = contextMenuItems,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .onGloballyPositioned { coordinates[0] = it }
            .then(hoverModifier)
            .graphicsLayer {
                alpha = if (isOffline && !isHovered) 0.3f else 1f
            },
        shape = RoundedCornerShape(12.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .height(56.dp)
                .handCursor(),
            onClick = {
                val position = coordinates[0]?.positionInRoot() ?: Offset.Zero
                profileStore.showProfile(userId, guildId, position = position)
            },
            color = if (isHovered) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(
                topStart = if (roundedTop) 20.dp else 5.dp,
                topEnd = if (roundedTop) 20.dp else 5.dp,
                bottomStart = if (roundedBottom) 20.dp else 5.dp,
                bottomEnd = if (roundedBottom) 20.dp else 5.dp
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (nameplate != null && env.loadImages) {
                    val decoUrl = "https://cdn.discordapp.com/assets/collectibles/${nameplate.asset}img.png?passthrough=true"
                    AsyncImage(
                        model = decoUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alpha = if (isHovered) 0.45f else 0.35f,
                        allowAnimation = isHovered
                    )
                }

                Row(
                    modifier = Modifier.padding(horizontal = 8.dp).fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(32.dp)) {
                        AvatarWithDecoration(
                            avatarUrl = avatarUrl,
                            decorationData = if (Settings.shared.showAvatarDecorations) member.avatar_decoration_data ?: displayUser.avatar_decoration_data else null,
                            size = 32.dp,
                            status = presenceStore.getUserStatus(userId, presence, env.currentUserId, env.currentUserStatus),
                            animated = env.animate
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            UsernameView(
                                name = member.nick ?: displayUser.global_name ?: displayUser.username ?: "Unknown User",
                                style = if (Settings.shared.showDisplayNameStyles) member.display_name_styles ?: displayUser.display_name_styles else null,
                                baseStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = roleColor,
                                roleGradient = roleGradient,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                marquee = true,
                                ignoreEffects = false,
                                ignoreColors = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            displayUser.primary_guild?.let {
                                ClanTagView(it)
                            }
                            UserTagView(displayUser)

                            if (userId == guild?.owner_id) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.Crown(),
                                    contentDescription = "Owner",
                                    modifier = Modifier.size(14.dp),
                                    tint = Color(0xFFF9A825)
                                )
                            }
                        }

                        val activities = presence?.activities ?: emptyList()
                        val customStatus = activities.find { it.type == 4 }
                        val otherActivity = activities.find { it.type != 4 }

                        if (customStatus != null) {
                            val emoji = customStatus.emoji
                            val emojiName = emoji?.name
                            val emojiId = emoji?.id
                            val stateText = customStatus.state
                            Row(
                                modifier = Modifier.alpha(0.75f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (emojiId != null) {
                                    AsyncImage(
                                        model = me.lampu.lampcord.shared.model.customEmojiCdnUrl(emojiId, emoji?.animated == true, 32),
                                        contentDescription = emojiName,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else if (!emojiName.isNullOrBlank()) {
                                    androidx.compose.material3.Text(
                                        text = emojiName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                if (!stateText.isNullOrBlank()) {
                                    androidx.compose.material3.Text(
                                        text = stateText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                } else if (emojiId == null && emojiName.isNullOrBlank()) {
                                    androidx.compose.material3.Text(
                                        text = customStatus.name ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else if (otherActivity != null) {
                            UserActivity(otherActivity, compact = true, modifier = Modifier.alpha(0.75f))
                        }
                    }
                }
            }
        }
    }
}
