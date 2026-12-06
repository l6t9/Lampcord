package me.lampu.lampcord.shared.ui.components.guilds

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.OnboardingApi
import me.lampu.lampcord.shared.api.OnboardingConfig
import me.lampu.lampcord.shared.api.OnboardingPrompt
import me.lampu.lampcord.shared.api.OnboardingPromptOption
import me.lampu.lampcord.shared.ui.components.ContainedLoadingIndicator
import me.lampu.lampcord.shared.ui.icons.Icon
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.showToast
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    guildId: String,
    guildName: String,
    onDismiss: () -> Unit,
    onCompleted: () -> Unit = onDismiss,
    onboardingApi: OnboardingApi = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var loading by remember(guildId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var config by remember(guildId) { mutableStateOf<OnboardingConfig?>(null) }
    var selected by remember(guildId) { mutableStateOf(setOf<String>()) }
    var error by remember(guildId) { mutableStateOf<String?>(null) }

    LaunchedEffect(guildId) {
        loading = true
        error = null
        val loaded = onboardingApi.getOnboarding(guildId)
        config = loaded
        selected = loaded?.responses?.toSet() ?: emptySet()
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Channels & Roles", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack(), contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        when {
            loading -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            }
            error != null -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(error ?: "Failed to load onboarding", color = MaterialTheme.colorScheme.error)
                }
            }
            config == null || (config?.prompts?.isEmpty() == true && config?.defaultChannelIds?.isEmpty() == true) -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(
                        "This server doesn't have onboarding set up.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                val cfg = config!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Text(
                            guildName,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Pick the channels and roles you want.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    items(cfg.prompts, key = { it.id }) { prompt ->
                        PromptCard(
                            prompt = prompt,
                            selected = selected,
                            onToggle = { optionId, isSingle ->
                                selected = if (isSingle) {
                                    val promptOptionIds = prompt.options.map { it.id }.toSet()
                                    selected - promptOptionIds + optionId
                                } else {
                                    if (optionId in selected) selected - optionId else selected + optionId
                                }
                            }
                        )
                    }

                    item {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                if (saving) return@Button
                                scope.launch {
                                    saving = true
                                    val ok = runCatching {
                                        onboardingApi.saveResponses(cfg.guildId.ifBlank { guildId }, cfg, selected, initial = false)
                                    }.onFailure { e -> showToast(e.message ?: "Failed to save") }.getOrDefault(false)
                                    saving = false
                                    if (ok) {
                                        showToast("Saved")
                                        onCompleted()
                                    } else {
                                        showToast("Failed to save")
                                    }
                                }
                            },
                            enabled = !saving,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(if (saving) "Saving…" else "Save")
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PromptCard(
    prompt: OnboardingPrompt,
    selected: Set<String>,
    onToggle: (String, Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(prompt.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (prompt.required) {
                Text("Required", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            prompt.options.forEach { option ->
                val isSelected = option.id in selected
                Surface(
                    onClick = { onToggle(option.id, prompt.singleSelect) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (prompt.singleSelect) {
                            RadioButton(selected = isSelected, onClick = { onToggle(option.id, true) })
                        } else {
                            Checkbox(checked = isSelected, onCheckedChange = { onToggle(option.id, false) })
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                option.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                            val desc = option.description
                            if (!desc.isNullOrBlank()) {
                                Text(
                                    desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
