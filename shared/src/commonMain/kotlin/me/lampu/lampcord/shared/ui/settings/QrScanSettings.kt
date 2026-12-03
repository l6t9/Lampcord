package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import me.lampu.lampcord.shared.ui.components.ContainedLoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.AuthApi
import me.lampu.lampcord.shared.ui.components.PlatformQrScanner
import me.lampu.lampcord.shared.ui.components.settings.SettingsSubScreen
import me.lampu.lampcord.shared.utils.getPlatformName
import org.koin.compose.koinInject

private sealed interface QrScanState {
    data object Scanning : QrScanState
    data object CreatingSession : QrScanState
    data class Confirm(val fingerprint: String, val handshakeToken: String) : QrScanState
    data class Mfa(val handshakeToken: String, val ticket: String?, val message: String?) : QrScanState
    data class Finishing(val handshakeToken: String) : QrScanState
    data object Success : QrScanState
    data class Error(val message: String) : QrScanState
}

@Composable
fun QrScanSettings(
    onBack: () -> Unit,
    authApi: AuthApi = koinInject(),
) {
    val isMobile = remember { getPlatformName().let { it == "android" || it == "ios" } }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<QrScanState>(if (isMobile) QrScanState.Scanning else QrScanState.Error("QR scanning is only available on mobile")) }
    var lastScanned by remember { mutableStateOf<String?>(null) }

    fun extractFingerprint(raw: String): String? {
        val value = raw.trim()
        val patterns = listOf("https://discord.com/ra/", "http://discord.com/ra/", "discord.com/ra/")
        for (p in patterns) {
            if (value.startsWith(p, ignoreCase = true)) {
                return value.substring(p.length).substringBefore('?').substringBefore('/').takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    fun startSession(fingerprint: String) {
        state = QrScanState.CreatingSession
        scope.launch {
            authApi.createRemoteAuthSession(fingerprint)
                .onSuccess { handshakeToken ->
                    state = QrScanState.Confirm(fingerprint, handshakeToken)
                }
                .onFailure { e ->
                    state = QrScanState.Error(e.message ?: "Failed to start remote login session")
                }
        }
    }

    var mfaCode by remember { mutableStateOf("") }

    fun finishSession(handshakeToken: String, code: String? = null, ticket: String? = null) {
        state = QrScanState.Finishing(handshakeToken)
        scope.launch {
            authApi.finishRemoteAuthSession(handshakeToken, temporaryToken = false, mfaCode = code, mfaTicket = ticket)
                .onSuccess { result ->
                    when (result) {
                        AuthApi.RemoteAuthFinishResult.Success -> state = QrScanState.Success
                        is AuthApi.RemoteAuthFinishResult.MfaRequired -> {
                            mfaCode = ""
                            state = QrScanState.Mfa(handshakeToken, result.ticket, result.message)
                        }
                    }
                }
                .onFailure { e ->
                    state = QrScanState.Error(e.message ?: "Failed to approve login")
                }
        }
    }

    fun cancelSession(handshakeToken: String) {
        scope.launch { authApi.cancelRemoteAuthSession(handshakeToken) }
        lastScanned = null
        state = QrScanState.Scanning
    }

    SettingsSubScreen(
        title = "Scan QR Code",
        onNavigateBack = onBack
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (val s = state) {
                QrScanState.Scanning -> {
                    Text(
                        "Scan a QR code on another device to log in there.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        PlatformQrScanner(
                            modifier = Modifier.fillMaxSize(),
                            onScanned = { raw ->
                                if (raw == lastScanned) return@PlatformQrScanner
                                lastScanned = raw
                                val fingerprint = extractFingerprint(raw)
                                if (fingerprint != null) {
                                    startSession(fingerprint)
                                } else {
                                    state = QrScanState.Error("That QR code is not a Discord login QR code.")
                                }
                            },
                            onError = { msg ->
                                if (state is QrScanState.Scanning) state = QrScanState.Error(msg)
                            }
                        )
                    }
                    Text(
                        "Only use QR codes from the official Discord login screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                QrScanState.CreatingSession, is QrScanState.Finishing -> {
                    Spacer(Modifier.height(32.dp))
                    ContainedLoadingIndicator()
                    Text(
                        if (s is QrScanState.Finishing) "Approving login..." else "Connecting...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                is QrScanState.Confirm -> {
                    AlertDialog(
                        onDismissRequest = { cancelSession(s.handshakeToken) },
                        title = { Text("Log in on another device?") },
                        text = {
                            Text("Someone is trying to log in to a Discord account using a QR code. Only approve this if you just scanned it yourself.")
                        },
                        confirmButton = {
                            Button(onClick = { finishSession(s.handshakeToken) }, shapes = ButtonDefaults.shapes()) {
                                Text("Log in")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { cancelSession(s.handshakeToken) }, shapes = ButtonDefaults.shapes()) {
                                Text("Cancel")
                            }
                        }
                    )
                    Text(
                        "Waiting for confirmation...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                is QrScanState.Mfa -> {
                    Text("Two-factor authentication", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        s.message ?: "Enter your 2FA code to approve this login.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    OutlinedTextField(
                        value = mfaCode,
                        onValueChange = { mfaCode = it },
                        label = { Text("2FA code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { finishSession(s.handshakeToken, code = mfaCode, ticket = s.ticket) },
                        enabled = mfaCode.isNotBlank(),
                        shapes = ButtonDefaults.shapes()
                    ) { Text("Approve") }
                    TextButton(onClick = { cancelSession(s.handshakeToken) }, shapes = ButtonDefaults.shapes()) {
                        Text("Cancel")
                    }
                }

                QrScanState.Success -> {
                    Spacer(Modifier.height(24.dp))
                    Text("Login approved", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "The other device should now be logged in.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = onBack, shapes = ButtonDefaults.shapes()) { Text("Done") }
                    OutlinedButton(
                        onClick = { lastScanned = null; state = QrScanState.Scanning },
                        shapes = ButtonDefaults.shapes()
                    ) { Text("Scan another code") }
                }

                is QrScanState.Error -> {
                    Spacer(Modifier.height(24.dp))
                    Text("Couldn't scan QR code", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        s.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = { lastScanned = null; state = QrScanState.Scanning },
                        shapes = ButtonDefaults.shapes()
                    ) { Text("Try again") }
                }
            }
        }
    }
}
