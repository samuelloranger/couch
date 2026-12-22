package cloud.samlo.couch.mosaic

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import cloud.samlo.couch.R
import cloud.samlo.couch.data.Images
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.index.Hero
import cloud.samlo.couch.index.IndexText
import cloud.samlo.couch.ui.Card
import cloud.samlo.couch.ui.FlatView
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.dpf

/**
 * The "Resume" tile: a [Card] (so it focuses like every tile) whose content is laid over it. The
 * art is loaded at the tile's own pixel size; when a reload brings a different program, the new art
 * fades in over the old, which stays until the new one is decoded. The card is built once and
 * updated in place, so a reload never takes focus from it.
 */
class MosaicHero(private val context: Context, layout: MosaicLayout, private val images: Images, onFocused: () -> Unit) {
    private val wPx = context.dp(layout.heroW)
    private val hPx = context.dp(layout.heroH)
    val card = Card(
        context, placeholder(), layout.heroW, layout.heroH, images, showLabel = false, look = "hero",
        radiusDp = MosaicLayout.HERO_RADIUS, onFocused = { onFocused() },
    )

    /** What the hero shows now; OK launches it. */
    var current: Hero? = null
        private set

    private val artBack = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }
    private val artFront = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_XY
        alpha = 0f
    }
    private val shade = FlatView(context).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(SHADE_TOP, SHADE_MID, SHADE_BOTTOM)).apply {
            cornerRadius = context.dpf(MosaicLayout.HERO_RADIUS)
        }
    }
    private val appIcon = ImageView(context)
    private val title = IndexText(context, Type.TITLE, 800, Tokens.textPrimary, 1.17f).apply {
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }
    private val line = IndexText(context, Type.LABEL, 500, Tokens.textPrimary).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        alpha = 0.85f
    }
    private val track = FlatView(context).apply { setBackgroundColor(TRACK) }
    private val fill = FlatView(context)
    private val overlay = FrameLayout(context).apply { clipChildren = false }

    /** Bumped on each change, so art that arrives for an earlier program is dropped. */
    @Volatile
    private var token = 0
    private var shownKey: String? = null

    init {
        val inset = context.dp(Tokens.RING_INSET)
        card.addView(overlay, FrameLayout.LayoutParams(wPx, hPx).apply { setMargins(inset, inset, 0, 0) })
        overlay.addView(artBack, full())
        overlay.addView(artFront, full())
        overlay.addView(shade, full())
        overlay.addView(appIcon, FrameLayout.LayoutParams(context.dp(ICON_DP), context.dp(ICON_DP)).apply {
            setMargins(context.dp(TEXT_INSET), context.dp(TOP_INSET), 0, 0)
        })
        val text = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(TEXT_INSET), 0, context.dp(TEXT_INSET), context.dp(BAR_ROOM))
            addView(title, title.stack(LinearLayout.LayoutParams(-1, -2), bottom = context.dp(6)))
            addView(line, line.stack(LinearLayout.LayoutParams(-1, -2)))
        }
        overlay.addView(text, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        overlay.addView(track, FrameLayout.LayoutParams(-1, context.dp(BAR_H), Gravity.BOTTOM).apply {
            setMargins(context.dp(TEXT_INSET), 0, context.dp(TEXT_INSET), 0)
        })
        overlay.addView(fill, FrameLayout.LayoutParams(-1, context.dp(BAR_H), Gravity.BOTTOM).apply {
            setMargins(context.dp(TEXT_INSET), 0, context.dp(TEXT_INSET), 0)
        })
        fill.pivotX = 0f
        card.isLongClickable = true
    }

    /**
     * Shows [hero] (null empties it). The same program only refreshes its progress; a different one
     * fades its art in over the old when [animate].
     */
    fun set(hero: Hero?, animate: Boolean) {
        val changed = hero?.tile?.key != shownKey || hero?.program != current?.program
        // Nothing differs: leave the views alone, so a reload costs no layout here.
        if (!changed && hero != null && hero.signature == current?.signature) return
        current = hero
        if (hero == null) {
            shownKey = null
            token++
            artBack.setImageDrawable(null)
            artFront.animate().cancel()
            artFront.alpha = 0f
            card.visibility = View.INVISIBLE
            return
        }
        card.visibility = View.VISIBLE
        card.contentDescription = hero.tile.label
        showText(hero)
        showProgress(hero.tile.progress, firstShow = changed && animate)
        if (!changed) return
        shownKey = hero.tile.key
        val mine = ++token
        val banner = hero.tile.banner
        when {
            banner != null -> show(banner, animate)
            hero.tile.imageUrl != null -> images.load(
                hero.tile.imageUrl, wPx, hPx, context.dpf(MosaicLayout.HERO_RADIUS), isCurrent = { token == mine },
            ) { show(it, animate) }
        }
    }

    private fun showText(hero: Hero) {
        val program = hero.program
        shade.visibility = if (program) View.VISIBLE else View.GONE
        title.visibility = if (program) View.VISIBLE else View.GONE
        line.visibility = if (program) View.VISIBLE else View.GONE
        appIcon.visibility = if (program && hero.appIcon != null) View.VISIBLE else View.GONE
        appIcon.setImageBitmap(hero.appIcon)
        title.text = hero.tile.label
        line.text = lineFor(hero)
    }

    /** "Resume · 42 min left", or the app's name when the program has no progress. */
    fun lineFor(hero: Hero): String {
        val left = MosaicText.remaining(context, hero.tile)
        return if (left != null) context.getString(R.string.mosaic_resume_line, left) else hero.appLabel
    }

    private fun showProgress(progress: Float, firstShow: Boolean) {
        val on = progress >= 0f && current?.program == true
        track.visibility = if (on) View.VISIBLE else View.GONE
        fill.visibility = track.visibility
        if (!on) return
        fill.setBackgroundColor(Tokens.accent)
        fill.animate().cancel()
        if (firstShow && ValueAnimator.areAnimatorsEnabled()) {
            // Fills from empty by scale, a render property: no layout.
            fill.scaleX = 0f
            fill.animate().scaleX(progress).setStartDelay(BAR_DELAY_MS).setDuration(Tokens.GLIDE_MS).setInterpolator(Tokens.ease).start()
        } else {
            fill.scaleX = progress
        }
    }

    private fun show(bitmap: Bitmap, animate: Boolean) {
        artFront.animate().cancel()
        if (artBack.drawable == null || !animate || !ValueAnimator.areAnimatorsEnabled()) {
            artBack.setImageBitmap(bitmap)
            artFront.alpha = 0f
            return
        }
        artFront.setImageBitmap(bitmap)
        artFront.alpha = 0f
        artFront.animate().alpha(1f).setDuration(Tokens.APPEAR_MS).setInterpolator(Tokens.ease)
            .setListener(object : AnimatorListenerAdapter() {
                // Ends or is cancelled by a newer change: either way the back layer takes this art.
                override fun onAnimationEnd(animation: Animator) {
                    artBack.setImageBitmap(bitmap)
                    artFront.alpha = 0f
                    artFront.animate().setListener(null)
                }
            }).start()
    }

    /** The tile a card needs at construction: nothing drawn but its surface. */
    private fun placeholder() = Tile(
        key = "couch:hero", kind = Tile.Kind.PROGRAM, label = "", intent = Intent(),
        banner = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888),
    )

    private companion object {
        const val ICON_DP = 30
        const val TEXT_INSET = 20
        const val TOP_INSET = 16
        const val BAR_H = 4
        const val BAR_ROOM = 16
        const val BAR_DELAY_MS = 120L
        const val SHADE_TOP = 0x0D06100E
        const val SHADE_MID = 0x8006100E.toInt()
        const val SHADE_BOTTOM = 0xF206100E.toInt()
        const val TRACK = 0x2EFFFFFF
        fun full() = FrameLayout.LayoutParams(-1, -1)
    }
}
