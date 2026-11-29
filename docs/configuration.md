# Configuration

Everything can be changed from the TV: press Up from the first app to reach Settings and open
**Customize**, or long-press an app. Changes apply the next time the home screen shows.

## Customize

Four groups, down the left of the screen, each with a line saying how it is set. Up and down
move between groups, Right or OK opens one, Back returns to the list of groups. Rows that only
matter for another option sit indented under it and show only when they apply. While a permission
is off, a line at the top says so and opens the permissions page.

| Group | Option | Values |
|---|---|---|
| Appearance | Accent colour | Mint, Ember, Amber, Sky, Coral, White |
| | Ambient mode | Never, 2, 5, 10 or 20 minutes |
| | Wallpaper *(ambient on)* | Photo of the day (Bing), Reddit, Gradient, My images |
| | Subreddit *(Reddit)* | any subreddit; only TV-shaped images (16:9 to 21:9) are kept |
| | Change image *(Reddit)* | every 1, 3, 6 or 24 hours |
| Home screen | App order | Usage, Manual, Alphabetical; pinned apps stay first |
| | App channels | a switch for each channel apps publish |
| | Show or hide apps | a switch for each app |
| | Inputs | rename inputs, pick their icon, and a switch for each |
| | Home Assistant | connect from the phone; up to six lights, plugs and appliances, with short names ([below](#home-assistant)) |
| Clock and weather | 24-hour clock, Weather | On / Off |
| | City, Units *(weather on)* | |
| Couch | Permissions | HOME button, Notification access, Usage access, TV listings ([setup](setup.md#3-permissions)) |
| | After a long sleep | under the HOME button: Off, 1, 2, 4 or 8 hours of standby, after which Couch closes apps left running and comes back in front before the TV wakes |
| | Other TVs, Remote buttons | their own pages |
| | Check for updates | On / Off |
| | About | the installed version; OK installs a newer one when there is one |
| | Android settings | the TV's own settings |

Couch follows the TV's language: English, or French on a TV set to French.

## Home screen

The home screen is a mosaic. The top row holds the clock (24-hour or 12-hour, as set in Customize),
the weather with its animated icon, and, on the right, the Home Assistant pills. Under it, the
**Resume** tile sits beside six big tiles (four on a 1080p TV at the full interface size): your apps as
their TV banners, full bleed. Resume shows the program to carry on with: the first Watch Next
program (while **Continue watching** is on), else the first program with playback progress among
your apps' channels, else the first program of your most used app, else that app's banner. Below
them the **other apps** follow A to Z, then Inputs and Settings as two plain tiles. A line under
the main block names the focused tile and its week; focus on another app shows its name under it.

- The D-pad moves to the nearest tile that way and stops at the edges. Down from the big tiles
  reaches the others and the whole page glides up; Up from the first row of others, or Back from
  anywhere below the top, brings it back. Up from the top tiles reaches the header's chips and
  pills, and Down returns.
- OK opens an app (it zooms out of its tile), a program, a folder (over the page, Back closes it),
  Inputs (a list beside the tile) or Settings.
- The big tiles are the first apps in the order set by **Customize → Home screen → App order**:
  pinned apps first in their saved order, then Usage (screen time over the last seven days),
  Manual, or Alphabetical. Without usage access, Usage keeps the order the apps are in. The
  other apps are always A to Z, whatever the order.
- Long-press an app (or press the remote's menu key) for a panel that slides in from the right
  with Pin to top / Unpin, Move, Add to folder, Hide, Rename, Force stop, Clear cache, App info and
  Uninstall; Back closes it. Move lifts a big tile: the D-pad moves it among the big tiles,
  OK drops it and Back puts it back. Moving an unpinned app switches to Manual. Move appears
  when another big tile is in the same group (pinned or not).
- HOME while on the home screen glides back to the top and focuses Resume.
- The wallpaper shows in ambient mode.

## Home Assistant

With Home Assistant connected, a row of up to six devices sits at the right of the header, after the update and input chips:
lights, then plugs, then appliances. Each pill shows an icon, a short name and its state: a light's
brightness, on or off, an appliance's cycle with its time left, or *Offline*. As many pills show as
fit beside the weather and the chips; a pill's colour eases when its state changes.

- Up from the top tiles reaches the row. OK switches a light or plug at once; holding OK on a
  dimmable light sets its brightness with Left and Right (OK or Back ends). Appliances only
  report.
- **Customize → Home screen → Home Assistant → Connect from your phone** shows a QR code. The phone
  opens a page the TV serves for that moment only, with Home Assistant's address filled in when
  it announces itself on the network, and takes a long-lived access token (Home Assistant: your
  profile, Security). The token stays in Couch's private storage, never in `config.json`.
- The same page picks the devices (lights, plugs, and washer, dryer or dishwasher state sensors)
  and their short names. *Disconnect* forgets the address and the token.
- Changes stream over Home Assistant's WebSocket API while the home screen or the Input panel shows, so a
  switch flipped elsewhere shows at once. Couch sends each command and keeps the new state until
  Home Assistant confirms it.

Home Assistant on a home network usually answers over plain HTTP, so Couch allows unencrypted
connections; its own internet requests all use HTTPS.

## Inputs turning on

When a device on an input turns on while the home screen shows (a console woken from its
controller, say), a **Switch to …** chip appears in the top bar. OK switches to that input. The
chip never moves focus to itself (Up reaches it like the other chips), and goes away after 30 seconds or when you leave the home screen. Hidden
inputs never offer themselves, and nothing is offered in the first seconds after the home screen
comes back (a TV waking up reports its inputs changing too).

## App channels

Preview channels are shown by default, even when hidden by the stock launcher. Use
**Customize → Home screen → App channels** to hide individual channels; Couch keeps those choices.
Their programs feed the Resume tile: one with playback progress is picked before one without.

## Fire TV recommendations

On Fire TV most apps (Netflix, Amazon Kids…) post recommendations instead of publishing
preview channels. Couch shows each app's recommendations as one channel, "Suggestions", on the
App channels list and can feed Resume. It reads them through notification access (see
[setup](setup.md#3-permissions)); an app that also publishes preview channels keeps only those.

## Long-press menus

- **App**: a panel sliding in from the right. Tiles: Pin to top / Unpin, Move, Add to folder (or Remove
  from folder), Hide. Manage: Rename, Force stop and Clear cache (with ADB on), App info. Uninstall
  stands alone at the bottom; Android asks to confirm. Back or Left closes it.
- **Show or video**: Open the app, App info.

Inputs are renamed, given an icon and hidden in **Customize → Home screen → Inputs**.

## Input icons

Inputs get an icon guessed from their name ("PS5", "Switch 2", "Serveur"…). Pick another in
the icon picker, which shows every choice as the card it will become. Brand marks are drawn in
white on the brand colour.

## Files

Couch keeps its settings in its external files directory, which ADB can read and write:

```
/sdcard/Android/data/cloud.samlo.couch/files/
├── config.json
├── wallpaper.jpg          # single-image fallback for "My images"
├── wallpapers/            # "My images" slideshow, in filename order
│   ├── 01-landscape.jpg
│   └── 02-night-sky.png
└── icons/
    ├── hdmi1.png          # custom image for an input (key = its system name, letters and digits)
    └── <package>.png      # custom image for an app (key = package name)
```

Custom images are centre-cropped to the card's 16:9 shape.

For an ambient slideshow, select **My images** and copy JPEG (`.jpg` or `.jpeg`), PNG or WebP
files into `wallpapers/`. Extensions are case-insensitive; hidden files, empty files and
subdirectories are ignored. Pictures alternate every 30 seconds with a crossfade and gentle
zoom, at 1920 × 1080 pixels. Number filenames to choose their order; the first picture when
ambient mode opens varies with the time, then playback follows that order and loops.

**Customize → Look → Ambient images** opens a thumbnail gallery on the TV, with preview and
confirmed deletion. **Add image** uses Android's document picker when the TV provides one;
otherwise use **Settings → Ambient images → Add photos** in Couch for iPhone. Uploaded files
are limited to 20 MB and 16 megapixels, with at most 200 gallery files. ADB copies remain
available for larger libraries and original files.

```sh
adb shell mkdir -p /sdcard/Android/data/cloud.samlo.couch/files/wallpapers
adb push 01-landscape.jpg 02-night-sky.png /sdcard/Android/data/cloud.samlo.couch/files/wallpapers/
```

While ambient mode is showing, the folder is scanned again before each two-minute transition.
New pictures join the same slideshow without waking the screen or restarting Couch. To replace an
image, use a new filename so an earlier copy is not reused from memory. When the folder has no
supported nonempty files at startup, Couch uses the original `wallpaper.jpg`; with neither, it
falls back to the photo of the day. If all files disappear during an active slideshow, its last
picture stays visible while Couch waits for new files. Existing single-image configurations
need no changes.

## config.json

Every key is optional; missing keys use the default. The file is rewritten by Couch whenever a
setting changes, so edit it while the home screen is in the background.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `pinnedApps` | string[] | `[]` | Favorite apps, in order (package names); always ahead of unpinned apps. |
| `appSort` | string | `usage` | Order of unpinned apps: `usage`, `manual`, or `alphabetical`. |
| `manualAppOrder` | string[] | `[]` | Saved manual order by package name. Unlisted apps follow alphabetically. |
| `hiddenApps` | string[] | vendor extras | Hidden apps (package names). |
| `hiddenInputs` | string[] | `[]` | Hidden inputs (keys like `hdmi3`). |
| `names` | object | `{}` | Custom names, by app package or input key. |
| `folders` | object[] | `[]` | Groups of apps shown as one row: `{"id", "name", "apps"}`. An app is in at most one folder; a hidden or uninstalled member leaves it. |
| `inputIcons` | object | `{}` | Input key → icon id (`ps5`, `xbox`, `switch2`, `server`…). |
| `channels` | object | `{}` | Channel id → shown or not. Channels without a saved choice are shown. |
| `preferredChannels` | object | `{}` | App package → channel id (string). Kept for old configs; the home screen no longer has a channel picker. |
| `accent` | string | `#34D399` | Accent colour (hex). |
| `wallpaper` | string | `daily` | `daily`, `reddit`, `gradient`, `custom`. |
| `subreddit` | string | `WidescreenWallpaper` | Subreddit for the `reddit` source. |
| `wallpaperHours` | number | `3` | Hours between Reddit images. |
| `clock24h` | boolean | `true` | 24-hour clock. |
| `weather` | boolean | `true` | Weather in the top bar. |
| `weatherCity` | string | `""` | City for the weather; empty locates by IP address. |
| `fahrenheit` | boolean | `false` | °F instead of °C. |
| `ambientMinutes` | number | `5` | Idle minutes before ambient mode; `0` turns it off. |
| `checkUpdates` | boolean | `true` | Look for a newer release once a day. |
| `godmode` | boolean | `false` | Set by the seven OK presses on About; lists the hidden [Godmode](godmode.md) page in Customize. |
| `preReleases` | boolean | `false` | Godmode's update channel: offer pre-releases too, never older than what is installed. |
| `hud` | string | `off` | Godmode's frame readout on the home screen: `off`, `ms` or `fps`. Debug builds only. |
| `syncEnabled` | boolean | `false` | Share screen time and settings with paired TVs on the home network ([Other TVs](sync.md)). |
| `remoteButtons` | boolean | `false` | The remote's Input and Settings buttons open Couch's lists ([Remote buttons](remote-buttons.md)). |
| `remoteInputKey` | number | `0` | The Input button's key code, as learned in Customize; `0` when not set up. |
| `remoteSettingsKey` | number | `0` | The Settings button's key code; `0` when not set up. |
| `homeAssistantUrl` | string | `""` | Home Assistant's address, such as `http://homeassistant.local:8123`; empty hides the row. |
| `homeDevices` | string[] | `[]` | The row's devices, by entity id, at most six: `light.*`, `switch.*`, or an appliance's state sensor. |
| `homeNames` | object | `{}` | Entity id → the short name its pill shows. Missing ones use Home Assistant's name. |
| `syncAllTvs` | boolean | `true` | With sync on, the home screen adds the paired TVs' screen time to this one's; `false` shows this TV alone. |

Back up or restore the whole setup by copying the directory:

```sh
adb pull /sdcard/Android/data/cloud.samlo.couch/files couch-backup
adb push couch-backup/. /sdcard/Android/data/cloud.samlo.couch/files/
```

Pairing keys, the other TVs' figures and when each shared setting last changed are not in `config.json`: they live in a private file the
app alone can read (see [Other TVs](sync.md#what-is-shared)).
