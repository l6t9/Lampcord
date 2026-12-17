package me.lampu.lampcord.shared.ui.components

import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.MemberListStore

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.add
import me.lampu.lampcord.shared.generated.resources.send
import org.jetbrains.compose.resources.stringResource

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.model.ApplicationCommand
import me.lampu.lampcord.shared.model.ApplicationCommandOption
import me.lampu.lampcord.shared.model.AutocompleteItem
import me.lampu.lampcord.shared.model.AutocompleteType
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.model.InteractionOption
import me.lampu.lampcord.shared.model.Member
import me.lampu.lampcord.shared.model.PendingFile
import me.lampu.lampcord.shared.model.Role
import me.lampu.lampcord.shared.model.isUnicodeEmoji
import me.lampu.lampcord.shared.api.CdnUrls
import me.lampu.lampcord.shared.state.*
import me.lampu.lampcord.shared.state.OPTION_CHANNEL
import me.lampu.lampcord.shared.state.OPTION_MENTIONABLE
import me.lampu.lampcord.shared.state.OPTION_ROLE
import me.lampu.lampcord.shared.state.OPTION_USER
import me.lampu.lampcord.shared.state.SlashCommandEntry
import me.lampu.lampcord.shared.state.flattenCommandEntries
import me.lampu.lampcord.shared.ui.components.chat.MediaPicker
import me.lampu.lampcord.shared.ui.components.sheet.KeyboardSheetPolicy
import me.lampu.lampcord.shared.ui.components.sheet.LocalCustomKeyboardGeometry
import me.lampu.lampcord.shared.ui.components.sheet.LocalCustomKeyboardPortal
import me.lampu.lampcord.shared.ui.components.sheet.LocalCustomKeyboardSheetState
import me.lampu.lampcord.shared.ui.components.sheet.systemKeyboardHeightPx
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.EmojiIndex
import me.lampu.lampcord.shared.utils.FilePicker
import me.lampu.lampcord.shared.utils.getClipboardFiles
import me.lampu.lampcord.shared.utils.showToast
import me.lampu.lampcord.shared.utils.getPlatformName
import org.koin.compose.koinInject
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import me.lampu.lampcord.shared.utils.performIfEnabled

class DiscordInputOutputTransformation(
    val primaryColor: Color,
    val highlightRanges: List<IntRange> = emptyList()
) : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        val rawText = asCharSequence()
        val textLength = length
        val ranges = highlightRanges
            .filter { it.first >= 0 && it.last < textLength && it.first <= it.last }
            .sortedBy { it.first }

        val style = SpanStyle(
            color = primaryColor,
            fontWeight = FontWeight.Bold,
            background = primaryColor.copy(alpha = 0.12f),
            textDecoration = TextDecoration.None
        )

        val commandMode = rawText.firstOrNull() == '/'
        var rangeIndex = 0
        var i = 0
        while (i < textLength) {
            while (rangeIndex < ranges.size && ranges[rangeIndex].last < i) {
                rangeIndex++
            }
            val activeRange = ranges.getOrNull(rangeIndex)
            if (activeRange != null && i >= activeRange.first) {
                val end = activeRange.last + 1
                if (end > i && end <= textLength) {
                    addStyle(style, i, end)
                }
                i = end
                rangeIndex++
                continue
            }

            val char = rawText[i]
            if (char == '@' || char == '#' || char == ':') {
                if (i == 0 || rawText[i - 1].isWhitespace()) {
                    val isEmoji = char == ':'
                    var end = i + 1
                    if (isEmoji) {
                        var cursor = i + 1
                        while (cursor < textLength && !rawText[cursor].isWhitespace()) {
                            if (rawText[cursor] == ':') {
                                cursor++
                                end = cursor
                                break
                            }
                            cursor++
                        }
                        if (end == i + 1) {
                            end = cursor.coerceAtMost(textLength)
                        }
                    } else {
                        while (end < textLength && !rawText[end].isWhitespace()) {
                            end++
                        }
                    }
                    if (end > i && end <= textLength) {
                        addStyle(style, i, end)
                    }
                    i = end
                    continue
                }
            }

            // Command parameter token: "name:" (Discord-style param label)
            if (commandMode && (i == 0 || rawText[i - 1].isWhitespace()) && char != '/' && !char.isWhitespace()) {
                var end = i
                while (end < textLength && !rawText[end].isWhitespace()) end++
                val token = rawText.subSequence(i, end).toString()
                val colon = token.indexOf(':')
                if (colon > 0 && colon == token.lastIndex) {
                    val name = token.substring(0, colon)
                    val isParamName = name.all { it.isLetterOrDigit() || it == '_' || it == '-' }
                    if (isParamName) {
                        val paramStyle = SpanStyle(
                            color = primaryColor,
                            fontWeight = FontWeight.SemiBold,
                            background = primaryColor.copy(alpha = 0.18f)
                        )
                        addStyle(paramStyle, i, end)
                        i = end
                        continue
                    }
                }
            }
            i++
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DiscordInputOutputTransformation) return false
        return primaryColor == other.primaryColor && highlightRanges == other.highlightRanges
    }

    override fun hashCode(): Int {
        var result = primaryColor.hashCode()
        result = 31 * result + highlightRanges.hashCode()
        return result
    }
}

@Composable
fun ChatInputBar(
    channel: Channel,
    messageStore: MessageStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    autocompleteStore: AutocompleteStore = koinInject(),
    commandStore: CommandStore = koinInject(),
    userStore: UserStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    memberListStore: MemberListStore = koinInject(),
    relationshipStore: RelationshipStore = koinInject(),
    emojiStore: EmojiStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    profileStore: ProfileStore = koinInject(),
    themeStore: ThemeStore = koinInject(),
    modifier: Modifier = Modifier,
    onHeightChanged: (Int) -> Unit = {}
) {
    val textFieldState = remember(channel.id) {
        val draft = messageStore.draftMessages[channel.id] ?: ""
        TextFieldState(draft, TextRange(draft.length))
    }
    var lastHandledText by remember(channel.id) {
        mutableStateOf(messageStore.draftMessages[channel.id] ?: "")
    }
    var lastHandledSelection by remember(channel.id) {
        val len = (messageStore.draftMessages[channel.id] ?: "").length
        mutableStateOf(TextRange(len))
    }

    val haptic = LocalHapticFeedback.current

    var mentionRanges by remember(channel.id) { mutableStateOf<Map<IntRange, String>>(emptyMap()) }

    var isFocused by remember { mutableStateOf(false) }
    var showFilePicker by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val expressionSheetState = LocalCustomKeyboardSheetState.current
    val customKeyboardPortal = LocalCustomKeyboardPortal.current
    val keyboardSheetMinHeight = LocalCustomKeyboardGeometry.current.minimum

    val currentUser by userStore.currentUser.collectAsState()
    val member = remember(navigationStore.selectedGuild, currentUser) {
        val guild = navigationStore.selectedGuild ?: return@remember null
        val user = currentUser ?: return@remember null
        userStore.getMember(guild.id, user.id)
    }

    val canSend = remember(channel, currentUser, member, navigationStore.selectedGuild) {
        val guild = navigationStore.selectedGuild
        val user = currentUser
        if (channel.thread_metadata?.locked == true && (user == null || member == null)) false
        else if (user == null) true
        else if (guild == null) true
        else if (member == null) channel.thread_metadata?.locked != true
        else me.lampu.lampcord.shared.utils.PermissionHelper.canSendMessages(
            member,
            guild,
            channel,
            user.id
        )
    }

    LaunchedEffect(canSend) {
        if (!canSend) navigationStore.closeCustomKeyboardPicker()
    }

    LaunchedEffect(
        navigationStore.isEmojiPickerVisible,
        navigationStore.isMediaPickerVisible
    ) {
        if (navigationStore.isCustomKeyboardPickerVisible) expressionSheetState.collapse()
    }

    // Root back checks this interceptor first, so an expanded sheet collapses
    // once before the custom keyboard is dismissed.
    DisposableEffect(navigationStore.isCustomKeyboardPickerVisible, expressionSheetState) {
        if (!navigationStore.isCustomKeyboardPickerVisible) return@DisposableEffect onDispose {}
        val unregister = navigationStore.backInterceptor.register {
            if (expressionSheetState.expanded) {
                expressionSheetState.collapse()
            } else {
                navigationStore.closeCustomKeyboardPicker()
            }
            true
        }
        onDispose(unregister)
    }

    val focusOnChannelOpen = getPlatformName() != "android" && getPlatformName() != "ios"
    LaunchedEffect(channel.id, canSend, focusOnChannelOpen) {
        if (!focusOnChannelOpen || !canSend) return@LaunchedEffect
        if (navigationStore.isEmojiPickerVisible) return@LaunchedEffect
        if (messageStore.editingMessage != null || messageStore.replyingTo != null) return@LaunchedEffect
        focusRequester.requestFocus()
    }

    val replyTarget = messageStore.replyingTo
    val isSelfOrWebhookReply = replyTarget != null &&
        (replyTarget.author?.id == currentUser?.id || replyTarget.webhook_id != null)
    val showReplyMentionToggle = replyTarget != null && navigationStore.selectedGuild != null && !isSelfOrWebhookReply
    val replyShouldMention = replyTarget != null &&
        navigationStore.shouldMentionReply &&
        !isSelfOrWebhookReply

    val allowedMentions = if (replyTarget == null || replyShouldMention) {
        null
    } else {
        me.lampu.lampcord.shared.model.AllowedMentions(
            parse = listOf("users", "roles", "everyone"),
            replied_user = false
        )
    }

    data class CommandContext(
        val command: ApplicationCommand,
        val entry: SlashCommandEntry,
        val option: ApplicationCommandOption,
        val tokenRange: IntRange,
        val valueStart: Int
    )

    var suppressCommandParamAutoInsertFor by remember(channel.id) { mutableStateOf<String?>(null) }

    fun commandContext(currentText: String = textFieldState.text.toString()): CommandContext? {
        val trimmed = currentText.trimStart()
        if (!trimmed.startsWith('/')) return null
        val offset = currentText.length - trimmed.length
        val rest = trimmed.substring(1)
        val lowered = rest.lowercase()
        val entries = (commandStore.availableCommands +
            commandStore.availableBuiltInCommands(navigationStore.selectedGuild, channel))
            .let { flattenCommandEntries(it) }
        val entry = entries
            .filter { candidate ->
                val name = candidate.display.lowercase()
                lowered.startsWith(name) &&
                    (lowered.length == name.length || lowered[name.length].isWhitespace())
            }
            .maxByOrNull { it.display.length } ?: return null

        val options = entry.options.ifEmpty { return null }
        val after = trimmed.substring(1 + entry.display.length)
        if (after.isNotEmpty() && !after.first().isWhitespace()) return null

        val marks = mutableListOf<Pair<Int, String>>()
        options.forEach { option ->
            val marker = "${option.name}:"
            var from = 1 + entry.display.length
            while (true) {
                val found = lowered.indexOf(marker.lowercase(), from)
                if (found < 0) break
                if (found == 1 + entry.display.length || trimmed[found - 1].isWhitespace()) {
                    marks.add((offset + found) to option.name)
                    break
                }
                from = found + marker.length
            }
        }
        if (marks.isEmpty()) return null
        marks.sortBy { it.first }
        val activeName = marks.lastOrNull { it.first <= textFieldState.selection.start }?.second
            ?: marks.first().second
        val option = options.firstOrNull { it.name == activeName } ?: options.first()
        val marker = "${option.name}:"
        val tokenStart = marks.firstOrNull { it.second == option.name }?.first ?: return null
        val tokenEnd = currentText.length
        return CommandContext(
            command = entry.command,
            entry = entry,
            option = option,
            tokenRange = tokenStart until tokenEnd.coerceAtLeast(tokenStart),
            valueStart = tokenStart + marker.length
        )
    }

    fun updateCommandValue(rawValue: String) {
        val context = commandContext() ?: return
        val nextText = buildString {
            append(textFieldState.text.substring(0, context.tokenRange.first))
            append(context.option.name)
            append(':')
            append(rawValue)
        }
        lastHandledText = nextText
        lastHandledSelection = TextRange(nextText.length)
        textFieldState.edit {
            replace(0, length, nextText)
            selection = TextRange(nextText.length)
        }
    }

    fun setCommandText(text: String, cursor: Int = text.length, closeAutocomplete: Boolean = true) {
        lastHandledText = text
        lastHandledSelection = TextRange(cursor.coerceIn(0, text.length))
        textFieldState.edit {
            replace(0, length, text)
            selection = TextRange(cursor.coerceIn(0, text.length))
        }
        mentionRanges = emptyMap()
        if (closeAutocomplete) {
            autocompleteStore.updateAutocomplete(null, "", navigationStore.selectedGuild, channel)
        }
        focusRequester.requestFocus()
    }

    fun showCommandParameters(entry: SlashCommandEntry) {
        val items = entry.options.map { opt ->
            AutocompleteItem(
                id = "opt:${entry.display}:${opt.name}",
                title = opt.name,
                subtitle = opt.description,
                iconType = { Icons.Filled.Terminal() },
                replacement = "${opt.name}:",
                inputText = "${opt.name}:",
                isCommand = false
            )
        }
        autocompleteStore.autocompleteType = AutocompleteType.COMMAND
        autocompleteStore.autocompleteQuery = ""
        autocompleteStore.autocompleteStart = ("/${entry.display} ").length
        autocompleteStore.autocompleteItems.clear()
        autocompleteStore.autocompleteItems.addAll(items)
        autocompleteStore.autocompleteSelectedIndex = 0
    }

    fun removeActiveCommandParameter() {
        val context = commandContext() ?: return
        val base = "/${context.entry.display} "
        suppressCommandParamAutoInsertFor = context.entry.display.lowercase()
        lastHandledText = base
        lastHandledSelection = TextRange(base.length)
        textFieldState.edit {
            replace(0, length, base)
            selection = TextRange(base.length)
        }
        commandStore.activeOptionName = null
        showCommandParameters(context.entry)
    }

    fun insertCommand(command: ApplicationCommand, display: String = command.name) {
        if (!canSend) return
        haptic.performIfEnabled(HapticFeedbackType.TextHandleMove)
        commandStore.activateCommand(command)
        val entry = flattenCommandEntries(listOf(command)).firstOrNull { it.display.equals(display, ignoreCase = true) }
            ?: flattenCommandEntries(listOf(command)).firstOrNull()
        val firstOption = entry?.options?.firstOrNull()
        val shouldAutoInsert = firstOption?.required == true
        val commandText = if (shouldAutoInsert && firstOption != null) {
            "/$display ${firstOption.name}:"
        } else {
            "/$display "
        }
        suppressCommandParamAutoInsertFor = if (shouldAutoInsert) null else display.lowercase()
        if (shouldAutoInsert && firstOption != null) {
            commandStore.activeOptionName = firstOption.name
        }
        setCommandText(commandText, closeAutocomplete = false)
        if (entry != null && entry.options.isNotEmpty()) {
            showCommandParameters(entry)
        } else {
            autocompleteStore.updateAutocomplete(null, "", navigationStore.selectedGuild, channel)
        }
    }

    fun activeCommandEntry(currentText: String = textFieldState.text.toString()): SlashCommandEntry? {
        val trimmed = currentText.trimStart()
        if (!trimmed.startsWith('/')) return null
        val rest = trimmed.substring(1)
        val lowered = rest.lowercase()
        val entries = (commandStore.availableCommands +
            commandStore.availableBuiltInCommands(navigationStore.selectedGuild, channel))
            .let { flattenCommandEntries(it) }
        return entries
            .filter { candidate ->
                val name = candidate.display.lowercase()
                lowered.startsWith(name) &&
                    (lowered.length == name.length || lowered[name.length].isWhitespace())
            }
            .maxByOrNull { it.display.length }
    }

    fun syncCommandStateFromText(currentText: String) {
        val context = commandContext(currentText)
        val entry = context?.entry ?: activeCommandEntry(currentText)
        commandStore.syncActiveCommand(entry?.command)
        commandStore.activeOptionName = context?.option?.name
        val suppressed = suppressCommandParamAutoInsertFor
        if (suppressed != null && entry?.display?.lowercase() != suppressed) {
            suppressCommandParamAutoInsertFor = null
        }
    }

    fun maybeAutoInsertCommandParameters(currentText: String) {
        if (!canSend || !textFieldState.selection.collapsed) return
        val trimmed = currentText.trimStart()
        if (!trimmed.startsWith('/')) return
        val rest = trimmed.substring(1)
        if (rest.isEmpty() || rest.contains('\n')) return
        val entries = (commandStore.availableCommands +
            commandStore.availableBuiltInCommands(navigationStore.selectedGuild, channel))
            .let { flattenCommandEntries(it) }
        val exact = entries.firstOrNull { it.display.equals(rest, ignoreCase = true) }
        if (exact != null) {
            // Exact command name typed: auto-insert first required param, but keep popout open.
            val option = exact.options.firstOrNull() ?: return
            if (suppressCommandParamAutoInsertFor == exact.display.lowercase()) {
                if (autocompleteStore.autocompleteType != AutocompleteType.COMMAND && exact.options.isNotEmpty()) {
                    showCommandParameters(exact)
                }
                return
            }
            if (option.required != true) {
                suppressCommandParamAutoInsertFor = exact.display.lowercase()
                commandStore.activateCommand(exact.command)
                showCommandParameters(exact)
                return
            }
            val next = "/${exact.display} ${option.name}:"
            if (currentText != next) {
                commandStore.activateCommand(exact.command)
                commandStore.activeOptionName = option.name
                setCommandText(next, closeAutocomplete = false)
                showCommandParameters(exact)
            }
            return
        }
        // User typed "/cmd " manually - add first required param token if missing; keep popout open.
        val lower = rest.lowercase()
        val matched = entries
            .filter { candidate ->
                val name = candidate.display.lowercase()
                lower.startsWith(name) && lower.length > name.length && lower[name.length].isWhitespace()
            }
            .maxByOrNull { it.display.length } ?: return
        val after = rest.substring(matched.display.length)
        if (after.any { !it.isWhitespace() }) return
        if (suppressCommandParamAutoInsertFor == matched.display.lowercase()) {
            if (autocompleteStore.autocompleteType != AutocompleteType.COMMAND && matched.options.isNotEmpty()) {
                showCommandParameters(matched)
            }
            return
        }
        val option = matched.options.firstOrNull() ?: return
        commandStore.activateCommand(matched.command)
        if (option.required != true) {
            suppressCommandParamAutoInsertFor = matched.display.lowercase()
            showCommandParameters(matched)
            return
        }
        val next = "/${matched.display} ${option.name}:"
        if (currentText != next) {
            commandStore.activeOptionName = option.name
            setCommandText(next, closeAutocomplete = false)
            showCommandParameters(matched)
        }
    }

    fun applyAutocomplete(item: AutocompleteItem, startOverride: Int? = null) {
        haptic.performIfEnabled(HapticFeedbackType.TextHandleMove)
        val currentSelection = textFieldState.selection
        if (currentSelection.collapsed) {
            val cursor = currentSelection.start
            val text = textFieldState.text.toString()
            val textBefore = text.take(cursor)
            val lastWordStart = textBefore.lastIndexOfAny(charArrayOf(' ', '\n')) + 1

            val colonStart = if (item.inputText?.startsWith(":") == true) {
                val idx = textBefore.lastIndexOf(':')
                if (idx >= 0) idx else lastWordStart
            } else lastWordStart

            val trackedStart = autocompleteStore.autocompleteStart
            val actualStart = when {
                item.isCommand -> 0
                startOverride != null -> startOverride.coerceIn(0, cursor)
                trackedStart in 0..cursor -> trackedStart
                else -> colonStart
            }
            val commandCtx = commandContext(text)
            val isCommandOptionValue = commandCtx != null && !item.isCommand && actualStart >= commandCtx.valueStart

            var inputText = when {
                isCommandOptionValue -> when (commandCtx!!.option.type) {
                    OPTION_USER, OPTION_ROLE, OPTION_MENTIONABLE -> "<@${item.replacement}> "
                    OPTION_CHANNEL -> "<#${item.replacement}> "
                    else -> "${item.replacement} "
                }
                else -> item.inputText ?: item.replacement
            }
            if (isCommandOptionValue) {
                val opts = commandCtx!!.entry.options
                val idx = opts.indexOfFirst { it.name == commandCtx.option.name }
                val next = if (idx >= 0) opts.drop(idx + 1).firstOrNull() else null
                if (next != null && !inputText.endsWith("\n")) {
                    inputText = inputText + "${next.name}:"
                }
            }
            val newText = text.replaceRange(actualStart, cursor, inputText)
            val newCursor = actualStart + inputText.length

            val removedLen = cursor - actualStart
            val delta = inputText.length - removedLen
            var shifted = shiftMentionRanges(mentionRanges, actualStart, cursor, delta)
            if (!isCommandOptionValue && item.inputText != null && item.inputText != item.replacement) {
                shifted = shifted + (actualStart until newCursor to item.replacement)
            }
            mentionRanges = shifted
            lastHandledText = newText
            lastHandledSelection = TextRange(newCursor)

            textFieldState.edit {
                replace(actualStart, cursor, inputText)
                selection = TextRange(newCursor)
            }

            autocompleteStore.updateAutocomplete(null, "", navigationStore.selectedGuild, channel)
        }
    }

    fun resolveContent(content: String): String {
        val guildId = navigationStore.selectedGuild?.id
        val channels = guildId?.let { gid ->
            guildStore.allGuildChannels.value.values.filter { it.guild_id == gid }
        } ?: emptyList()
        val members = memberListStore.memberListItems.mapNotNull { it?.member } +
            relationshipStore.relationships.value.mapNotNull { rel -> rel.user?.let { Member(user = it) } }
        val roles = navigationStore.selectedGuild?.roles ?: emptyList()

        val guildEmojis = guildStore.guilds.value.flatMap { guild ->
            guild.emojis.map { it.copy(guild_id = guild.id) }
        }
        val allAvailableEmojis = guildEmojis.distinctBy { it.id }

        return resolveServerContent(content, mentionRanges, channels, members, roles, allAvailableEmojis, currentUser, guildId)
    }

    fun clearMentions() {
        mentionRanges = emptyMap()
    }

    LaunchedEffect(textFieldState, channel.id) {
        snapshotFlow { textFieldState.text.toString() }
            .collect { text ->
                if (text.isEmpty()) {
                    messageStore.draftMessages.remove(channel.id)
                } else {
                    messageStore.draftMessages[channel.id] = text
                }
            }
    }

    LaunchedEffect(textFieldState, channel.id, canSend) {
        snapshotFlow { textFieldState.text.toString() to textFieldState.selection }
            .collect { (currentText, selection) ->
                val textChanged = currentText != lastHandledText
                val selectionChanged = selection != lastHandledSelection

                if (!textChanged && !selectionChanged) return@collect

                if (textChanged) {
                    mentionRanges = shiftMentionRanges(mentionRanges, lastHandledText, currentText)
                    lastHandledText = currentText
                }
                lastHandledSelection = selection
                if (textChanged) {
                    syncCommandStateFromText(currentText)
                    maybeAutoInsertCommandParameters(currentText)
                }

                if (canSend) {
                    if (selection.collapsed) {
                        val cursor = selection.start
                        val textBefore = currentText.take(cursor)
                        val lastWordStart = textBefore.lastIndexOfAny(charArrayOf(' ', '\n')) + 1
                        val lastWord = textBefore.substring(lastWordStart)

                        val activeType = autocompleteStore.autocompleteType
                        val trackedStart = autocompleteStore.autocompleteStart
                        val mentionStillOpen = activeType == AutocompleteType.MENTION &&
                            trackedStart in 0..cursor &&
                            cursor > trackedStart &&
                            currentText.getOrNull(trackedStart) == '@' &&
                            !currentText.substring(trackedStart, cursor).contains('\n')
                        val commandCtx = commandContext(currentText)

                        val (type, query, start) = when {
                            currentText.startsWith('/') && !currentText.contains(' ') ->
                                Triple(AutocompleteType.COMMAND, currentText.substring(1), 0)
                            mentionStillOpen ->
                                Triple(
                                    AutocompleteType.MENTION,
                                    currentText.substring(trackedStart + 1, cursor),
                                    trackedStart
                                )
                            lastWord.length >= 3 && lastWord.startsWith(':') && lastWord[1].isLetter() ->
                                Triple(AutocompleteType.EMOJI, lastWord.substring(1), lastWordStart)
                            lastWord.startsWith('@') && commandCtx == null ->
                                Triple(AutocompleteType.MENTION, lastWord.substring(1), lastWordStart)
                            lastWord.startsWith('#') && commandCtx == null ->
                                Triple(AutocompleteType.CHANNEL, lastWord.substring(1), lastWordStart)
                            commandCtx != null && (
                                commandCtx.option.type == OPTION_USER ||
                                    commandCtx.option.type == OPTION_CHANNEL ||
                                    commandCtx.option.type == OPTION_ROLE ||
                                    commandCtx.option.type == OPTION_MENTIONABLE
                                ) && cursor >= commandCtx.valueStart -> {
                                val q = currentText.substring(commandCtx.valueStart, cursor).removePrefix("@").removePrefix("#")
                                Triple(
                                    when (commandCtx.option.type) {
                                        OPTION_CHANNEL -> AutocompleteType.CHANNEL
                                        OPTION_ROLE -> AutocompleteType.ROLE
                                        OPTION_MENTIONABLE -> AutocompleteType.MENTION
                                        else -> AutocompleteType.USER
                                    },
                                    q,
                                    commandCtx.valueStart
                                )
                            }
                            else -> Triple(null, "", -1)
                        }
                        autocompleteStore.updateAutocomplete(
                            type,
                            query,
                            navigationStore.selectedGuild,
                            channel,
                            start = start
                        )
                    } else {
                        autocompleteStore.updateAutocomplete(null, "", navigationStore.selectedGuild, channel)
                    }

                    if (textChanged && currentText.isNotEmpty() && !currentText.startsWith('/')) {
                        messageStore.sendTyping(channel.id)
                    }
                }
            }
    }

    LaunchedEffect(channel.id) {
        autocompleteStore.clear()
    }

    LaunchedEffect(messageStore.editingMessage) {
        messageStore.editingMessage?.let {
            lastHandledText = it.content
            lastHandledSelection = TextRange(it.content.length)
            textFieldState.setTextAndPlaceCursorAtEnd(it.content)
            clearMentions()
            messageStore.pendingFiles.clear()
            messageStore.replyingTo = null
            focusRequester.requestFocus()
        }
    }

    LaunchedEffect(messageStore.replyingTo) {
        messageStore.replyingTo?.let {
            messageStore.editingMessage = null
            focusRequester.requestFocus()
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val settings = me.lampu.lampcord.shared.settings.Settings.shared
    val reduceMotion = settings.reduceMotion
    val chatboxFontSize = settings.chatboxFontSize
    val chatboxMinHeight = settings.chatboxHeight.dp * chatboxFontSize
    val buttonSize = chatboxMinHeight + (6.dp * chatboxFontSize)
    val iconSize = buttonSize * 0.55f
    val maxMessageLength = if ((currentUser?.premium_type ?: 0) > 0) 4000 else 2000

    fun insertEmoji(emoji: me.lampu.lampcord.shared.model.Emoji) {
        if (!canSend) return
        haptic.performIfEnabled(HapticFeedbackType.TextHandleMove)
        val hasNitro = (currentUser?.premium_type ?: 0) > 0
        val serverReplacement = if (emoji.id != null) {
            val forceF = settings.freeNitroEmojis && settings.realmojis && !hasNitro
            val namePart = if (forceF) "F_${emoji.name}" else emoji.name ?: "emoji"
            "<${if (emoji.animated == true) "a" else ""}:${namePart}:${emoji.id}>"
        } else null

        if (emoji.id != null && serverReplacement != null) {
            applyAutocomplete(
                AutocompleteItem(
                    id = emoji.id,
                    title = ":${emoji.name}:",
                    replacement = serverReplacement,
                    inputText = ":${emoji.name}:"
                ),
                startOverride = textFieldState.selection.start
            )
        } else {

            val char = emoji.name ?: return
            val shortcode = if (isUnicodeEmoji(char)) {
                EmojiIndex.getNamesForChar(char)?.firstOrNull()
            } else {
                char.removeSurrounding(":").takeIf { it.isNotBlank() }
            }
            val inputText = if (shortcode != null) ":$shortcode:" else char
            val insertStart = textFieldState.selection.min
            val insertEnd = textFieldState.selection.max
            val currentText = textFieldState.text.toString()
            val newText = currentText.replaceRange(
                insertStart,
                insertEnd,
                inputText
            )
            val newCursor = insertStart + inputText.length
            val delta = inputText.length - (insertEnd - insertStart)
            var shifted = shiftMentionRanges(mentionRanges, insertStart, insertEnd, delta)
            val unicode = EmojiIndex.getCharForName(shortcode ?: char)
            if (unicode != null && unicode != inputText) {
                shifted = shifted + (insertStart until newCursor to unicode)
            }
            mentionRanges = shifted
            lastHandledText = newText
            lastHandledSelection = TextRange(newCursor)
            textFieldState.edit {
                replace(insertStart, insertEnd, inputText)
                selection = TextRange(newCursor)
            }
        }
    }

    /**
     * Discord returns to the system keyboard after GIF/sticker sends and when
     * the expression button is pressed while its custom keyboard is open.
     */
    fun switchToSystemKeyboard() {
        navigationStore.closeCustomKeyboardPicker()
        expressionSheetState.collapse()
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    fun onAttachClick() {
        haptic.performIfEnabled(HapticFeedbackType.LongPress)
        if (getPlatformName() == "android") {
            if (navigationStore.isMediaPickerVisible) {
                switchToSystemKeyboard()
            } else {
                expressionSheetState.collapse()
                navigationStore.openMediaPicker()
                keyboardController?.hide()
            }
        } else {
            showFilePicker = true
        }
    }

    fun onSendClick() {
        haptic.performIfEnabled(HapticFeedbackType.LongPress)
        val currentText = textFieldState.text.toString()
        if (messageStore.editingMessage != null) {
            messageStore.editMessage(messageStore.editingMessage!!, resolveContent(currentText))
            messageStore.editingMessage = null
        } else if (currentText.trimStart().startsWith('/') &&
            commandStore.trySendSlashCommand(
                text = resolveContent(currentText),
                channel = channel,
                guild = navigationStore.selectedGuild,
                member = member,
                currentUser = currentUser
            )
        ) {
            // Slash command handled, including built-in commands.
        } else {
            messageStore.sendMessageDraft(resolveContent(currentText), allowedMentions = allowedMentions)
        }
        lastHandledText = ""
        lastHandledSelection = TextRange.Zero
        textFieldState.clearText()
        clearMentions()
        autocompleteStore.clear()
        messageStore.resetTypingEmission(channel.id)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .then(modifier)
            .onSizeChanged { onHeightChanged(it.height) }
    ) {
        val platform = getPlatformName()
        val isMobileDevice = platform == "android" || platform == "ios"
        val isMobileView = isMobileDevice || maxWidth < 600.dp
        val isDesktopTarget = platform == "desktop" || platform == "macos" || platform == "windows" || platform == "linux"
        val pickerDensity = LocalDensity.current

        Column(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(
                    visible = autocompleteStore.autocompleteType != null &&
                        (isFocused || autocompleteStore.autocompleteType == AutocompleteType.COMMAND),
                    enter = if (reduceMotion) EnterTransition.None else slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = if (reduceMotion) ExitTransition.None else slideOutVertically(targetOffsetY = { it }) + fadeOut()
                ) {
                    autocompleteStore.autocompleteType?.let { type ->
                        AutocompletePicker(
                            type = type,
                            query = autocompleteStore.autocompleteQuery,
                            selectedIndex = autocompleteStore.autocompleteSelectedIndex,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                                .layout { measurable, constraints ->
                                    val maxHeight = minOf(
                                        constraints.maxHeight,
                                        with(pickerDensity) { 200.dp.roundToPx() }
                                    )
                                    val placeable = measurable.measure(
                                        constraints.copy(minHeight = 0, maxHeight = maxHeight)
                                    )
                                    layout(placeable.width, placeable.height) {
                                        placeable.place(0, 0)
                                    }
                                },
                            onItemSelected = { item ->
                                if (item.isCommand && item.commandObj != null) {
                                    insertCommand(item.commandObj, item.replacement)
                                } else {
                                    applyAutocomplete(item)
                                }
                            }
                        )
                    }
                }

                val themeBackgroundUrl = themeStore.themeBackgroundUrl.orEmpty()
                val wallpaperUrl = if (themeBackgroundUrl.isNotEmpty()) themeBackgroundUrl else settings.chatBackground
                val hasFrostedBackdrop = wallpaperUrl.isNotBlank()
                val customPickerVisible = isMobileView && canSend && navigationStore.isCustomKeyboardPickerVisible
                val density = LocalDensity.current
                val systemKeyboardHeight = systemKeyboardHeightPx(density)
                val navigationBottom = WindowInsets.navigationBars.getBottom(density)
                val bottomInsetPx = KeyboardSheetPolicy.channelBottomInset(
                    systemKeyboardHeightPx = systemKeyboardHeight.toFloat(),
                    navigationBottomPx = navigationBottom.toFloat(),
                    customKeyboardHeightPx = with(density) { keyboardSheetMinHeight.toPx() },
                    customKeyboardVisible = customPickerVisible,
                    minimumInsetPx = with(density) { 16.dp.toPx() }
                )
                val inputBottomPadding = with(density) { bottomInsetPx.toDp() }
                val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
                val navBottomDp = with(density) { navigationBottom.toDp() }
                // Floating composer: nothing but the navigation-bar inset when
                // idle; rides on top of the system keyboard or custom picker.
                val mobileFloatingBottom = if (customPickerVisible) {
                    keyboardSheetMinHeight
                } else if (imeBottom > 0.dp) {
                    imeBottom
                } else {
                    navBottomDp
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isMobileView) 4.dp else 0.dp)
                            .padding(bottom = if (isMobileView) mobileFloatingBottom else minOf(inputBottomPadding, 8.dp))
                    ) {
                        Column {
                        TypingIndicator()

                        if (messageStore.pendingFiles.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp)
                                    .height(120.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                messageStore.pendingFiles.forEachIndexed { index, pendingFile ->
                                    Surface(
                                        modifier = Modifier.size(100.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Box {
                                            val name = pendingFile.name
                                            val data = pendingFile.data
                                            val uri = pendingFile.uri
                                            val isVideo = name.lowercase().let { it.endsWith(".mp4") || it.endsWith(".mov") || it.endsWith(".mkv") || it.endsWith(".webm") }

                                            if (name.lowercase().let { it.endsWith(".png") || it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".webp") || it.endsWith(".gif") }) {
                                                AsyncImage(
                                                    model = data,
                                                    contentDescription = name,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else if (isVideo && uri != null) {
                                                VideoThumbnail(
                                                    uri = uri,
                                                    contentDescription = name,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Text(name, modifier = Modifier.align(Alignment.Center).padding(4.dp), style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(4.dp)
                                                    .size(28.dp)
                                                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                                                    .clickableCursor { messageStore.pendingFiles.removeAt(index) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Filled.Close(),
                                                    contentDescription = "Remove",
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (!isMobileView) {
                            AnimatedVisibility(
                                visible = navigationStore.isMediaPickerVisible,
                                enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
                                exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut()
                            ) {
                                MediaPicker(onDismiss = {
                                    navigationStore.closeCustomKeyboardPicker()
                                })
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = if (isMobileView) 16.dp else 8.dp,
                                    end = if (isMobileView) 16.dp else 8.dp,
                                    top = 2.dp,
                                    bottom = 8.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val density = LocalDensity.current
                            val isKeyboardVisible = WindowInsets.ime.getBottom(density) > 0
                            val showCollapsibleItems = textFieldState.text.isEmpty() && (!isFocused || !isKeyboardVisible)

                            val uploadVisible = !settings.chatboxHideUploadButton && messageStore.editingMessage == null && canSend
                            val voiceVisible = !settings.chatboxHideVoiceButton &&
                                messageStore.editingMessage == null &&
                                canSend &&
                                getPlatformName() == "android"

                            val composerActionSize = if (isMobileView) 32.dp else buttonSize
                            val composerAttachSize = if (isMobileView) 32.dp else buttonSize
                            val composerSendSize = if (isMobileView) 32.dp else buttonSize
                            val composerIconSize = if (isMobileView) 20.dp else iconSize
                            val composerAttachIconSize = if (isMobileView) 20.dp else iconSize
                            val composerMinHeight = if (isMobileView) 54.dp else 48.dp * chatboxFontSize
                            val composerHorizontalPadding = if (isMobileView) 12.dp else 4.dp
                            val composerVerticalPadding = if (isMobileView) 10.dp else 0.dp
                            val composerGap = if (isMobileView) 8.dp else 4.dp
                            val composerBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = if (isSystemInDarkTheme()) 0.04f else 0.2f
                            )
                            val showSend = if (isDesktopTarget) {
                                settingsStore.chatboxShowSendButton
                            } else {
                                textFieldState.text.isNotBlank() ||
                                    messageStore.pendingFiles.isNotEmpty()
                            }

                            if (uploadVisible && getPlatformName() != "android") {
                                FilePicker(
                                    show = showFilePicker,
                                    onFileSelected = { it -> messageStore.pendingFiles.addAll(it.map { PendingFile(it.first, it.second) }) },
                                    onDismiss = { showFilePicker = false }
                                )
                            }

                            AnimatedVisibility(
                                visible = settings.chatboxShowAvatar && currentUser != null && showCollapsibleItems,
                                enter = composerEnterTransition(reduceMotion),
                                exit = composerExitTransition(reduceMotion)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AvatarWithDecoration(
                                        avatarUrl = CdnUrls.getUserAvatarUrl(currentUser!!.id, currentUser!!.avatar, 128),
                                        decorationData = if (Settings.shared.showAvatarDecorations) currentUser!!.avatar_decoration_data else null,
                                        size = buttonSize,
                                        status = null,
                                        modifier = Modifier
                                            .clickableCursor {
                                                profileStore.showProfile(currentUser!!.id, navigationStore.selectedGuild?.id)
                                            }
                                    )
                                    Spacer(Modifier.width(if (isMobileView) 8.dp else 4.dp))
                                }
                            }

                            val isDm = channel.type == 1 || channel.type == 3 || channel.guild_id == null
                            val isThread = channel.type == 10 || channel.type == 11 || channel.type == 12

                            val placeholderText = when {
                                !canSend -> "You do not have permission to send messages."
                                isThread -> "Reply to thread..."
                                isDm -> {
                                    val recipientId = channel.recipients?.firstOrNull()?.id ?: channel.recipient_ids?.firstOrNull()
                                    val recipient = recipientId?.let { userStore.getUser(it) } ?: channel.recipients?.firstOrNull()
                                    val name = recipient?.let { it.global_name ?: it.username } ?: "Unknown"
                                    "Message @$name"
                                }
                                else -> "Message #${channel.name ?: "unnamed"}"
                            }

                            val hasComposerHeader = messageStore.replyingTo != null || messageStore.editingMessage != null
                            val composerShape = if (hasComposerHeader) {
                                RoundedCornerShape(16.dp)
                            } else {
                                RoundedCornerShape(percent = 50)
                            }
                            val composerSurfaceColor = if (hasFrostedBackdrop) {
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            }
                            Surface(
                                shape = composerShape,
                                border = BorderStroke(1.dp, composerBorderColor),
                                color = composerSurfaceColor,
                                shadowElevation = if (isMobileView) 0.dp else 6.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .animateContentSize(
                                        animationSpec = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                            ) {
                                Column {
                                    if (hasComposerHeader) {
                                        val isEditing = messageStore.editingMessage != null
                                        val activeMsg = messageStore.editingMessage ?: messageStore.replyingTo
                                        val guildId = activeMsg?.guild_id ?: navigationStore.selectedGuild?.id

                                        val roleColor = remember(activeMsg, guildId) {
                                            val guild = guildStore.guilds.value.find { it.id == guildId }
                                                ?: return@remember Color.Unspecified
                                            val authorId = activeMsg?.author?.id ?: return@remember Color.Unspecified
                                            val member = userStore.getMember(guild.id, authorId) ?: return@remember Color.Unspecified
                                            val memberRoles = member.roles.mapNotNull { roleId -> guild.roles.find { it.id == roleId } }
                                            val colorRole = memberRoles.filter { it.color != 0 }.maxByOrNull { it.position }
                                            if (colorRole != null) Color(colorRole.color or 0xFF000000.toInt()) else Color.Unspecified
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val displayName = activeMsg?.author?.global_name
                                                ?: activeMsg?.author?.username ?: "Unknown"
                                            val headerText = if (isEditing) {
                                                AnnotatedString("Editing message")
                                            } else {
                                                AnnotatedString.Builder().apply {
                                                    append("Replying to ")
                                                    withStyle(
                                                        SpanStyle(
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (roleColor != Color.Unspecified) {
                                                                roleColor
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurface
                                                            }
                                                        )
                                                    ) {
                                                        append(displayName)
                                                    }
                                                }.toAnnotatedString()
                                            }

                                            Text(
                                                text = headerText,
                                                style = MaterialTheme.typography.labelMedium,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            if (showReplyMentionToggle) {
                                                val mentionOn = navigationStore.shouldMentionReply
                                                TextButton(
                                                    onClick = {
                                                        haptic.performIfEnabled(HapticFeedbackType.TextHandleMove)
                                                        navigationStore.shouldMentionReply = !navigationStore.shouldMentionReply
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                                    modifier = Modifier.height(32.dp)
                                                ) {
                                                    Text(
                                                        text = if (mentionOn) "@ ON" else "@ OFF",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                                                        color = if (mentionOn) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                                        }
                                                    )
                                                }
                                            }

                                            Box(
                                                modifier = Modifier.size(28.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        if (isEditing) {
                                                            messageStore.editingMessage = null
                                                            lastHandledText = ""
                                                            lastHandledSelection = TextRange.Zero
                                                            textFieldState.clearText()
                                                        } else {
                                                            messageStore.replyingTo = null
                                                        }
                                                    },
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(Icons.Filled.Close(), null, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }

                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = composerMinHeight, max = 160.dp),
                                        shape = composerShape,
                                        color = Color.Transparent
                                    ) {
                                        Box {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = if (isMobileView) composerActionSize else buttonSize)
                                            .padding(
                                                horizontal = composerHorizontalPadding,
                                                vertical = composerVerticalPadding
                                            ),
                                        horizontalArrangement = Arrangement.spacedBy(composerGap),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AnimatedVisibility(
                                            visible = uploadVisible,
                                            enter = composerEnterTransition(reduceMotion),
                                            exit = composerExitTransition(reduceMotion)
                                        ) {
                                            val mediaRotation by animateFloatAsState(
                                                targetValue = if (navigationStore.isMediaPickerVisible) 45f else 0f,
                                                animationSpec = if (reduceMotion) snap() else spring(
                                                    dampingRatio = 0.46f,
                                                    stiffness = 400f
                                                ),
                                                label = "MediaButtonRotation"
                                            )
                                            IconButton(
                                                onClick = ::onAttachClick,
                                                modifier = Modifier
                                                    .size(composerAttachSize)
                                                    .graphicsLayer(rotationZ = mediaRotation),
                                                colors = IconButtonDefaults.iconButtonColors(
                                                    containerColor = Color.Transparent,
                                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            ) {
                                                me.lampu.lampcord.shared.ui.icons.PackIcon(
                                                    assetName = "PlusLargeIcon",
                                                    fallback = Icons.Filled.Add(),
                                                    contentDescription = stringResource(Res.string.add),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(composerAttachIconSize)
                                                )
                                            }
                                        }

                                        BasicTextField(
                                            state = textFieldState,
                                            enabled = canSend,
                                            readOnly = !canSend,
                                            outputTransformation = DiscordInputOutputTransformation(
                                                primaryColor,
                                                highlightRanges = mentionRanges.keys.toList()
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = if (isMobileView) composerActionSize else 0.dp)
                                                .padding(
                                                    start = if (isMobileView) 0.dp else 12.dp,
                                                    top = if (isMobileView) 0.dp else 8.dp,
                                                    bottom = if (isMobileView) 0.dp else 8.dp
                                                )
                                                .pointerInput(navigationStore.isCustomKeyboardPickerVisible) {
                                                    if (!navigationStore.isCustomKeyboardPickerVisible) return@pointerInput
                                                    awaitEachGesture {

                                                        awaitFirstDown(requireUnconsumed = false)
                                                        navigationStore.closeCustomKeyboardPicker()
                                                        expressionSheetState.collapse()
                                                        focusRequester.requestFocus()
                                                        keyboardController?.show()
                                                    }
                                                }
                                                .keyboardImageReceiver { pf ->
                                                    messageStore.pendingFiles.add(pf)
                                                }
                                                .focusRequester(focusRequester)
                                                .onFocusChanged {
                                                    isFocused = it.isFocused
                                                    navigationStore.isChatInputFocused = it.isFocused
                                                }
                                                .onPreviewKeyEvent { event ->
                                                    if (!canSend) return@onPreviewKeyEvent false
                                                    if (event.type == KeyEventType.KeyDown) {
                                                        if (autocompleteStore.autocompleteType != null) {
                                                            val itemCount = autocompleteStore.autocompleteItems.size
                                                            when (event.key) {
                                                                Key.DirectionUp -> {
                                                                    if (itemCount > 0) {
                                                                        autocompleteStore.autocompleteSelectedIndex = (autocompleteStore.autocompleteSelectedIndex - 1 + itemCount) % itemCount
                                                                        return@onPreviewKeyEvent true
                                                                    }
                                                                }
                                                                Key.DirectionDown -> {
                                                                    if (itemCount > 0) {
                                                                        autocompleteStore.autocompleteSelectedIndex = (autocompleteStore.autocompleteSelectedIndex + 1) % itemCount
                                                                        return@onPreviewKeyEvent true
                                                                    }
                                                                }
                                                                Key.Tab, Key.Enter -> {
                                                                    if (itemCount > 0 && autocompleteStore.autocompleteSelectedIndex in 0 until itemCount) {
                                                                        val item = autocompleteStore.autocompleteItems[autocompleteStore.autocompleteSelectedIndex]
                                                                        if (item.isCommand && item.commandObj != null) {
                                                                            insertCommand(item.commandObj, item.replacement)
                                                                        } else {
                                                                            applyAutocomplete(item)
                                                                        }
                                                                        return@onPreviewKeyEvent true
                                                                    }
                                                                }
                                                            }
                                                        }

                                                        if (event.key == Key.Backspace) {
                                                            val ctx = commandContext()
                                                            val currentText = textFieldState.text.toString()
                                                            if (ctx != null && textFieldState.selection.collapsed &&
                                                                textFieldState.selection.start == ctx.valueStart &&
                                                                currentText.substring(ctx.tokenRange.first, minOf(ctx.valueStart, currentText.length)) == "${ctx.option.name}:"
                                                            ) {
                                                                removeActiveCommandParameter()
                                                                return@onPreviewKeyEvent true
                                                            }
                                                        }
                                                        if (event.key == Key.Escape) {
                                                            val ctx = commandContext()
                                                            if (ctx != null) {
                                                                removeActiveCommandParameter()
                                                                return@onPreviewKeyEvent true
                                                            }
                                                            if (autocompleteStore.autocompleteType != null) {
                                                                autocompleteStore.updateAutocomplete(null, "", navigationStore.selectedGuild, channel)
                                                                return@onPreviewKeyEvent true
                                                            }
                                                            if (messageStore.editingMessage != null) {
                                                                messageStore.editingMessage = null
                                                                lastHandledText = ""
                                                                lastHandledSelection = TextRange.Zero
                                                                textFieldState.clearText()
                                                                return@onPreviewKeyEvent true
                                                            }
                                                            if (messageStore.replyingTo != null) {
                                                                messageStore.replyingTo = null
                                                                return@onPreviewKeyEvent true
                                                            }
                                                        }
                                                        if (event.isCtrlPressed && event.key == Key.V) {
                                                                val files = getClipboardFiles()
                                                                if (files.isNotEmpty()) {
                                                                    messageStore.pendingFiles.addAll(files.map { PendingFile(it.first, it.second) })
                                                                    return@onPreviewKeyEvent true
                                                                }
                                                        }
                                                        if (event.key == Key.Enter && !event.isShiftPressed && !isMobileView) {
                                                            val currentText = textFieldState.text.toString()
                                                            if (currentText.startsWith('/') && !currentText.contains(' ')) {
                                                                val cmdName = currentText.substring(1).trim()
                                                                val command = (commandStore.availableCommands +
                                                                    commandStore.availableBuiltInCommands(
                                                                        navigationStore.selectedGuild,
                                                                        channel
                                                                    )).find { it.name.equals(cmdName, ignoreCase = true) }
                                                                if (command != null) {
                                                                    insertCommand(command)
                                                                    return@onPreviewKeyEvent true
                                                                }
                                                            }
                                                            if (currentText.length > maxMessageLength) {
                                                                showToast("Message is ${currentText.length - maxMessageLength} characters too long")
                                                                return@onPreviewKeyEvent true
                                                            }
                                                            if (currentText.isNotBlank() || messageStore.pendingFiles.isNotEmpty()) {
                                                                onSendClick()
                                                                return@onPreviewKeyEvent true
                                                            }
                                                        }
                                                    }
                                                    false
                                                },
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = MaterialTheme.typography.bodyLarge.fontSize * chatboxFontSize
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            decorator = TextFieldDecorator { innerTextField ->
                                                Box(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    contentAlignment = Alignment.CenterStart
                                                ) {
                                                    if (textFieldState.text.isEmpty()) {
                                                        Text(
                                                            text = placeholderText,
                                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                                fontSize = MaterialTheme.typography.bodyLarge.fontSize * chatboxFontSize
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                            }
                                        )

                                        val silentTypingEnabled = settingsStore.silentTyping
                                        AnimatedVisibility(
                                            visible = settingsStore.silentTypingButtonEnabled && canSend,
                                            enter = composerEnterTransition(reduceMotion),
                                            exit = composerExitTransition(reduceMotion)
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    haptic.performIfEnabled(HapticFeedbackType.TextHandleMove)
                                                    settingsStore.silentTyping = !settingsStore.silentTyping
                                                },
                                                modifier = Modifier.size(composerActionSize)
                                            ) {
                                                Icon(
                                                    imageVector = if (silentTypingEnabled) Icons.Filled.KeyboardOff() else Icons.Filled.Keyboard(),
                                                    contentDescription = if (silentTypingEnabled) "Silent typing enabled" else "Silent typing disabled",
                                                    modifier = Modifier.size(composerIconSize),
                                                    tint = if (silentTypingEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        AnimatedVisibility(
                                            visible = !settings.chatboxHideEmojiButton && canSend,
                                            enter = composerEnterTransition(reduceMotion),
                                            exit = composerExitTransition(reduceMotion)
                                        ) {
                                            val showKeyboardIcon = isMobileView &&
                                                navigationStore.isEmojiPickerVisible &&
                                                !settingsStore.silentTyping
                                            IconButton(
                                                onClick = {
                                                    haptic.performIfEnabled(HapticFeedbackType.TextHandleMove)
                                                    if (navigationStore.isEmojiPickerVisible && showKeyboardIcon) {
                                                        switchToSystemKeyboard()
                                                    } else {
                                                        expressionSheetState.collapse()
                                                        navigationStore.openEmojiPicker()
                                                        if (isMobileView) {
                                                            keyboardController?.hide()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.size(composerActionSize)
                                            ) {
                                                me.lampu.lampcord.shared.ui.icons.PackIcon(
                                                    assetName = if (showKeyboardIcon) "KeyboardIcon" else "EmojiSlightlySmilingFaceIcon",
                                                    fallback = if (showKeyboardIcon) Icons.Filled.Keyboard() else Icons.Filled.SentimentSatisfied(),
                                                    contentDescription = if (showKeyboardIcon) "Switch to keyboard" else "Emojis",
                                                    modifier = Modifier.size(composerIconSize),
                                                    tint = if (navigationStore.isEmojiPickerVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        if (navigationStore.isEmojiPickerVisible && canSend && !isMobileView) {
                                            androidx.compose.ui.window.Popup(
                                                alignment = Alignment.BottomEnd,
                                                offset = IntOffset(0, -48),
                                                onDismissRequest = { navigationStore.isEmojiPickerVisible = false },
                                                properties = androidx.compose.ui.window.PopupProperties(focusable = true)
                                            ) {
                                                EmojiPicker { emoji ->
                                                    insertEmoji(emoji)
                                                    navigationStore.isEmojiPickerVisible = false
                                                }
                                            }
                                        }

                                        val trailingAction = when {
                                            showSend -> ComposerTrailingAction.SEND
                                            voiceVisible -> ComposerTrailingAction.VOICE
                                            else -> null
                                        }
                                        // TSX send slot: expands with the bounce spring
                                        // (mass .5, damping 13, stiffness 400).
                                        val trailingWidth by animateDpAsState(
                                            targetValue = when (trailingAction) {
                                                ComposerTrailingAction.SEND -> composerSendSize
                                                ComposerTrailingAction.VOICE -> composerActionSize
                                                null -> 0.dp
                                            },
                                            animationSpec = if (reduceMotion) snap() else
                                                androidx.compose.animation.core.spring(
                                                    dampingRatio = 0.46f,
                                                    stiffness = 400f
                                                ),
                                            label = "ComposerTrailingWidth"
                                        )
                                        val sendScale by androidx.compose.animation.core.animateFloatAsState(
                                            targetValue = if (trailingAction == ComposerTrailingAction.SEND) 1f else 0f,
                                            animationSpec = if (reduceMotion) snap() else
                                                androidx.compose.animation.core.spring(
                                                    dampingRatio = 0.46f,
                                                    stiffness = 400f
                                                ),
                                            label = "ComposerSendScale"
                                        )
                                        if (trailingAction != null) {
                                            Box(
                                                modifier = Modifier
                                                    .width(trailingWidth)
                                                    .height(composerSendSize),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                when (trailingAction) {
                                                    ComposerTrailingAction.SEND -> FilledIconButton(
                                                        onClick = ::onSendClick,
                                                        enabled = canSend &&
                                                            textFieldState.text.length <= maxMessageLength,
                                                        colors = IconButtonDefaults.filledIconButtonColors(
                                                            containerColor = MaterialTheme.colorScheme.primary,
                                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                                        ),
                                                        modifier = Modifier
                                                            .size(composerSendSize)
                                                            .graphicsLayer {
                                                                scaleX = sendScale
                                                                scaleY = sendScale
                                                                alpha = sendScale
                                                            },
                                                        shape = CircleShape
                                                    ) {
                                                        me.lampu.lampcord.shared.ui.icons.PackIcon(
                                                            assetName = "SendMessageIcon",
                                                            fallback = Icons.Rounded.Send(),
                                                            contentDescription = stringResource(Res.string.send),
                                                            tint = MaterialTheme.colorScheme.onPrimary,
                                                            modifier = Modifier.size(composerIconSize)
                                                        )
                                                    }

                                                    ComposerTrailingAction.VOICE -> VoiceMessageRecorder(
                                                        enabled = true,
                                                        buttonSize = composerActionSize,
                                                        iconSize = composerIconSize,
                                                        onRecordingReady = { messageStore.pendingFiles.add(it) }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    val remaining = maxMessageLength - textFieldState.text.length
                                    if (remaining <= 100) {
                                        Text(
                                            text = remaining.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (remaining < 0) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(end = 12.dp, top = 2.dp)
                                        )
                                    }
                            }
                        }
                                    }
                                }

                    }
                }
                }
            }
        }
        }

        DisposableEffect(
            isMobileView,
            isDesktopTarget,
            canSend,
            navigationStore.isMediaPickerVisible,
            navigationStore.isEmojiPickerVisible,
            textFieldState
        ) {
            if (isMobileView && canSend && !isDesktopTarget && navigationStore.isCustomKeyboardPickerVisible) {
                customKeyboardPortal.content = { expanded: Boolean ->
                    if (navigationStore.isEmojiPickerVisible) {
                        EmojiPicker(
                            modifier = Modifier.fillMaxWidth(),
                            fillAvailableHeight = true,
                            scrollEnabled = expanded,
                            onSwitchToKeyboard = ::switchToSystemKeyboard,
                            onSearchFocused = {
                                expressionSheetState.expand()
                                if (getPlatformName() != "ios") {
                                    keyboardController?.hide()
                                }
                            },
                            onEmojiSelected = { emoji ->
                                insertEmoji(emoji)
                                expressionSheetState.collapse()
                            }
                        )
                    } else {
                        MediaPicker(
                            onDismiss = { navigationStore.closeCustomKeyboardPicker() },
                            sheetExpanded = expanded
                        )
                    }
                }
            } else {
                customKeyboardPortal.content = null
            }
            onDispose {
                customKeyboardPortal.content = null
            }
        }
    }
}

private val ComposerEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private const val ComposerCollapsedScale = 0.5f

private fun composerEnterTransition(
    reduceMotion: Boolean,
    initialScale: Float = ComposerCollapsedScale,
    delayMillis: Int = 0
): EnterTransition {
    if (reduceMotion) return EnterTransition.None
    return fadeIn(
        animationSpec = tween(durationMillis = 200, delayMillis = delayMillis, easing = ComposerEasing)
    ) + scaleIn(
        initialScale = initialScale,
        animationSpec = spring(dampingRatio = 0.46f, stiffness = 400f)
    )
}

private fun composerExitTransition(reduceMotion: Boolean): ExitTransition {
    if (reduceMotion) return ExitTransition.None
    val spec = tween<Float>(durationMillis = 50, easing = ComposerEasing)
    return fadeOut(animationSpec = spec) + scaleOut(targetScale = ComposerCollapsedScale, animationSpec = spec)
}

private enum class ComposerTrailingAction { SEND, VOICE }

private fun shiftMentionRanges(
    ranges: Map<IntRange, String>,
    editStart: Int,
    editOldEnd: Int,
    delta: Int
): Map<IntRange, String> {
    return ranges.mapNotNull { (range, value) ->
        when {
            range.last < editStart -> range to value
            range.first >= editOldEnd -> (range.first + delta)..(range.last + delta) to value
            else -> null
        }
    }.toMap()
}

private fun shiftMentionRanges(ranges: Map<IntRange, String>, oldText: String, newText: String): Map<IntRange, String> {
    val editStart = oldText.commonPrefixWith(newText).length
    val commonSuffixLen = oldText.commonSuffixWith(newText).length
    val editOldEnd = oldText.length - commonSuffixLen
    val delta = newText.length - oldText.length
    return shiftMentionRanges(ranges, editStart, editOldEnd, delta)
}

private fun resolveServerContent(
    content: String,
    ranges: Map<IntRange, String>,
    channels: List<Channel>,
    members: List<Member>,
    roles: List<Role>,
    emojis: List<me.lampu.lampcord.shared.model.Emoji>,
    currentUser: me.lampu.lampcord.shared.model.User?,
    selectedGuildId: String?
): String {
    var result = content

    for ((range, value) in ranges.entries.sortedByDescending { it.key.first }) {
        if (range.first >= 0 && range.last < result.length && range.first <= range.last) {
            result = result.replaceRange(range.first, range.last + 1, value)
        }
    }

    val pattern = Regex("""(?<![<\p{L}\p{N}_])(?:([#@])([^\s]+)|(:)([a-zA-Z0-9_-]+)(:))""")
    val subs = pattern.findAll(result).mapNotNull { m ->
        val trigger = m.groupValues[1].ifEmpty { m.groupValues[3] }
        val token = if (trigger == ":") m.groupValues[4] else m.groupValues[2].trimEnd(',', '.', '!', '?', ';', ':', '"', '\'', ')', ']', '}').removeSuffix(":")

        val replacement = when (trigger) {
            "#" -> channels.firstOrNull { it.name?.equals(token, ignoreCase = true) == true }
                ?.let { "<#${it.id}>" }
            "@" -> when {
                token == "everyone" || token == "here" -> null
                else -> {
                    val role = roles.firstOrNull { it.name.equals(token, ignoreCase = true) }
                    if (role != null) {
                        "<@&${role.id}>"
                    } else {
                        val member = members.firstOrNull { mem ->
                            mem.nick?.equals(token, ignoreCase = true) == true ||
                            mem.user?.global_name?.equals(token, ignoreCase = true) == true ||
                            mem.user?.username?.equals(token, ignoreCase = true) == true
                        }
                        member?.user?.id?.let { "<@$it>" }
                    }
                }
            }
            ":" -> {
                val parts = token.split('-')
                val baseName = if (parts.size > 1 && parts.last().toIntOrNull() != null) {
                    token.substringBeforeLast('-')
                } else token
                val index = if (parts.size > 1) parts.last().toIntOrNull() ?: 0 else 0

                val matches = emojis.filter { it.name?.equals(baseName, ignoreCase = true) == true }
                    .sortedWith(compareBy({ it.guild_id != selectedGuildId }, { it.id }))
                val emoji = matches.getOrNull(index)
                if (emoji != null) {
                    me.lampu.lampcord.shared.utils.FreeNitroEmojis.getReplacement(emoji, currentUser, selectedGuildId)
                } else null
            }
            else -> null
        }
        if (replacement != null) m.range to replacement else null
    }.toList()
    subs.sortedByDescending { it.first.first }.forEach { (range, value) ->
        result = result.replaceRange(range.first, range.last + 1, value)
    }

    val unicodeRegex = Regex(""":([a-zA-Z0-9_+-]+):""")
    result = unicodeRegex.replace(result) { m ->
        val unmatchedBackticks = result.substring(0, m.range.first).count { it == '`' } % 2
        if (unmatchedBackticks == 1) m.value
        else EmojiIndex.getCharForName(m.groupValues[1]) ?: m.value
    }

    return result
}

expect fun Modifier.keyboardImageReceiver(
    onMediaReceived: (PendingFile) -> Unit
): Modifier
