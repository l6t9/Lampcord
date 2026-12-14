package me.lampu.lampcord.shared.imaging

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.drawable.AnimationDrawable
import android.graphics.drawable.BitmapDrawable
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.size.Dimension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.BufferedSource
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import kotlin.math.sqrt

internal class AndroidApngDecoder(
    private val source: BufferedSource,
    private val resources: Resources,
    private val animates: Boolean,
    private val maxWidth: Int,
    private val maxHeight: Int,
) : Decoder {

    override suspend fun decode(): DecodeResult? = withContext(Dispatchers.IO) {
        val data = source.readByteArray()
        val parsed = parseApng(data, maxWidth, maxHeight) ?: return@withContext null

        if (!animates || parsed.frames.size <= 1) {
            val still = parsed.frames.first()
            parsed.frames.drop(1).forEach { it.recycle() }
            return@withContext DecodeResult(
                image = BitmapDrawable(resources, still).asImage(),
                isSampled = parsed.sampled,
            )
        }

        val drawable = AnimationDrawable().apply {
            isOneShot = false
            parsed.frames.forEachIndexed { index, bitmap ->
                addFrame(BitmapDrawable(resources, bitmap), parsed.durations[index])
            }
        }
        DecodeResult(
            image = drawable.asImage(),
            isSampled = parsed.sampled,
        )
    }

    class Factory : Decoder.Factory {
        override fun create(
            result: SourceFetchResult,
            options: Options,
            imageLoader: ImageLoader,
        ): Decoder? {
            val source = result.source.source()
            val head = Buffer()
            source.peek().use { peeked -> peeked.read(head, 8L) }
            val sig = head.snapshot().toByteArray()
            if (sig.size < 8 || !PNG_SIGNATURE.indices.all { sig[it] == PNG_SIGNATURE[it] }) {
                return null
            }
            if (!hasApngChunk(source)) return null
            return AndroidApngDecoder(
                source = source,
                resources = options.context.resources,
                animates = options.allowsAnimation(),
                maxWidth = (options.size.width as? Dimension.Pixels)?.px ?: Int.MAX_VALUE,
                maxHeight = (options.size.height as? Dimension.Pixels)?.px ?: Int.MAX_VALUE,
            )
        }
    }
}

private val PNG_SIGNATURE = byteArrayOf(
    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
)

private const val DISPOSE_NONE = 0
private const val DISPOSE_BACKGROUND = 1
private const val DISPOSE_PREVIOUS = 2
private const val BLEND_SOURCE = 0
private const val DEFAULT_DELAY_MS = 100
private const val MAX_COMPOSITED_PIXELS = 24_000_000L

private class ParsedApng(
    val frames: List<Bitmap>,
    val durations: IntArray,
    val sampled: Boolean,
)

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

private fun parseApng(bytes: ByteArray, maxWidth: Int, maxHeight: Int): ParsedApng? {
    if (bytes.size < 8) return null
    if (!PNG_SIGNATURE.indices.all { bytes[it] == PNG_SIGNATURE[it] }) return null

    var width = 0
    var height = 0
    var ihdrData: ByteArray? = null
    val controls = mutableListOf<IntArray>()
    val frameData = mutableListOf<MutableList<ByteArray>>()
    var sawAcTL = false
    var palette: ByteArray? = null
    var transparency: ByteArray? = null
    var pos = 8

    while (pos + 8 <= bytes.size) {
        val length = readInt(bytes, pos)
        if (length < 0 || pos + 12L + length > bytes.size) break
        val type = String(bytes, pos + 4, 4, Charsets.US_ASCII)
        val dataStart = pos + 8
        val dataEnd = dataStart + length
        val chunkEnd = dataEnd + 4

        when (type) {
            "IHDR" -> if (length >= 13) {
                width = readInt(bytes, dataStart)
                height = readInt(bytes, dataStart + 4)
                ihdrData = bytes.copyOfRange(dataStart, dataEnd)
            }
            "acTL" -> sawAcTL = true
            "PLTE" -> palette = bytes.copyOfRange(dataStart, dataEnd)
            "tRNS" -> transparency = bytes.copyOfRange(dataStart, dataEnd)
            "fcTL" -> if (length >= 26) {
                controls += intArrayOf(
                    readInt(bytes, dataStart + 4),
                    readInt(bytes, dataStart + 8),
                    readInt(bytes, dataStart + 12),
                    readInt(bytes, dataStart + 16),
                    readShort(bytes, dataStart + 20),
                    readShort(bytes, dataStart + 22),
                    bytes[dataStart + 24].toInt() and 0xFF,
                    bytes[dataStart + 25].toInt() and 0xFF,
                )
                frameData.add(mutableListOf())
            }
            "IDAT" -> frameData.firstOrNull()?.add(bytes.copyOfRange(dataStart, dataEnd))
            "fdAT" -> if (length > 4) {
                frameData.lastOrNull()?.add(bytes.copyOfRange(dataStart + 4, dataEnd))
            }
        }
        pos = chunkEnd
    }

    if (!sawAcTL || ihdrData == null || width <= 0 || height <= 0 || controls.isEmpty()) return null

    val ihdrTail = ihdrData.copyOfRange(8, 13)
    val frameStreams = mutableListOf<ByteArray>()
    val frameControls = mutableListOf<IntArray>()
    for (index in controls.indices) {
        val chunks = frameData.getOrNull(index).orEmpty()
        if (chunks.isEmpty()) continue
        val combined = if (chunks.size == 1) chunks[0] else chunks.reduce { a, b -> a + b }
        frameStreams += buildPng(ihdrTail, controls[index][0], controls[index][1], combined, palette, transparency)
        frameControls += controls[index]
    }
    if (frameStreams.isEmpty()) return null

    val scale = minOf(1.0, maxWidth.toDouble() / width, maxHeight.toDouble() / height)
    var outWidth = (width * scale).toInt().coerceIn(1, width)
    var outHeight = (height * scale).toInt().coerceIn(1, height)

    val totalPixels = frameStreams.size.toLong() * outWidth * outHeight
    if (totalPixels > MAX_COMPOSITED_PIXELS) {
        val budgetScale = sqrt(MAX_COMPOSITED_PIXELS.toDouble() / totalPixels.toDouble())
        outWidth = (outWidth * budgetScale).toInt().coerceIn(1, outWidth)
        outHeight = (outHeight * budgetScale).toInt().coerceIn(1, outHeight)
    }

    val canvasBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(canvasBitmap)
    val clearPaint = android.graphics.Paint().apply {
        xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    val replacePaint = android.graphics.Paint().apply {
        xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC)
    }
    val composited = ArrayList<Bitmap>(frameStreams.size)
    val durations = IntArray(frameStreams.size)
    var previous: Bitmap? = null

    try {
        for (index in frameStreams.indices) {
            val control = frameControls[index]
            val frameWidth = control[0]
            val frameHeight = control[1]
            val left = control[2]
            val top = control[3]
            val region = Rect(left, top, left + frameWidth, top + frameHeight)

            if (control[6] == DISPOSE_PREVIOUS) {
                previous?.recycle()
                previous = canvasBitmap.copy(Bitmap.Config.ARGB_8888, false)
            }

            if (control[7] == BLEND_SOURCE) {
                canvas.drawRect(region, clearPaint)
            }

            val frameBitmap = BitmapFactory.decodeByteArray(frameStreams[index], 0, frameStreams[index].size)
                ?: break
            try {
                if (frameBitmap.width != frameWidth || frameBitmap.height != frameHeight) break
                canvas.drawBitmap(frameBitmap, null, region, null)
            } finally {
                frameBitmap.recycle()
            }

            val snapshot = if (outWidth == width && outHeight == height) {
                canvasBitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                Bitmap.createScaledBitmap(canvasBitmap, outWidth, outHeight, true)
            }
            composited += snapshot
            durations[index] = delayMillis(control[4], control[5])

            when (control[6]) {
                DISPOSE_BACKGROUND -> canvas.drawRect(region, clearPaint)
                DISPOSE_PREVIOUS -> previous?.let { saved ->
                    canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    canvas.drawBitmap(saved, 0f, 0f, replacePaint)
                }
            }
        }
    } finally {
        previous?.recycle()
        canvasBitmap.recycle()
    }

    if (composited.isEmpty()) return null
    return ParsedApng(
        frames = composited,
        durations = durations.copyOf(composited.size),
        sampled = outWidth < width || outHeight < height,
    )
}

private fun buildPng(
    ihdrTail: ByteArray,
    width: Int,
    height: Int,
    idatData: ByteArray,
    palette: ByteArray?,
    transparency: ByteArray?,
): ByteArray {
    val ihdr = ByteArray(13)
    writeInt(ihdr, 0, width)
    writeInt(ihdr, 4, height)
    ihdrTail.copyInto(ihdr, destinationOffset = 8)

    val out = ByteArrayOutputStream(64 + idatData.size)
    out.write(PNG_SIGNATURE)
    writeChunk(out, "IHDR", ihdr)
    if (palette != null) writeChunk(out, "PLTE", palette)
    if (transparency != null) writeChunk(out, "tRNS", transparency)
    writeChunk(out, "IDAT", idatData)
    writeChunk(out, "IEND", ByteArray(0))
    return out.toByteArray()
}

private fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
    val header = ByteArray(4)
    writeInt(header, 0, data.size)
    val typeBytes = type.toByteArray(Charsets.US_ASCII)
    val crc = CRC32().apply {
        update(typeBytes)
        update(data)
    }.value.toInt()
    val crcBytes = ByteArray(4)
    writeInt(crcBytes, 0, crc)
    out.write(header)
    out.write(typeBytes)
    out.write(data)
    out.write(crcBytes)
}

private fun delayMillis(num: Int, den: Int): Int {
    val d = if (den <= 0) 100 else den
    val ms = ((num.toLong() * 1000L) / d).toInt()
    return if (ms <= 10) DEFAULT_DELAY_MS else ms
}

private fun readInt(bytes: ByteArray, offset: Int): Int =
    ((bytes[offset].toInt() and 0xFF) shl 24) or
        ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
        ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
        (bytes[offset + 3].toInt() and 0xFF)

private fun readShort(bytes: ByteArray, offset: Int): Int =
    ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

private fun writeInt(bytes: ByteArray, offset: Int, value: Int) {
    bytes[offset] = (value ushr 24 and 0xFF).toByte()
    bytes[offset + 1] = (value ushr 16 and 0xFF).toByte()
    bytes[offset + 2] = (value ushr 8 and 0xFF).toByte()
    bytes[offset + 3] = (value and 0xFF).toByte()
}
