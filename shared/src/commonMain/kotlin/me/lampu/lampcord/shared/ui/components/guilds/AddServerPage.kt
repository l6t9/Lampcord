package me.lampu.lampcord.shared.ui.components.guilds

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.GuildApi
import me.lampu.lampcord.shared.api.JoinGuildResult
import me.lampu.lampcord.shared.model.Guild
import me.lampu.lampcord.shared.ui.components.ContainedLoadingIndicator
import me.lampu.lampcord.shared.ui.components.settings.SettingsSubScreen
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject

@Composable
fun AddServerPage(
    onBack: () -> Unit,
    onJoined: (Guild) -> Unit,
    guildApi: GuildApi = koinInject(),
) {
    var showJoin by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }

    when {
        showJoin -> JoinServerPage(
            onBack = { showJoin = false },
            onJoined = onJoined,
            guildApi = guildApi,
        )
        showCreate -> CreateServerStubPage(onBack = { showCreate = false })
        else -> SettingsSubScreen(title = "Add a server", onNavigateBack = onBack) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Create a server or join one with an invite.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    onClick = { showCreate = true },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    ListItem(
                        headlineContent = { Text("Create My Own") },
                        supportingContent = { Text("Set up a new server (coming soon)") },
                        leadingContent = { Icon(Icons.Rounded.Add(), null) }
                    )
                }
                Surface(
                    onClick = { showJoin = true },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    ListItem(
                        headlineContent = { Text("Join a Server") },
                        supportingContent = { Text("Enter an invite link or code") },
                        leadingContent = { Icon(Icons.Rounded.Link(), null) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateServerStubPage(onBack: () -> Unit) {
    SettingsSubScreen(title = "Create a server", onNavigateBack = onBack) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Server creation isn’t implemented yet.", style = MaterialTheme.typography.bodyLarge)
            Text(
                "This will follow the Discord server creation flow.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun JoinServerPage(
    onBack: () -> Unit,
    onJoined: (Guild) -> Unit,
    guildApi: GuildApi,
) {
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var invalidLink by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<JoinGuildResult.Failed?>(null) }
    val scope = rememberCoroutineScope()
    val errorText = when {
        invalidLink -> "That invite link is not valid."
        else -> failure?.let { joinFailureText(it) }
    }

    suspend fun join() {
        val code = extractInviteCode(input)
        if (code == null) {
            invalidLink = true
            return
        }
        busy = true
        invalidLink = false
        failure = null
        val result = guildApi.joinGuild(code)
        busy = false
        when (result) {
            is JoinGuildResult.Joined -> onJoined(result.guild)
            is JoinGuildResult.Failed -> failure = result
        }
    }

    SettingsSubScreen(title = "Join a server", onNavigateBack = onBack) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Enter an invite below to join an existing server.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; invalidLink = false; failure = null },
                label = { Text("Invite link") },
                placeholder = { Text("discord.gg/example", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                enabled = !busy,
                isError = errorText != null,
                supportingText = { errorText?.let { Text(it) } },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                enabled = !busy && input.isNotBlank(),
                onClick = { scope.launch { join() } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shapes = ButtonDefaults.shapes()
            ) {
                if (busy) {
                    ContainedLoadingIndicator(Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text("Join Server")
            }
        }
    }
}
