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
    onSwitchAccount: (SavedAccount) -> Unit,
    onSetCustomStatus: () -> Unit,
    onAddAccount: () -> Unit,
    userApi: UserApi = koinInject(),
    userStore: UserStore = koinInject(),
    tokenStore: TokenStore = koinInject(),
    presenceStore: PresenceStore = koinInject(),
    settingsStore: SettingsStore = koinInject()
) {
    val currentUser by userStore.currentUser.collectAsState()
    val accounts = tokenStore.getAccounts()
    
    var showAccountSwitcher by remember { mutableStateOf(false) }

    DiscordBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
                .animateContentSize()
        ) {
            if (!showAccountSwitcher) {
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
                            icon = { Icon(Icons.Rounded.EmojiEmotions(), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = {
                                onSetCustomStatus()
                                onDismiss()
                            }
                        ),
                        SheetAction(
                            label = "Switch Account",
                            icon = { Icon(Icons.Rounded.Groups(), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { showAccountSwitcher = true },
                            trailingContent = if (accounts.size > 1) {
                                {
                                    Text(
                                        text = "${accounts.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            } else null
                        )
                    )
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showAccountSwitcher = false }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack(), null)
                    }
                    Text(
                        text = "Switch Account",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    accounts.forEach { account ->
                        val isSelected = account.user.id == currentUser?.id
                        AccountSwitcherItem(
                            account = account,
                            isSelected = isSelected,
                            onClick = {
                                if (!isSelected) {
                                    onSwitchAccount(account)
                                    onDismiss()
                                }
                            }
                        )
                    }
                    
                    Spacer(Modifier.height(8.dp))
                    
                    Button(
                        onClick = {
                            onAddAccount()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Filled.Add(), null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Add Account")
                    }
                }
            }
        }
    }
}

@Composable
fun AccountSwitcherItem(
    account: SavedAccount,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarWithDecoration(
                avatarUrl = CdnUrls.getUserAvatarUrl(account.user.id, account.user.avatar, 128),
                decorationData = account.user.avatar_decoration_data,
                size = 40.dp,
                animated = true,
                forceAnimate = true
            )
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.user.global_name ?: account.user.username ?: "Unknown User",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = account.user.username ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
