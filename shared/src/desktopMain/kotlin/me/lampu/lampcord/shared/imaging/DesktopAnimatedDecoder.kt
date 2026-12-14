package me.lampu.lampcord.shared.imaging

import coil3.ImageLoader
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.size.Dimension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.BufferedSource
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data

internal class DesktopAnimatedDecoder(
    private val source: okio.BufferedSource,
    private val timeSource: kotlin.time.TimeSource = kotlin.time.TimeSource.Monotonic,
    private val animates: Boolean = true,
    private val maxWidth: Int = Int.MAX_VALUE,
    private val maxHeight: Int = Int.MAX_VALUE,
) : Decoder {

    override suspend fun decode(): DecodeResult = withContext(Dispatchers.IO) {
        val data = source.readByteArray()
        if (hasApngChunk(data)) {
            val frames = ApngFrameSource.parse(data, maxWidth, maxHeight)
                ?: error("Failed to parse APNG")
            DecodeResult(SkiaAnimatedImage(frames, timeSource, animates), isSampled = maxWidth != Int.MAX_VALUE || maxHeight != Int.MAX_VALUE)
        } else {
            val codec = Codec.makeFromData(Data.makeFromBytes(data))
            val (outW, outH) = scaledAnimatedSize(codec.width, codec.height, maxWidth, maxHeight)
            val frameSource = SkiaCodecFrameSource(codec, outW, outH)
            DecodeResult(SkiaAnimatedImage(frameSource, timeSource, animates), isSampled = outW != codec.width || outH != codec.height)
        }
    }

    class Factory(
        private val timeSource: kotlin.time.TimeSource = kotlin.time.TimeSource.Monotonic
    ) : Decoder.Factory {
        override fun create(
            result: SourceFetchResult,
            options: Options,
            imageLoader: ImageLoader
        ): Decoder? {
            val source = result.source.source()

            if (!isAnimatable(source)) return null
            return DesktopAnimatedDecoder(
                source, timeSource, options.allowsAnimation(),
                maxWidth = (options.size.width as? Dimension.Pixels)?.px ?: Int.MAX_VALUE,
                maxHeight = (options.size.height as? Dimension.Pixels)?.px ?: Int.MAX_VALUE,
            )
        }
    }
}

private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

private const val HEADER_BYTES = 64L

private fun isAnimatable(source: BufferedSource): Boolean {
    val head = Buffer()
    source.peek().use { peeked -> peeked.read(head, HEADER_BYTES) }
    val bytes = head.snapshot().toByteArray()

    if (bytes.startsWith(PNG_SIGNATURE)) return hasApngChunk(source)

    if (bytes.size >= 6) {
        val header = String(bytes, 0, 6, Charsets.US_ASCII)
        if (header == "GIF87a" || header == "GIF89a") return true
    }

    if (bytes.size >= 14 &&
        String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
        String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP"
    ) {
        return String(bytes, 12, 4, Charsets.US_ASCII) == "VP8X" && (bytes[20].toInt() and 0x02) != 0
    }
    return false
}

private fun hasApngChunk(source: BufferedSource): Boolean = runCatching {
    source.peek().use { peeked ->
        peeked.skip(8L)
        while (true) {
            val length = peeked.readInt()
            if (length < 0) return@use false
            val type = peeked.readUtf8(4L)
            if (type == "acTL") return@use true
            if (type == "IDAT" || type == "IEND") return@use false
            peeked.skip(length.toLong() + 4L)
        }
        false
    }
}.getOrDefault(false)

private fun hasApngChunk(bytes: ByteArray): Boolean {
    var pos = 8
    while (pos + 8 <= bytes.size) {
        val length = readIntBigEndian(bytes, pos)
        if (length < 0 || pos + 12L + length > bytes.size) return false
        val type = String(bytes, pos + 4, 4, Charsets.US_ASCII)
        if (type == "acTL") return true
        if (type == "IDAT") return false
        pos += 12 + length
    }
    return false
}

private fun readIntBigEndian(bytes: ByteArray, offset: Int): Int =
    ((bytes[offset].toInt() and 0xFF) shl 24) or
        ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
        ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
        (bytes[offset + 3].toInt() and 0xFF)

private fun scaledAnimatedSize(srcW: Int, srcH: Int, maxW: Int, maxH: Int): Pair<Int, Int> {
    val capW = if (maxW == Int.MAX_VALUE) 720 else maxW
    val capH = if (maxH == Int.MAX_VALUE) 720 else maxH
    val scale = minOf(capW.toDouble() / srcW, capH.toDouble() / srcH, 1.0)
    return (srcW * scale).toInt().coerceAtLeast(1) to (srcH * scale).toInt().coerceAtLeast(1)
}

private fun ByteArray.startsWith(prefix: ByteArray): Boolean {
    if (size < prefix.size) return false
    for (index in prefix.indices) {
        if (this[index] != prefix[index]) return false
    }
    return true
}
