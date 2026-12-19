package me.lampu.lampcord.shared.notifications

import android.content.Context

object NotificationIds {
    private const val MESSAGE_BASE = 0x1000_0000
    private const val MESSAGE_MASK = 0x0FFF_FFFF

    const val VOICE_SESSION = 4201

    const val INCOMING_CALL = 4202

    const val GROUP_SUMMARY = -1

    fun scopeKey(channelId: String, accountId: String? = null): String =
        if (accountId.isNullOrBlank()) channelId else "$accountId:$channelId"

    fun forMessage(channelId: String, accountId: String? = null): Int =
        MESSAGE_BASE or (scopeKey(channelId, accountId).hashCode() and MESSAGE_MASK)
}

object PendingIntentRequest {
    private const val CHANNEL_MASK = 0x0FFF_FFF0

    private const val CONTENT = 0x1
    private const val BUBBLE = 0x2
    private const val REPLY = 0x3
    private const val MARK_READ = 0x4
    private const val DELETE = 0x5
    private const val INCOMING_CALL = 0x6

    fun content(channelId: String, accountId: String? = null): Int = of(channelId, accountId, CONTENT)
    fun bubble(channelId: String, accountId: String? = null): Int = of(channelId, accountId, BUBBLE)
    fun reply(channelId: String, accountId: String? = null): Int = of(channelId, accountId, REPLY)
    fun markRead(channelId: String, accountId: String? = null): Int = of(channelId, accountId, MARK_READ)
    fun delete(channelId: String, accountId: String? = null): Int = of(channelId, accountId, DELETE)

    val incomingCall: Int = INCOMING_CALL

    private fun of(channelId: String, accountId: String?, purpose: Int): Int =
        (NotificationIds.scopeKey(channelId, accountId).hashCode() and CHANNEL_MASK) or purpose
}

fun isDirectMessageChannel(channelType: Int?, guildId: String?): Boolean =
    guildId == null || channelType == 1 || channelType == 3

internal fun Context.notificationManager(): android.app.NotificationManager =
    getSystemService(android.app.NotificationManager::class.java)