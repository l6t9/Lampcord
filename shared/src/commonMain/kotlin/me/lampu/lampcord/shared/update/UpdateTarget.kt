package me.lampu.lampcord.shared.update

import me.lampu.lampcord.shared.utils.getOsArch
import me.lampu.lampcord.shared.utils.getPlatformName

fun currentUpdateTarget(): UpdateTarget? = when (getPlatformName()) {
    "android" -> UpdateTarget.ANDROID
    "linux" -> UpdateTarget.LINUX
    "windows" -> UpdateTarget.WINDOWS
    "macos" -> {
        val arch = getOsArch().lowercase()
        if (arch == "aarch64" || arch == "arm64") UpdateTarget.MACOS_ARM64 else UpdateTarget.MACOS_X64
    }
    else -> null
}

expect fun runningAppImagePath(): String?
