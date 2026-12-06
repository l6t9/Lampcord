package me.lampu.lampcord.shared.sounds

import me.lampu.lampcord.shared.settings.Settings

enum class AppSound(val id: String, val asset: String, val label: String) {
    Message("message1", "notification.wav", "Message"),
    Mute("mute", "mute.wav", "Mute"),
    Unmute("unmute", "unmute.wav", "Unmute"),
    Deafen("deafen", "deafen.wav", "Deafen"),
    Undeafen("undeafen", "undeafen.wav", "Undeafen"),
    UserJoin("user_join", "user_join.wav", "User Join"),
    UserLeave("user_leave", "user_leave.wav", "User Leave"),
    UserMoved("user_moved", "user_moved.wav", "User Moved"),
    Disconnect("disconnect", "notification.wav", "Disconnect"),
    Reconnect("reconnect", "reconnect.wav", "Reconnect"),
    CallCalling("call_calling", "call_calling.wav", "Call Calling"),
    CallRinging("call_ringing", "call_ringing.wav", "Call Ringing"),
    StreamStarted("stream_started", "stream_started.wav", "Stream Started"),
    StreamEnded("stream_ended", "stream_ended.wav", "Stream Ended"),
    StreamUserJoined("stream_user_joined", "stream_user_joined.wav", "Stream User Joined"),
    StreamUserLeft("stream_user_left", "stream_user_left.wav", "Stream User Left");

    companion object {
        val ALL = entries
        fun fromId(id: String) = entries.firstOrNull { it.id == id }
    }
}

fun isAppSoundEnabled(sound: AppSound): Boolean {
    val s = Settings.shared
    if (s.disableAllSounds) return false
    val disabled = s.disabledAppSounds.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    return sound.id !in disabled
}

fun setAppSoundEnabled(sound: AppSound, enabled: Boolean) {
    val s = Settings.shared
    val disabled = s.disabledAppSounds.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
    if (enabled) disabled.remove(sound.id) else disabled.add(sound.id)
    s.disabledAppSounds = disabled.sorted().joinToString(",")
}

fun playAppSound(sound: AppSound) {
    if (!isAppSoundEnabled(sound)) return
    previewAppSound(sound)
}

expect fun previewAppSound(sound: AppSound)
