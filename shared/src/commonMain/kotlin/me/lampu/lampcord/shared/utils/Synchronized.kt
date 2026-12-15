package me.lampu.lampcord.shared.utils

expect class PlatformLock()

expect fun <T> platformSynchronized(lock: PlatformLock, block: () -> T): T
