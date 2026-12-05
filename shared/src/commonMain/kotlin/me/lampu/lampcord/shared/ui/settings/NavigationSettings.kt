package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.components.settings.*
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_slim_nav_bar
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_slim_nav_bar_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_floating_nav_bar
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_floating_nav_bar_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_folder_columns
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_folder_columns_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_horizontal_guild_bar
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_horizontal_guild_bar_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_top_bar
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_top_bar_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_nav_dm
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_nav_home
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_nav_you
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_navigation
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_tab_order
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_tabs_visibility
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_bars
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_folders
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_folder_close_others
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_folder_close_others_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_circle_server_icons
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_circle_server_icons_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_you_bar
import me.lampu.lampcord.shared.generated.resources.mentions
import me.lampu.lampcord.shared.generated.resources.search
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlinx.serialization.json.*
import kotlinx.serialization.encodeToString

@Composable
fun NavigationSettings(
    onBack: () -> Unit,
    settingsStore: SettingsStore = koinInject()
) {
    SettingsSubScreen(
        title = stringResource(Res.string.lampcord_settings_navigation),
        onNavigateBack = onBack,
        contentScrollable = true
    ) {
        NavigationSettingsContent(settingsStore)
    }
}

@Composable
private fun NavigationSettingsContent(
    settingsStore: SettingsStore
) {
    val isMobile = remember { getPlatformName() == "android" || getPlatformName() == "ios" }
    if (!isMobile) return

    val json = Json { ignoreUnknownKeys = true }
    
    var items by remember(settingsStore.navTabsOrderJson) {
        val default = listOf("home", "dm", "search", "mentions", "you")
        val order = runCatching {
            json.decodeFromString<List<String>>(settingsStore.navTabsOrderJson)
        }.getOrDefault(default)
        val normalized = order
            .map { if (it == "settings") "you" else it }
            .filter { it != "friends" }
            .let { list -> default.filter { it in list } + default.filter { it !in list } }
        mutableStateOf(normalized)
    }

    fun updateOrder(newList: List<String>) {
        items = newList
        settingsStore.navTabsOrderJson = json.encodeToString(newList)
    }

    val labelHome = stringResource(Res.string.lampcord_settings_nav_home)
    val labelDm = stringResource(Res.string.lampcord_settings_nav_dm)
    val labelSearch = stringResource(Res.string.search)
    val labelMentions = stringResource(Res.string.mentions)
    val labelYou = stringResource(Res.string.lampcord_settings_nav_you)

    Column(modifier = Modifier.fillMaxSize()) {
        Material3SettingsGroup(
            title = stringResource(Res.string.lampcord_settings_tabs_visibility),
            items = listOf(
                switchSettingsItem(
                    title = labelHome,
                    checked = settingsStore.showNavHome,
                    onCheckedChange = { settingsStore.showNavHome = it }
                ),
                switchSettingsItem(
                    title = labelDm,
                    checked = settingsStore.showNavDm,
                    onCheckedChange = { settingsStore.showNavDm = it }
                ),
                switchSettingsItem(
                    title = labelSearch,
                    checked = settingsStore.showNavSearch,
                    onCheckedChange = { settingsStore.showNavSearch = it }
                ),
                switchSettingsItem(
                    title = labelMentions,
                    checked = settingsStore.showNavMentions,
                    onCheckedChange = { settingsStore.showNavMentions = it }
                ),
                switchSettingsItem(
                    title = labelYou,
                    checked = settingsStore.showNavSettings,
                    onCheckedChange = { settingsStore.showNavSettings = it }
                )
            )
        )

        Spacer(Modifier.height(16.dp))

        Material3SettingsGroup(
            title = stringResource(Res.string.lampcord_settings_bars),
            items = listOf(
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_slim_nav_bar),
                    description = stringResource(Res.string.lampcord_settings_slim_nav_bar_desc),
                    checked = settingsStore.slimNavBar,
                    onCheckedChange = { settingsStore.slimNavBar = it }
                ),
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_floating_nav_bar),
                    description = stringResource(Res.string.lampcord_settings_floating_nav_bar_desc),
                    checked = settingsStore.floatingNavBar,
                    onCheckedChange = { settingsStore.floatingNavBar = it }
                ),
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_horizontal_guild_bar),
                    description = stringResource(Res.string.lampcord_settings_horizontal_guild_bar_desc),
                    checked = settingsStore.horizontalGuildBar,
                    onCheckedChange = { settingsStore.horizontalGuildBar = it }
                ),
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_circle_server_icons),
                    description = stringResource(Res.string.lampcord_settings_circle_server_icons_desc),
                    checked = settingsStore.guildIconShape == "circle",
                    onCheckedChange = { settingsStore.guildIconShape = if (it) "circle" else "rounded" }
                ),
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_top_bar),
                    description = stringResource(Res.string.lampcord_settings_top_bar_desc),
                    checked = settingsStore.mobileTopBar,
                    onCheckedChange = { settingsStore.mobileTopBar = it }
                )
            )
        )

        Spacer(Modifier.height(16.dp))

        Material3SettingsGroup(
            title = stringResource(Res.string.lampcord_settings_folders),
            items = listOf(
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_guild_folder_columns),
                    description = stringResource(Res.string.lampcord_settings_guild_folder_columns_desc),
                    checked = settingsStore.guildFolderColumns,
                    onCheckedChange = { settingsStore.guildFolderColumns = it }
                ),
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_guild_folder_close_others),
                    description = stringResource(Res.string.lampcord_settings_guild_folder_close_others_desc),
                    checked = settingsStore.guildFolderCloseOthers,
                    onCheckedChange = { settingsStore.guildFolderCloseOthers = it }
                )
            )
        )

        Spacer(Modifier.height(16.dp))

        Material3SettingsGroup(
            title = stringResource(Res.string.lampcord_settings_you_bar),
            items = listOf(
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_you_bar),
                    checked = settingsStore.useYouBar,
                    onCheckedChange = { settingsStore.useYouBar = it }
                )
            )
        )

        Spacer(Modifier.height(16.dp))

        Text(
            text = stringResource(Res.string.lampcord_settings_tab_order),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {            items.forEachIndexed { index, item ->
                val label = when (item) {
                    "home" -> labelHome
                    "dm" -> labelDm
                    "search" -> labelSearch
                    "mentions" -> labelMentions
                    "you", "settings" -> labelYou
                    else -> item
                }
                val icon = when (item) {
                    "home" -> Icons.Rounded.Home()
                    "dm" -> Icons.Rounded.ChatBubble()
                    "search" -> Icons.Filled.Search()
                    "mentions" -> Icons.Rounded.AlternateEmail()
                    "you", "settings" -> Icons.Rounded.AccountCircle()
                    else -> Icons.Filled.QuestionMark()
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(16.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        
                        Row {
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val newList = items.toMutableList()
                                        val temp = newList[index]
                                        newList[index] = newList[index - 1]
                                        newList[index - 1] = temp
                                        updateOrder(newList)
                                    }
                                },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Rounded.ArrowUpward(), null)
                            }
                            IconButton(
                                onClick = {
                                    if (index < items.size - 1) {
                                        val newList = items.toMutableList()
                                        val temp = newList[index]
                                        newList[index] = newList[index + 1]
                                        newList[index + 1] = temp
                                        updateOrder(newList)
                                    }
                                },
                                enabled = index < items.size - 1
                            ) {
                                Icon(Icons.Rounded.ArrowDownward(), null)
                            }
                        }
                    }
                }
            }
        }
        
        Spacer(Modifier.height(16.dp))
    }
}
