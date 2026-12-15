package me.lampu.lampcord.shared.utils

import platform.Foundation.NSLock

actual class PlatformLock {
    internal val lock = NSLock()
}

actual fun <T> platformSynchronized(lock: PlatformLock, block: () -> T): T {
    lock.lock.lock()
    try {
        return block()
    } finally {
        lock.lock.unlock()
    }
}
