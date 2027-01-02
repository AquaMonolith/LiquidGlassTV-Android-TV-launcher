# LiquidGlassTV

English | [Русский](README.md)

<p align="center">
  <img src="docs/project-card.jpg" alt="LiquidGlassTV Android TV launcher" width="100%">
</p>

## Your TV. Your atmosphere. One press of Home.

The screen lights up, and the room settles into the evening you were waiting for. A living sky moves across your wallpaper. Time and weather stay close without covering the view. The glass dock catches focus from your remote and leads straight to your next film, game, or playlist.

**LiquidGlassTV is made for a home screen you'll want to look at.** Choose one of six layouts, place each element to your taste, and set the mood with your wallpapers. Weather comes alive on screen, Control Center stays within reach, and the remote keeps navigation effortless.

Lite mode reduces the load from visual effects. The dedicated Speed Up Android tool offers actions for system apps, shows what will change, and keeps a log of actual changes. Availability depends on your device and permissions. The launcher itself does not boost the TV processor or apps.

**Install LiquidGlassTV. Let the Home button open your world every evening.**

Current release: 0.14.1 (build 221).

## New in 0.14.1

- App catalog — install, update and removal are reflected without manually restarting the launcher. HOME and All apps also reconcile the current catalog.
- Phone settings — compact cards, concise statuses and expandable help behind ⓘ. Action confirmations and backups are preserved.
- Dynamic Island diagnostics account for app selection changes during collection, discard observations of deselected apps, and do not record titles, artwork or messages.
- Control Center cancels background preparation correctly when the panel closes before its first frame.
- Experimental ADB validates legacy protocol responses and handles disconnect requests during an operation safely. Disconnect waits for verification of an already-issued command; parallel mutations are blocked.
- ADB limitations are unchanged: writes are allowed only for the Xiaomi Mi Box 3 (MIBOX3/once, Android 9, PI.3934) profile and two optional telemetry packages. Other firmware remains read-only. Modern Android 11+ TLS pairing is not supported. Compatibility with a particular physical device still needs verification.

## New in 0.14

- Dynamic Island preserves genuine media titles across app backgrounding, without mistaking the app name for the media title. Optional, manually started diagnostics do not retain titles or artwork.
- Control Center opens with one consistent glass style instead of switching tile designs after opening.
- Experimental local ADB in the phone's Speed Up Android panel: on-TV authorization, state backup, confirmation for every action and reversible disabling of optional telemetry packages. Write access is limited to the Xiaomi Mi Box 3 Android 9 PI.3934 profile; unknown firmware is read-only. Modern Android 11+ TLS pairing is not supported. [Safety and recovery](docs/adb-safety.md).

## New in 0.13.26

- Whole-capsule focus in Dynamic Island, vector controls, shared dock glass styling and genuine media timing and supported playback actions.
- Refactored settings, live preview, app catalog, update checking and installation.

## New in 0.13.25

- Remote navigation: press Up from any island action or Right at the island's right edge to reach Control Center, and return using Down.
- Improved preservation of actual media information from selected apps. Title and progress are displayed when the app provides them to Android; otherwise the recently opened app card is used.

## New in 0.13.24

- Dynamic Island: clear notification access control, recently opened selected apps after Home, and a bounded media session refresh. If a player supplies no metadata, the island honestly shows the recent app without inventing playback progress.
- The logo gently flexes in a traveling wave like a leaf in the wind. Optional Update companion 2.0 is a separate upgrade; version 1.0 remains compatible.
- More pronounced tree LEDs, a star seated on the treetop, additional glass ornaments and delicate silver and gold tinsel. The upper fir branch and gifts remain unchanged.
- Remote focus stays at section boundaries; visible typography is polished.
- Screensaver behavior now offers Static or Animated instead of a display hardware type. Existing settings and backups remain compatible.

## New in 0.13.23

- Photorealistic tree ornaments, red glowing star and wrapped gifts; brighter, softly blooming lights on both festive garlands.
- Redesigned weather effects: translucent rain droplets, layered snowfall, cloud and mist textures, natural light and lightning within the weather card.
- Control Center reverse animation on physical Home, including a brief system pause. Dock title appears below or above the selected icon depending on the available space.
- Settings organized by task: Home, Dock, Appearance, Apps, Performance, General and About; matching phone categories.
- Automatic pre-change snapshots and validated phone export/import/restore of safe launcher settings. System actions record prior state, use explicit Android confirmation and protect critical services. This is not a full Android backup; direct wireless ADB pairing requires hardware validation.
- Optional independent LiquidGlassTV Update companion displays a branded screen during launcher replacement and returns after a verified successful update. The companion is installed once by choice; the regular installer remains available.

## New in 0.13.22

- Photorealistic fir trim and tree with 85 independently animated glass LEDs, hidden wiring and local reflections. The tree sits at bottom right behind the dock; each decoration can be toggled separately.
- Control Center flows out from a compact glass shortcut and back on Back/Home while the launcher is visible. Centered tiles, overflowing Wi-Fi names scroll, and the animated AirPlay triangle masks the screen outline.
- Responsive dock icon sizes and whole-cell D-pad scrolling; one gentle glass reflection on focus.
- Visible moving clouds in overcast weather; seven wallpapers removed with migration to 21 remaining static images.
- Branded Software Update screen, animated LiquidGlassTV mark during download and hourly foreground checks without automatic APK downloads.
- Phone optimization guide and paired web panel with recommended, protected and manual app groups, native Android app-info actions requiring on-TV confirmation, and a journal of observed changes. Direct ADB is not embedded.

## New in 0.13.21

- The Control Center caption is shown only for the five circular controls in the bottom row.
- More lifelike pine trim with dimensional needles, five LED colors, a clearly visible smooth brightness chase, and colored reflections on the foliage.

## New in 0.13.20

- New LiquidGlassTV brand mark, adaptive icon and Android TV banner; consistent AquaMonolith attribution.
- Dynamic Island: active media session selection, title, artwork, actual progress and supported controls; optional on-device history for explicitly selected apps.
- Live home-screen preview for sizes, positions and glass; OK saves, Back discards.
- Consistent glass dialogs, galleries and update-download UI, with redundant buttons removed, improved typography and predictable settings focus.
- The dock shows only the focused app title above its tile, without changing tile dimensions; improved dock geometry and vertical positioning.
- Continuous current-condition weather effects, five distinct size levels, and a realistic pine garland with soft lights behind the clock and controls.
- Precise web slider buttons and three graphics modes across TV and browser: Performance, Balanced, and Quality.

## New in 0.13.19

- Remote settings: press OK to edit, use left/right to change the draft, press OK again to apply, or Back to cancel.
- Clock, weather and dock sizes use descriptive levels rather than technical units. Graphics mode and system optimization have their own Performance section.
- Dynamic Island displays real media sessions and can be focused with the remote; the inactive recent-app placeholder is removed.
- Control Center icons animate continuously only while focused; independent icon components have their own motion.
- Slideshow interval is edited inline, the wallpaper gallery uses consistent glass styling, and explanatory text, typography and version credits are improved.
- Hold OK on a dock app for a contextual menu to move it or remove it from the dock.
- Phone-based settings over a QR code on a trusted local network. Launcher preview and screen sharing with explicit Android consent, without enabling ADB.

## New in 0.13.18

- Redesigned launcher settings: five sections, direct restart, readable labels, and consistent glass styling.
- Six ready-made layouts with independently positioned and sized clock, weather and dock within the actual screen; no forced overscan padding or layout constructor.
- Control Center removes the redundant header, adds local frosted blur with a lightweight fallback, and opens Bluetooth connection settings where supported.
- Weather particles remain inside the text area and keep moving while Control Center is open.
- Wallpaper no longer shifts when navigating the dock. Glass opacity can be reduced to 0%.
- Home closes launcher dialogs, the favorite star is centered, and slideshow wallpaper selection saves instantly.
- System optimization lists selected components and separates hide, disable and restore actions. The dimming timer is replaced with screensaver settings; no automatic power-off commands.

## New in 0.13.17

- Visual gallery of all 28 wallpapers with previews and remote-friendly slideshow multi-select.

- Compact Liquid Glass Control Center with animated icons and remote focus.
- DVD-style OLED screensaver with subdued moving text; display type is requested only on a fresh install and can be changed in settings. The launcher keeps the display awake; the timer only dims the screen.
- Dynamic Island exposes supported media commands and can resume the last launched app.
- Automatic weather effects render only inside the transparent widget, fading in and out at its boundaries.
- Removed video and GTA VI wallpapers; 28 static wallpapers remain. Previously selected removed backgrounds and slideshow entries migrate to valid static options.
- Fixed overlap across all six layouts, independent dock positioning, and root-command timeouts.

## New in 0.13.16

- Local builds now use Gradle so APK version metadata matches the published release.
- Releases include the numeric version code for update checks.

## New in 0.13.15

- Refined independent layout ranges and controls for weather and clock.
- Dock position no longer moves weather; app labels wrap to two readable lines.
- Glass density previews in settings and the refreshed Control Center glass style.

## New in 0.13.5

- Four new wallpapers in the Liquid Glass collection: Northern Lights, Alpine Lake, Liquid Glass and Twilight Dunes.
- A gallery in wallpaper settings supports remote navigation and one-click selection.
- Wallpaper selections from that release's catalog were preserved on update.

## New in 0.13.4

- Clock weight and selected clock size apply across all four home layouts.
- The clock and weather have separate regions between the top controls and dock. Content scales down proportionally when space is limited.
- Dock height takes icon size, labels and padding into account. Position offsets are kept within the available area.

## New in 0.13.3

- The four home layouts now have distinct compositions: centered Cinematic clock, two-column Classic, compact top row, and Focus with weather opposite the clock.
- Positions and spacing adapt to the available screen area for a better fit across TV sizes.

## New in 0.13.2

- Refined the glass surfaces across Control Center, settings, dialogs, and app cards with layered gradients, lighter fills, fine highlights, and clearer focus states.
- Removed the opaque weather-card backdrop so wallpapers remain visible behind the weather information.
- Home layout presets no longer overwrite the user's selected dock size or weather style.

## New in 0.13 (in development)

- Four selectable home screen layouts: Cinematic, Classic, Compact, and Focus. Each changes the placement of the clock, weather, and dock, along with clock and dock scale.
- The layout selector is available in Home Screen settings. Manual positioning remains separate.

## New in 0.12 (in development)

- Liquid Glass: wallpaper-tinted glass and opacity, refined dock and focus, four clock styles, side control center, and two-column settings on wide displays.
- App grid with TV banners, regular icons as a fallback, and favorite markers.
- All, Favorites and Recent filters, hold OK to toggle a favorite, and restore the selected app when reopening the grid.
- Background loading of visible banners with a bounded cache; filter and sort apps without rescanning installed packages.

## New in 0.11 (in development)

- Auto, Lite, Balanced and Ultra graphics modes in home screen settings. Lite caps weather effects at 30 fps, disables parallax and the dock neighbor wave.
- Discover both TV and regular Android apps, refresh after package changes, and use a recyclable scrollable app grid.
- Background wallpaper and preview decoding, cancellation of stale requests, memory-budgeted caching and pausing hidden effects.

Updates use signed APKs published through GitHub Releases.

## Features

- Russian and English interface, language follows the TV system settings
- glassOS-style dock with square app tiles, original app icon colors, optional labels, and a soft glass focus highlight
- Top bar with "Wi-Fi" and "Control Center" buttons; floating Control Center tiles and an update badge
- Unified glass settings: Home, Apps, Wallpapers and Effects, General, Performance, and About; independent placement, and inline left/right editing confirmed with OK
- Weather: Line, Card, and Strip styles, city name with max/min temperatures, Open-Meteo source
- Automatic weather effects inside the transparent widget: rain, snow, sun, clouds, fog and thunder; seasonal garland and tree are separate settings.
- 28 built-in static wallpapers with a full home-screen preview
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
