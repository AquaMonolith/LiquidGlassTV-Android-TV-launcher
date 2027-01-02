# LiquidCast — embedded QR candidate

This feature branch starts from stable launcher 0.14.1. It is not a published release and does not change the version code, release tag, updater, HOME role or companion app. No additional APK is needed by the user: the phone receiver is a private `Activity` inside the launcher, reached by the existing Control Center icon (both panel and inline style). It replaces the prior automatic download/installation prompt, while already-installed external receiver apps remain available in the application grid. The old name option is explicitly external and appears only if that app is installed.

## Real user path

1. Open Control Center using the TV remote.
2. Select **LiquidCast**; the built-in screen opens.
3. Press Start to open a bounded one-use encrypted session on the active trusted Wi-Fi/Ethernet private IPv4 address.
4. Scan the secure QR with the phone's normal camera/browser. Select a compatible file and send.
5. The television displays the image or plays video; Stop, Back, Home/background or expiration closes the session and removes temporary media.

No root, Wi-Fi Direct, package download, external receiver, accessibility or new permission is needed by this flow. The QR session is not shared, and is never offered through screenshots. Native AirPlay/Miracast and whole-screen mirroring are not implemented by this mode.

## Deployment gate (must precede any user-facing update)

The new browser sender has its own **`/cast-test-v2`** route and v2 QR marker. Existing standalone 0.14.3-test uses the live **`/cast-test`** v1 route; preserve v1 HTML/CSS/JS byte-for-byte. The v2 files in `experiments/liquidcast-phone/web/` are separate static sources; serve exact GET `/cast-test-v2`, `/cast-test-v2/style.css`, `/cast-test-v2/phone.mjs` only with no query/unknown route (404) and no non-GET (405). No server upload, analytics, tracking, cookies, account or redirect. Keep existing website routes untouched. Serve through HTTPS with:

- Content-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'none'; form-action http:; base-uri 'none'; frame-ancestors 'none'; object-src 'none'
- Referrer-Policy: no-referrer
- Cache-Control: no-store
- X-Content-Type-Options: nosniff
- X-Frame-Options: DENY
- Cross-Origin-Resource-Policy: same-origin

File selection and encryption happen in the browser. The form body has only fixed session fields and ciphertext, sent directly to the private TV listener. The v2 route/host is bound into the QR/session policy. No data leaves the trusted LAN except loading the static site itself. HTTP response is not proof of a successful decode; only the TV display confirms.

JPEG/PNG/HEIC/HEIF image limit: 4 MiB; MP4/MOV video limit: 8 MiB. File bytes, not extension or MIME alone, establish the type. Android 28+ with a compatible decoder is needed for HEIC/HEIF, and MOV depends on the contained codec supported by the TV. No renaming MOV to MP4, no server transcoding, no DRM bypass. These limits are deliberate memory and session bounds for low-end devices.

## Verification

- Normal release build includes a single private receiver Activity with no intent filter; original MainActivity still owns HOME. No development build flag.
- Workflow installs an ephemeral, CI-only signed release on Android TV API 28/30/34, uses real D-pad to open the control center and receiver, and verifies Back focus. No candidate APK is uploaded by this workflow.
- Host protocol tests and actual Chromium mobile browser → Android TV API34 receiver using synthetic original PNG/MP4/HEIC/MOV fixtures. CI substitutes only a temporary isolated HTTPS fixture origin; no production browser policy disabled and no APK published.
- Real iPhone/Stick validated v1 JPEG/PNG and MP4 delivery. V2 HEIC/MOV compatibility still requires tests on the physical user's TV after the separate HTTPS page and candidate release are authorized and deployed. Do not present emulator decoding as proof for every device.

No stable publication is implied by a green test, source commit, or draft PR.
