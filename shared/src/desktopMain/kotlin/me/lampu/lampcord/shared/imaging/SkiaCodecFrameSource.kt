package me.lampu.lampcord.shared.imaging

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec

internal class SkiaCodecFrameSource(
    private val codec: Codec,
    override val width: Int,
    override val height: Int,
) : FrameSource {
    private val srcWidth = codec.width
    private val srcHeight = codec.height
    private val needsScale = srcWidth != width || srcHeight != height
    private var scratch: Bitmap? = null

    private val durations: IntArray = IntArray(codec.frameCount) { index ->

        codec.getFrameInfo(index).duration.takeIf { it > 0 } ?: DEFAULT_FRAME_DURATION_MS
    }

    private val cumulative: LongArray = LongArray(durations.size + 1)
    private val totalDurationMs: Long

    init {
        for (index in durations.indices) {
            cumulative[index + 1] = cumulative[index] + durations[index]
        }
        totalDurationMs = cumulative.last().coerceAtLeast(1L)
    }

    override val frameCount: Int get() = durations.size

    override val byteSize: Long = 4L * width * height

    override fun frameIndexAt(elapsedMs: Long): Int {
        if (durations.size <= 1) return 0
        var time = elapsedMs % totalDurationMs

        var low = 0
        var high = durations.size - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (cumulative[mid] <= time) low = mid else high = mid - 1
        }
        return low
    }

    override fun renderFrame(target: Bitmap, frameIndex: Int) {
        if (!needsScale) {
            codec.readPixels(target, frameIndex)
            target.notifyPixelsChanged()
            return
        }
        val src = scratch ?: Bitmap().also {
            check(it.allocN32Pixels(srcWidth, srcHeight, false)) {
                "Failed to allocate ${srcWidth}x${srcHeight} scratch frame buffer"
            }
            scratch = it
        }
        codec.readPixels(src, frameIndex)
        src.notifyPixelsChanged()
        val canvas = org.jetbrains.skia.Canvas(target)
        canvas.clear(org.jetbrains.skia.Color.TRANSPARENT)
        val image = org.jetbrains.skia.Image.makeFromBitmap(src)
        try {
            canvas.drawImageRect(
                image,
                org.jetbrains.skia.Rect.makeWH(srcWidth.toFloat(), srcHeight.toFloat()),
                org.jetbrains.skia.Rect.makeWH(width.toFloat(), height.toFloat()),
                org.jetbrains.skia.FilterMipmap(org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.MipmapMode.LINEAR),
                null,
                true
            )
        } finally {
            image.close()
        }
        target.notifyPixelsChanged()
    }

    private companion object {
        const val DEFAULT_FRAME_DURATION_MS = 100
    }
}
