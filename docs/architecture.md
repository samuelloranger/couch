# Architecture

Couch is one Gradle module of plain Kotlin on framework Views. Fifteen packages, each with one job;
no file is longer than about 160 lines.

```
cloud.samlo.couch
├── MainActivity, HomeAccessibilityService, MediaListener, BootReceiver
├── home/      the home screen's wiring: loading, system watchers, long-press menus, ambient
├── ui/        reusable views: Card, Ambient, chips, tokens, interface size, transitions
├── data/      config, apps, inputs, channels, weather, wallpapers, image pipeline
├── update/    daily release check, download, checksum, Android's package installer
├── settings/  Customize: activity shell, option rows, one file per page, icon picker
├── index/     what the home screen is built from: tile data, app sheet, folder grid, Inputs menu, Home Assistant pills
├── mosaic/    the home screen itself: layout math, header, hero, tiles, panels, move, entrance
├── godmode/   the hidden page: TV settings, real-home takeover, tools, frame readouts
├── debloat/   removing the apps a TV came with, measured and reversible, through the TV's own shell
├── adb/       a small ADB client (key, protocol, shell) for the TV's own debugging port
├── measure/   frame timing: the HUD, the meter and the benchmark (reached only from debug builds)
├── sync/      screen time shared between TVs: snapshot and merge, pairing, a bounded socket server
├── phone/     the iPhone app's sessions: encrypted frames, settings, keys, text and the picture
└── capture/   a low-latency screen capture run under app_process, with screenrecord as fallback
```

The four classes at the root are referenced by name from the TV's settings (the launcher entry,
the accessibility service, the notification listener, the boot receiver), so they keep their name
and package. `MainActivity` only forwards lifecycle calls and keys to `home.HomeScreen`.

## Data flow

```text
loader thread                                         main thread
─────────────                                         ───────────
config.json ─▶ HomeLoader
                ├─ AppSource ───┐
                ├─ InputSource ─┼─▶ IndexBuilder ─IndexData─▶ MosaicScreen.bind
                ├─ Programs ────┘                               │
                └─ Weather, Wallpapers                          ▼
                                                     MosaicTiles / MosaicHero / Card
settings/* ─▶ config.json
```

1. `HomeLoader` runs on a single background thread: it reads `config.json`, lists apps and inputs,
   queries preview channels and screen time, and fetches the weather and the ambient pictures.
   Banners are rendered there, at their final pixel size: big tiles, the others and the hero each at
   their own (an app with no banner gets its icon on its edge colour, drawn the same way). The apps
   are applied first, then the network extras (weather, pictures); on the first load after start the
   apps also go before the preview channels, the slowest local query. The home screen stays hidden
   until that first bind, then plays its entrance once per process.
2. `IndexBuilder` turns that into `IndexData`: the tiles in display order (the first
   `MosaicLayout.bigCount` are the big tiles, the rest the others A to Z), each with what it offers,
   and the hero's pick (`HeroPick`: Watch Next, else a program with progress, else the most used
   app's first program, else its banner).
3. `MosaicScreen.bind` applies it on the main thread. A tile whose data and size didn't change is
   the same view as before (`MosaicTiles.sync`), and the focused one is never removed before focus
   has somewhere to go, so reloads don't move you.

Loads happen on every return to the home screen and when apps or inputs change
(`SystemWatchers`). Because unchanged tiles aren't touched, a reload is invisible.

## Views and motion

- **`Card`** animates only scale and the ring's alpha on focus. Its content (`CardContent`) is a
  pre-rounded bitmap, remote art loaded at its exact size, or an icon with a label.
- **`Tokens`** holds every colour, size and timing. Everything shares one expo-out curve.

## Home screen

`MosaicScreen` is the home screen. `MosaicLayout` (plain Kotlin, unit tested) works every position out
of the canvas (`canvasW()`, `canvasH()` and the safe margins: 960x540 dp at full size, about
1129x635 at the default interface size): the column counts, tile sizes and rows. The screen places
its children from those boxes when it binds, so focus moves never lay out.

- **`MosaicHeader`**: the clock, the animated weather, then (right) the chips and the Home Assistant
  pills (`HomeRow`, `HomePill`: as many as fit, chips first).
- **`MosaicHero`** is the Resume tile: a `Card` built once and updated in place, so it never loses
  focus. Art loaded at its pixel size; a new program's art fades in over the old.
- **`MosaicTiles`** places the big tiles, the others and the Inputs and Settings tiles as `Card`s.
  A tile is only rebuilt when its tile data, size or look changes.
- **`MosaicNav`** is the D-pad: the nearest tile that way, on plain boxes (unit tested); it stops at
  the edges. `MosaicScreen.focusSearch` uses it over every reachable view.
- **Glide.** Focus in the others' rows moves the whole page by `translationY` (one animator,
  retargeted on each move, `Tokens.GLIDE_MS`); the header fades out as it leaves. Focus back at the top
  glides it down. The caption under the main block cross-fades (80 ms out, 160 ms in).
- **`MosaicPanel`** is the long-press menu: an `AppSheet` in a panel sliding in from the right over a
  scrim (translation and alpha). **`FolderPanel`** opens a folder's `FolderGrid` the same way.
- **`MosaicMove`**: the focused big tile lifts and the D-pad moves it among the big tiles, the others
  gliding by translation; OK drops it (`Folders.drop`), Back cancels.
- **`MosaicIntro`**: the cold-start entrance, one animator driving alpha and translationY with a
  stagger. Returning from an app plays a short fade-up of the whole page; launching zooms the app out
  of its tile (`ActivityOptions.makeScaleUpAnimation`).
- **`AppSheet`** is an app's page: icon, name, then arrange tiles, a Manage list, Uninstall alone
  below, and the folder list as a second page. It routes its own D-pad moves.
- **`InputMenu`** is the Inputs panel: a dialog window beside the Inputs tile, its `InputMenuRow`s
  with a gliding selection. Being a window, it takes the remote while open and gives focus back
  to the tile when Back closes it.
- **`Recommendations`** turns Fire TV's recommendation notifications (read through `MediaListener`)
  into one channel per app that has no preview channel; `Programs` lists them with the others.
- **`Usage`** reads usage events (with usage access) into seven days per app; `Usage.Tally` is the
  pure part and is unit tested. **`SystemInfo`** gives Godmode its readings.
- Text uses Hanken Grotesk (`Fonts`, a Latin subset of the variable font in `assets/fonts`, OFL).

## Data

- **`Config`** is the user's setup; `ConfigJson` reads and writes it atomically. Unknown or broken
  values fall back to defaults instead of failing.
- **`AppSource` / `InputSource` / `Programs`** produce `Tile`s, the one data type every card shows.
  Inputs get their name from the TV's label or the connected CEC device, and their icon from
  `InputIcon.resolve`.
- **`Images`** is the image pipeline: `Fetcher` downloads, `DiskCache` keeps remote art on disk
  (60 MB budget), and decoded bitmaps sit in a memory cache sized from the heap.
- **`Weather`** (Open-Meteo, with Meteocons icons by Bas Milius, MIT, as animated vectors) and **`Wallpapers`** (Bing, a subreddit through Arctic Shift, a local
  image) cache every answer in preferences, so a network hiccup keeps the last good result.

## Settings

`SettingsActivity` hosts one page at a time, chosen by an intent extra. The main page is a
`Rail` of the four `Group`s down the left, each with a one-line summary of how it is set, and the
focused group's options on the right; Right or OK steps into them, Back or Left steps out. The
pages that belong to a group (channels, apps, inputs, permissions, other TVs, remote buttons) show
the same rail without focus, their group lit. Godmode and its built-in apps page keep the full
width. Pages build their list from `OptionList` helpers, each producing an `OptionRow` whose right
side shows what kind of row it is: `choice` (every option side by side when two or three short ones
fit, else `‹ value ›`), `swatches` (the accent colours), `toggle` (a switch), `text` (an underlined
value that opens the keyboard), `page` (`›`, opens another page), `leaves` (`↗`, opens one of
Android's screens or goes back home) and `link` (an action done in place, no arrow). The focused
row opens its help under its title. Every change is saved immediately; the home screen picks it up
when it resumes.
`IconPickerActivity` shows input icons as real `Card`s.

### Interface size and the canvas

Couch draws smaller than the TV's default so more fits on screen, without changing the TV's
resolution. `ui/UiScale` stores the size (100, 90 or 85 %, default 85) in the preferences file
rather than the config, so it is per TV and never shared, and every Activity wraps its base
context with `UiScale.wrap` in `attachBaseContext`: the same pixels at a lower density, so dp and
sp both shrink. Dialogs (`Popover`, `InputMenu`) inherit it from their activity. The accessibility
service keeps its own context for windows but builds the remote panels' views from a wrapped one.
At 85 % a 1080p screen is about 1129x635 dp, so layouts outside the home screen read the real
canvas through `canvasW()`, `canvasH()`, `safeH()` and `safeV()` (`ui/Screen.kt`; `safeHPx` and
`safeVPx` for margins) instead of assuming 960x540. Changing the size in Customize rebuilds that
page with a fade, and the home screen rebuilds on its next resume.

### Transitions

Window animations live in `res/anim` with the expo-out curve of `Tokens.ease` as an interpolator
(`ui/Transitions`): Customize opens with a fade and a 0.97 to 1 scale, and the pages inside it
step in from the right and leave to the right. In Customize's detail column a changed row slides
in a few dp and fades, interruptibly. `Popover` and `InputMenu` arrive with a view animation and
leave through a short window fade, so dismissing stays immediate for the caller.

## Godmode and Other TVs

Both are off until the user turns them on, and neither costs the home screen anything while off.

- **Godmode** reaches the TV's own `shell` right through `adb/`: a small client that talks to the
  TV's debugging port from inside the app, so removing built-in apps (`debloat/`) and changing
  TV-wide settings (`godmode/`) need no computer. One `Engine` holds one connection per visit, so
  Android's "Allow debugging?" question appears at most once.
- **Other TVs** (`sync/`) sends each TV's last week of per-app usage to the TVs it is paired with.
  `Snapshot` and `Merge` are plain Kotlin with no Android in them: a snapshot pins its days to
  dates, and the merge adds peers to this TV's live figures, matching apps by package and then by
  name. `Server` and `Client` speak a small framed protocol over TCP; `Discovery` uses the
  platform's own mDNS. It also keeps the shared settings the same: `Config.save` writes only the
  keys a caller changed and reports them, `SharedSettings` times each change, and two TVs swap
  their timed settings, the newest of each winning. See [Other TVs](sync.md) for what is shared and
  how pairing works.
- **Phone** (`phone/`) answers the iPhone app on the same port. A phone pairs like a TV, then each
  session derives its own keys from the pairing key and seals every frame with AES-GCM, counting
  frames per direction. Keys go through the relay's virtual keyboard (else `input keyevent`), and
  the picture comes from `capture/`, a small encoder run under `app_process` through the TV's own
  ADB or root, falling back to `screenrecord`. See [Phone](phone.md).

## HOME takeover

`HomeAccessibilityService` only receives window-state events from the stock launchers' packages
and opens `MainActivity` when one appears. It never filters keys. With `WRITE_SECURE_SETTINGS`,
`HomeAccessibilityService.restore` puts the service back in Android's enabled list after a
force-stop removes it; `HomeScreen` and `BootReceiver` call it.

## Tests

JVM unit tests (`app/src/test`) cover the pure logic: config defaults, round-trip and migrations,
input icon guessing, row ordering, weather conditions, subreddit image filtering, input keys,
and how usage events add up to screen time.
