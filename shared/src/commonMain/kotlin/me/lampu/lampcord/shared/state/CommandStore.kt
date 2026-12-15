package me.lampu.lampcord.shared.state

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.*
import me.lampu.lampcord.shared.api.GuildApi
import me.lampu.lampcord.shared.api.UserApi
import me.lampu.lampcord.shared.gateway.GatewayManager
import me.lampu.lampcord.shared.model.*
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.utils.getCurrentTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.random.Random

class CommandStore(
    private val guildApi: GuildApi,
    private val userApi: UserApi,
    private val restClient: me.lampu.lampcord.shared.api.RestClient,
    private val messageStore: MessageStore,
    private val userStore: UserStore,
    private val errorStore: AppErrorStore,
    private val gatewayManager: GatewayManager,
    private val scope: CoroutineScope
) {
    val availableCommands = mutableStateListOf<ApplicationCommand>()
    val availableApplications = mutableStateListOf<Application>()

    var activeCommand by mutableStateOf<ApplicationCommand?>(null)
    val commandOptions = mutableStateMapOf<String, JsonElement>()

    var selectedGroup by mutableStateOf<ApplicationCommandOption?>(null)
    var selectedSubCommand by mutableStateOf<ApplicationCommandOption?>(null)
    var activeOptionName by mutableStateOf<String?>(null)

    fun activateCommand(command: ApplicationCommand) {
        if (activeCommand?.id == command.id && activeCommand?.application_id == command.application_id) {
            activeOptionName = activeOptionName ?: firstFillableOptionName()
            return
        }
        activeCommand = command
        commandOptions.clear()
        resetSubCommand()
        activeOptionName = firstFillableOptionName()
    }

    fun syncActiveCommand(command: ApplicationCommand?) {
        if (command == null) {
            if (activeCommand != null) clearActiveCommand()
            return
        }
        activateCommand(command)
    }

    fun clearActiveCommand() {
        activeCommand = null
        commandOptions.clear()
        resetSubCommand()
        activeOptionName = null
    }

    fun setActiveOption(name: String?) {
        activeOptionName = name
    }

    fun updateOption(name: String, value: JsonElement?) {
        if (value == null) commandOptions.remove(name) else commandOptions[name] = value
    }

    fun isGroupSelected() = selectedGroup != null
    fun selectGroup(option: ApplicationCommandOption?) {
        selectedGroup = option
        selectedSubCommand = null
        activeOptionName = firstFillableOptionName()
    }
    fun selectSubCommand(option: ApplicationCommandOption?) {
        selectedSubCommand = option
        activeOptionName = firstFillableOptionName()
    }

    fun setCommands(commands: List<ApplicationCommand>, applications: List<Application>) {
        availableCommands.clear()
        availableCommands.addAll(commands)
        availableApplications.clear()
        availableApplications.addAll(applications)
    }

    fun mergeCommands(commands: List<ApplicationCommand>, applications: List<Application>) {
        val commandIds = availableCommands.map { it.id }.toMutableSet()
        commands.forEach { if (commandIds.add(it.id)) availableCommands.add(it) }
        val appIds = availableApplications.map { it.id }.toMutableSet()
        applications.forEach { if (appIds.add(it.id)) availableApplications.add(it) }
    }

    suspend fun loadUserCommandIndex() {
        val index = userApi.getCommandIndex() ?: return
        mergeCommands(index.application_commands, index.applications)
    }

    suspend fun loadChannelCommandIndex(channelId: String) {
        val index = guildApi.getChannelCommandIndex(channelId) ?: return
        mergeCommands(index.application_commands, index.applications)
    }

    fun availableBuiltInCommands(guild: Guild?, channel: Channel?): List<ApplicationCommand> {
        val user = userStore.currentUser.value
        val member = if (guild != null && user != null) userStore.getMember(guild.id, user.id) else null
        return builtInCommands(guild, channel, member, user?.id)
    }

    fun addEphemeralLocalMessage(channelId: String, content: String) {
        val now = kotlin.time.Clock.System.now().toString()
        val msg = Message(
            id = "local-${getCurrentTimeMillis()}-${Random.nextInt(100000, 999999)}",
            channel_id = channelId,
            author = userStore.currentUser.value,
            content = content,
            timestamp = now,
            flags = 64
        )
        messageStore.insertLocalMessage(channelId, msg)
    }

    fun resetSubCommand() {
        selectedGroup = null
        selectedSubCommand = null
    }

    fun leafOptions(): List<ApplicationCommandOption> {
        val cmd = activeCommand ?: return emptyList()
        val opts = selectedGroup?.options
            ?: selectedSubCommand?.options
            ?: cmd.options.orEmpty()
        return opts.filter { it.type != OPTION_SUB_COMMAND && it.type != OPTION_SUB_COMMAND_GROUP }
    }

    fun firstFillableOptionName(): String? = leafOptions().firstOrNull()?.name

    fun hasSubcommands(): Boolean {
        val cmd = activeCommand ?: return false
        return cmd.options.orEmpty().any { it.type == OPTION_SUB_COMMAND || it.type == OPTION_SUB_COMMAND_GROUP }
    }

    fun isCommandValid(): Boolean {
        val cmd = activeCommand ?: return false
        val hasSubs = cmd.options.orEmpty().any { it.type == OPTION_SUB_COMMAND || it.type == OPTION_SUB_COMMAND_GROUP }
        if (hasSubs && selectedSubCommand == null) return false
        return leafOptions().all { opt ->
            !opt.required || commandOptions[opt.name] != null
        }
    }

    fun buildInteractionOptions(): List<InteractionOption>? {
        val cmd = activeCommand ?: return null
        val leaf = leafOptions().mapNotNull { opt ->
            val value = commandOptions[opt.name] ?: return@mapNotNull null
            InteractionOption(type = opt.type, name = opt.name, value = value)
        }
        return when {
            selectedGroup != null && selectedSubCommand != null -> listOf(
                InteractionOption(type = OPTION_SUB_COMMAND_GROUP, name = selectedGroup!!.name, options = listOf(
                    InteractionOption(type = OPTION_SUB_COMMAND, name = selectedSubCommand!!.name, options = leaf)
                ))
            )
            selectedSubCommand != null -> listOf(
                InteractionOption(type = OPTION_SUB_COMMAND, name = selectedSubCommand!!.name, options = leaf)
            )
            else -> leaf.ifEmpty { null }
        }
    }

    fun sendInteraction(
        command: ApplicationCommand,
        guildId: String?,
        channelId: String,
        options: List<InteractionOption>? = null,
        channel: Channel? = null,
        currentUser: User? = null
    ) {
        if (isBuiltInCommand(command)) {
            val target = channel ?: return
            executeBuiltIn(command, options.orEmpty(), target, currentUser)
            return
        }
        scope.launch {
            val sent = guildApi.sendInteraction(
                InteractionRequest(
                    type = 2,
                    application_id = command.application_id,
                    guild_id = guildId,
                    channel_id = channelId,
                    session_id = gatewayManager.sessionId ?: "",
                    data = InteractionData(
                        id = command.id,
                        name = command.name,
                        type = command.type,
                        version = command.version,
                        options = options
                    ),
                    nonce = "${getCurrentTimeMillis()}${Random.nextInt(1000, 9999)}"
                )
            )
            if (!sent) errorStore.pushError("Failed to use /${command.name}.")
        }
    }

    fun trySendSlashCommand(
        text: String,
        channel: Channel,
        guild: Guild?,
        member: Member?,
        currentUser: User?
    ): Boolean {
        val entries = flattenCommandEntries(availableCommands) +
            flattenCommandEntries(builtInCommands(guild, channel, member, currentUser?.id))
        return when (val result = parseSlashCommand(text, entries)) {
            SlashParseResult.Unknown -> false
            is SlashParseResult.Failure -> {
                errorStore.pushError(result.message)
                true
            }
            is SlashParseResult.Success -> {
                val invocation = result.invocation
                if (isBuiltInCommand(invocation.entry.command)) {
                    executeBuiltIn(invocation.entry.command, invocation.options, channel, currentUser)
                } else {
                    sendInteraction(
                        command = invocation.entry.command,
                        guildId = guild?.id,
                        channelId = channel.id,
                        options = invocation.options,
                        channel = channel,
                        currentUser = currentUser
                    )
                }
                true
            }
        }
    }

    private fun executeBuiltIn(
        command: ApplicationCommand,
        options: List<InteractionOption>,
        channel: Channel,
        currentUser: User?
    ) {
        val values = options.associateBy { it.name }
        fun text(name: String): String =
            (values[name]?.value as? JsonPrimitive)?.content.orEmpty()
        fun number(name: String): Long = text(name).toLongOrNull() ?: 0L

        val message = text("message")
        val content = when (command.name) {
            "shrug" -> "$message ¯\\_(ツ)_/¯"
            "tableflip" -> "$message (╯°□°)╯︵ ┻━┻"
            "unflip" -> "$message ┬─┬ ノ( º _ ºノ)"
            "tts" -> message
            "me" -> "_${message}_"
            "spoiler" -> "||$message||"
            else -> null
        }
        if (content != null) {
            val user = currentUser ?: run {
                errorStore.pushError("You need to be signed in to send messages.")
                return
            }
            messageStore.sendMessage(
                channelId = channel.id,
                content = content.trim(),
                currentUser = user,
                guildId = channel.guild_id,
                tts = command.name == "tts"
            )
            return
        }

        if (command.name == "token") {
            val confirm = text("confirm").trim()
            if (confirm != "CONFIRM") {
                addEphemeralLocalMessage(
                    channel.id,
                    "Token was **not** revealed. Run `/token confirm:CONFIRM` to show it locally (ephemeral). Never share it."
                )
                return
            }
            val token = restClient.token?.takeIf { it.isNotBlank() }
                ?: Settings.shared.discordToken.takeIf { it.isNotBlank() }
            if (token.isNullOrBlank()) {
                addEphemeralLocalMessage(channel.id, "No token is currently stored.")
            } else {
                addEphemeralLocalMessage(
                    channel.id,
                    "⚠️ **Your account token (ephemeral, local only):**\n||`$token`||\nDo not share this. Anyone with it can control your account."
                )
            }
            return
        }

        val guildId = channel.guild_id ?: return
        val reason = text("reason").ifBlank { null }
        scope.launch {
            val succeeded = when (command.name) {
                "nick" -> guildApi.updateNickname(guildId, text("new_nick").ifBlank { null })
                "kick" -> {
                    val userId = text("user")
                    userId.isNotBlank() && guildApi.kickMember(guildId, userId, reason)
                }
                "ban" -> {
                    val userId = text("user")
                    userId.isNotBlank() &&
                        guildApi.banMember(guildId, userId, number("delete_messages"), reason)
                }
                "timeout" -> {
                    val userId = text("user")
                    userId.isNotBlank() &&
                        guildApi.timeoutMember(guildId, userId, number("duration"), reason)
                }
                else -> false
            }
            if (!succeeded) errorStore.pushError("Failed to run /${command.name}.")
        }
    }

    fun sendComponentInteraction(
        message: Message,
        customId: String,
        componentType: Int,
        values: List<String>? = null
    ) {
        val applicationId = message.interaction_metadata?.id?.let {
            // interaction_metadata doesn't carry application_id; fall back to message author for bots
            null
        }
        // For message components, Discord expects the application_id of the app that authored the message.
        val appId = message.application_id
            ?: message.author?.id?.takeIf { message.author.bot == true }
            ?: run {
                errorStore.pushError("Cannot use this component: missing application id.")
                return
            }
        val nonce = "${getCurrentTimeMillis()}${Random.nextInt(1000, 9999)}"
        scope.launch {
            val sent = guildApi.sendMessageComponentInteraction(
                MessageComponentInteractionRequest(
                    type = 3,
                    application_id = appId,
                    guild_id = message.guild_id,
                    channel_id = message.channel_id,
                    session_id = gatewayManager.sessionId ?: "",
                    data = MessageComponentInteractionData(
                        component_type = componentType,
                        custom_id = customId,
                        values = values
                    ),
                    nonce = nonce,
                    message_id = message.id,
                    message_flags = message.flags ?: 0
                )
            )
            if (!sent) errorStore.pushError("Failed to use this button/menu.")
        }
    }

    fun clear() {
        availableCommands.clear()
        availableApplications.clear()
        resetSubCommand()
    }
}
