package me.lampu.lampcord.shared.imaging

import android.os.Build
import coil3.decode.Decoder
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder

actual fun platformImageDecoders(): List<Decoder.Factory> = buildList {
    add(AndroidApngDecoder.Factory())
    if (Build.VERSION.SDK_INT >= 28) {
        add(AnimatedImageDecoder.Factory())
    } else {
        add(GifDecoder.Factory())
    }
}
