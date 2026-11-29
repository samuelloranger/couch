package cloud.samlo.couch.mosaic

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import cloud.samlo.couch.data.Banners
import cloud.samlo.couch.index.IndexTokens

/** A folder's tile: up to four of its apps' icons in a 2x2 mark on a dark tile, drawn at the tile's own size. */
object FolderArt {
    private const val MEMBERS = 4
    /** The icons' side as a share of the tile's height, and the gap between them. */
    private const val CELL_SHARE = 0.38f
    private const val GAP_SHARE = 0.06f
    private const val ICON_CORNER = 0.22f

    fun render(context: Context, members: List<String>, w: Int, h: Int, radius: Float): Bitmap? {
        val pm = context.packageManager
        val shown = members.take(MEMBERS)
        // The stamp keeps an updated app's new icon from being masked by an old render.
        val stamp = shown.joinToString(",") { key ->
            "$key:" + (runCatching { pm.getPackageInfo(key, 0).lastUpdateTime }.getOrDefault(0L))
        }
        return Banners.memoized("folderart|$stamp|$w|$h|$radius") {
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = IndexTokens.folderIcon })
            val cell = (h * CELL_SHARE).toInt()
            val gap = (h * GAP_SHARE).toInt()
            val left = (w - (2 * cell + gap)) / 2
            val top = (h - (2 * cell + gap)) / 2
            val path = Path()
            shown.forEachIndexed { i, key ->
                val icon = try {
                    pm.getApplicationIcon(key)
                } catch (e: PackageManager.NameNotFoundException) {
                    return@forEachIndexed
                }
                val x = left + (i % 2) * (cell + gap)
                val y = top + (i / 2) * (cell + gap)
                path.reset()
                path.addRoundRect(RectF(x.toFloat(), y.toFloat(), (x + cell).toFloat(), (y + cell).toFloat()), cell * ICON_CORNER, cell * ICON_CORNER, Path.Direction.CW)
                canvas.save()
                canvas.clipPath(path)
                icon.setBounds(x, y, x + cell, y + cell)
                icon.draw(canvas)
                canvas.restore()
            }
            bitmap
        }
    }
}
