@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package me.lampu.lampcord.shared.ui.components.guilds

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import me.lampu.lampcord.shared.gateway.GatewayManager
import me.lampu.lampcord.shared.model.GuildFolder
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.icons.Icon
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject

private val FolderColumnWidth = 72.dp
private val FolderColumnIconSize = 48.dp
private val FolderColumnCornerRadius = 16.dp

/**
 * BetterFolders-style folder expansion: an open server folder gets its own
 * column beside the server rail instead of expanding inside it. The header
 * button collapses the folder again.
 */
@Composable
fun GuildFolderColumn(
    folder: GuildFolder,
    navigationStore: NavigationStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    gatewayManager: GatewayManager = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    modifier: Modifier = Modifier
) {
    val guilds by guildStore.guilds.collectAsState()
    val haptic = LocalHapticFeedback.current

    val folderKey = remember(folder) {
        folder.id?.jsonPrimitive?.contentOrNull
            ?: folder.guild_ids.mapNotNull { it.jsonPrimitive.contentOrNull }.joinToString("|")
    }
    val folderColor = folder.color?.let { Color(it.toLong() or 0xFF000000L) }
        ?: MaterialTheme.colorScheme.primary

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxHeight()
            .width(FolderColumnWidth)
    ) {
        Box(Modifier.fillMaxSize().statusBarsPadding()) {
            LazyColumn(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = guildRailBottomSpace(settingsStore.useYouBar)
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "folder-column-header:$folderKey") {
                    Box(
                        modifier = Modifier
                            .size(FolderColumnIconSize)
                            .clip(
                                if (Settings.shared.guildIconShape == "circle") androidx.compose.foundation.shape.CircleShape
                                else RoundedCornerShape(FolderColumnCornerRadius)
                            )
                            .background(folderColor.copy(alpha = 0.2f))
                            .clickable {
                                Settings.shared.setGuildFolderOpen(folderKey, false)
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen(),
                            contentDescription = folder.name ?: "Folder",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                folder.guild_ids.forEach { el ->
                    val guildId = el.jsonPrimitive.contentOrNull ?: return@forEach
                    val guild = guilds.find { it.id == guildId }
                    if (guild != null) {
                        item(key = "folder-column-guild:${guild.id}") {
                            GuildIcon(
                                guild = guild,
                                isSelected = !navigationStore.isFavoritesSelected &&
                                    navigationStore.selectedGuild?.id == guild.id,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                    navigationStore.selectGuild(guild) { gatewayManager.sendSubscription(it) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
