package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.UserApi
import me.lampu.lampcord.shared.model.ConnectedAccount
import me.lampu.lampcord.shared.model.OAuth2Authorization
import me.lampu.lampcord.shared.ui.components.settings.*
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject

@Composable
fun ConnectionsSettings(onBack: () -> Unit) {
    SettingsSubScreen(
        title = "Connections",
        onNavigateBack = onBack
    ) {
        ConnectionsSettingsContent()
    }
}

@Composable
fun ConnectionsSettingsContent(userApi: UserApi = koinInject()) {
    var connections by remember { mutableStateOf<List<ConnectedAccount>>(emptyList()) }
    var apps by remember { mutableStateOf<List<OAuth2Authorization>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var deauthorizing by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        loading = true
        connections = runCatching { userApi.getConnections() }.getOrDefault(emptyList())
        apps = runCatching { userApi.getAuthorizedApps() }.getOrDefault(emptyList())
        loading = false
    }

    LaunchedEffect(Unit) { reload() }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Material3SettingsGroup(
            title = "Connected accounts",
            items = buildList {
                when {
                    loading -> add(Material3SettingsItem(title = { Text("Loading…") }))
                    connections.isEmpty() -> add(Material3SettingsItem(
                        title = { Text("No connections") },
                        description = { Text("Connect accounts from Discord to show them on your profile.") }
                    ))
                    else -> addAll(connections.map { c ->
                        Material3SettingsItem(
                            icon = { Icons.Filled.Public() },
                            title = { Text(c.name) },
                            description = { Text(c.type + if (c.verified) " • Verified" else "") },
                        )
                    })
                }
            }
        )

        Material3SettingsGroup(
            title = "Authorized apps",
            items = buildList {
                when {
                    loading -> add(Material3SettingsItem(title = { Text("Loading…") }))
                    apps.isEmpty() -> add(Material3SettingsItem(
                        title = { Text("No authorized apps") },
                        description = { Text("Apps you authorize, including user-installed bots, appear here.") }
                    ))
                    else -> addAll(apps.map { auth ->
                        val app = auth.application
                        Material3SettingsItem(
                            icon = { Icons.Rounded.Settings() },
                            title = { Text(app?.name ?: "Unknown app") },
                            description = {
                                val scopes = auth.scopes.takeIf { it.isNotEmpty() }?.joinToString(", ")
                                Text(scopes ?: app?.description ?: "Authorized application")
                            },
                            trailingContent = {
                                TextButton(
                                    enabled = deauthorizing != auth.id,
                                    onClick = {
                                        scope.launch {
                                            deauthorizing = auth.id
                                            val ok = userApi.deauthorizeApp(auth.id)
                                            if (ok) apps = apps.filterNot { it.id == auth.id }
                                            deauthorizing = null
                                        }
                                    }
                                ) { Text(if (deauthorizing == auth.id) "…" else "Deauthorize") }
                            }
                        )
                    })
                }
            }
        )

        Material3SettingsGroup(
            items = listOf(
                Material3SettingsItem(
                    icon = { Icons.Rounded.Refresh() },
                    title = { Text("Refresh") },
                    description = { Text("Reload connections and authorized apps.") },
                    onClick = { scope.launch { reload() } }
                )
            )
        )
    }
}
