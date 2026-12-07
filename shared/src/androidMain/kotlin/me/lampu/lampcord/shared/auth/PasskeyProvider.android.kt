package me.lampu.lampcord.shared.auth

import android.os.Build
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.lampu.lampcord.shared.utils.AndroidContextProvider
import me.lampu.lampcord.shared.utils.Logging
import org.json.JSONObject

actual object PasskeyProvider {
    actual fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M

    actual suspend fun authenticate(requestJson: String): PasskeyResult = withContext(Dispatchers.Main) {
        val context = AndroidContextProvider.applicationContext
        val optionJson = normalizeRequestJson(requestJson)
        try {
            val manager = CredentialManager.create(context)
            val result = manager.getCredential(
                context = context,
                request = GetCredentialRequest(listOf(GetPublicKeyCredentialOption(optionJson)))
            )
            val credential = result.credential
            if (credential is PublicKeyCredential) {
                PasskeyResult.Success(credential.authenticationResponseJson)
            } else {
                PasskeyResult.Failure("Unexpected credential type: ${credential.type}")
            }
        } catch (_: GetCredentialCancellationException) {
            PasskeyResult.Cancelled
        } catch (_: NoCredentialException) {
            PasskeyResult.Failure("No passkey was found for this account on this device.")
        } catch (e: GetCredentialException) {
            Logging.e("Passkey", "Passkey authentication failed: ${e.type}: ${e.message}")
            PasskeyResult.Failure(e.message?.takeIf { it.isNotBlank() } ?: "Passkey authentication failed.")
        } catch (e: Exception) {
            Logging.e("Passkey", "Passkey authentication error: ${e.message}")
            PasskeyResult.Failure(e.message?.takeIf { it.isNotBlank() } ?: "Passkey authentication failed.")
        }
    }

    private fun normalizeRequestJson(requestJson: String): String {
        return try {
            val obj = JSONObject(requestJson)
            val publicKey = obj.optJSONObject("publicKey")
            if (publicKey != null) publicKey.toString() else requestJson
        } catch (_: Exception) {
            requestJson
        }
    }
}
