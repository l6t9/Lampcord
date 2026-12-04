package me.lampu.lampcord.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.lampu.lampcord.shared.gateway.GatewayManager
import me.lampu.lampcord.shared.state.EntityStore
import me.lampu.lampcord.shared.state.FinderResult
import me.lampu.lampcord.shared.state.FinderStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.ProfileStore
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject

@Composable
fun FloatingGlobalSearchOverlay(
    onDismiss: () -> Unit,
    finderStore: FinderStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    gatewayManager: GatewayManager = koinInject(),
    entityStore: EntityStore = koinInject(),
    profileStore: ProfileStore = koinInject(),
) {
    val results by finderStore.results.collectAsState()
    val query by finderStore.searchQueryFlow.collectAsState()
    val focusRequester = remember { FocusRequester() }
    var visible by remember { mutableStateOf(false) }
    var hasShown by remember { mutableStateOf(false) }
    var selectedIndex by remember { mutableIntStateOf(-1) }
    val scrimAlpha by animateFloatAsState(
        targetValue = if (visible) 0.55f else 0f,
        animationSpec = tween(180),
        label = "floatingSearchScrim"
    )

    fun dismiss() {
        visible = false
    }

    fun open(result: FinderResult) {
        when (result) {
            is FinderResult.Guild -> navigationStore.selectGuild(result.guild) { gatewayManager.sendSubscription(it) }
            is FinderResult.Channel -> navigationStore.selectChannel(result.channel, explicitlySelected = true)
            is FinderResult.DirectMessage -> navigationStore.selectChannel(result.channel, explicitlySelected = true)
            is FinderResult.UserResult -> result.dmChannelId?.let { channelId ->
                entityStore.channels.value[channelId]?.let { navigationStore.selectChannel(it, explicitlySelected = true) }
            } ?: profileStore.showProfile(result.user.id, navigationStore.selectedGuild?.id)
        }
        dismiss()
    }

    LaunchedEffect(Unit) {
        visible = true
        hasShown = true
        focusRequester.requestFocus()
    }
    LaunchedEffect(visible) {
        if (hasShown && !visible) {
            delay(140)
            onDismiss()
        }
    }
    LaunchedEffect(query, results.size) {
        selectedIndex = -1
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = ::dismiss
                )
        )

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(160)) + scaleIn(
                initialScale = 0.92f,
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 520f)
            ),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.96f, animationSpec = tween(120))
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .focusGroup()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Escape -> {
                                dismiss()
                                true
                            }
                            Key.DirectionDown -> {
                                if (results.isNotEmpty()) {
                                    selectedIndex = (selectedIndex + 1).coerceAtMost(results.lastIndex)
                                }
                                true
                            }
                            Key.DirectionUp -> {
                                if (results.isNotEmpty()) {
                                    selectedIndex = (selectedIndex - 1).coerceAtLeast(-1)
                                }
                                true
                            }
                            Key.Enter -> {
                                val result = results.getOrNull(selectedIndex) ?: results.firstOrNull()
                                if (result != null) {
                                    open(result)
                                    true
                                } else false
                            }
                            else -> false
                        }
                    },
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 32.dp
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    TextField(
                        value = query,
                        onValueChange = { finderStore.searchQuery = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                        placeholder = { Text("Search servers, channels, DMs, and people") },
                        leadingIcon = { Icon(Icons.Filled.Search(), contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { finderStore.searchQuery = "" }) {
                                    Icon(Icons.Filled.Close(), contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        )
                    )

                    if (results.isEmpty()) {
                        Text(
                            text = if (query.isBlank()) "Start typing to search everywhere" else "No results found",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            itemsIndexed(results) { index, result ->
                                FinderResultRow(
                                    result = result,
                                    onClick = { open(result) },
                                    selected = index == selectedIndex
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
