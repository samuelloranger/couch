# Decisions

The less obvious choices, and what they cost.

## Plain Views, no AndroidX or Compose

The target is TVs with weak GPUs and little memory. Framework Views are precompiled into the
system image, so Couch has nothing to warm up: no JIT-compiled UI toolkit, no first-scroll stutter.
The APK stays under 1.3 MB: its only runtime libraries are OkHttp and Kotlin coroutines, used for
Home Assistant and HTTP calls. CI fails the build above 1.3 MB so another dependency can't slip in
unnoticed. The cost is more hand-written view code, kept manageable by small classes (see
[architecture](architecture.md)).

## Only render properties move

Focus changes animate scale, alpha and translation, which the render thread applies without
redrawing anything. Lists glide by translating a strip instead of scrolling, so holding the D-pad
retargets one smooth animation instead of restarting a scroll (the stock smooth scroll snaps when a
new scroll starts within 250 ms of the last). Text that changes on every focus move lives in
fixed-size views, so it never triggers a layout pass.

## Bitmaps are drawn at their final size

Banners, posters and backdrops are decoded, scaled and corner-rounded off the main thread at the
exact pixel size they are shown. Drawing them is then a plain copy. Backdrops are 720p RGB_565:
behind the scrim the softness doesn't show, and they move less than half the bytes of 1080p ARGB.

## A mosaic of banners, laid out from the canvas

The home screen is a grid of the apps' own TV banners with a Resume tile beside the big ones, not a
list with a detail column: the banners are what apps ship for exactly this, and one glance at
many of them beats reading names. Positions come from the real canvas (`MosaicLayout`), so the same
code fills a 960x540 dp canvas and the larger one the interface-size setting gives, with more
columns when there is room. Banner bitmaps are rendered at each tile class's pixel size (big, other,
hero), which costs a second render for the big tiles; the memo in `Banners` keeps it to once per app
version. The cost of the grid is that the others are always A to Z (only the big tiles follow the
chosen order), and that spatial D-pad moves are our own rule (`MosaicNav`) rather than the framework's.

## HOME button

Some TVs hardwire HOME to the stock launcher. Couch replaces the stock launcher when its window
appears, through an accessibility service limited to that launcher's window events.

The alternative is to catch the HOME key itself (accessibility key filtering). It avoids the
stock launcher flashing and the few-second delay Android imposes on activity starts right after a
HOME press. It was rejected: filtering keys routes every remote press through the app, and on the
tested TV it stopped held keys from repeating, so holding volume no longer ramped.

## Waking after a long sleep

Closing what was left running and coming back to the front after the TV slept for hours needs
something of Couch alive while another app is on screen, and allowed to start an activity from the
background. The launcher activity is paused then, and a manifest receiver can't hear the screen
turning on; only the HOME accessibility service qualifies, so it holds the screen receiver, and the
setting sits on the Permissions page under the HOME access it depends on. The cost is that a TV
where HOME opens Couch without that service gets nothing, and a standby that never sends a
screen-off broadcast simply never counts.

The work runs from a wake-up timer set at screen-off, while the screen is still dark: acting on
screen-on instead showed the app that was on screen for a moment before Couch replaced it. The
timer is inexact, so it needs no exact-alarm permission. A standby deep enough to hold the timer
until the TV wakes falls back to doing it on screen-on, with that brief flash.

## Configuration in a JSON file

Settings live in `config.json` in the app's external files directory rather than in private
preferences, so they can be read, backed up and edited over ADB without root, and custom icons and
wallpaper sit next to them.

## Updates through Android's installer

Couch is sideloaded, so nothing else tells people a new version exists. It downloads the release
APK, checks it against the SHA-256 the release publishes, and hands it to Android's package
installer. Android can't install silently without root or device-owner rights, so the user
confirms each update once; on Android 12 and later, updates after the first one Couch installed
itself can skip that prompt. The checksum catches a broken download; Android's rule that an update
must be signed with the same key is what keeps a foreign APK out, so debug builds and forks get a
message to reinstall instead.

## Network use

Each network feature is opt-in or replaceable: the wallpaper can be a local image or a gradient,
weather can be turned off or given a city instead of IP location. Reddit's own API refuses
anonymous clients, so subreddit wallpapers go through the public Arctic Shift archive. The update
check asks GitHub for the latest release once a day and can be turned off.

## Pairing TVs by comparing six digits

Sharing screen time needs two TVs to trust each other, and a remote is a poor keyboard. A typed
code would also let anyone who watched the exchange guess it offline. Instead the two TVs agree on
a key, the first one committing to its half before it sees the other's, and both show six digits
derived from that exchange; one OK on each says they match. A stranger in the middle ends up with
different digits on each screen. The cost is that both TVs must be on the Add a TV screen at once.

## No server for sharing screen time

Totals travel straight between the TVs on the home network, so there is no account, no service to
run, and nothing to trust outside the house. The cost is that a TV that is off can't answer: it
keeps its last answer, and the row says how old that is.

## Remote buttons through a relay

The TV routes Input and Settings straight to its own menus, so an app never sees them. Two app-level
ways around that were tried and rejected. Filtering keys in an accessibility service catches them,
but on the tested TV it stopped held keys from repeating, so volume no longer ramped. Letting the
TV's menu open and replacing it as soon as it appears works, but the TV's menu shows for a moment on
every press.

The relay works below Android's key handling instead. It runs as the debugging shell, which may
grab an input device and create virtual ones, and replays the remote through a virtual twin with the
same name, so Android loads the same key layout and treats every key as before. It is C rather than
a Java process started with `app_process` because grabbing a device and creating a virtual one are
ioctls a Java process can't make. It needs debugging on, which is why the feature is off by default.

Picture and sound settings go through Sony's IP control API rather than the TV's own settings
service, which only Sony's system apps may use.

