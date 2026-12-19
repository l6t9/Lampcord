package me.lampu.lampcord.shared.state

import androidx.compose.runtime.mutableStateListOf
import me.lampu.lampcord.shared.model.User
import me.lampu.lampcord.shared.settings.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SavedAccount(
    val token: String,
    val user: User
)

data class AccountSummary(
    val user: User
) {
    val userId: String get() = user.id
    val displayName: String get() = user.global_name?.takeUnless { it.isBlank() }
        ?: user.username?.takeUnless { it.isBlank() }
        ?: "Unknown User"
}

class TokenStore(private val json: Json) {
    private var accounts = mutableStateListOf<SavedAccount>()

    init {
        load()
    }

    private fun load() {
        try {
            val jsonStr = Settings.shared.savedAccountsJson
            if (jsonStr.isNotBlank() && jsonStr != "[]") {
                val loaded = json.decodeFromString<List<SavedAccount>>(jsonStr)
                accounts.clear()
                accounts.addAll(loaded)
            }
        } catch (_: Exception) {
        }
    }

    private fun save() {
        try {
            val list = accounts.toList()
            val jsonStr = json.encodeToString(list)
            Settings.shared.savedAccountsJson = jsonStr
        } catch (_: Exception) {
        }
    }

    fun getAccounts(): List<AccountSummary> = accounts.map { AccountSummary(it.user) }

    fun hasAccounts(): Boolean = accounts.isNotEmpty()

    fun findAccount(userId: String): AccountSummary? =
        accounts.firstOrNull { it.user.id == userId }?.let { AccountSummary(it.user) }

    internal fun tokenForUser(userId: String): String? =
        accounts.firstOrNull { it.user.id == userId }?.token?.takeIf { it.isNotBlank() }

    internal fun userIdForToken(token: String): String? {
        val clean = token.trim()
        if (clean.isEmpty()) return null
        return accounts.firstOrNull { it.token.trim() == clean }?.user?.id
    }

    internal fun allTokens(): List<String> =
        accounts.mapNotNull { it.token.trim().takeIf { token -> token.isNotEmpty() } }.distinct()

    fun addAccount(token: String, user: User) {
        val existingIndex = accounts.indexOfFirst { it.user.id == user.id }
        if (existingIndex != -1) {
            accounts[existingIndex] = SavedAccount(token, user)
        } else {
            accounts.add(SavedAccount(token, user))
        }
        save()
    }

    fun removeAccount(token: String) {
        accounts.removeAll { it.token == token }
        save()
    }
}
