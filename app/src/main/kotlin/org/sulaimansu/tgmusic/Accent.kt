package org.sulaimansu.tgmusic

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap

/**
 * Picks a vivid accent from a cover: the hue with the most saturated, bright pixels wins.
 * Brightness is then fixed for the theme (light accent on dark themes, deeper on light ones) so it stays readable.
 */
fun accentFrom(img: ImageBitmap, dark: Boolean): Color? = runCatching {
    val n = 24
    val bmp = android.graphics.Bitmap.createScaledBitmap(img.asAndroidBitmap(), n, n, true)
    val px = IntArray(n * n)
    bmp.getPixels(px, 0, n, 0, 0, n, n)
    val w = FloatArray(12); val sSum = FloatArray(12); val hx = FloatArray(12); val hy = FloatArray(12)
    val hsv = FloatArray(3)
    for (p in px) {
        android.graphics.Color.colorToHSV(p, hsv)
        if (hsv[1] < 0.18f || hsv[2] < 0.2f) continue
        val wt = hsv[1] * hsv[2]
        val b = (hsv[0] / 30f).toInt().coerceIn(0, 11)
        w[b] += wt; sSum[b] += hsv[1] * wt
        val r = Math.toRadians(hsv[0].toDouble())
        hx[b] += (Math.cos(r) * wt).toFloat(); hy[b] += (Math.sin(r) * wt).toFloat()
    }
    var best = -1
    for (i in 0 until 12) if (w[i] > 0.3f && (best < 0 || w[i] > w[best])) best = i
    if (best < 0) null else {
        var h = Math.toDegrees(Math.atan2(hy[best].toDouble(), hx[best].toDouble())).toFloat()
        if (h < 0) h += 360f
        val s = (sSum[best] / w[best]).coerceIn(0.5f, 0.9f)
        Color.hsv(h, s, if (dark) 0.95f else 0.62f)
    }
}.getOrNull()
