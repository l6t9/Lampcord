package me.lampu.lampcord.shared.auth

actual object PasskeyProvider {
    // iOS passkey support requires ASAuthorizationController wiring with a UI anchor.
    // The common login flow is wired; this platform hook can be completed with
    // AuthenticationServices integration.
    actual fun isSupported(): Boolean = false

    actual suspend fun authenticate(requestJson: String): PasskeyResult = PasskeyResult.Unsupported
}
