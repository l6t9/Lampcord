package me.lampu.lampcord.shared.state

import me.lampu.lampcord.shared.model.ApplicationCommand
import me.lampu.lampcord.shared.model.ApplicationCommandOption
import me.lampu.lampcord.shared.model.ApplicationCommandOptionChoice
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.model.Guild
import me.lampu.lampcord.shared.model.InteractionOption
import me.lampu.lampcord.shared.model.Member
import me.lampu.lampcord.shared.utils.Permission
import me.lampu.lampcord.shared.utils.PermissionHelper
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

const val OPTION_SUB_COMMAND = 1
const val OPTION_SUB_COMMAND_GROUP = 2
const val OPTION_STRING = 3
const val OPTION_INTEGER = 4
const val OPTION_BOOLEAN = 5
const val OPTION_USER = 6
const val OPTION_CHANNEL = 7
const val OPTION_ROLE = 8
const val OPTION_MENTIONABLE = 9
const val OPTION_NUMBER = 10
const val OPTION_ATTACHMENT = 11

const val BUILT_IN_APPLICATION_ID = "18446744073709551615"

data class SlashCommandEntry(
    val command: ApplicationCommand,
    val path: List<Pair<Int, String>>,
    val options: List<ApplicationCommandOption>,
    val description: String
) {
    val display: String
        get() = buildString {
            append(command.name)
            path.forEach { (_, name) ->
                append(' ')
                append(name)
            }
        }
}

data class SlashInvocation(
    val entry: SlashCommandEntry,
    val options: List<InteractionOption>
)

sealed interface SlashParseResult {
    data class Success(val invocation: SlashInvocation) : SlashParseResult
    data class Failure(val message: String) : SlashParseResult
    data object Unknown : SlashParseResult
}

fun isBuiltInCommand(command: ApplicationCommand): Boolean =
    command.application_id == BUILT_IN_APPLICATION_ID

fun flattenCommandEntries(commands: List<ApplicationCommand>): List<SlashCommandEntry> {
    val entries = mutableListOf<SlashCommandEntry>()
    commands.filter { it.type == 1 }.forEach { command ->
        val options = command.options.orEmpty()
        val structural = options.any { it.type == OPTION_SUB_COMMAND || it.type == OPTION_SUB_COMMAND_GROUP }
        if (!structural) {
            entries.add(
                SlashCommandEntry(
                    command = command,
                    path = emptyList(),
                    options = options,
                    description = command.description.orEmpty()
                )
            )
            return@forEach
        }
        options.forEach { option ->
            when (option.type) {
                OPTION_SUB_COMMAND -> entries.add(
                    SlashCommandEntry(
                        command = command,
                        path = listOf(OPTION_SUB_COMMAND to option.name),
                        options = option.options.orEmpty(),
                        description = option.description
                    )
                )
                OPTION_SUB_COMMAND_GROUP -> option.options.orEmpty()
                    .filter { it.type == OPTION_SUB_COMMAND }
                    .forEach { sub ->
                        entries.add(
                            SlashCommandEntry(
                                command = command,
                                path = listOf(
                                    OPTION_SUB_COMMAND_GROUP to option.name,
                                    OPTION_SUB_COMMAND to sub.name
                                ),
                                options = sub.options.orEmpty(),
                                description = sub.description
                            )
                        )
                    }
            }
        }
    }
    return entries
}

fun parseSlashCommand(text: String, entries: List<SlashCommandEntry>): SlashParseResult {
    val trimmed = text.trimStart()
    if (!trimmed.startsWith('/')) return SlashParseResult.Unknown
    val rest = trimmed.substring(1)
    val lowered = rest.lowercase()
    val entry = entries
        .filter { candidate ->
            val name = candidate.display.lowercase()
            lowered.startsWith(name) &&
                (lowered.length == name.length || lowered[name.length].isWhitespace())
        }
        .maxByOrNull { it.display.length }
        ?: return SlashParseResult.Unknown

    val typed = rest.substring(entry.display.length)
    val marks = mutableListOf<Triple<Int, Int, ApplicationCommandOption>>()
    entry.options.forEach { option ->
        val marker = "${option.name}:"
        var from = 0
        while (true) {
            val found = typed.indexOf(marker, from)
            if (found < 0) break
            if (found == 0 || typed[found - 1].isWhitespace()) {
                marks.add(Triple(found, found + marker.length, option))
                break
            }
            from = found + marker.length
        }
    }
    marks.sortBy { it.first }

    val values = mutableListOf<Triple<Int, String, JsonElement>>()
    val restText = typed.trim()
    if (marks.isEmpty() && restText.isNotEmpty() && isBuiltInCommand(entry.command) && entry.options.size == 1) {
        val option = entry.options.first()
        val coerced = coerceOption(option, restText)
        if (coerced == null) return SlashParseResult.Failure(invalidMessage(option))
        values.add(Triple(option.type, option.name, coerced))
    }
    marks.forEachIndexed { index, (_, valueStart, option) ->
        val end = marks.getOrNull(index + 1)?.first ?: typed.length
        val raw = typed.substring(valueStart, end).trim()
        if (raw.isEmpty()) return@forEachIndexed
        val coerced = coerceOption(option, raw) ?: return SlashParseResult.Failure(invalidMessage(option))
        values.add(Triple(option.type, option.name, coerced))
    }
    entry.options.filter { it.required }.forEach { option ->
        if (values.none { it.second == option.name }) {
            return SlashParseResult.Failure("Missing required option: ${option.name}")
        }
    }

    val leafOptions = values.map { (type, name, value) ->
        InteractionOption(type = type, name = name, value = value)
    }
    var options: List<InteractionOption> = leafOptions
    entry.path.asReversed().forEach { (type, name) ->
        options = listOf(InteractionOption(type = type, name = name, options = options))
    }
    return SlashParseResult.Success(SlashInvocation(entry, options))
}

private fun invalidMessage(option: ApplicationCommandOption): String =
    "Invalid value for ${option.name}: expected ${expected(option)}"

private fun expected(option: ApplicationCommandOption): String = when {
    !option.choices.isNullOrEmpty() -> "one of the choices"
    option.type == OPTION_STRING -> "text"
    option.type == OPTION_INTEGER -> "a whole number"
    option.type == OPTION_NUMBER -> "a number"
    option.type == OPTION_BOOLEAN -> "true or false"
    option.type == OPTION_USER || option.type == OPTION_CHANNEL ||
        option.type == OPTION_ROLE || option.type == OPTION_MENTIONABLE -> "a mention"
    else -> "a value this client can send"
}

fun coerceOption(option: ApplicationCommandOption, raw: String): JsonElement? {
    option.choices?.firstOrNull { choice ->
        choice.name.equals(raw, ignoreCase = true) || choice.value.toString().trim('"') == raw
    }?.let { return it.value }
    if (!option.choices.isNullOrEmpty()) return null

    return when (option.type) {
        OPTION_STRING -> JsonPrimitive(raw)
        OPTION_INTEGER -> raw.toLongOrNull()?.let(::JsonPrimitive)
        OPTION_NUMBER -> raw.toDoubleOrNull()?.let(::JsonPrimitive)
        OPTION_BOOLEAN -> when (raw.lowercase()) {
            "true", "yes", "on" -> JsonPrimitive(true)
            "false", "no", "off" -> JsonPrimitive(false)
            else -> null
        }
        OPTION_USER, OPTION_CHANNEL, OPTION_ROLE, OPTION_MENTIONABLE ->
            mentionId(raw)?.let(::JsonPrimitive)
        else -> null
    }
}

private fun mentionId(raw: String): String? {
    val inner = raw.removePrefix("<").removeSuffix(">")
    val digits = inner.trimStart('@', '#', '&', '!')
    return digits.takeIf { it.isNotEmpty() && it.all { char -> char.isDigit() } }
}

fun builtInCommands(
    guild: Guild?,
    channel: Channel?,
    member: Member?,
    userId: String?
): List<ApplicationCommand> {
    val inGuild = guild != null && channel?.guild_id != null
    fun can(permission: Permission): Boolean =
        inGuild && guild != null && channel != null && member != null &&
            PermissionHelper.hasPermission(member, guild, channel, permission, userId)

    val commands = mutableListOf<ApplicationCommand>()
    commands.add(textCommand(1, "shrug", required = false))
    commands.add(textCommand(2, "tableflip", required = false))
    commands.add(textCommand(3, "unflip", required = false))
    if (can(Permission.SEND_TTS_MESSAGES)) {
        commands.add(textCommand(4, "tts", required = true))
    }
    commands.add(textCommand(5, "me", required = true))
    commands.add(textCommand(6, "spoiler", required = true))
    commands.add(
        builtIn(
            7,
            "token",
            "Show your account token (private, requires confirmation)",
            listOf(option("confirm", OPTION_STRING, "Type CONFIRM to reveal your token locally", required = true))
        )
    )
    if (can(Permission.CHANGE_NICKNAME) || can(Permission.MANAGE_NICKNAMES)) {
        commands.add(
            builtIn(
                8,
                "nick",
                "Change your nickname",
                listOf(option("new_nick", OPTION_STRING, "The new nickname", required = false))
            )
        )
    }
    if (can(Permission.KICK_MEMBERS)) {
        commands.add(
            builtIn(
                11,
                "kick",
                "Kick a member from the server",
                listOf(
                    option("user", OPTION_USER, "Who to kick", required = true),
                    option("reason", OPTION_STRING, "Why they are kicked", required = false)
                )
            )
        )
    }
    if (can(Permission.BAN_MEMBERS)) {
        val deleteMessages = option(
            "delete_messages",
            OPTION_INTEGER,
            "How much message history to delete",
            required = true
        ).copy(
            choices = listOf(
                choice("Don't delete any", 0),
                choice("Previous hour", 3600),
                choice("Previous 6 hours", 6 * 3600),
                choice("Previous 12 hours", 12 * 3600),
                choice("Previous 24 hours", 24 * 3600),
                choice("Previous 3 days", 3 * 86400),
                choice("Previous 7 days", 7 * 86400)
            )
        )
        commands.add(
            builtIn(
                12,
                "ban",
                "Ban a member from the server",
                listOf(
                    option("user", OPTION_USER, "Who to ban", required = true),
                    deleteMessages,
                    option("reason", OPTION_STRING, "Why they are banned", required = false)
                )
            )
        )
    }
    if (can(Permission.MODERATE_MEMBERS)) {
        val duration = option(
            "duration",
            OPTION_INTEGER,
            "How long to time them out",
            required = true
        ).copy(
            choices = listOf(
                choice("60 seconds", 60),
                choice("5 minutes", 300),
                choice("10 minutes", 600),
                choice("1 hour", 3600),
                choice("1 day", 86400),
                choice("1 week", 7 * 86400)
            )
        )
        commands.add(
            builtIn(
                13,
                "timeout",
                "Time out a member",
                listOf(
                    option("user", OPTION_USER, "Who to time out", required = true),
                    duration,
                    option("reason", OPTION_STRING, "Why they are timed out", required = false)
                )
            )
        )
    }
    return commands
}

private fun textCommand(id: Int, name: String, required: Boolean): ApplicationCommand =
    builtIn(
        id,
        name,
        builtInDescription(name),
        listOf(option("message", OPTION_STRING, "The message", required = required))
    )

private fun builtIn(
    id: Int,
    name: String,
    description: String,
    options: List<ApplicationCommandOption>
): ApplicationCommand = ApplicationCommand(
    id = "builtin-$id",
    application_id = BUILT_IN_APPLICATION_ID,
    name = name,
    description = description,
    options = options
)

private fun builtInDescription(name: String): String = when (name) {
    "shrug" -> "Append a shrug to your message"
    "tableflip" -> "Flip a table"
    "unflip" -> "Put the table back"
    "tts" -> "Send a text-to-speech message"
    "me" -> "Send an action message"
    "spoiler" -> "Send a spoiler message"
    else -> name
}

private fun option(
    name: String,
    type: Int,
    description: String,
    required: Boolean
): ApplicationCommandOption = ApplicationCommandOption(
    type = type,
    name = name,
    description = description,
    required = required
)

private fun choice(name: String, value: Long): ApplicationCommandOptionChoice =
    ApplicationCommandOptionChoice(name, JsonPrimitive(value))
