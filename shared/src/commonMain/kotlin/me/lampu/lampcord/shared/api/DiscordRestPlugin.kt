package me.lampu.lampcord.shared.api

import io.ktor.client.call.HttpClientCall
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.lampu.lampcord.shared.utils.Logging
import me.lampu.lampcord.shared.utils.getCurrentTimeMillis
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

class DiscordRateLimiter {
    private val lock = Mutex()
    private val routeToBucket = mutableMapOf<String, String>()
    private val buckets = mutableMapOf<String, Bucket>()
    private var globalRetryUntil = 0L
    private val probing = mutableSetOf<String>()

    private class Bucket(var remaining: Int, var resetAtMs: Long)

    private sealed interface Gate {
        data class Go(val probe: Boolean) : Gate
        data class WaitUntil(val untilMs: Long) : Gate
        object WaitForProbe : Gate
    }

    private suspend fun gate(route: String): Gate = lock.withLock {
        val now = getCurrentTimeMillis()
        if (globalRetryUntil > now) {
            return@withLock Gate.WaitUntil(globalRetryUntil)
        }
        val hash = routeToBucket[route]
        if (hash == null) {
            return@withLock if (probing.add(route)) Gate.Go(probe = true) else Gate.WaitForProbe
        }
        val bucket = buckets[hash]
        if (bucket != null && bucket.resetAtMs > now) {
            if (bucket.remaining == 0) {
                return@withLock Gate.WaitUntil(bucket.resetAtMs)
            }
            bucket.remaining -= 1
            Gate.Go(probe = false)
        } else {
            Gate.Go(probe = false)
        }
    }

    inner class Permit(private val route: String, val probe: Boolean) {
        suspend fun release() {
            if (!probe) return
            lock.withLock { probing.remove(route) }
        }
    }

    suspend fun acquire(route: String): Permit {
        while (true) {
            when (val g = gate(route)) {
                is Gate.Go -> return Permit(route, g.probe)
                is Gate.WaitUntil -> {
                    val wait = g.untilMs - getCurrentTimeMillis()
                    if (wait > 0) delay(wait)
                }
                Gate.WaitForProbe -> delay(PROBE_POLL_MS)
            }
        }
    }

    suspend fun observe(
        route: String,
        global: Boolean,
        retryAfterSecs: Double?,
        bucket: String?,
        remaining: Int?,
        resetAfterSecs: Double?
    ) {
        lock.withLock {
            val now = getCurrentTimeMillis()
            if (global && retryAfterSecs != null) {
                globalRetryUntil = now + (retryAfterSecs * 1000).toLong()
            }
            if (bucket != null) routeToBucket[route] = bucket
            if (bucket != null && remaining != null && resetAfterSecs != null) {
                buckets[bucket] = Bucket(remaining, now + (resetAfterSecs * 1000).toLong())
            }
        }
    }

    suspend fun observeGlobalRetryAfter(retryAfterSecs: Double) {
        lock.withLock {
            globalRetryUntil = getCurrentTimeMillis() + (retryAfterSecs * 1000).toLong()
        }
    }

    companion object {
        const val PROBE_POLL_MS = 20L

        val RETRY_STATUSES = setOf(502, 504, 507, 598, 599, 522, 523, 524)

        const val MAX_REQUEUES = 30

        fun routeOf(method: String, path: String): String {
            val normalized = path.split('/').joinToString("/") { segment ->
                if (segment.length >= 15 && segment.all { it.isDigit() }) ":id" else segment
            }
            return "$method $normalized"
        }
    }
}

val DiscordRestPlugin = createClientPlugin("DiscordRest") {
    val limiter = DiscordRateLimiter()

    fun isManaged(request: HttpRequestBuilder): Boolean {
        val host = request.url.host
        return host == "discord.com" || host.endsWith(".discord.com")
    }

    on(Send) { request ->
        var finalCall: HttpClientCall? = null
        if (!isManaged(request)) {
            finalCall = proceed(prepareRequest(request))
        } else {
            val route = DiscordRateLimiter.routeOf(request.method.value, request.url.build().encodedPath)
            var retried = 0
            var retriesLeft = DEFAULT_RETRIES
            var requeues = 0
            var backoffStep = 0

            while (true) {
                val permit = limiter.acquire(route)
                val subRequest = prepareRequest(request)
                val call: HttpClientCall
                try {
                    if (retried > 0) {
                        subRequest.headers.remove("x-failed-requests")
                        subRequest.header("x-failed-requests", retried.toString())
                    }
                    call = proceed(subRequest)
                    val response = call.response
                    limiter.observe(
                        route,
                        global = response.headers["x-ratelimit-global"] != null,
                        retryAfterSecs = response.headers["retry-after"]?.toDoubleOrNull(),
                        bucket = response.headers["x-ratelimit-bucket"],
                        remaining = response.headers["x-ratelimit-remaining"]?.toIntOrNull(),
                        resetAfterSecs = response.headers["x-ratelimit-reset-after"]?.toDoubleOrNull()
                    )
                } catch (cause: Throwable) {
                    permit.release()
                    if (cause is CancellationException) throw cause
                    if (retriesLeft > 0) {
                        retriesLeft--
                        retried++
                        backoffStep++
                        Logging.w("REST", "$route failed (${cause.message}), retrying ($retried)")
                        delay(backoffDelayMs(backoffStep))
                        continue
                    }
                    throw cause
                }
                permit.release()

                val response = call.response
                val status = response.status.value

                if (status == 429) {
                    val headerRetry = response.headers["retry-after"]?.toDoubleOrNull()
                    var bodyRetry: Double? = null
                    if (headerRetry == null && requeues < DiscordRateLimiter.MAX_REQUEUES) {
                        val text = runCatching { response.bodyAsText() }.getOrDefault("")
                        bodyRetry = Regex("\"retry_after\"\\s*:\\s*([0-9.]+)")
                            .find(text)?.groupValues?.get(1)?.toDoubleOrNull()
                    }
                    val wait = (headerRetry ?: bodyRetry ?: 1.0).coerceIn(0.05, 30.0)
                    if (response.headers["x-ratelimit-global"] != null) {
                        limiter.observeGlobalRetryAfter(wait)
                    }
                    if (requeues < DiscordRateLimiter.MAX_REQUEUES) {
                        requeues++
                        retried = 0
                        retriesLeft = DEFAULT_RETRIES
                        Logging.w("REST", "$route got 429, sending again in ${wait}s")
                        delay((wait * 1000).toLong())
                        continue
                    }
                    Logging.e("REST", "$route still 429 after $requeues requeues")
                    finalCall = call
                    break
                }

                if (retriesLeft > 0 && status in DiscordRateLimiter.RETRY_STATUSES) {
                    retriesLeft--
                    retried++
                    backoffStep++
                    Logging.w("REST", "$route got $status, retrying ($retried)")
                    delay(backoffDelayMs(backoffStep))
                    continue
                }

                finalCall = call
                break
            }
        }
        checkNotNull(finalCall)
    }
}

private const val DEFAULT_RETRIES = 3

private fun backoffDelayMs(step: Int): Long {
    val base = 2.0.pow((step - 1).coerceAtMost(6))
    return min((base * 500).toLong(), 10_000L) + Random.nextLong(250)
}

private fun prepareRequest(request: HttpRequestBuilder): HttpRequestBuilder {
    val subRequest = HttpRequestBuilder().takeFrom(request)
    val parent = request.executionContext as? CompletableJob
    parent?.invokeOnCompletion { cause ->
        val child = subRequest.executionContext as? CompletableJob
        if (child != null) {
            if (cause == null) child.complete() else child.completeExceptionally(cause)
        }
    }
    return subRequest
}
