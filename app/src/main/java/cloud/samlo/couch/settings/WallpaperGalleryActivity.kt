package cloud.samlo.couch.settings

import android.annotation.SuppressLint
import cloud.samlo.couch.ui.safeVPx
import cloud.samlo.couch.ui.safeHPx
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import cloud.samlo.couch.R
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.data.Fetcher
import cloud.samlo.couch.data.Images
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.data.UserFiles
import cloud.samlo.couch.data.WallpaperImages
import cloud.samlo.couch.data.WallpaperLibrary
import cloud.samlo.couch.data.WallpaperUpload
import cloud.samlo.couch.index.IndexText
import cloud.samlo.couch.phone.HomeReload
import cloud.samlo.couch.phone.Phones
import cloud.samlo.couch.ui.Card
import cloud.samlo.couch.ui.Fonts
import cloud.samlo.couch.ui.accentChip
import cloud.samlo.couch.ui.dpf
import cloud.samlo.couch.ui.plainChip
import cloud.samlo.couch.ui.Popover
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.Transitions
import cloud.samlo.couch.ui.Type
import cloud.samlo.couch.ui.UiScale
import cloud.samlo.couch.ui.dp
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Remote-friendly gallery using the same cards, focus rings and image pipeline as the launcher.
 * OK shows an image over the whole screen, a long press offers what else it can do, and deleting
 * asks for a second OK in the popover: no dialog boxes.
 */
class WallpaperGalleryActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val files by lazy { UserFiles(this) }
    private val images by lazy { Images(this, Fetcher(this)) }
    private lateinit var screen: FrameLayout
    private lateinit var frame: SettingsLayout
    private lateinit var grid: LinearLayout
    private lateinit var status: TextView
    private lateinit var add: TextView
    private lateinit var useMine: TextView
    private var adding = false
    /** The full-screen image showing, the thumbnail it came from, and the thumbnail whose actions are open. */
    private var preview: FrameLayout? = null
    private var previewCard: View? = null
    private var actions: Popover? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(UiScale.wrap(base))
    }

    override fun finish() {
        super.finish()
        Transitions.leave(this, Transitions.Kind.PAGE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Transitions.enter(this, Transitions.Kind.PAGE)
        Tokens.applyAccent(Config.load(files.dir).accent)
        // The same frame as Customize's pages: breadcrumb, title and hint, the list, a key hint.
        frame = SettingsLayout(this)
        frame.useDescription(false)
        frame.fullColumn()
        frame.breadcrumb.text = getString(R.string.breadcrumb, getString(R.string.settings_title), getString(R.string.group_look))
        frame.title.setText(R.string.gallery_title)
        frame.hint.setText(R.string.gallery_help)
        frame.keys.text = getString(R.string.gallery_keys, getString(R.string.group_look))
        grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        add = chip(R.string.gallery_add, accent = true) { pick() }
        useMine = chip(R.string.gallery_use_mine, accent = false) { if (useMineReason == 0) use() else toast(useMineReason) }
        status = TextView(this).apply {
            textSize = Type.LABEL; typeface = Fonts.hanken(this@WallpaperGalleryActivity, 500); setTextColor(Tokens.textMuted)
        }
        frame.list.clipChildren = false
        frame.list.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(16))
            addView(add, LinearLayout.LayoutParams(WRAP_CONTENT, dp(40)))
            addView(useMine, LinearLayout.LayoutParams(WRAP_CONTENT, dp(40)).apply { marginStart = dp(12) })
            addView(status, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(20) })
        })
        frame.list.addView(grid)
        // A plain frame over the whole screen, so a preview covers the gallery without a dialog.
        screen = FrameLayout(this).apply { addView(frame.root, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
        setContentView(screen)
        add.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        HomeReload.listener = { runOnUiThread { load() } }
        load()
    }

    override fun onPause() { HomeReload.listener = null; super.onPause() }
    override fun onDestroy() { worker.shutdown(); images.shutdown(); super.onDestroy() }

    // Opted out of predictive back in the manifest, so this legacy hook still sees Back.
    @SuppressLint("GestureBackNavigation")
    @Suppress("DEPRECATION")
    @Deprecated("A preview closes with Back; the gallery leaves the screen.")
    override fun onBackPressed() {
        if (preview != null) closePreview() else super.onBackPressed()
    }

    /** Pills like the update chip on the home screen: the accent one is the main action. */
    private fun chip(label: Int, accent: Boolean, click: () -> Unit) = TextView(this).apply {
        setText(label)
        textSize = Type.BODY
        typeface = Fonts.hanken(this@WallpaperGalleryActivity, 500)
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        setTextColor(if (accent) Tokens.accent else Tokens.textPrimary)
        background = if (accent) accentChip(this@WallpaperGalleryActivity) else plainChip(this@WallpaperGalleryActivity)
        setPadding(dp(20), 0, dp(20), 0)
        setOnClickListener { click() }
    }

    /** Ambient mode takes the whole folder, so this picks the source, as the toolbar's button does. */
    private fun use() {
        Config.load(files.dir).apply { wallpaper = "custom" }.save(files.dir)
        Phones.configChanged(Config.load(files.dir))
        toast(R.string.gallery_selected)
        showStatus(hasImages)
    }

    private var hasImages = false

    /** Why "Use my images" can't run now (a string resource), or 0 when it can. */
    private var useMineReason = R.string.gallery_use_none

    /** Which source ambient mode shows now, and whether switching to the images is possible. */
    private fun showStatus(images: Boolean) {
        hasImages = images
        val source = Config.load(files.dir).wallpaper
        val label = getString(when (source) {
            "reddit" -> R.string.wallpaper_reddit
            "gradient" -> R.string.wallpaper_gradient
            "custom" -> R.string.wallpaper_custom
            else -> R.string.wallpaper_daily
        })
        status.text = getString(R.string.gallery_status, label)
        // Nothing to switch to without an image, or when the images are already the source.
        val enabled = images && source != "custom"
        // Still focusable when there is nothing to switch to: OK says why instead of doing nothing.
        useMine.alpha = if (enabled) 1f else DISABLED
        useMineReason = if (enabled) 0 else if (!images) R.string.gallery_use_none else R.string.gallery_use_already
    }

    /** What to do with no images: lead with the phone, then the file picker. */
    private fun emptyCard(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(dp(32), dp(24), dp(32), dp(24))
        background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dpf(12f); setColor(Tokens.surface) }
        addView(LinearLayout(this@WallpaperGalleryActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@WallpaperGalleryActivity).apply {
                setText(R.string.gallery_empty_title); textSize = Type.HEADING; typeface = Fonts.hanken(this@WallpaperGalleryActivity, 500); setTextColor(Tokens.textPrimary)
            })
            addView(TextView(this@WallpaperGalleryActivity).apply {
                setText(R.string.gallery_empty_body); textSize = Type.BODY; typeface = Fonts.hanken(this@WallpaperGalleryActivity, 500); setTextColor(Tokens.textMuted)
                setLineSpacing(0f, 1.2f)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(LinearLayout(this@WallpaperGalleryActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@WallpaperGalleryActivity).apply {
                setText(R.string.gallery_phone_title); textSize = Type.BODY; typeface = Fonts.hanken(this@WallpaperGalleryActivity, 600); setTextColor(Tokens.textPrimary)
            })
            addView(TextView(this@WallpaperGalleryActivity).apply {
                setText(R.string.gallery_phone_body); textSize = Type.LABEL; typeface = Fonts.hanken(this@WallpaperGalleryActivity, 500); setTextColor(Tokens.textMuted)
                setLineSpacing(0f, 1.2f)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(32) })
    }

    private fun load() {
        if (isDestroyed) return
        worker.execute {
            val entries = runCatching { WallpaperLibrary(checkNotNull(files.dir)).entries() }.getOrNull()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                grid.removeAllViews()
                frame.hint.setText(if (entries == null) R.string.gallery_failed else R.string.gallery_help)
                showStatus(!entries.isNullOrEmpty())
                // The card explains the empty gallery; once there is an image it steps aside.
                if (entries != null && entries.isEmpty()) grid.addView(emptyCard(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                entries.orEmpty().chunked(3).forEach { chunk ->
                    val row = LinearLayout(this).apply { clipChildren = false }
                    chunk.forEach { entry ->
                        val tile = Tile(entry.id, Tile.Kind.PROGRAM, entry.file.name, Intent(), imageUrl = entry.file.path)
                        val card = Card(this, tile, 260, 146, images, true, "gallery") {}
                        card.setOnClickListener { previewImage(entry, card) }
                        card.isLongClickable = true
                        card.setOnLongClickListener {
                            showActions(entry, card)
                            true
                        }
                        row.addView(card)
                    }
                    grid.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(16) })
                }
            }
        }
    }

    /** What a thumbnail can do, in a popover beside it: use it, see it full screen, or delete it. */
    private fun showActions(entry: WallpaperLibrary.Entry, card: View) {
        if (actions != null) return
        val items = listOf(
            Popover.Item(R.drawable.ic_menu_wallpaper, getString(R.string.gallery_use)) { use() },
            Popover.Item(R.drawable.ic_menu_fullscreen, getString(R.string.gallery_fullscreen)) { previewImage(entry, card) },
            // A delete is never one press away: the row asks again, in the warning colour.
            Popover.Item(
                R.drawable.ic_menu_trash,
                getString(R.string.gallery_delete),
                warn = true,
                confirm = getString(R.string.gallery_delete_again),
            ) { delete(entry) },
        )
        actions = Popover(this, card, items, GALLERY_PANEL_W).apply {
            setOnDismissListener { if (actions === this) actions = null }
            show()
        }
    }

    /**
     * The image over the whole screen, on black, its name in the corner: Back or OK closes it. It is
     * a view of this screen rather than a dialog, so the picture gets every pixel.
     */
    private fun previewImage(entry: WallpaperLibrary.Entry, card: View) {
        if (preview != null) return
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = entry.file.name
        }
        val name = IndexText(this, Type.CAPTION, 500, Tokens.textMuted).apply { text = entry.file.name }
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            isFocusable = true
            isClickable = true
            addView(image, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(name, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
                leftMargin = safeHPx()
                bottomMargin = safeVPx()
            })
            setOnClickListener { closePreview() }
        }
        screen.addView(overlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        preview = overlay
        previewCard = card
        overlay.requestFocus()
        // The picture comes from the cards' own pipeline: decoded once, off the UI thread.
        worker.execute {
            val bitmap = runCatching {
                WallpaperImages.jpeg(entry.file, true)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            }.getOrNull()
            runOnUiThread {
                if (preview === overlay && !isFinishing && !isDestroyed) image.setImageBitmap(bitmap)
                else bitmap?.recycle()
            }
        }
    }

    private fun closePreview() {
        val overlay = preview ?: return
        preview = null
        (overlay.parent as? FrameLayout)?.removeView(overlay)
        // The thumbnail takes the remote back, so up, down and OK keep working after a preview.
        previewCard?.requestFocus()
        previewCard = null
    }

    private fun delete(entry: WallpaperLibrary.Entry) {
        worker.execute {
            val ok = runCatching { WallpaperLibrary(checkNotNull(files.dir)).delete(entry.id) }.isSuccess
            runOnUiThread { if (ok) changed() else toast(R.string.gallery_failed) }
        }
    }

    private fun pick() {
        if (adding) return
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE)
            }, PICK)
        } catch (e: ActivityNotFoundException) { toast(R.string.gallery_phone_import) }
    }

    @Deprecated("Activity result API used without an AndroidX dependency")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        adding = true
        frame.hint.setText(R.string.gallery_importing)
        worker.execute {
            val ok = runCatching {
                // Some document providers do not know the length: bound the stream ourselves.
                val bytes = checkNotNull(contentResolver.openInputStream(uri)).use { input ->
                    val buffer = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(WallpaperLibrary.CHUNK_BYTES)
                    while (true) {
                        val count = input.read(chunk)
                        if (count < 0) break
                        require(buffer.size() + count <= WallpaperLibrary.MAX_BYTES)
                        buffer.write(chunk, 0, count)
                    }
                    buffer.toByteArray()
                }
                WallpaperUpload().use { upload ->
                    val id = UUID.randomUUID().toString()
                    upload.begin(checkNotNull(files.dir), id, "Photo", bytes.size)
                    var offset = 0
                    while (offset < bytes.size) {
                        val end = minOf(offset + WallpaperLibrary.CHUNK_BYTES, bytes.size)
                        upload.append(id, offset, bytes.copyOfRange(offset, end)); offset = end
                    }
                    upload.finish(id) { file -> WallpaperImages.format(file)?.takeIf { WallpaperImages.jpeg(file, false) != null } }
                }
            }.isSuccess
            runOnUiThread {
                adding = false
                if (!isFinishing && !isDestroyed) { if (ok) changed() else { toast(R.string.gallery_failed); load() } }
            }
        }
    }

    private fun changed() {
        Phones.broadcast(JSONObject().put("t", "wallpapers.changed"))
        if (!isDestroyed && !isFinishing) load()
    }

    private fun toast(label: Int) = Toast.makeText(this, label, Toast.LENGTH_LONG).show()
    private companion object {
        const val PICK = 801
        const val DISABLED = 0.45f
        /** Wide enough for the second-press delete warning, in either language. */
        const val GALLERY_PANEL_W = 260
    }
}
