# Architecture

Couch is one Gradle module of plain Kotlin on framework Views. Fourteen packages, each with one job;
no file is longer than about 160 lines.

```
cloud.samlo.couch
├── MainActivity, HomeAccessibilityService, MediaListener, BootReceiver
├── home/      the home screen's wiring: loading, system watchers, long-press menus, ambient
├── ui/        reusable views: Card, FocusRow, Ambient, NowPlaying, chips, tokens
├── data/      config, apps, inputs, channels, weather, wallpapers, image pipeline
├── update/    daily release check, download, checksum, Android's package installer
├── settings/  Customize: activity shell, option rows, one file per page, icon picker
├── index/     the home screen itself: app list, program text, channel row, the week, system line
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
                ├─ InputSource ─┼─▶ IndexBuilder ─IndexData─▶ IndexScreen.bind
                ├─ Programs ────┘                               │
                └─ Weather, Wallpapers                          ▼
                                                     AppList / FocusRow / Card
settings/* ─▶ config.json
```

1. `HomeLoader` runs on a single background thread: it reads `config.json`, lists apps and inputs,
   queries preview channels and screen time, and fetches the weather and the ambient pictures.
   Banners are rendered there, at their final pixel size. The apps are applied first, then the
   network extras (weather, pictures); on the first load after start the apps also go before the
   preview channels, the slowest local query. The Index stays hidden until that first bind, then
   fades in whole.
2. `IndexBuilder` turns that into `IndexData`: the apps in order, each with what it offers.
3. `IndexScreen.bind` applies it on the main thread. Rows and cards whose data didn't change are
   left alone (`FocusRow.update` and `arrange`), and the focused one is never detached before
   focus has somewhere to go, so reloads don't move you.

Loads happen on every return to the home screen and when apps or inputs change
(`SystemWatchers`). Because unchanged rows aren't touched, a reload is invisible.

## Views and motion

- **`Card`** animates only scale and the ring's alpha on focus. Its content (`CardContent`) is a
  pre-rounded bitmap, remote art loaded at its exact size, or an icon with a label.
- **`FocusRow`** never scrolls: it translates its strip so the focused card sits at a fixed
  anchor, retargeting one animation per move. It draws the focused card last and keeps left/right
  inside the row.
- **`Tokens`** holds every colour, size and timing. Everything shares one expo-out curve.

## Home screen

`IndexScreen` is the home screen, called Index in the docs. Everything sits at fixed positions
from `IndexTokens` (dp on the 960x540 canvas), so focus moves never lay out.

- **`AppList`** glides its column by translation instead of scrolling; `AppRow` only swaps colours when
  selected. `IndexScreen.focusSearch` routes the D-pad between the list, the channel row (a
  `FocusRow` of `Card`s with a thin ring), the rail (`IndexRail`) and the Home Assistant row.
- **`Spotlight`** is text only: the channel line with the place in the row, and under the cards the
  position dots and the focused program's title, synopsis and progress. The pictures are the
  channel's cards, so moving along them decodes no larger copy of their art. The program shown is
  the card the row last stood on, so the text and the strip never disagree.
- **`AppSheet`** is an app's page in the right column: icon, name, then actions. An app without a
  channel shows one inline (an Open button); the long-press menu shows another over the whole column
  (arrange tiles, a Manage list, Uninstall alone below, and the folder list as a second page). One
  component, built from one `Spec`, so both look and move alike; the sheet routes its own D-pad moves.
- **`StatsBar`** shows the week's total, when the app was last opened, and a bar per day; without
  usage access a button opens Android's own screen for it.
- **`IndexRail`** is the strip down the left edge: Home (marks the screen, not an action), Inputs and
  Settings, at fixed positions; focus only repaints colours. Its items open `InputMenu` and Customize.
- **`InputMenu`** is the Inputs panel: a dialog window beside the rail item, its
  `InputMenuRow`s set like the app list, with the same gliding selection. Being a window, it takes
  the remote while open and gives focus back to the rail item when Back closes it.
- **`Recommendations`** turns Fire TV's recommendation notifications (read through `MediaListener`)
  into one channel per app that has no preview channel; `Programs` lists them with the others.
- **`Usage`** reads usage events (with usage access) into seven days per app; `Usage.Tally` is the
  pure part and is unit tested. **`SystemInfo`** gives `SystemLine` its readings every few seconds.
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
