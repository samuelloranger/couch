package cloud.samlo.couch.index

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import cloud.samlo.couch.data.AppLabels
import cloud.samlo.couch.data.AppSource
import cloud.samlo.couch.data.AppUsage
import cloud.samlo.couch.data.Banners
import cloud.samlo.couch.data.Config
import cloud.samlo.couch.data.Folders
import cloud.samlo.couch.data.InputSource
import cloud.samlo.couch.data.Programs
import cloud.samlo.couch.data.Tile
import cloud.samlo.couch.data.Usage
import cloud.samlo.couch.mosaic.FolderArt
import cloud.samlo.couch.mosaic.HeroPick
import cloud.samlo.couch.mosaic.MosaicLayout
import cloud.samlo.couch.mosaic.mosaicLayout
import cloud.samlo.couch.sync.Sync
import cloud.samlo.couch.ui.Tokens
import cloud.samlo.couch.ui.dp
import cloud.samlo.couch.ui.dpf
import java.io.File
import java.text.Collator
import java.util.Locale

/**
 * One tile of the home screen: an app or a folder. Its [app] tile carries the banner rendered at
 * the size the Mosaic draws it (a big tile or an other), a small rounded [icon], its available
 * channels, and its last week of use.
 *
 * A folder's key is [FOLDER] plus its id, and it holds the apps it stands for in [folderApps].
 */
class IndexChannel(val id: Long, val title: String, val programs: List<Tile>)

class IndexEntry(
    val app: Tile,
    val icon: Bitmap?,
    val channels: List<IndexChannel>,
    preferredChannel: String?,
    val usage: AppUsage?,
    /** The apps a folder tile stands for, in the order shown; empty for an app. */
    val folderApps: List<IndexEntry> = emptyList(),
) {
    val channel = channels.firstOrNull { it.id.toString() == preferredChannel } ?: channels.firstOrNull()
    val programs get() = channel?.programs.orEmpty()
    val key: String get() = app.key
    val signature: String = "${app.signature}|${icon?.generationId}|${channel?.id}|" +
        "${usage?.perDayMs?.joinToString(",")}|${usage?.opens}|${usage?.lastUsed}|" +
        channels.joinToString(";") { "${it.id}|${it.title}|" + it.programs.joinToString(";") { tile -> tile.signature } } +
        folderApps.joinToString(";") { it.signature }

    /** True for a folder tile, which stands for its [folderApps]: OK opens the folder instead of an app. */
    val isFolder: Boolean get() = isFolderKey(key)

    /** The folder a folder tile shows; null for an app. */
    val folderId: String? get() = key.takeIf { isFolder }?.removePrefix(FOLDER)

    companion object {
        /** A folder tile's key starts with this and its id follows: never an app. */
        const val FOLDER = "folder:"

        /** True for a folder tile's key: its id follows [FOLDER]. */
        fun isFolderKey(key: String): Boolean = key.startsWith(FOLDER)
    }
}

/** What the hero shows: a program to resume, or else an app's banner at the hero's size. */
class Hero(val tile: Tile, val appKey: String?, val appLabel: String, val appIcon: Bitmap?, val program: Boolean) {
    val signature: String get() = "${tile.signature}|$appKey|$appLabel|$program|${appIcon?.generationId}"
}

class IndexData(
    /** Every tile in display order: the first [bigCount] are the big tiles, the rest the others, A to Z. */
    val entries: List<IndexEntry>,
    /** How many of [entries] sit in the big tiles. */
    val bigCount: Int,
    /** False without usage access: no screen time, apps in the user's order. */
    val usageKnown: Boolean,
    val inputs: List<Tile>,
    /** False while the channels are still being read: the hero waits rather than say nothing is playing. */
    val channelsKnown: Boolean = true,
    /** Watch Next programs from every app, the hero's first choice while the setting is on. */
    val watchNext: List<Tile> = emptyList(),
    val hero: Hero? = null,
    val layout: MosaicLayout,
    val iconsDir: File? = null,
)

/** Builds [IndexData] on the loader thread. */
object IndexBuilder {
    /**
     * [withChannels] false skips the preview-channel queries and the other-TV merge, for callers that list only apps and inputs.
     * [banners] false skips rendering banners and folder art, for callers that show only icons and labels.
     */
    fun build(context: Context, config: Config, iconsDir: File?, withChannels: Boolean = true, banners: Boolean = true): IndexData {
        val apps = apps(context, config, iconsDir, otherTvs = withChannels, banners = banners)
        return if (withChannels) withChannels(context, config, apps) else apps
    }

    /** The tiles in order, with icons and screen time but no channels yet: the quick part on a cold start. */
    fun apps(
        context: Context,
        config: Config,
        iconsDir: File?,
        otherTvs: Boolean = true,
        layout: MosaicLayout = context.mosaicLayout(),
        banners: Boolean = true,
    ): IndexData {
        val others = Size(context.dp(layout.otherW), context.dp(layout.otherH), context.dpf(MosaicLayout.OTHER_RADIUS))
        val big = Size(context.dp(layout.bigW), context.dp(layout.bigH), context.dpf(MosaicLayout.BIG_RADIUS))
        val infos = AppSource.launchable(context.packageManager)
        val apps = AppSource.tiles(context, config, iconsDir, others.w, others.h, others.radius, banners)
        val usage = Usage.lastWeek(context)?.let { if (otherTvs && config.syncEnabled && config.syncAllTvs) Sync.withOtherTvs(context, it) else it }
        val byKey = apps.associateBy { it.key }
        val folderUsage = config.folders.associate { folder ->
            // Only the apps this TV still shows count: a hidden member is no part of the tile.
            folderKey(folder.id) to Folders.usage(folder.apps.filter { it in byKey }.mapNotNull { usage?.get(it) })
        }
        // A folder takes its apps' time together, so it sorts where that much use puts it.
        val slots = Folders.arrange(apps.map { it.key }, config, usage?.mapValues { it.value.weekMs }, byKey.keys)
        fun entry(slot: Folders.Slot, size: Size): IndexEntry = when (slot) {
            is Folders.Slot.App -> {
                val tile = if (banners && size === big) AppSource.tileFor(context, config, iconsDir, slot.key, size.w, size.h, size.radius, infos) else null
                IndexEntry(app = tile ?: byKey.getValue(slot.key), icon = icon(context, slot.key), channels = emptyList(), preferredChannel = null, usage = usage?.get(slot.key))
            }
            is Folders.Slot.Group -> folderEntry(context, config, iconsDir, infos, slot, size, folderUsage, banners)
        }
        val shown = slots.take(layout.bigCount).map { entry(it, big) }
        val collator = Collator.getInstance(Locale.getDefault())
        val rest = slots.drop(layout.bigCount).map { entry(it, others) }.sortedWith { a, b -> collator.compare(a.app.label, b.app.label) }
        return IndexData(
            shown + rest, shown.size, usage != null, InputSource.tiles(context, config, iconsDir),
            channelsKnown = false, layout = layout, iconsDir = iconsDir,
        )
    }

    /** [data] with each app's preview channels and the hero's pick: the slow part, about a second on a weak TV. */
    fun withChannels(context: Context, config: Config, data: IndexData): IndexData {
        val channels = Programs.channels(context, config).groupBy { it.packageName }
        val entries = data.entries.map { e ->
            // A folder keeps the apps it stands for as they are: its grid never shows their channels.
            if (e.isFolder) e else IndexEntry(
                app = e.app,
                icon = e.icon,
                channels = channels[e.key].orEmpty().map { IndexChannel(it.id, Programs.title(context, it.packageName, it.name, ", "), it.tiles) },
                preferredChannel = config.preferredChannels[e.key],
                usage = e.usage,
            )
        }
        // Watch Next changed since the quick part: it is read here, with the channels, off the main thread.
        val watchNext = if (config.continueWatching) Programs.watchNext(context, config) else emptyList()
        return IndexData(
            entries, data.bigCount, data.usageKnown, data.inputs, watchNext = watchNext,
            hero = hero(context, config, data, entries, watchNext), layout = data.layout, iconsDir = data.iconsDir,
        )
    }

    /** What the hero resumes: see [HeroPick]; with no program anywhere, the most used app's banner, large. */
    private fun hero(context: Context, config: Config, data: IndexData, entries: List<IndexEntry>, watchNext: List<Tile>): Hero? {
        val byUse = entries.filterNot { it.isFolder }.sortedByDescending { it.usage?.weekMs ?: 0L }
        val program = HeroPick.pick(watchNext, byUse.map { it.programs }) { it.progress >= 0f }
        if (program != null) {
            val owner = byUse.firstOrNull { it.key == program.packageName }
            val label = owner?.app?.label ?: program.packageName?.let { AppLabels.of(context, it) }.orEmpty()
            return Hero(program, program.packageName, label, program.packageName?.let { heroIcon(context, it) }, program = true)
        }
        val top = byUse.firstOrNull() ?: return null
        val layout = data.layout
        val tile = AppSource.tileFor(
            context, config, data.iconsDir, top.key, context.dp(layout.heroW), context.dp(layout.heroH), context.dpf(MosaicLayout.HERO_RADIUS),
        ) ?: return null
        return Hero(tile, top.key, top.app.label, heroIcon(context, top.key), program = false)
    }

    /** A folder's tile: its name, its members and their icons' 2x2 mark at the tile's size. */
    private fun folderEntry(
        context: Context,
        config: Config,
        iconsDir: File?,
        infos: List<ResolveInfo>,
        group: Folders.Slot.Group,
        size: Size,
        usage: Map<String, AppUsage>,
        banners: Boolean,
    ): IndexEntry {
        // The folder's own grid draws its apps' banners at its own card size.
        val members = group.members.mapNotNull {
            AppSource.tileFor(context, config, iconsDir, it, context.dp(Tokens.APP_W), context.dp(Tokens.APP_H), context.dpf(Tokens.CARD_RADIUS), infos, banners)
        }.map { tile ->
            IndexEntry(app = tile, icon = icon(context, tile.key), channels = emptyList(), preferredChannel = null, usage = null)
        }
        val key = folderKey(group.id)
        val art = if (banners) FolderArt.render(context, members.map { it.key }, size.w, size.h, size.radius) else null
        return IndexEntry(
            app = Tile(key = key, kind = Tile.Kind.APP, label = group.name, intent = Intent(), banner = art),
            icon = null,
            channels = emptyList(),
            preferredChannel = null,
            usage = usage[key],
            folderApps = members,
        )
    }

    /** The app's launcher icon as a small rounded square, rendered once per app version. */
    private fun icon(context: Context, pkg: String): Bitmap? = rounded(context, pkg, context.dp(IndexTokens.LIST_ICON), "icon")

    /** The small icon on the hero, a little larger than the list's. */
    private fun heroIcon(context: Context, pkg: String): Bitmap? = rounded(context, pkg, context.dp(HERO_ICON_DP), "hero")

    private fun rounded(context: Context, pkg: String, size: Int, tag: String): Bitmap? {
        val pm = context.packageManager
        val updated = try {
            pm.getPackageInfo(pkg, 0).lastUpdateTime
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }
        return Banners.memoized("$tag|$pkg|$size|$updated") {
            try {
                Banners.render(pm.getApplicationIcon(pkg), size, size, context.dpf(IndexTokens.ICON_RADIUS))
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
        }
    }

    /** A tile's pixel size and corner radius. */
    private class Size(val w: Int, val h: Int, val radius: Float)

    private const val HERO_ICON_DP = 30

    private fun folderKey(id: String) = IndexEntry.FOLDER + id
}
