# LiquidCast release boundary review

The current stable channel resolves `/releases/latest`, and the existing signed launcher requires
the same package, trusted signer, SHA-256, and strictly increasing versionCode.
Never create a numerical `0.*` / `1.*` tag on old experimental commits:
their inherited workflow can sign and mark a release latest. Updating a workflow on main
does not retroactively rewrite the workflow in an older tagged commit.

The stable production release must be built and signed only on the official main branch.
A preview must never use the production signer or the stable package unless the user
explicitly approves that replacement and every production release gate passes.
For a physical diagnostic use a separate package (e.g. `com.liquidglasstv.castdiagnostic`),
separate dedicated test key, explicit Activity (no HOME or default launcher claim),
no production updater/companion handoff, no background listener, no network or new permissions
unless justified by the test. Verify manifest, signer, file SHA-256 and side-by-side installation
before delivery. This is diagnostic only; not a working AirPlay/Miracast receiver.

The existing flag `-PliquidCastPreview=true` is debug-only: regular release intentionally
excludes all preview code, QR dependency, fixtures and notices. A debug APK with the ordinary
launcher package cannot be safely installed over the stable APK (different signer); uninstalling
stable to install it would disrupt settings and installed HOME preference. Do not do that.
Do not claim LiquidCast is in a normal signed release solely because the property was set.

If a separately approved diagnostic prerelease is later qualified, choose a nonnumeric preview
tag and distinct asset name/package, mark GitHub prerelease=true and make_latest=false, verify
`/releases/latest` still reports the stable release after publication, and do not route it through
the production workflow. A true production release awaits native device verification and all
strict quality gates. Preserve original MIT notices for receiver and profiles, Apache license
and ZXing NOTICE, and the exact SIL OFL 1.1 notice for the bundled Outfit font.
