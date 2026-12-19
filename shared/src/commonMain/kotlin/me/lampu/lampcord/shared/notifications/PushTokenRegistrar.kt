package me.lampu.lampcord.shared.notifications

interface PushTokenRegistrar {
    fun register(authToken: String, fcmToken: String? = null)
    fun registerAll(authTokens: List<String>, fcmToken: String? = null) {
        authTokens.map(String::trim).filter(String::isNotEmpty).distinct().forEach {
            register(it, fcmToken)
        }
    }
    fun unregister(authToken: String) {}
    fun unregisterAll(authTokens: List<String>) {
        authTokens.map(String::trim).filter(String::isNotEmpty).distinct().forEach {
            unregister(it)
        }
    }
}
