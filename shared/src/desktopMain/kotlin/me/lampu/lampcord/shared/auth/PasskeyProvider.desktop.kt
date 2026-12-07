package me.lampu.lampcord.shared.auth

actual object PasskeyProvider {
    actual fun isSupported(): Boolean = false

    actual suspend fun authenticate(requestJson: String): PasskeyResult = PasskeyResult.Unsupported
}
