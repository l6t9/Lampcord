package me.lampu.lampcord

import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.UserApi
import me.lampu.lampcord.shared.notifications.PushTokenRegistrar
import me.lampu.lampcord.shared.utils.Logging

@Suppress("DEPRECATION")
class AndroidPushTokenRegistrar(
    private val userApi: UserApi
) : PushTokenRegistrar {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var lastToken: String? = null
    @Volatile
    private var lastSyncedSignature: String? = null

    override fun register(authToken: String, fcmToken: String?) {
        registerAll(listOf(authToken), fcmToken)
    }

    override fun registerAll(authTokens: List<String>, fcmToken: String?) {
        val cleanAuthTokens = authTokens.map(String::trim).filter(String::isNotEmpty).distinct()
        if (cleanAuthTokens.isEmpty()) return

        val knownToken = fcmToken?.takeIf { it.isNotBlank() }
        if (knownToken != null) {
            uploadAll(knownToken, cleanAuthTokens)
            return
        }
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token -> uploadAll(token, cleanAuthTokens) }
            .addOnFailureListener { Logging.e("FCM", "Unable to get push token: ${it.message}") }
    }

    override fun unregister(authToken: String) {
        unregisterAll(listOf(authToken))
    }

    override fun unregisterAll(authTokens: List<String>) {
        val cleanAuthTokens = authTokens.map(String::trim).filter(String::isNotEmpty).distinct()
        if (cleanAuthTokens.isEmpty()) return

        val cached = lastToken
        if (!cached.isNullOrBlank()) {
            removeAll(cached, cleanAuthTokens)
            return
        }
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token -> removeAll(token, cleanAuthTokens) }
            .addOnFailureListener { Logging.e("FCM", "Unable to get push token for unregistration: ${it.message}") }
    }

    private fun uploadAll(fcmToken: String, authTokens: List<String>) {
        if (fcmToken.isBlank() || authTokens.isEmpty()) return
        lastToken = fcmToken
        val signature = "$fcmToken|${authTokens.sorted().joinToString("|")}"
        if (signature == lastSyncedSignature) return
        scope.launch {
            val activeAuth = authTokens.first()
            if (authTokens.size == 1) {
                if (userApi.registerPushToken(fcmToken, authToken = activeAuth)) {
                    lastSyncedSignature = signature
                }
                return@launch
            }

            // Registering the same FCM token individually via POST /users/@me/devices overwrites
            // previous account mappings. Use Discord's multi-account PUT /users/@me/devices/sync
            // with per-account push sync tokens instead.
            val syncTokens = authTokens.mapNotNull { auth -> userApi.getPushSyncToken(auth) }
            val synced = if (syncTokens.size > 1) {
                userApi.syncPushTokens(
                    fcmToken = fcmToken,
                    activeAuthToken = activeAuth,
                    pushSyncTokens = syncTokens
                )
            } else {
                false
            }
            if (synced) {
                lastSyncedSignature = signature
            } else {
                // Fall back to registering only the active account so background accounts never
                // overwrite the active session's push registration.
                userApi.registerPushToken(fcmToken, authToken = activeAuth)
            }
        }
    }

    private fun removeAll(fcmToken: String, authTokens: List<String>) {
        if (fcmToken.isBlank()) return
        lastSyncedSignature = null
        scope.launch {
            authTokens.forEach { auth ->
                userApi.unregisterPushToken(fcmToken, authToken = auth)
            }
        }
    }
}
