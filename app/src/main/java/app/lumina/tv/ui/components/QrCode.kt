package app.lumina.tv.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

@Composable
fun PhoneQr(url: String, modifier: Modifier = Modifier) {
    val bitmap = remember(url) { qrBitmap(url) }
    Box(
        modifier
            .size(120.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White)
            .padding(6.dp),
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = "Scan to open $url",
            contentScale = ContentScale.FillBounds,
            filterQuality = FilterQuality.None,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun qrBitmap(text: String): androidx.compose.ui.graphics.ImageBitmap {
    val matrix = Encoder.encode(text, ErrorCorrectionLevel.M).matrix
    val modules = matrix.width
    val quiet = 2
    val scale = 8
    val span = modules + quiet * 2
    val size = span * scale
    val pixels = IntArray(size * size) { 0xFFFFFFFF.toInt() }
    val dark = 0xFF111111.toInt()
    for (y in 0 until modules) {
        for (x in 0 until modules) {
            if (matrix.get(x, y).toInt() != 1) continue
            val origin = ((y + quiet) * size + (x + quiet)) * scale
            for (row in 0 until scale) {
                val start = origin + row * size
                for (col in 0 until scale) pixels[start + col] = dark
            }
        }
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}
