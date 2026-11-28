# Remote buttons

Couch can answer two of the remote's buttons with its own lists: **Input** opens the TV's inputs
and your apps, and **Settings** opens quick settings. It is experimental and off until you turn it
on. Every other button, volume included, keeps working exactly as before.

## What you need

- **Network debugging (ADB) on.** Couch starts a small helper through the TV's own debugging
  connection; see [Setup](setup.md#_1-enable-adb-on-the-tv). The TV asks once to allow Couch.
- **Couch's accessibility service on.** It draws the lists over whatever is playing. Turning the
  feature on enables it if needed.
- On Android 12 and later, Couch gives itself the Bluetooth permission over the same debugging
  connection, to list the Bluetooth audio devices.

## Turning it on

1. **Customize → Remote buttons → Use Couch's lists.** If the TV asks to allow debugging, tick
   *Always allow* and choose *Allow*. **Status** says *Running* once the helper is up.
2. **Input button**: press OK, then the remote's Input button.
3. **Settings button**: press OK, then the remote's Settings button.

Each button is learned by pressing it, so any remote works, as long as the button reaches Android
as a key. Navigation, OK, Back, Home, volume and power can't be taken over.

## Input

Three bands, so each looks like what it is: the Home Assistant row's devices as pills (name on the
left, state on the right), the TV's inputs as cards in their brand colour with the port underneath,
and your apps as icon tiles in the Index list's order. Everything fits without scrolling in the
usual case. The D-pad moves in every direction, and Up and Down land on the nearest cell in the
next band. The panel opens on what is on now: the app in front, or the input last chosen here,
marked with a dot; with neither it opens on the first input that has something plugged in. An
unplugged input is dimmed and says so in amber, but stays selectable like the TV's own list.

OK switches a light or plug and the panel stays open; holding OK on a dimmable light sets its
brightness with Left and Right. A second press of Input moves to the next input, as the TV's own
list does. If the lists haven't loaded yet the panel says so, and fills in as soon as they have.

## Settings

Quick settings on three tabs, so nothing scrolls, showing only what the TV has. Up from the first
row reaches the tab strip; Left and Right change the tab there and Down goes back into the page.
On a row, Left and Right change its value (shown between arrows, with a bar for a number).

- **Quick**: what you change while watching. On a Sony Bravia that Couch is paired with (below):
  picture mode, brightness, light sensor, sound output and power saving, changed with Left and
  Right. Then the sleep timer, a **Bluetooth audio** line showing which device the sound goes to
  (OK opens the TV's own list, where Connect is), and *Picture off*.
- **Settings**: all settings, network, accessibility and parental controls, then the paired
  Bluetooth audio devices (OK opens the device's page in the TV's settings, with Connect as the
  first choice; only the connected one says so).
- **TV**: the TV's own picture, sound, notification, eco, timer, alarm and theatre screens. Without
  the picture and sound rows above, it also has **TV quick settings**, which opens the TV's own
  quick settings. Pressing Settings again in the panel does the same.

Android only lets system apps connect a Bluetooth device, which is why Couch shows the state but
hands the connecting to the TV's settings.

## Pairing with a Sony Bravia

Sony TVs have a control API ("IP control") that can change picture and sound settings. Reading
needs nothing; changing needs pairing once: **Customize → Remote buttons → Sony TV control**. The
TV shows a four-digit PIN in a window that takes over the remote, so Couch asks for it on a pad
drawn above that window: Up and Down change a digit, Left and Right move, number keys type, OK
pairs. Couch renews the sign-in by itself afterwards. If the TV refuses, check that remote control
over the network is on in the TV's network settings.

## How it works

Android hands the Input and Settings buttons to the TV's own menus before any app sees them. The
only app-level way around that, filtering keys in an accessibility service, stops held keys from
repeating, so holding volume no longer ramps.

So Couch works one level lower. Through the TV's debugging connection it starts a small helper
program (about 8 KB, built from `app/src/main/native/relay.c`). The helper takes the remote's input
device for itself and passes every event on through a virtual copy of the remote, with the same
name and key layout, so Android sees no difference. Only the buttons you set up are held back and
sent to Couch instead. If the helper stops for any reason, the remote goes back to the TV at once.

Turning the feature off stops the helper and gives the buttons back to the TV. The helper doesn't
survive a restart; Couch starts it again when the TV boots.
