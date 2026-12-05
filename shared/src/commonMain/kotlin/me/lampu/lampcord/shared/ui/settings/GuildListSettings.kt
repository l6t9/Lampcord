package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_circle_server_icons_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_folders
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_folder_close_others
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_folder_close_others_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_folder_columns
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_folder_columns_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_icon_shape
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_icon_shape_circle
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_icon_shape_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_icon_shape_rounded
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_list
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_horizontal_guild_bar
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_horizontal_guild_bar_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_show_channels_and_roles
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_show_channels_and_roles_desc
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.components.settings.*
import me.lampu.lampcord.shared.utils.getPlatformName
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
fun GuildListSettings(
    onBack: () -> Unit,
    settingsStore: SettingsStore = koinInject()
) {
    SettingsSubScreen(
        title = stringResource(Res.string.lampcord_settings_guild_list),
        onNavigateBack = onBack,
        contentScrollable = true
    ) {
        GuildListSettingsContent(settingsStore)
    }
}

@Composable
private fun GuildListSettingsContent(
    settingsStore: SettingsStore
) {
    val isMobile = remember { getPlatformName() == "android" || getPlatformName() == "ios" }
    if (!isMobile) return

    val circleLabel = stringResource(Res.string.lampcord_settings_guild_icon_shape_circle)
    val roundedLabel = stringResource(Res.string.lampcord_settings_guild_icon_shape_rounded)

    Column(modifier = Modifier.fillMaxSize()) {
        Material3SettingsGroup(
            title = stringResource(Res.string.lampcord_settings_guild_list),
            items = listOf(
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_horizontal_guild_bar),
                    description = stringResource(Res.string.lampcord_settings_horizontal_guild_bar_desc),
                    checked = settingsStore.horizontalGuildBar,
                    onCheckedChange = { settingsStore.horizontalGuildBar = it }
                ),
                choiceSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_guild_icon_shape),
                    description = stringResource(Res.string.lampcord_settings_guild_icon_shape_desc),
                    selected = settingsStore.guildIconShape,
                    options = listOf("circle", "rounded"),
                    label = { if (it == "circle") circleLabel else roundedLabel },
                    onSelected = { settingsStore.guildIconShape = it }
                ),
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_show_channels_and_roles),
                    description = stringResource(Res.string.lampcord_settings_show_channels_and_roles_desc),
                    checked = settingsStore.showChannelsAndRolesLink,
                    onCheckedChange = { settingsStore.showChannelsAndRolesLink = it }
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
    }
}
