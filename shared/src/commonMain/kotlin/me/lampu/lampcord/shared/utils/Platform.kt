package me.lampu.lampcord.shared.utils

import androidx.compose.runtime.Composable
import me.lampu.lampcord.shared.model.LocalMedia
import androidx.room.RoomDatabase
import me.lampu.lampcord.shared.database.AppDatabase

expect fun getPlatformName(): String

expect fun getCurrentTimeMillis(): Long

expect fun randomUUID(): String

expect fun getOsVersion(): String

expect fun getOsSdkVersion(): String

expect fun getOsArch(): String

expect fun getDeviceName(): String

expect fun getCpuCoreCount(): Int

expect fun getMemoryMemory(): Long

expect suspend fun getLocalMedia(): List<LocalMedia>

expect suspend fun getLocalFiles(): List<LocalMedia>

expect suspend fun getLocalMediaBytes(uri: String): ByteArray?

expect fun getDatabaseBuilder(): RoomDatabase.Builder<AppDatabase>

expect fun getAppStoragePath(): String

expect fun writeInternalFile(name: String, content: String)

expect fun writeInternalBytes(name: String, content: ByteArray)

expect fun readInternalFile(name: String): String?

expect fun checkInternalFileExists(name: String): Boolean

expect fun deleteInternalFile(name: String): Boolean

expect fun deleteInternalDirectory(name: String): Boolean

expect fun getInternalFilePath(name: String): String

expect fun showToast(text: String)

expect fun restartApp()

expect fun isEmbeddedWebViewAvailable(): Boolean

/** Platform-specific WebView hardening needed before the CAPTCHA page is loaded. */
expect fun configureCaptchaWebView(native: Any)

@Composable
expect fun RequestMediaPermissions(onResult: (Boolean) -> Unit)

val reloadTrigger = kotlinx.coroutines.flow.MutableStateFlow(0)
