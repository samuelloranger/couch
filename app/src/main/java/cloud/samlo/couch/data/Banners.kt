package cloud.samlo.couch.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.dpf
import java.io.File
import java.util.Collections

/** Card banners, rendered once at the card's pixel size and reused across reloads. */
object Banners {
    /**
     * Reused until the app updates or its custom image changes. Bounded, so switching layouts
     * (each renders its own size) or a long app list can't keep piling up bitmaps.
     */
    private val memo = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    /** Keys that rendered nothing (no banner), so they aren't tried again. */
    private val none: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun memoized(key: String, make: () -> Bitmap?): Bitmap? {
        memo.get(key)?.let { return it }
        if (key in none) return null
        return make().also { if (it == null) none.add(key) else memo.put(key, it) }
    }

    /** Part of a memo key, so replacing `icons/<key>.png` invalidates the cached render. */
    fun mtime(dir: File?, key: String) = dir?.let { File(it, "$key.png").lastModified() } ?: 0L

    /** The user's `icons/<key>.png`, if any. */
    fun custom(dir: File?, key: String, w: Int, h: Int, context: Context, radius: Float = context.dpf(Tokens.CARD_RADIUS)): Bitmap? {
        val file = dir?.let { File(it, "$key.png") }?.takeIf { it.isFile } ?: return null
        val bitmap = BitmapFactory.decodeFile(file.path) ?: return null
        return render(BitmapDrawable(context.resources, bitmap), w, h, radius)
    }

    /** Draws [drawable] center-cropped into a w x h bitmap with rounded corners of [radius] px. */
    fun render(drawable: Drawable, w: Int, h: Int, radius: Float): Bitmap {
        val flat = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val iw = drawable.intrinsicWidth.takeIf { it > 0 } ?: w
        val ih = drawable.intrinsicHeight.takeIf { it > 0 } ?: h
        val scale = maxOf(w.toFloat() / iw, h.toFloat() / ih)
        val dw = (iw * scale).toInt()
        val dh = (ih * scale).toInt()
        drawable.setBounds((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2)
        drawable.draw(Canvas(flat))

        val rounded = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(flat, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        Canvas(rounded).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, paint)
        flat.recycle()
        return rounded
    }

    /**
     * An app with no banner: its [icon] centred at [ICON_SHARE] percent of the tile's height, on the
     * colour its edge pixels have (the surface colour when the icon is see-through there).
     */
    fun iconTile(icon: Drawable, w: Int, h: Int, radius: Float): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = edgeColor(icon) })
        val size = h * ICON_SHARE / 100
        icon.setBounds((w - size) / 2, (h - size) / 2, (w + size) / 2, (h + size) / 2)
        icon.draw(canvas)
        return bitmap
    }

    /** The average colour around the icon's edge, or the surface colour when it is mostly transparent there. */
    private fun edgeColor(icon: Drawable): Int {
        val side = EDGE_SAMPLE
        val probe = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, side, side)
        icon.draw(Canvas(probe))
        var a = 0L
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0
        for (i in 0 until side) for (edge in intArrayOf(0, side - 1)) {
            for (pixel in intArrayOf(probe.getPixel(i, edge), probe.getPixel(edge, i))) {
                val alpha = pixel ushr 24
                a += alpha
                r += ((pixel shr 16) and 0xFF) * alpha
                g += ((pixel shr 8) and 0xFF) * alpha
                b += (pixel and 0xFF) * alpha
                n++
            }
        }
        probe.recycle()
        if (a == 0L || a / n < OPAQUE_EDGE) return Tokens.surface
        return Color.rgb((r / a).toInt(), (g / a).toInt(), (b / a).toInt())
    }

    private const val ICON_SHARE = 62
    private const val EDGE_SAMPLE = 24
    /** Mean edge alpha (of 255) below which the icon floats on the surface colour instead. */
    private const val OPAQUE_EDGE = 150
}
