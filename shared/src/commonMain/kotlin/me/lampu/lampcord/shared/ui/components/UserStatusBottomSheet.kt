package me.lampu.lampcord.shared.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.api.CdnUrls
import me.lampu.lampcord.shared.api.UserApi
import me.lampu.lampcord.shared.model.User
import me.lampu.lampcord.shared.model.UserSettings
import me.lampu.lampcord.shared.state.*
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.kit.clickableCursor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserStatusBottomSheet(
    onDismiss: () -> Unit,
    onSwitchAccount: (AccountSummary, NotificationStore.BackgroundAccountUnread?) -> Unit,
    onOpenProfile: (() -> Unit)? = null,
    onSetCustomStatus: () -> Unit,
    onAddAccount: () -> Unit,
    userApi: UserApi = koinInject(),
    userStore: UserStore = koinInject(),
    tokenStore: TokenStore = koinInject(),
    presenceStore: PresenceStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    notificationStore: NotificationStore = koinInject()
) {
    val currentUser by userStore.currentUser.collectAsState()
    val accounts = tokenStore.getAccounts()
    val backgroundUnreads by notificationStore.backgroundUnreads.collectAsState()
    val hasMultipleAccounts = accounts.size > 1

    DiscordBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
                .animateContentSize()
        ) {
            if (hasMultipleAccounts) {
                // Multi-account mode: list every account vertically right away for one-tap switching.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    accounts.forEachIndexed { index, account ->
                        val isSelected = account.userId == currentUser?.id
                        val unread = if (isSelected) null else backgroundUnreads[account.userId]
                        val isFirst = index == 0
                        val isLast = index == accounts.lastIndex
                        val shape = RoundedCornerShape(
                            topStart = if (isFirst) 24.dp else 8.dp,
                            topEnd = if (isFirst) 24.dp else 8.dp,
                            bottomStart = if (isLast) 24.dp else 8.dp,
                            bottomEnd = if (isLast) 24.dp else 8.dp
                        )
                        AccountSwitcherItem(
                            account = account,
                            isSelected = isSelected,
                            unread = unread,
                            shape = shape,
                            status = if (isSelected) {
                                presenceStore.getUserStatus(
                                    account.userId,
                                    account.userId,
                                    settingsStore.userSettings?.status
                                )
                            } else null,
                            subtitleOverride = if (isSelected) {
                                settingsStore.userSettings?.custom_status?.text?.takeIf { it.isNotBlank() }
                            } else null,
                            onClick = {
                                if (isSelected) {
                                    onDismiss()
                                    onOpenProfile?.invoke()
                                } else {
                                    onSwitchAccount(account, unread)
                                    onDismiss()
                                }
                            }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Compact status strip so online/idle/dnd/invisible stay 1 tap away.
                val currentStatus = currentUser?.let { u ->
                    presenceStore.getUserStatus(u.id, u.id, settingsStore.userSettings?.status)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "online" to "Online",
                        "idle" to "Idle",
                        "dnd" to "DND",
                        "invisible" to "Invisible"
                    ).forEach { (statusKey, label) ->
                        val active = currentStatus == statusKey
                        Surface(
                            onClick = {
                                settingsStore.updateUserSettings(UserSettings.Partial(status = statusKey))
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) else null
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                StatusIndicator(status = statusKey, size = 14.dp, borderWidth = 0.dp)
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                SheetActionGroup(
                    buildList {
                        if (onOpenProfile != null) {
                            add(
                                SheetAction(
                                    label = "Profile & Settings",
                                    icon = { Icon(Icons.Filled.Person(), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = {
                                        onDismiss()
                                        onOpenProfile()
                                    }
                                )
                            )
                        }
                        add(
                            SheetAction(
                                label = "Set Custom Status",
                                icon = { Icon(Icons.Rounded.Mood(), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                onClick = {
                                    onSetCustomStatus()
                                    onDismiss()
                                }
                            )
                        )
                        add(
                            SheetAction(
                                label = "Add Account",
                                icon = { Icon(Icons.Filled.Add(), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                onClick = {
                                    onAddAccount()
                                    onDismiss()
                                }
                            )
                        )
                    }
                )
            } else {
                currentUser?.let { user ->
                    val currentStatus = presenceStore.getUserStatus(user.id, user.id, settingsStore.userSettings?.status)
                    
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(28.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarWithDecoration(
                                avatarUrl = CdnUrls.getUserAvatarUrl(user.id, user.avatar, 128),
                                decorationData = user.avatar_decoration_data,
                                size = 40.dp,
                                status = currentStatus,
                                animated = true,
                                forceAnimate = true
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.global_name ?: user.username ?: "Unknown",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                val customStatus = settingsStore.userSettings?.custom_status
                                if (customStatus != null && !customStatus.text.isNullOrBlank()) {
                                    Text(
                                        text = customStatus.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        text = user.username ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                SheetActionGroup(
                    listOf(
                        SheetAction(
                            label = "Online",
                            icon = { StatusIndicator(status = "online", size = 24.dp, borderWidth = 0.dp) },
                            onClick = {
                                settingsStore.updateUserSettings(UserSettings.Partial(status = "online"))
                                onDismiss()
                            }
                        ),
                        SheetAction(
                            label = "Idle",
                            icon = { StatusIndicator(status = "idle", size = 24.dp, borderWidth = 0.dp) },
                            onClick = {
                                settingsStore.updateUserSettings(UserSettings.Partial(status = "idle"))
                                onDismiss()
                            }
                        ),
                        SheetAction(
                            label = "Do Not Disturb",
                            icon = { StatusIndicator(status = "dnd", size = 24.dp, borderWidth = 0.dp) },
                            onClick = {
                                settingsStore.updateUserSettings(UserSettings.Partial(status = "dnd"))
                                onDismiss()
                            }
                        ),
                        SheetAction(
                            label = "Invisible",
                            icon = { StatusIndicator(status = "invisible", size = 24.dp, borderWidth = 0.dp) },
                            onClick = {
                                settingsStore.updateUserSettings(UserSettings.Partial(status = "invisible"))
                                onDismiss()
                            }
                        )
                    )
                )

                Spacer(Modifier.height(12.dp))
                SheetActionGroup(
                    listOf(
                        SheetAction(
                            label = "Set Custom Status",
                            icon = { Icon(Icons.Rounded.Mood(), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = {
                                onSetCustomStatus()
                                onDismiss()
                            }
                        ),
                        SheetAction(
                            label = "Add Account",
                            icon = { Icon(Icons.Rounded.SwitchAccount(), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = {
                                onAddAccount()
                                onDismiss()
                            }
                        )
                    )
                )
            }
        }
    }
}

@Composable
fun AccountSwitcherItem(
    account: AccountSummary,
    isSelected: Boolean,
    unread: NotificationStore.BackgroundAccountUnread? = null,
    shape: RoundedCornerShape = RoundedCornerShape(28.dp),
    status: String? = null,
    subtitleOverride: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = when {
            isSelected -> MaterialTheme.colorScheme.surfaceContainerHighest
            unread != null -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = when {
            isSelected -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            unread != null -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            else -> null
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarWithDecoration(
                avatarUrl = CdnUrls.getUserAvatarUrl(account.user.id, account.user.avatar, 128),
                decorationData = account.user.avatar_decoration_data,
                size = 40.dp,
                status = status,
                animated = true,
                forceAnimate = true
            )
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        unread != null -> "${unread.latestAuthor}: ${unread.latestPreview}"
                        !subtitleOverride.isNullOrBlank() -> subtitleOverride
                        else -> account.user.username ?: ""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (unread != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (unread != null && unread.count > 0) {
                Badge(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                    modifier = Modifier.padding(end = if (isSelected) 8.dp else 0.dp)
                ) {
                    Text(if (unread.count > 99) "99+" else unread.count.toString())
                }
            }
            
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle(),
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

private data class SheetAction(
    val label: String,
    val icon: @Composable () -> Unit,
    val onClick: () -> Unit,
    val trailingContent: (@Composable () -> Unit)? = null
)

@Composable
private fun SheetActionGroup(items: List<SheetAction>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEachIndexed { index, item ->
            val isFirst = index == 0
            val isLast = index == items.lastIndex
            val shape = RoundedCornerShape(
                topStart = if (isFirst) 28.dp else 6.dp,
                topEnd = if (isFirst) 28.dp else 6.dp,
                bottomStart = if (isLast) 28.dp else 6.dp,
                bottomEnd = if (isLast) 28.dp else 6.dp
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .clickable(onClick = item.onClick),
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        item.icon()
                    }
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    item.trailingContent?.invoke()
                }
            }
        }
    }
}
