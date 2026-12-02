package me.lampu.lampcord.shared.ui.components.settings

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.back
import me.lampu.lampcord.shared.ui.components.PlatformBackHandler
import org.jetbrains.compose.resources.stringResource

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.ui.components.ExpressiveSwitch
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.ui.kit.clickableCursor

/** Metrolist's connected-card shape: rounded outer corners, small inner ones. */
fun connectedGroupShape(first: Boolean, last: Boolean, outer: Dp, inner: Dp) =
    RoundedCornerShape(
        topStart = if (first) outer else inner,
        topEnd = if (first) outer else inner,
        bottomStart = if (last) outer else inner,
        bottomEnd = if (last) outer else inner
    )

/**
 * Metrolist-style settings row tint: surfaceContainerHigh normally,
 * surfaceContainerHighest while pressed, with a tonal-elevation fallback when
 * a scheme (e.g. pure black) collapses the container tokens onto the background.
 */
fun androidx.compose.material3.ColorScheme.settingsCardColor(pressed: Boolean = false): Color {
    val container = if (pressed) surfaceContainerHighest else surfaceContainerHigh
    return if (container == background) {
        this.surfaceColorAtElevation(if (pressed) 12.dp else 6.dp)
    } else {
        container
    }
}

@Composable
fun Material3SettingsGroup(
    title: String? = null,
    description: String? = null,
    items: List<Material3SettingsItem> = emptyList(),
    horizontalPadding: Dp = 16.dp,
    footer: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        title?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .padding(
                        bottom = if (description != null) 4.dp else 8.dp,
                        top = 4.dp,
                        start = horizontalPadding + 4.dp,
                        end = horizontalPadding + 4.dp,
                    )
                    .semantics { heading() },
            )
        }
        description?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    bottom = 8.dp,
                    start = horizontalPadding + 4.dp,
                    end = horizontalPadding + 4.dp,
                ),
            )
        }

        if (content != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .clip(connectedGroupShape(true, true, 20.dp, 5.dp))
                    .background(MaterialTheme.colorScheme.settingsCardColor())
            ) {
                content()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items.forEachIndexed { index, item ->
                    val shape = connectedGroupShape(index == 0, index == items.lastIndex, 20.dp, 5.dp)
                    Material3SettingsItemRow(
                        item = item,
                        isFirst = index == 0,
                        isLast = index == items.lastIndex,
                        horizontalPadding = 0.dp,
                        showDivider = false,
                        shape = shape,
                        containerColor = null
                    )
                }
            }
        }

        footer?.let {
            Box(
                modifier = Modifier.padding(
                    start = horizontalPadding + 4.dp,
                    end = horizontalPadding + 4.dp,
                    top = 8.dp,
                )
            ) {
                ProvideTextStyle(
                    MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        it()
                    }
                }
            }
        }
    }
}

@Composable
fun Material3SettingsItemRow(
    item: Material3SettingsItem,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    horizontalPadding: Dp = 16.dp,
    showDivider: Boolean = false,
    shape: androidx.compose.ui.graphics.Shape? = null,
    containerColor: androidx.compose.ui.graphics.Color? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = Settings.shared.reduceMotion

    val backgroundColor by animateColorAsState(
        targetValue = when {
            !item.enabled -> (item.containerColor ?: Color.Transparent).copy(
                alpha = if (item.containerColor == null) 0f else 0.38f
            )
            isPressed -> item.containerColor?.let { it.copy(alpha = (it.alpha * 1.1f).coerceAtMost(1f)) }
                ?: MaterialTheme.colorScheme.settingsCardColor(pressed = true)
            else -> item.containerColor ?: containerColor ?: MaterialTheme.colorScheme.settingsCardColor()
        },
        label = "settingsRowBackground",
        animationSpec = if (reduceMotion) snap() else spring(),
    )

    val hasLeading = item.leadingContent != null || item.icon != null
    val rowMinHeight = if (item.description != null) 64.dp else 56.dp
    val dividerStart = if (hasLeading) 56.dp else 16.dp

    Column(
        modifier = item.modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .then(if (shape != null) Modifier.clip(shape) else Modifier)
            .background(backgroundColor)
            .animateContentSize(animationSpec = if (reduceMotion) snap() else spring()),
    ) {
        val rowModifier = Modifier
            .fillMaxWidth()
            .heightIn(min = rowMinHeight)
            .then(
                when {
                    item.role == Role.Switch && item.semanticState != null && item.onClick != null ->
                        Modifier.toggleable(
                            value = item.semanticState,
                            enabled = item.enabled,
                            role = Role.Switch,
                            interactionSource = interactionSource,
                            indication = null,
                            onValueChange = { item.onClick.invoke() }
                        )
                    item.role == Role.RadioButton && item.semanticState != null && item.onClick != null ->
                        Modifier.selectable(
                            selected = item.semanticState,
                            enabled = item.enabled,
                            role = Role.RadioButton,
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { item.onClick.invoke() }
                        )
                    else -> Modifier.clickableCursor(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = item.enabled && item.onClick != null,
                        onClick = { item.onClick?.invoke() },
                    )
                }
            )
            .then(if (item.onClick != null && item.role == null) Modifier.semantics { role = Role.Button } else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp)

        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.leadingContent != null) {
                Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    item.leadingContent.invoke()
                }
                Spacer(modifier = Modifier.width(16.dp))
            } else if (item.icon != null) {
                Box(
                    modifier = Modifier.size(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        item.icon(),
                        contentDescription = null,
                        tint = item.iconTint ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                ProvideTextStyle(
                    MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        color = if (!item.enabled) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    ),
                ) {
                    item.title()
                }

                item.description?.let { desc ->
                    Spacer(modifier = Modifier.height(2.dp))
                    val color = if (!item.enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.material3.LocalContentColor provides color,
                        androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.bodyMedium.copy(color = Color.Unspecified)
                    ) {
                        desc()
                    }
                }
            }

            if (item.trailingContent != null) {
                Spacer(modifier = Modifier.width(12.dp))
                item.trailingContent.invoke()
            } else if (item.expandableContent != null) {
                val rotation by animateFloatAsState(
                    targetValue = if (item.expanded) 90f else 0f,
                    animationSpec = if (reduceMotion) snap() else tween(200)
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight(),
                    contentDescription = if (item.expanded) "Collapse" else "Expand",
                    modifier = Modifier.graphicsLayer { rotationZ = rotation },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (item.enabled) 1f else 0.38f),
                )
            } else if (item.onClick != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight(),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (item.enabled) 0.7f else 0.38f),
                )
            }
        }

        AnimatedVisibility(
            visible = item.expanded && item.enabled,
            enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
            exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut()
        ) {
            Column {
                item.expandableContent?.invoke()
            }
        }

        if (showDivider) {
            androidx.compose.material3.HorizontalDivider(
                modifier = Modifier.padding(start = dividerStart),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSubScreen(
    title: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    contentScrollable: Boolean = true,
    content: @Composable () -> Unit,
) {
    val platform = remember { me.lampu.lampcord.shared.utils.getPlatformName() }
    val isMobile = platform == "android" || platform == "ios"

    PlatformBackHandler(onBack = onNavigateBack)

    if (!isMobile) {
        Column(modifier = modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack(), contentDescription = stringResource(Res.string.back))
                }
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                content()
            }
        }
        return
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack(), contentDescription = stringResource(Res.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                windowInsets = TopAppBarDefaults.windowInsets,
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .then(
                    if (contentScrollable) {
                        Modifier
                            .verticalScroll(scrollState)
                    } else Modifier
                )

                .navigationBarsPadding()
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            content()
        }
    }
}

data class Material3SettingsItem(
    val icon: (@Composable () -> ImageVector)? = null,
    val leadingContent: (@Composable () -> Unit)? = null,
    val title: @Composable () -> Unit,
    val description: (@Composable () -> Unit)? = null,
    val trailingContent: (@Composable () -> Unit)? = null,
    val enabled: Boolean = true,
    val iconContainerColor: Color? = null,
    val iconTint: Color? = null,
    val containerColor: Color? = null,
    val modifier: Modifier = Modifier,
    val onClick: (() -> Unit)? = null,
    val expanded: Boolean = false,
    val expandableContent: (@Composable () -> Unit)? = null,
    val role: Role? = null,
    val semanticState: Boolean? = null,
)

/**
 * Metrolist-style choice row: the current value and a chevron sit at the end of
 * the same row; tapping opens a selection menu.
 */
@Composable
fun <T> choiceSettingsItem(
    title: String,
    description: String? = null,
    selected: T,
    options: List<T>,
    label: (T) -> String,
    icon: (@Composable (T, Boolean) -> ImageVector)? = null,
    onSelected: (T) -> Unit,
): Material3SettingsItem {
    var expanded by remember { mutableStateOf(false) }
    return Material3SettingsItem(
        title = { Text(title) },
        description = description?.let { { Text(it) } },
        onClick = { expanded = true },
        trailingContent = {
            Box {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        label(selected),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.widthIn(max = 128.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowDown() else Icons.Filled.KeyboardArrowDown(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(label(option)) },
                            leadingIcon = icon?.let { provider ->
                                { Icon(provider(option, option == selected), null, modifier = Modifier.size(20.dp)) }
                            },
                            trailingIcon = if (option == selected) {
                                { Icon(Icons.Filled.Check(), null, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = {
                                onSelected(option)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    )
}

@Composable
fun switchSettingsItem(
    title: String,
    description: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
): Material3SettingsItem {
    return Material3SettingsItem(
        title = { Text(title) },
        description = description?.let { { Text(it) } },
        enabled = enabled,
        trailingContent = {
            ExpressiveSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
        },
        onClick = if (enabled) ({ onCheckedChange(!checked) }) else null,
        role = Role.Switch,
        semanticState = checked,
    )
}

fun expandableSettingsItem(
    title: String,
    description: String? = null,
    expanded: Boolean,
    enabled: Boolean = true,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
): Material3SettingsItem {
    return Material3SettingsItem(
        title = { Text(title) },
        description = description?.let { { Text(it) } },
        expanded = expanded,
        expandableContent = content,
        enabled = enabled,
        onClick = onToggle
    )
}

@Composable
fun navigationSettingsItem(
    title: String,
    description: String? = null,
    icon: (@Composable () -> ImageVector)? = null,
    value: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
): Material3SettingsItem {
    val contentColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (destructive) MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
    else MaterialTheme.colorScheme.onSurfaceVariant
    return Material3SettingsItem(
        icon = icon,
        iconTint = if (destructive) MaterialTheme.colorScheme.error else null,
        enabled = enabled,
        title = {
            Text(
                title,
                color = if (enabled) contentColor else contentColor.copy(alpha = 0.38f)
            )
        },
        description = description?.let {
            {
                Text(
                    it,
                    color = if (enabled) secondaryColor else secondaryColor.copy(alpha = 0.38f)
                )
            }
        },
        trailingContent = if (value != null) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Rounded.ChevronRight(),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.7f else 0.38f)
                    )
                }
            }
        } else null,
        onClick = onClick,
    )
}

@Composable
fun SettingsNoteCard(
    text: String,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> ImageVector)? = { Icons.Rounded.Info() },
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            icon?.let {
                Icon(
                    it(),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
            )
        }
    }
}

@Composable
fun SettingsBulletPoints(
    points: List<String>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        points.forEach { point ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp)
                        .size(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant)
                )
                Text(
                    text = point,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun <T> radioSettingsItem(
    title: String,
    value: T,
    selectedValue: T,
    description: String? = null,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
): Material3SettingsItem {
    val selected = value == selectedValue
    return Material3SettingsItem(
        title = { Text(title) },
        description = description?.let { { Text(it) } },
        enabled = enabled,
        trailingContent = {
            RadioButton(
                selected = selected,
                onClick = null,
                enabled = enabled,
            )
        },
        onClick = if (enabled) ({ onSelect(value) }) else null,
        role = Role.RadioButton,
        semanticState = selected,
    )
}

@Composable
fun settingsSliderItem(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    valueLabel: String = value.toString(),
    description: String? = null,
    enabled: Boolean = true,
    steps: Int = 0,
): Material3SettingsItem {
    return Material3SettingsItem(
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title)
                Text(
                    valueLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        description = {
            Column {
                description?.let {
                    Text(it)
                    Spacer(Modifier.height(4.dp))
                }
                androidx.compose.material3.Slider(
                    value = value,
                    onValueChange = onValueChange,
                    valueRange = valueRange,
                    steps = steps,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        enabled = enabled,
    )
}

@Composable
fun settingsValueItem(
    title: String,
    value: String,
    description: String? = null,
    icon: (@Composable () -> ImageVector)? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
): Material3SettingsItem {
    return Material3SettingsItem(
        icon = icon,
        title = { Text(title) },
        description = description?.let { { Text(it) } },
        enabled = enabled,
        trailingContent = {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
            )
        },
        onClick = onClick,
    )
}

@Composable
fun rememberSettingsIconTones(): Map<String, Pair<Color, Color>> {
    val palette = MaterialTheme.colorScheme
    return remember(palette) {
        mapOf(
            "neutral" to Pair(palette.primary, palette.primary.copy(alpha = 0.1f)),
            "orange" to Pair(Color(0xFFFF9800), Color(0xFFFF9800).copy(alpha = 0.1f)),
            "rose" to Pair(Color(0xFFE91E63), Color(0xFFE91E63).copy(alpha = 0.1f)),
            "cyan" to Pair(Color(0xFF00BCD4), Color(0xFF00BCD4).copy(alpha = 0.1f)),
            "gold" to Pair(Color(0xFFFFC107), Color(0xFFFFC107).copy(alpha = 0.1f)),
            "blue" to Pair(Color(0xFF2196F3), Color(0xFF2196F3).copy(alpha = 0.1f)),
            "green" to Pair(Color(0xFF4CAF50), Color(0xFF4CAF50).copy(alpha = 0.1f)),
            "purple" to Pair(Color(0xFF9C27B0), Color(0xFF9C27B0).copy(alpha = 0.1f)),
        )
    }
}
