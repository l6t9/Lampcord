package me.lampu.lampcord.shared.auth

sealed class PasskeyResult {
    data class Success(val responseJson: String) : PasskeyResult()
    data object Cancelled : PasskeyResult()
    data class Failure(val message: String) : PasskeyResult()
    data object Unsupported : PasskeyResult()
}

expect object PasskeyProvider {
    fun isSupported(): Boolean
    suspend fun authenticate(requestJson: String): PasskeyResult
}
