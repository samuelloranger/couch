<p align="center">
  <img src="docs/public/logo.svg" width="96" alt="Couch logo" />
</p>

<h1 align="center">Couch</h1>

<p align="center">
  <a href="https://github.com/samuelloranger/couch/releases"><img src="https://img.shields.io/github/v/release/samuelloranger/couch" alt="Latest release" /></a>
  <a href="https://github.com/samuelloranger/couch/actions/workflows/ci.yml"><img src="https://github.com/samuelloranger/couch/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue" alt="License: GPL-3.0" /></a>
  <img src="https://img.shields.io/badge/Android%20TV%20%C2%B7%20Google%20TV%20%C2%B7%20Fire%20TV-9%2B-34D399?logo=androidtv&logoColor=white" alt="Android TV, Google TV and Fire TV, Android 9+" />
  <img src="https://img.shields.io/badge/APK-under%201.3%20MB-111715" alt="APK under 1.3 MB" />
  <a href="https://buymeacoffee.com/samlo122"><img src="https://img.shields.io/badge/Buy%20me%20a%20coffee-FFDD00?logo=buymeacoffee&logoColor=black" alt="Buy me a coffee" /></a>
</p>

A light, fast home screen for Android TV, built for TVs whose chips struggle with the stock
launcher. Plain Android Views, no AndroidX, no Compose, no tracking: the APK is under 1.3 MB.

Runs on Android TV, Google TV and Fire TV, on Android 9 or later. On each, the HOME button can open
Couch instead of the stock home screen.

<p align="center">
  <img src="docs/screenshots/dpad.gif" alt="Ten seconds of D-pad focus navigation on the home screen: the page glides as focus moves down to the other apps and back up" width="72%">
</p>

<p align="center">
  <img src="docs/screenshots/home.jpg" alt="The Mosaic home screen" width="32%">
  <img src="docs/screenshots/others.jpg" alt="Focus in the other apps, sorted A to Z, with the name under the focused tile" width="32%">
  <img src="docs/screenshots/settings.jpg" alt="Customize, on the interface size setting" width="32%">
</p>

## Why

- **Smooth on weak hardware.** On a 2020 MediaTek-based TV, Couch renders frames in
  10 / 13 / 14 ms (p50 / p90 / p99) where a popular third-party launcher needs 14 / 25 / 31 ms
  for the same remote presses. Focus only animates render properties, lists glide by translation,
  and every bitmap is decoded at the exact size it is drawn.
- **Nothing you didn't ask for.** No ads, no sponsored rows, no analytics. The network is only
  used for the features you turn on (wallpaper, weather, app artwork).
- **Yours to arrange.** Every app, channel, input and colour can be changed from the remote.

## Features

- **Mosaic**: a Resume tile (what you were watching, from Watch Next and the preview channels apps
  publish) beside big banner tiles for the apps you use most, ordered by screen time, manually or
  alphabetically, then the other apps A to Z. The page glides as you move, the long-press menu
  slides in from the side, and it all animates on render properties only.
- An Inputs list with brand logos (PlayStation, Xbox, Nintendo Switch, Apple TV…).
- When a console or player on an input turns on, a chip offers to switch to it.
- Wallpaper: Bing photo of the day, the best images of a subreddit, a gradient, or your own.
- Weather (Open-Meteo, located automatically or by city), animated.
- Home Assistant: up to six lights, plugs and appliances in the header, switched from the remote and
  updated live.
- Ambient mode after a few idle minutes: full-screen wallpaper, large clock, weather.
- Long-press an app to pin it, move it, rename it or hide it. Pinned apps stay first.
- **Customize**: interface size (100, 90 or 85 %, per TV), accent colour, ambient mode and its wallpaper, app channels, which apps show,
  inputs (name, icon, shown), clock format, weather, and which permissions are still missing.
- HOME button takeover on TVs that hardwire HOME to the stock launcher (Google TV, Fire TV, Sony
  Bravia and others), repairing itself if Android drops it.
- Updates itself: an Update button appears when a new release is out, one confirmation installs it.
- **Other TVs**: share screen time and settings between the TVs in the house, over your home network only,
  paired by comparing six digits on both screens. See [the docs](https://samlo.cloud/couch/sync).
- **Phone**: the Couch app for iPhone, paired the same way: a remote with a keyboard, every setting
  (live, both ways), apps and inputs, screen time across your TVs, and a live picture of the screen.
  See [the docs](https://samlo.cloud/couch/phone).
- **Godmode**, hidden behind seven OK presses on About: remove the apps the TV came with (measured
  on your TV, reversible), free cache space, close idle apps, a sleep timer and screenshots. See
  [the docs](https://samlo.cloud/couch/godmode).

The interface is in English, or French on a TV set to French.

## Install

**On the TV:** install **Downloader** from the Play Store, open it and enter
`samlo.cloud/couch/couch-latest.apk`. Then turn on **Couch: Home button** in the TV's
accessibility settings so HOME opens Couch.

**From a computer**, with ADB enabled on the TV:

```sh
adb connect <tv-address>:5555
curl -L -o couch.apk https://samlo.cloud/couch/couch-latest.apk   # the latest release
adb install couch.apk
adb shell pm grant cloud.samlo.couch android.permission.READ_TV_LISTINGS
adb shell cmd notification allow_listener cloud.samlo.couch/cloud.samlo.couch.MediaListener
adb shell pm grant cloud.samlo.couch android.permission.WRITE_SECURE_SETTINGS
adb shell appops set cloud.samlo.couch GET_USAGE_STATS allow
adb shell settings put secure enabled_accessibility_services \
  cloud.samlo.couch/cloud.samlo.couch.HomeAccessibilityService
adb shell settings put secure accessibility_enabled 1
```

The ADB permissions add the now-playing pill and screen time, and let the HOME button repair
itself. The [setup guide](https://samlo.cloud/couch/setup) explains each step.

## Documentation

The full documentation is at **[samlo.cloud/couch](https://samlo.cloud/couch)**. The same pages live in [`docs/`](docs):

- [Setup](https://samlo.cloud/couch/setup): install, permissions, HOME button, updating.
- [Configuration](https://samlo.cloud/couch/configuration): every option, `config.json`, custom icons and wallpaper.
- [Architecture](https://samlo.cloud/couch/architecture): how the code is organised and why it stays fast.
- [Development](https://samlo.cloud/couch/development): building, the TV emulator, tests, releases.
- [Decisions](https://samlo.cloud/couch/decisions): the trade-offs behind the less obvious choices.

## License

Copyright (c) 2026 Samuel Loranger.

Couch is free software: you can redistribute it and/or modify it under the terms of the
[GNU General Public License, version 3](LICENSE) (`GPL-3.0-only`).

Couch is distributed without any warranty, including the implied warranties of merchantability
or fitness for a particular purpose. See the license for details.

Bundled third-party fonts and icons remain under their respective licenses. Hanken Grotesk is
licensed under the [SIL Open Font License 1.1](app/src/main/assets/fonts/hanken_grotesk_OFL.txt);
icon credits are listed below.

## Credits

Brand marks from [Simple Icons](https://simpleicons.org) (CC0) and Wikimedia Commons (public
domain); quick settings icons from [Material Icons](https://fonts.google.com/icons) (Apache 2.0). All trademarks belong to their owners. Weather by [Open-Meteo](https://open-meteo.com),
IP location by [ipwho.is](https://ipwho.is), subreddit images through the
[Arctic Shift](https://github.com/ArthurHeitmann/arctic_shift) archive.
