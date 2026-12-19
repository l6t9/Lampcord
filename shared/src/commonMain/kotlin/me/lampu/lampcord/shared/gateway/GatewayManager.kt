package me.lampu.lampcord.shared.gateway

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import io.ktor.websocket.send
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import me.lampu.lampcord.shared.api.AuthApi
import me.lampu.lampcord.shared.api.RestClient
import me.lampu.lampcord.shared.model.Activity
import me.lampu.lampcord.shared.model.buildUpdatePresencePayload
import me.lampu.lampcord.shared.model.GatewayPayload
import me.lampu.lampcord.shared.model.MemberListUpdate
import me.lampu.lampcord.shared.model.Resume
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.AppVisibilityStore
import me.lampu.lampcord.shared.utils.Logging
import me.lampu.lampcord.shared.utils.NetworkMonitor
import me.lampu.lampcord.shared.utils.getCpuCoreCount
import me.lampu.lampcord.shared.utils.getCurrentTimeMillis
import me.lampu.lampcord.shared.utils.getDeviceName
import me.lampu.lampcord.shared.utils.getMemoryMemory
import me.lampu.lampcord.shared.utils.getOsSdkVersion
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.utils.randomUUID
import kotlin.concurrent.Volatile
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val SEND_WINDOW_MS = 60_000L
private const val SEND_LIMIT = 110
private const val MAX_QUEUE_SIZE = 500

private const val OP_DISPATCH = 0
private const val OP_HEARTBEAT = 1
private const val OP_IDENTIFY = 2
private const val OP_RESUME = 6
private const val OP_RECONNECT = 7
private const val OP_INVALID_SESSION = 9
private const val OP_HELLO = 10
private const val OP_HEARTBEAT_ACK = 11
private const val OP_GUILD_SUBSCRIPTIONS_BULK = 37
private const val OP_QOS_HEARTBEAT = 40
private const val OP_UPDATE_TIME_SPENT_SESSION_ID = 41

private const val MAX_RESUME_AGE_MS = 3 * 60 * 1000L

private const val QOS_VERSION = 31

private const val CLIENT_SESSION_LIFETIME_MS = 30 * 60 * 1000L

private const val CLIENT_HEARTBEAT_INTERVAL_MS = 15 * 60 * 1000L

private const val SUBSCRIPTION_FRAME_LIMIT = 15_360

private const val MAX_SUBSCRIBED_CHANNELS = 5

private fun closeCodeEndsSession(code: Int): Boolean =
    code == 4003 || code == 4004 || code == 4005 || code == 4007 ||
        code == 4009 || (code in 4010..4014)

private fun buildSubscriptionFrames(guilds: List<Pair<String, kotlinx.serialization.json.JsonObject>>): List<kotlinx.serialization.json.JsonObject> {
    val out = mutableListOf<kotlinx.serialization.json.JsonObject>()
    var current = mutableMapOf<String, kotlinx.serialization.json.JsonElement>()
    var size = 0
    for ((guildId, value) in guilds) {
        val item = kotlinx.serialization.json.buildJsonArray {
            add(JsonPrimitive(guildId)); add(value)
        }.toString().length
        if (size + item > SUBSCRIPTION_FRAME_LIMIT && current.isNotEmpty()) {
            out.add(buildJsonObject { put("subscriptions", kotlinx.serialization.json.JsonObject(current)) })
            current = mutableMapOf()
            size = 0
        }
        current[guildId] = value
        size += item
    }
    if (current.isNotEmpty()) {
        out.add(buildJsonObject { put("subscriptions", kotlinx.serialization.json.JsonObject(current)) })
    }
    return out
}

class GatewayManager(
    private val client: HttpClient,
    private val authApi: AuthApi,
    private val rest: RestClient,
    private val readStateStore: me.lampu.lampcord.shared.state.ReadStateStore? = null,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
) {
    private var session: DefaultClientWebSocketSession? = null
    private var connectionJob: Job? = null
    private val _events = MutableSharedFlow<GatewayPayload>(
        extraBufferCapacity = Int.MAX_VALUE
    )
    val events: SharedFlow<GatewayPayload> = _events.asSharedFlow()

    private val queue = ArrayDeque<GatewayPayload>()
    private val queueLock = Mutex()
    private val queueChannel = Channel<Unit>(Channel.CONFLATED)
    private val sendTimes = ArrayDeque<Long>()
    @Volatile private var authenticated = false

    private var heartbeatJob: Job? = null
    @Volatile private var awaitingHeartbeatAck = false
    @Volatile private var lastHeartbeatAckAt = 0L
    private var timeSpentJob: Job? = null
    private var foregroundJob: Job? = null
    private var helloTimeoutJob: Job? = null
    private var lastSequence: Int? = null
    var sessionId: String? = null
    private var resumeGatewayUrl: String? = null
    private var connectionToken: String? = null
    private var cachedGatewayUrl: String? = null

    private data class CachedGatewaySession(
        val sessionId: String,
        val lastSequence: Int,
        val resumeGatewayUrl: String?,
        val savedAtMs: Long
    )

    private val cachedSessionsLock = me.lampu.lampcord.shared.utils.PlatformLock()
    private val cachedSessions = LinkedHashMap<String, CachedGatewaySession>()

    private val qosState = QosState()
    private val qosLock = me.lampu.lampcord.shared.utils.PlatformLock()
    private var clientHeartbeatSession: ClientHeartbeatSession? = null
    private val clientLaunchId = randomUUID()
    private val launchSignature = (getCurrentTimeMillis() * 1_000_000L).toString()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private var reconnectAttempt = 0
    private val maxReconnectDelay = 30.seconds

    private val subscriptions = GuildSubscriptionsState()
    private val subscriptionsLock = me.lampu.lampcord.shared.utils.PlatformLock()

    private fun canResume(): Boolean = sessionId != null && lastSequence != null

    private fun clearSession() {
        sessionId = null
        lastSequence = null
        resumeGatewayUrl = null
    }

    private fun sessionUrls(defaultUrl: String): List<String> {
        val urls = mutableListOf<String>()
        if (canResume()) {
            resumeGatewayUrl?.takeIf { it.isNotBlank() }?.let { resume ->
                val url = if (!resume.contains('?')) {
                    val query = defaultUrl.substringAfter('?', "").takeIf { it.isNotEmpty() }?.let { "?$it" } ?: ""
                    resume.trimEnd('/') + query
                } else {
                    resume
                }
                if (url != defaultUrl) urls.add(url)
            }
        }
        urls.add(defaultUrl)
        return urls
    }

    fun suspendSessionForSwitch() {
        val token = connectionToken?.trim()
        val currentSessionId = sessionId
        val currentSeq = lastSequence
        if (!token.isNullOrEmpty() && !currentSessionId.isNullOrBlank() && currentSeq != null) {
            me.lampu.lampcord.shared.utils.platformSynchronized(cachedSessionsLock) {
                cachedSessions.remove(token)
                cachedSessions[token] = CachedGatewaySession(
                    sessionId = currentSessionId,
                    lastSequence = currentSeq,
                    resumeGatewayUrl = resumeGatewayUrl,
                    savedAtMs = getCurrentTimeMillis()
                )
                while (cachedSessions.size > 5) {
                    val oldest = cachedSessions.keys.firstOrNull() ?: break
                    cachedSessions.remove(oldest)
                }
            }
        }
        Logging.i("Gateway", "Disconnecting: account switch (session preserved)")
        destroy()
        me.lampu.lampcord.shared.utils.platformSynchronized(subscriptionsLock) { subscriptions.reset() }
        clearSession()
        connectionToken = null
    }

    fun forgetCachedSession(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) return
        me.lampu.lampcord.shared.utils.platformSynchronized(cachedSessionsLock) {
            cachedSessions.remove(clean)
        }
    }

    fun connect(token: String) {
        val cleanToken = token.trim()
        if (connectionToken != cleanToken) {
            val restored = me.lampu.lampcord.shared.utils.platformSynchronized(cachedSessionsLock) {
                cachedSessions.remove(cleanToken)
            }
            if (restored != null && getCurrentTimeMillis() - restored.savedAtMs <= MAX_RESUME_AGE_MS) {
                sessionId = restored.sessionId
                lastSequence = restored.lastSequence
                resumeGatewayUrl = restored.resumeGatewayUrl
                lastHeartbeatAckAt = restored.savedAtMs
                Logging.i("Gateway", "Restored cached session ${restored.sessionId} for fast RESUME")
            } else {
                clearSession()
                lastHeartbeatAckAt = 0L
            }
            connectionToken = cleanToken
        }
        destroy()
        Logging.i("Gateway", "Connecting to Discord Gateway...")
        connectionJob = scope.launch {
            clearQueues()
            try {
                val gatewayUrl = cachedGatewayUrl
                    ?: (authApi.getGatewayUrl()?.also { cachedGatewayUrl = it } ?: "wss://gateway.discord.gg")
                val defaultUrl = gatewayUrl.removeSuffix("/") + "/?v=9&encoding=json"

                val userAgent = when (val platform = getPlatformName()) {
                    "android" -> {
                        "Discord-Android/341200;RNA"
                    }
                    "ios" -> {
                        "Discord/105180 CFNetwork/1410.0.3 Darwin/22.4.0"
                    }
                    else -> {
                        val browserOsName = when (platform) {
                            "windows" -> "Windows NT 10.0; Win64; x64"
                            "linux" -> "X11; Linux x86_64"
                            "macos" -> "Macintosh; Intel Mac OS X 10_15_7"
                            else -> "X11; Linux x86_64"
                        }
                        "Mozilla/5.0 ($browserOsName) AppleWebKit/537.36 (KHTML, like Gecko) discord/0.0.398 Chrome/138.0.7204.251 Electron/37.6.0 Safari/537.36"
                    }
                }

                startHelloTimeout(token)

                var connected = false
                for (url in sessionUrls(defaultUrl)) {
                    try {
                        client.webSocket(
                            urlString = url,
                            request = {
                                header("User-Agent", userAgent)
                                header("Origin", "https://discord.com")
                                header("Accept-Language", "en-US,en;q=0.9")
                                header("Cache-Control", "no-cache")

                                timeout {
                                    socketTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                                }
                            }
                        ) {
                            Logging.i("Gateway", "WebSocket connected: $url")
                            connected = true
                            session = this
                            reconnectAttempt = 0
                            authenticated = false
                            awaitingHeartbeatAck = false
                            sendTimes.clear()
                            val sender = launch { drainQueue(this@webSocket) }

                            while (isActive) {
                                try {
                                    val frame = incoming.receive()
                                    if (frame is Frame.Text) {
                                        val payload = decodePayload(frame.readText()).also {
                                            it.authToken = cleanToken
                                        }
                                        lastSequence = payload.s ?: lastSequence
                                        handlePayload(payload, cleanToken)
                                        if (payload.op == OP_DISPATCH) _events.emit(payload)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: ClosedReceiveChannelException) {
                                    Logging.w("Gateway", "WebSocket terminated unexpectedly", e)
                                    val reason = withTimeoutOrNull(2.seconds) { closeReason.await() }
                                    handleClose(reason?.code?.toInt())
                                    when (reason?.code?.toInt()) {
                                        4003, 4004 -> {
                                            _events.emit(
                                                GatewayPayload(op = -1, t = "AUTH_FAILED").also {
                                                    it.authToken = token
                                                }
                                            )
                                            disconnect("auth failed ${reason.code}")
                                        }
                                    }
                                    break
                                } catch (e: Exception) {
                                    Logging.e("Gateway", "Error in WebSocket loop", e)
                                    break
                                }
                            }
                            sender.cancel()
                            val reason = withContext(NonCancellable) {
                                withTimeoutOrNull(1.seconds) { closeReason.await() }
                            }
                            handleClose(reason?.code?.toInt())
                            Logging.w("Gateway", "WebSocket closed: code=${reason?.code} reason=${reason?.message}")
                        }
                        break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (connected) throw e
                        Logging.w("Gateway", "Could not connect to $url: ${e.message}")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logging.e("Gateway", "Connection failed", e)
            } finally {
                Logging.i("Gateway", "Cleaning up connection...")
                session = null
                authenticated = false
                stopHeartbeat()
                stopForegroundWatcher()
                stopTimeSpentUpdates()
                stopHelloTimeout()

                if (isActive) {
                    reconnectAttempt++
                    val delay = (1.seconds * (1 shl (reconnectAttempt - 1).coerceAtMost(5))).coerceAtMost(maxReconnectDelay)
                    Logging.i("Gateway", "Reconnecting in $delay (attempt $reconnectAttempt)...")
                    delay(delay)
                    if (!NetworkMonitor.isOnline.value) {
                        Logging.i("Gateway", "Offline. Waiting for network...")
                        NetworkMonitor.isOnline.first { it }
                        reconnectAttempt = 0
                    }
                    connect(token)
                }
            }
        }
    }

    private fun handleClose(code: Int?) {
        if (code != null && closeCodeEndsSession(code)) {
            Logging.w("Gateway", "Close code $code ends the session; identifying fresh next time")
            clearSession()
        }
    }

    fun disconnect(reason: String = "requested") {
        Logging.i("Gateway", "Disconnecting: $reason")
        destroy()
    }

    private fun destroy() {
        connectionJob?.cancel()
        connectionJob = null
        session = null
        authenticated = false
        stopHeartbeat()
        stopForegroundWatcher()
        stopTimeSpentUpdates()
        stopHelloTimeout()
    }

    private suspend fun clearQueues() {
        queueLock.withLock {
            queue.clear()
        }
    }

    fun clearSubscriptions() {
        me.lampu.lampcord.shared.utils.platformSynchronized(subscriptionsLock) { subscriptions.reset() }
        clearSession()
        connectionToken = null
    }

    fun replaySubscriptions() {
        sendSubscriptionFrames(connectionOpen(fresh = false))
    }

    fun close() {
        destroy()
        clearSubscriptions()
        me.lampu.lampcord.shared.utils.platformSynchronized(cachedSessionsLock) {
            cachedSessions.clear()
        }
        scope.cancel()
    }

    private fun decodePayload(text: String): GatewayPayload {
        val payload = json.decodeFromString<GatewayPayload>(text)

        if (payload.t != "GUILD_MEMBER_LIST_UPDATE") return payload
        val data = payload.d ?: return payload

        val update = runCatching { json.decodeFromJsonElement<MemberListUpdate>(data) }.getOrNull() ?: return payload
        return payload.copy(d = null).also { it.decoded = update }
    }

    private fun enqueue(payload: GatewayPayload) {
        scope.launch {
            queueLock.withLock {
                queue.addLast(payload)
                while (queue.size > MAX_QUEUE_SIZE) {
                    val presenceIdx = queue.indexOfFirst { it.op == 3 }
                    queue.removeAt(if (presenceIdx >= 0) presenceIdx else 0)
                }
            }
            queueChannel.trySend(Unit)
        }
    }

    private suspend fun drainQueue(socket: DefaultClientWebSocketSession) {
        for (signal in queueChannel) {
            while (true) {
                val next = queueLock.withLock { if (authenticated) queue.removeFirstOrNull() else null }
                    ?: break
                awaitSendSlot()
                if (Logging.debugEnabled) Logging.d("Gateway", "send op=${next.op} window60s=${sendTimes.size}")
                try {
                    socket.send(json.encodeToString(next))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logging.e("Gateway", "Send failed for op ${next.op}", e)
                    return
                }
            }
        }
    }

    private suspend fun awaitSendSlot() {
        while (true) {
            val now = getCurrentTimeMillis()
            while (sendTimes.isNotEmpty() && now - sendTimes.first() >= SEND_WINDOW_MS) sendTimes.removeFirst()
            if (sendTimes.size < SEND_LIMIT) break
            val wait = SEND_WINDOW_MS - (now - sendTimes.first())
            Logging.w("Gateway", "Send budget exhausted, pausing ${wait}ms")
            delay(wait.milliseconds)
        }
        sendTimes.addLast(getCurrentTimeMillis())
    }

    private suspend fun handlePayload(payload: GatewayPayload, token: String) {
        when (payload.op) {
            OP_HELLO -> {
                stopHelloTimeout()
                val heartbeatInterval = payload.d?.jsonObject?.get("heartbeat_interval")?.jsonPrimitive?.let {
                    it.longOrNull ?: it.doubleOrNull?.toLong()
                } ?: 41250
                qosState.handleActiveStateChange(Qos.forForeground(AppVisibilityStore.isVisibleNow))
                startForegroundWatcher()
                startHeartbeat(heartbeatInterval)
                beginSession(token)
            }
            OP_DISPATCH -> {
                when (payload.t) {
                    "READY" -> {
                        val data = payload.d?.jsonObject
                        sessionId = data?.get("session_id")?.jsonPrimitive?.content
                        resumeGatewayUrl = data?.get("resume_gateway_url")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                        Logging.i("Gateway", "READY. Session: $sessionId")
                        markAuthenticated()
                        sendSubscriptionFrames(connectionOpen(fresh = true))
                        announceClientSessionIfChanged()
                        startTimeSpentUpdates()
                    }
                    "RESUMED" -> {
                        Logging.i("Gateway", "RESUMED session $sessionId at sequence $lastSequence")
                        markAuthenticated()
                        sendSubscriptionFrames(connectionOpen(fresh = false))
                        startTimeSpentUpdates()
                    }
                }
            }
            OP_HEARTBEAT -> {
                sendHeartbeat()
            }
            OP_RECONNECT -> {
                disconnect("server requested reconnect (op 7)")
                connect(token)
            }
            OP_INVALID_SESSION -> {
                val resumable = payload.d?.jsonPrimitive?.boolean ?: false
                Logging.w("Gateway", "Invalid session. Resumable: $resumable")
                authenticated = false
                if (!resumable) {
                    clearSession()
                }
                beginSession(token)
            }
            OP_HEARTBEAT_ACK -> {
                awaitingHeartbeatAck = false
                lastHeartbeatAckAt = getCurrentTimeMillis()
            }
        }
    }

    private suspend fun beginSession(token: String) {
        val young = canResume() &&
            (lastHeartbeatAckAt == 0L || getCurrentTimeMillis() - lastHeartbeatAckAt <= MAX_RESUME_AGE_MS)
        lastHeartbeatAckAt = getCurrentTimeMillis()
        if (young) {
            resume(token)
        } else {
            if (sessionId != null || lastSequence != null) {
                Logging.i("Gateway", "Session too old to resume; identifying fresh")
            }
            clearSession()
            identify(token)
        }
    }

    private val isDesktopClient: Boolean
        get() = getPlatformName() !in listOf("android", "ios")

    private fun startHeartbeat(intervalMs: Long) {
        Logging.d("Gateway", "Starting heartbeat every ${intervalMs}ms")
        heartbeatJob?.cancel()
        awaitingHeartbeatAck = false
        heartbeatJob = scope.launch {
            delay(Random.nextLong(intervalMs.coerceAtLeast(1)))
            while (isActive) {
                if (awaitingHeartbeatAck) {
                    Logging.w("Gateway", "Zombied connection (no heartbeat ack); closing")
                    session?.close(CloseReason(4000.toShort(), ""))
                    return@launch
                }
                sendHeartbeat()
                awaitingHeartbeatAck = true
                delay(intervalMs)
            }
        }
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private suspend fun sendHeartbeat() {
        val payload = if (isDesktopClient) {
            val qos = me.lampu.lampcord.shared.utils.platformSynchronized(qosLock) { qosState.consume() }
            GatewayPayload(
                op = OP_QOS_HEARTBEAT,
                d = buildJsonObject {
                    put("seq", lastSequence?.let { JsonPrimitive(it) } ?: JsonNull)
                    put("qos", qos?.let { qosToJson(it) } ?: JsonNull)
                }
            )
        } else {
            GatewayPayload(
                op = OP_HEARTBEAT,
                d = lastSequence?.let { JsonPrimitive(it) } ?: JsonNull
            )
        }
        sendNow(payload)
    }

    fun sendExpeditedHeartbeat() {
        scope.launch {
            sendHeartbeat()
        }
    }

    private fun startForegroundWatcher() {
        if (!isDesktopClient) return
        foregroundJob?.cancel()
        foregroundJob = scope.launch {
            AppVisibilityStore.isVisible.collect { foregrounded ->
                val sendNow = me.lampu.lampcord.shared.utils.platformSynchronized(qosLock) {
                    qosState.handleActiveStateChange(Qos.forForeground(foregrounded))
                }
                if (sendNow && authenticated) {
                    sendHeartbeat()
                }
            }
        }
    }

    private fun stopForegroundWatcher() {
        foregroundJob?.cancel()
        foregroundJob = null
    }

    private fun markAuthenticated() {
        authenticated = true
        queueChannel.trySend(Unit)
    }

    private fun startHelloTimeout(token: String) {
        helloTimeoutJob?.cancel()
        helloTimeoutJob = scope.launch {
            delay(20.seconds)
            disconnect("no HELLO within 20s")
            connect(token)
        }
    }

    private fun stopHelloTimeout() {
        helloTimeoutJob?.cancel()
        helloTimeoutJob = null
    }

    private class ClientHeartbeatSession(
        val uuid: String,
        val createdMs: Long,
        var lastUsedMs: Long
    ) {
        fun expired(nowMs: Long): Boolean = lastUsedMs + CLIENT_SESSION_LIFETIME_MS <= nowMs
    }

    private fun touchClientSession(active: Boolean): Pair<ClientHeartbeatSession?, Boolean> {
        val now = getCurrentTimeMillis()
        val current = clientHeartbeatSession
        if (!active) {
            if (current != null && current.expired(now)) {
                clientHeartbeatSession = null
            }
            return null to false
        }
        if (current == null || current.expired(now)) {
            val fresh = ClientHeartbeatSession(randomUUID(), now, now)
            clientHeartbeatSession = fresh
            return fresh to true
        }
        current.lastUsedMs = now
        return current to false
    }

    private fun startTimeSpentUpdates() {
        timeSpentJob?.cancel()
        timeSpentJob = scope.launch {
            while (isActive) {
                delay(CLIENT_HEARTBEAT_INTERVAL_MS)
                if (!AppVisibilityStore.isVisibleNow) continue
                val (session, changed) = touchClientSession(true)
                if (session != null && changed) {
                    enqueueClientSessionAnnouncement(session)
                    if (isDesktopClient) sendHeartbeat()
                }
            }
        }
    }

    private fun stopTimeSpentUpdates() {
        timeSpentJob?.cancel()
        timeSpentJob = null
    }

    private fun announceClientSessionIfChanged() {
        val (session, changed) = touchClientSession(true)
        if (session != null && changed) {
            enqueueClientSessionAnnouncement(session)
        }
    }

    private fun enqueueClientSessionAnnouncement(session: ClientHeartbeatSession) {
        val payload = GatewayPayload(
            op = OP_UPDATE_TIME_SPENT_SESSION_ID,
            d = buildJsonObject {
                put("initialization_timestamp", JsonPrimitive(session.createdMs))
                put("session_id", JsonPrimitive(session.uuid))
                put("client_launch_id", JsonPrimitive(clientLaunchId))
            }
        )
        enqueue(payload)
    }

    private suspend fun resume(token: String) {
        val id = sessionId ?: return identify(token)
        val seq = lastSequence ?: return identify(token)
        Logging.i("Gateway", "Resuming session $id at sequence $seq")
        val resume = Resume(
            token = token,
            session_id = id,
            seq = seq
        )
        val payload = GatewayPayload(op = OP_RESUME, d = json.encodeToJsonElement(resume))
        sendNow(payload)
    }

    private suspend fun identify(token: String) {
        Logging.i("Gateway", "Identifying...")
        val platform = getPlatformName()
        val isMobile = platform == "android" || platform == "ios"

        val heartbeatSessionId = touchClientSession(true)?.first?.uuid ?: clientHeartbeatSession?.uuid ?: randomUUID()

        val properties = buildMap {
            if (isMobile) {
                put("os", JsonPrimitive(if (platform == "android") "Android" else "iOS"))
                put("browser", JsonPrimitive(if (platform == "android") "Discord Android" else "Discord iOS"))
                put("device", JsonPrimitive(getDeviceName()))
            } else {
                put("os", JsonPrimitive(platform.replaceFirstChar { it.uppercase() }))
                put("browser", JsonPrimitive("Discord Client"))
                put("device", JsonPrimitive(""))
            }
            put("system_locale", JsonPrimitive("en-US"))
            put("has_client_mods", JsonPrimitive(false))
            put("client_version", JsonPrimitive(if (isMobile) "341.0 - rn" else "0.0.398"))
            put("release_channel", JsonPrimitive("stable"))
            put("device_vendor_id", JsonPrimitive(rest.vendorId))
            put("design_id", JsonPrimitive(if (isMobile) 2 else 0))
            put("browser_user_agent", JsonPrimitive(""))
            put("browser_version", JsonPrimitive(if (isMobile) "" else "37.6.0"))
            put("os_version", JsonPrimitive(getOsSdkVersion()))
            put("client_build_number", JsonPrimitive(if (isMobile) 6081 else 575562))
            put("client_event_source", JsonNull)
            put("client_launch_id", JsonPrimitive(clientLaunchId))
            put("launch_signature", JsonPrimitive(launchSignature))
            put("client_heartbeat_session_id", JsonPrimitive(heartbeatSessionId))
            put("client_app_state", JsonPrimitive(if (AppVisibilityStore.isVisibleNow) "focused" else "unfocused"))
            put("accessibility_features", JsonPrimitive(0))
            put("accessibility_support_enabled", JsonPrimitive(false))
            put("client_performance_cpu", JsonPrimitive(getCpuCoreCount()))
            put("client_performance_memory", JsonPrimitive(getMemoryMemory()))
            put("cpu_core_count", JsonPrimitive(getCpuCoreCount()))
            put("is_fast_connect", JsonPrimitive(false))
            put("gateway_connect_reasons", JsonPrimitive("AppSkeleton"))
            put("installation_id", JsonPrimitive(Settings.shared.installationId))
        }

        val d = buildJsonObject {
            put("token", JsonPrimitive(token))
            put("capabilities", JsonPrimitive(1_734_653))
            put("properties", buildJsonObject { properties.forEach { (k, v) -> put(k, v) } })
            put("presence", buildJsonObject {
                put("status", JsonPrimitive("unknown"))
                put("since", JsonPrimitive(0))
                put("activities", buildJsonArray { })
                put("afk", JsonPrimitive(false))
            })
            put("compress", JsonPrimitive(false))
            put("client_state", buildJsonObject {
                put("guild_versions", buildJsonObject { })
            })
        }
        val payload = GatewayPayload(op = OP_IDENTIFY, d = d)
        sendNow(payload)
    }

    suspend fun sendPayload(payload: GatewayPayload) {
        enqueue(payload)
    }

    fun requestGuildMembers(
        guildId: String,
        query: String? = null,
        userIds: List<String>? = null,
        limit: Int = 100
    ) {
        val payload = GatewayPayload(
            op = 8,
            d = buildJsonObject {
                put("guild_id", JsonPrimitive(guildId))
                query?.let { put("query", it) }
                userIds?.let { ids ->
                    put("user_ids", buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } })
                }
                put("limit", limit)
                put("presences", true)
            }
        )
        enqueue(payload)
    }

    private suspend fun sendNow(payload: GatewayPayload) {
        val socket = session
        if (socket != null) {
            socket.send(json.encodeToString(payload))
            return
        }
        Logging.w("Gateway", "No active session for op ${payload.op}; scheduling retry")
        enqueue(payload)
    }

    fun updatePresence(status: String?, activities: List<Activity>?) {
        val payload = GatewayPayload(
            op = 3,
            d = buildUpdatePresencePayload(status, activities, json)
        )
        enqueue(payload)
    }

    private class GuildSubscriptionsState {
        val typing = mutableSetOf<String>()
        val threads = mutableSetOf<String>()
        val activities = mutableSetOf<String>()

        val channels = mutableMapOf<String, MutableList<Pair<String, List<List<Int>>>>>()

        val threadMemberLists = mutableMapOf<String, LinkedHashSet<String>>()

        val subscribed = mutableListOf<String>()

        val pending = LinkedHashMap<String, kotlinx.serialization.json.JsonObject>()

        var selectedGuild: String? = null
        var selectedChannel: String? = null
        var membersVisible = false

        fun reset() {
            typing.clear()
            threads.clear()
            activities.clear()
            channels.clear()
            threadMemberLists.clear()
            subscribed.clear()
            pending.clear()
            selectedGuild = null
            selectedChannel = null
            membersVisible = false
        }

        fun enqueueDelta(guildId: String, key: String, value: kotlinx.serialization.json.JsonElement) {
            val map = pending[guildId]?.toMutableMap() ?: mutableMapOf()
            map[key] = value
            pending[guildId] = kotlinx.serialization.json.JsonObject(map)
        }

        fun channelsJson(guildId: String): kotlinx.serialization.json.JsonObject = buildJsonObject {
            channels[guildId]?.forEach { (channelId, ranges) ->
                put(channelId, buildJsonArray {
                    ranges.forEach { range ->
                        add(buildJsonArray {
                            add(JsonPrimitive(range[0]))
                            add(JsonPrimitive(range[1]))
                        })
                    }
                })
            }
        }

        fun subscribeToGuild(guildId: String) {
            if (typing.add(guildId)) enqueueDelta(guildId, "typing", JsonPrimitive(true))
            if (activities.add(guildId)) enqueueDelta(guildId, "activities", JsonPrimitive(true))
            if (threads.add(guildId)) enqueueDelta(guildId, "threads", JsonPrimitive(true))
        }

        fun subscribeChannel(guildId: String, channelId: String, ranges: List<List<Int>>): Boolean {
            val list = channels.getOrPut(guildId) { mutableListOf() }
            val existing = list.indexOfFirst { it.first == channelId }
            if (existing >= 0) {
                val (_, current) = list.removeAt(existing)
                if (current == ranges) {
                    list.add(0, channelId to current)
                    return false
                }
            }
            list.removeAll { it.first == channelId }
            list.add(0, channelId to ranges)
            while (list.size > MAX_SUBSCRIBED_CHANNELS) list.removeAt(list.size - 1)
            enqueueDelta(guildId, "channels", channelsJson(guildId))
            return true
        }

        fun subscribeThreadMemberList(guildId: String, channelId: String): Boolean {
            val set = threadMemberLists.getOrPut(guildId) { LinkedHashSet() }
            if (!set.add(channelId)) return false
            enqueueDelta(guildId, "thread_member_lists", buildJsonArray {
                set.forEach { add(JsonPrimitive(it)) }
            })
            return true
        }

        fun full(guildId: String): kotlinx.serialization.json.JsonObject = buildJsonObject {
            put("typing", JsonPrimitive(guildId in typing))
            put("threads", JsonPrimitive(guildId in threads))
            put("activities", JsonPrimitive(guildId in activities))
            put("members", buildJsonArray { })
            put("member_updates", JsonPrimitive(false))
            put("channels", channelsJson(guildId))
            put("thread_member_lists", buildJsonArray {
                threadMemberLists[guildId]?.forEach { add(JsonPrimitive(it)) }
            })
        }

        fun clearWithoutFlushing(guildId: String) {
            subscribed.remove(guildId)
            pending.remove(guildId)
            channels.remove(guildId)
            threadMemberLists.remove(guildId)
            typing.remove(guildId)
            threads.remove(guildId)
            activities.remove(guildId)
        }

        fun flush(): List<kotlinx.serialization.json.JsonObject> {
            val pendingGuilds = pending.keys.toList()
            pendingGuilds.forEach { guildId ->
                if (guildId !in subscribed) subscribed.add(guildId)
            }
            val entries = pending.entries.map { (guildId, delta) -> guildId to delta }
            pending.clear()
            return buildSubscriptionFrames(entries)
        }

        fun connectionOpen(fresh: Boolean): List<kotlinx.serialization.json.JsonObject> {
            if (fresh) {
                val keep = selectedGuild
                subscribed.toList().forEach { guildId ->
                    if (guildId != keep) clearWithoutFlushing(guildId)
                }
            }
            val guild = selectedGuild
            val channel = selectedChannel
            if (guild != null && channel != null) {
                subscribeToGuild(guild)
                if (membersVisible) {
                    subscribeChannel(guild, channel, listOf(listOf(0, 99)))
                }
            } else if (guild != null) {
                subscribeToGuild(guild)
            }
            val full = subscribed.map { guildId -> guildId to full(guildId) }
            return buildSubscriptionFrames(full) + flush()
        }
    }

    fun sendSubscription(guildId: String) {
        val frames = me.lampu.lampcord.shared.utils.platformSynchronized(subscriptionsLock) {
            subscriptions.selectedGuild = guildId
            subscriptions.subscribeToGuild(guildId)
            subscriptions.flush()
        }
        sendSubscriptionFrames(frames)
    }

    fun selectChannel(guildId: String, channelId: String) {
        val frames = me.lampu.lampcord.shared.utils.platformSynchronized(subscriptionsLock) {
            subscriptions.selectedGuild = guildId
            subscriptions.selectedChannel = channelId
            subscriptions.subscribeToGuild(guildId)
            if (subscriptions.membersVisible) {
                subscriptions.subscribeChannel(guildId, channelId, listOf(listOf(0, 99)))
            }
            subscriptions.flush()
        }
        sendSubscriptionFrames(frames)
    }

    fun sendLazyRequest(guildId: String, channelId: String, listId: String, ranges: List<List<Int>>, isThread: Boolean = false) {
        val frames = me.lampu.lampcord.shared.utils.platformSynchronized(subscriptionsLock) {
            subscriptions.selectedGuild = guildId
            subscriptions.selectedChannel = channelId
            subscriptions.membersVisible = true
            if (isThread) {
                subscriptions.subscribeThreadMemberList(guildId, channelId)
            } else {
                subscriptions.subscribeChannel(guildId, channelId, ranges)
            }
            subscriptions.flush()
        }
        sendSubscriptionFrames(frames)
    }

    private fun sendSubscriptionFrames(frames: List<kotlinx.serialization.json.JsonObject>) {
        if (frames.isEmpty()) return
        if (!authenticated) return
        frames.forEach { subscriptionsPayload ->
            enqueue(GatewayPayload(op = OP_GUILD_SUBSCRIPTIONS_BULK, d = subscriptionsPayload))
        }
    }

    private fun connectionOpen(fresh: Boolean): List<kotlinx.serialization.json.JsonObject> =
        me.lampu.lampcord.shared.utils.platformSynchronized(subscriptionsLock) { subscriptions.connectionOpen(fresh) }

    fun sendVoiceStateUpdate(guildId: String?, channelId: String?, selfMute: Boolean = false, selfDeaf: Boolean = false, selfVideo: Boolean = false) {
        val payload = GatewayPayload(
            op = 4,
            d = buildJsonObject {
                put("guild_id", guildId?.toLongOrNull())
                put("channel_id", channelId?.toLongOrNull())
                put("self_mute", JsonPrimitive(selfMute))
                put("self_deaf", JsonPrimitive(selfDeaf))
                put("self_video", JsonPrimitive(selfVideo))
            }
        )
        enqueue(payload)
    }

    private data class Qos(val active: Boolean, val reasons: List<String>) {
        companion object {
            fun forForeground(foregrounded: Boolean): Qos =
                if (foregrounded) Qos(true, listOf("foregrounded")) else Qos(false, emptyList())
        }
    }

    private fun qosToJson(qos: Qos): kotlinx.serialization.json.JsonObject = buildJsonObject {
        put("active", JsonPrimitive(qos.active))
        put("ver", JsonPrimitive(QOS_VERSION))
        put("reasons", buildJsonArray { qos.reasons.forEach { add(JsonPrimitive(it)) } })
    }

    private class QosState {
        var current: Qos? = null
        var upcoming: Qos? = null

        fun handleActiveStateChange(change: Qos): Boolean {
            val wasInactive = current?.active != true
            val sendNow = change.active && wasInactive
            val base = current ?: change
            current = if (change.active) {
                Qos(true, (base.reasons + change.reasons).distinct().sorted())
            } else {
                base
            }
            upcoming = change
            return sendNow
        }

        fun consume(): Qos? {
            val sent = current
            upcoming?.let { current = it }
            upcoming = null
            return sent
        }
    }
}
