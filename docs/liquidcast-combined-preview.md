# LiquidCast combined developer preview

Only debug builds launched with `-PliquidCastPreview=true` contain the two opt-in
developer adapters. Default APKs and release APKs (even with that property set)
must exclude their implementation, activities, QR dependency, fixture and notices.

The built-in center shows four distinct modes. Native AirPlay and Miracast remain
unverified, and phone QR file reception remains unconnected. The PC TLS receive
test is separately identified as development-only; physical LAN compatibility
is not established. Miracast's offline video/audio test is an independent local
decoder diagnostic, not a discovery or connection test.

The normal build retains legacy behavior. The preview does not install, download
or launch the external receiver. No APK, hosted page, system setting, production
key or native protocol compatibility is published.

Combined Android TV 14 emulator workflow checks actual D-pad entry/focus, each
developer action, native-unverified statuses, stop/back/cleanup, embedded offline
AVC/AAC and separate real pinned TLS/image/video runtime fixture. It uses an
explicit Activity entry, not default HOME. Only safe center and synthetic offline
screenshots may be uploaded; never take a screenshot of a PC pairing session.
