# LiquidGlassTV

English | [Русский](README.md)

An Android TV launcher with a liquid-glass interface: a glassOS-style dock and Control Center, live weather, static and video wallpapers, inline settings, and built-in update checks.

The new version line starts at 0.8 (build 186). Current release: 0.10 (build 188).

## Features

- Russian and English interface, language follows the TV system settings
- glassOS-style dock with square app tiles, original app icon colors, optional labels, and a soft glass focus highlight
- Top bar with "Wi-Fi" and "Control Center" buttons; floating Control Center tiles and an update badge
- Unified glass settings panel with a fixed size, collapsible sections, and inline left/right value steppers (clock size and weight, dock size, weather size and horizontal offset, weather style, wallpaper, dock labels) applied instantly to the home screen
- Weather: Line, Card, and Strip styles, city name with max/min temperatures, Open-Meteo source
- Weather effects: follow weather automatically, rain, snow, sun, clouds, fog, thunder, New Year garland
- Wallpapers split into "Static wallpapers" (34 built-in) and "Live wallpapers" (4 looping silent videos), with live preview of the full working home screen
- Ambient mode and night dim with configurable timeout
- AirPlay / DLNA / Miracast receiver (`top.jast.miracastreceiver`) is downloaded and installed with your consent on first launch (SHA-256 verified); editable receiver name (default `LiquidGlassTV`)
- Built-in system optimization: with root or device owner access, only system apps from a curated, user-confirmed plan are disabled (nothing is removed; Restore brings them back); without root, the launcher stays within regular-app capabilities and never touches the screen-off timeout
- Built-in update checker using GitHub Releases with SHA-256 verification before installation
- QR code in settings to open the project page and leave a review

## Build

Requires JDK 17 and Android SDK build-tools 34.0.0 with platform 34.

```bash
export ANDROID_HOME=/path/to/android-sdk
export BUILD_TOOLS=$ANDROID_HOME/build-tools/34.0.0
export KEYSTORE=/path/to/gospodin.jks
bash build.sh
```

The signed APK is written to `LiquidGlassTV.apk` in the project root.

## Install

Install the APK on an Android TV device and set LiquidGlassTV as the home application.

## Updates

The update source is fixed to this repository and cannot be changed from the interface. When a new release is published, a badge appears on the Control Center icon in the top right corner and in the Updates section. The APK digest is verified against the SHA-256 published with the release before installation.

## Feedback and suggestions

Open Settings, then "Rate the project", and scan the QR code with your phone to leave a review or suggestion on GitHub.
