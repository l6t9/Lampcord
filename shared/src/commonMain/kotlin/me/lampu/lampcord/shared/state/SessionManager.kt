package me.lampu.lampcord.shared.state

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.lampu.lampcord.shared.api.AuthApi
import me.lampu.lampcord.shared.gateway.GatewayManager
import me.lampu.lampcord.shared.utils.Logging
import me.lampu.lampcord.shared.gateway.VoiceGatewayManager
import me.lampu.lampcord.shared.api.ForgotPasswordResult
import me.lampu.lampcord.shared.auth.PasskeyProvider
import me.lampu.lampcord.shared.auth.PasskeyResult
import me.lampu.lampcord.shared.model.LoginRequest
import me.lampu.lampcord.shared.model.LoginResponse
import me.lampu.lampcord.shared.model.MFALoginRequest
import me.lampu.lampcord.shared.notifications.MessageNotifier
import me.lampu.lampcord.shared.notifications.PushTokenRegistrar
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.update.UpdateManager

class SessionManager(
    val gatewayManager: GatewayManager,
    val voiceGatewayManager: VoiceGatewayManager,
    val authApi: AuthApi,
    val navigationStore: NavigationStore,
    val tokenStore: TokenStore,
    val userStore: UserStore,
    val gatewayHandler: GatewayHandler,
    val entityStore: EntityStore,
    val readStateStore: ReadStateStore,
    val userGuildSettingsStore: UserGuildSettingsStore,
    val presenceStore: PresenceStore,
    val relationshipStore: RelationshipStore,
    val guildStore: GuildStore,
    val memberListStore: MemberListStore,
    val messageStore: MessageStore,
    val typingStore: TypingStore,
    val commandStore: CommandStore,
    val voiceStore: VoiceStore,
    val updateManager: UpdateManager,
    val themeStore: ThemeStore,
    val pushTokenRegistrar: PushTokenRegistrar? = null,
    private val notifier: MessageNotifier? = null,
    private val notificationStore: NotificationStore? = null,
    private val selectionStore: SelectionStore? = null,
    private val profileStore: ProfileStore? = null,
    private val searchStore: SearchStore? = null,
    private val autocompleteStore: AutocompleteStore? = null,
    private val mentionsStore: MentionsStore? = null,
    private val appErrorStore: AppErrorStore? = null,
    private val settingsStore: SettingsStore? = null
) {
    private val scope = CoroutineScope(
        SupervisorJob() +
            Dispatchers.Main +
            CoroutineExceptionHandler { _, throwable ->
                me.lampu.lampcord.shared.utils.Logging.e(
                    tag = "SessionManager",
                    message = "Uncaught exception in session scope",
                    throwable = throwable
                )
            }
    )

    private var loginFingerprint: String? = null

    init {
        scope.launch {

            gatewayManager.events.collect { payload ->
                try {
                    val currentToken = Settings.shared.discordToken.trim()
                    if (payload.op == -1 && payload.t == "AUTH_FAILED") {
                        if (payload.authToken == null || payload.authToken == currentToken) {
                            logout(currentToken)
                        }
                    } else if (payload.authToken != null && payload.authToken != currentToken) {
                        // Drop stale gateway events emitted by a previous account's WebSocket.
                        return@collect
                    } else {
                        withContext(Dispatchers.Default) {
                            gatewayHandler.handleGatewayEvent(payload)
                        }
                    }
                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    me.lampu.lampcord.shared.utils.Logging.e(
                        tag = "SessionManager",
                        message = "Failed to handle gateway event ${payload.op}:${payload.t}",
                        throwable = e
                    )
                }
            }
        }

        scope.launch {
            authApi.rest.unauthorizedEvents.collect { failedToken ->
                if (failedToken.isNotBlank() && failedToken == Settings.shared.discordToken.trim()) {
                    logout(failedToken)
                }
            }
        }

        val savedToken = Settings.shared.discordToken
        if (savedToken.isNotBlank()) connect(savedToken)
    }

    fun hasActiveSession(): Boolean = Settings.shared.discordToken.isNotBlank()

    fun activeAccountId(): String? =
        userStore.currentUser.value?.id ?: tokenStore.userIdForToken(Settings.shared.discordToken)

    fun connect(token: String, restoreCachedUserId: String? = null) {
        authApi.setToken(token)
        Settings.shared.discordToken = token
        loginFingerprint = null
        val targetUserId = restoreCachedUserId ?: tokenStore.userIdForToken(token)
        targetUserId?.let { notificationStore?.clearBackgroundAccount(it) }
        if (RustCoreMode.enabled) {
            Logging.i("SessionManager", "RustCoreMode enabled; skipping Kotlin gateway connect")
            navigationStore.isConnecting = false
            return
        }
        val restored = targetUserId?.let { gatewayHandler.restoreCachedReady(it) } == true
        if (!restored) {
            navigationStore.isConnecting = true
        }
        gatewayManager.connect(token)
        syncPushRegistrations()
    }

    fun disconnect(
        unregisterPush: Boolean = true,
        clearNotifications: Boolean = true,
        preserveGatewaySession: Boolean = false
    ) {
        val currentToken = Settings.shared.discordToken.trim()
        // Must run before the session token is cleared so the DELETE carries valid auth.
        if (unregisterPush && currentToken.isNotEmpty()) {
            pushTokenRegistrar?.unregister(currentToken)
        }
        if (clearNotifications) {
            notifier?.dismissAllNotifications()
        }
        voiceStore.disconnectFromVoice()
        if (preserveGatewaySession) {
            gatewayManager.suspendSessionForSwitch()
        } else {
            gatewayManager.disconnect()
        }
        navigationStore.isConnected = false
        navigationStore.isConnecting = false
        authApi.setToken(null)
        Settings.shared.discordToken = ""
        clearAllStores(resetGatewaySession = !preserveGatewaySession)
    }

    fun shutdown() {
        disconnect(unregisterPush = false)
        gatewayHandler.clearAllCachedReady()
        gatewayManager.close()
        voiceGatewayManager.close()
        updateManager.close()
        themeStore.close()
        authApi.rest.closeClient()
        scope.cancel()
    }

    fun signOut() {
        val token = Settings.shared.discordToken.trim()
        val userId = activeAccountId()
        disconnect(unregisterPush = true, clearNotifications = true)
        userId?.let {
            notificationStore?.clearBackgroundAccount(it)
            gatewayHandler.clearCachedReady(it)
        }
        if (token.isNotEmpty()) {
            gatewayManager.forgetCachedSession(token)
            tokenStore.removeAccount(token)
            scope.launch { authApi.logoutRemote(token) }
        }
        syncPushRegistrations()
    }

    fun switchAccountById(userId: String): Boolean {
        val token = tokenStore.tokenForUser(userId) ?: return false
        val currentToken = Settings.shared.discordToken.trim()
        if (currentToken == token.trim() && (navigationStore.isConnected || navigationStore.isConnecting)) {
            notificationStore?.clearBackgroundAccount(userId)
            return true
        }
        switchAccount(token, targetUserId = userId)
        notificationStore?.clearBackgroundAccount(userId)
        return true
    }

    internal fun switchAccount(token: String, targetUserId: String? = null) {
        val keepBackgroundPush = Settings.shared.backgroundAccountNotifications
        disconnect(
            unregisterPush = !keepBackgroundPush,
            clearNotifications = !keepBackgroundPush,
            preserveGatewaySession = true
        )
        connect(token, restoreCachedUserId = targetUserId)
    }

    fun syncPushRegistrations(fcmToken: String? = null) {
        val registrar = pushTokenRegistrar ?: return
        val activeToken = Settings.shared.discordToken.trim()
        val savedTokens = tokenStore.allTokens()
        if (activeToken.isEmpty() && savedTokens.isEmpty()) return

        if (Settings.shared.backgroundAccountNotifications) {
            val all = buildList {
                if (activeToken.isNotEmpty()) add(activeToken)
                addAll(savedTokens)
            }.distinct()
            if (all.isNotEmpty()) registrar.registerAll(all, fcmToken)
        } else {
            if (activeToken.isNotEmpty()) {
                registrar.register(activeToken, fcmToken)
            }
            val backgroundTokens = savedTokens.filter { it != activeToken }
            if (backgroundTokens.isNotEmpty()) {
                registrar.unregisterAll(backgroundTokens)
            }
            notificationStore?.clearAllBackgroundAccounts()
        }
    }

    fun onPushTokenRefreshed(fcmToken: String) {
        if (fcmToken.isBlank()) return
        if (!hasActiveSession() && !tokenStore.hasAccounts()) return
        syncPushRegistrations(fcmToken)
    }

    fun logout(token: String) {
        val cleanToken = token.trim()
        val userId = tokenStore.userIdForToken(cleanToken)
        if (cleanToken.isNotEmpty()) {
            pushTokenRegistrar?.unregister(cleanToken)
            gatewayManager.forgetCachedSession(cleanToken)
        }
        tokenStore.removeAccount(cleanToken)
        userId?.let {
            notificationStore?.clearBackgroundAccount(it)
            gatewayHandler.clearCachedReady(it)
        }
        if (Settings.shared.discordToken.trim() == cleanToken) {
            disconnect(unregisterPush = false)
        }
    }

    private fun clearAllStores(resetGatewaySession: Boolean = true) {
        if (resetGatewaySession) {
            gatewayManager.clearSubscriptions()
        }
        navigationStore.clear()
        selectionStore?.clear()
        entityStore.clear()
        readStateStore.clear()
        userGuildSettingsStore.clear()
        presenceStore.clear()
        userStore.clear()
        relationshipStore.clear()
        guildStore.clear()
        memberListStore.clear()
        messageStore.clear()
        typingStore.clear()
        commandStore.clear()
        voiceStore.clear()
        profileStore?.clear()
        searchStore?.clear()
        autocompleteStore?.clear()
        mentionsStore?.clear()
        appErrorStore?.clear()
        settingsStore?.userSettings = null
    }

    private suspend fun loginFlowFingerprint(): String {
        loginFingerprint?.takeIf { it.isNotEmpty() }?.let { return it }
        val fingerprint = authApi.getFingerprint() ?: ""
        loginFingerprint = fingerprint
        return fingerprint
    }

    suspend fun login(email: String, pass: String, undelete: Boolean = false): LoginResponse? {
        val fingerprint = loginFlowFingerprint()
        return authApi.login(LoginRequest(login = email, password = pass, undelete = undelete), fingerprint)
    }

    suspend fun sendMfaSms(ticket: String): Result<String> =
        authApi.sendMfaSms(ticket, loginFlowFingerprint())

    suspend fun verifyLoginPhone(phone: String, code: String): Result<String> =
        authApi.verifyPhoneForLogin(phone, code, loginFlowFingerprint())

    suspend fun resendLoginPhoneCode(phone: String): Result<Unit> =
        authApi.resendPhoneCode(phone, loginFlowFingerprint())

    suspend fun authorizeLoginIp(token: String): Result<Unit> =
        authApi.authorizeIp(token, loginFlowFingerprint())

    suspend fun forgotPassword(login: String): ForgotPasswordResult =
        authApi.forgotPassword(login, loginFlowFingerprint())

    suspend fun verifyMFA(
        code: String,
        ticket: String,
        type: String,
        loginInstanceId: String? = null
    ): LoginResponse? {
        val fingerprint = loginFlowFingerprint()
        val request = MFALoginRequest(code = code, ticket = ticket, login_instance_id = loginInstanceId)
        return authApi.loginMFA(request, fingerprint, type)
    }

    fun isPasskeySupported(): Boolean = PasskeyProvider.isSupported()

    suspend fun loginWithPasskey(): LoginResponse? {
        val fingerprint = loginFlowFingerprint()
        val start = authApi.startPasswordlessLogin(fingerprint).getOrElse { e ->
            return LoginResponse(message = e.message ?: "Could not start passkey login.")
        }
        val challenge = start.challenge ?: return LoginResponse(message = "Discord did not return a passkey challenge.")
        val ticket = start.ticket ?: return LoginResponse(message = "Discord did not return a passkey ticket.")
        return when (val result = PasskeyProvider.authenticate(challenge)) {
            is PasskeyResult.Success -> authApi.finishPasswordlessLogin(ticket, result.responseJson, fingerprint)
            PasskeyResult.Cancelled -> LoginResponse(captchaCancelled = true)
            is PasskeyResult.Failure -> LoginResponse(message = result.message)
            PasskeyResult.Unsupported -> LoginResponse(message = "Passkeys are not supported on this device.")
        }
    }

    suspend fun verifyMfaPasskey(ticket: String, challenge: String, loginInstanceId: String? = null): LoginResponse? {
        val fingerprint = loginFlowFingerprint()
        return when (val result = PasskeyProvider.authenticate(challenge)) {
            is PasskeyResult.Success -> verifyMFA(result.responseJson, ticket, "webauthn", loginInstanceId)
            PasskeyResult.Cancelled -> LoginResponse(captchaCancelled = true)
            is PasskeyResult.Failure -> LoginResponse(message = result.message)
            PasskeyResult.Unsupported -> LoginResponse(message = "Passkeys are not supported on this device.")
        }
    }
}
