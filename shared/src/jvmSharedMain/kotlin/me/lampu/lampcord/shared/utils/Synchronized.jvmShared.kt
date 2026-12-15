package me.lampu.lampcord.shared.utils

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

actual class PlatformLock {
    internal val lock = ReentrantLock()
}

actual fun <T> platformSynchronized(lock: PlatformLock, block: () -> T): T =
    lock.lock.withLock(block)
