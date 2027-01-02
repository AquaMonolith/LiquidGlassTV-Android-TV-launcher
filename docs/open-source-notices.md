# Open-source notices in the launcher

The packaged application assets under `app/src/main/assets/licenses/` contain
verbatim notices. The television can display them offline in Settings — About —
Licenses. These are legal texts and are not passed through typography replacement.

- **LiquidGlassTV** — exact project MIT license from the repository root `LICENSE`.
- **Outfit** (variable font, version 1.100) — © 2021 The Outfit Project Authors,
  SIL Open Font License 1.1. The existing `app/src/main/res/font/outfit.ttf`
  (110884 bytes) has SHA-256
  `fc7287273e66929776e2ba54f144fe699080bec29f61bf649d70d871468aeade`.
  On 2027-01-02, the [official Google Fonts variable font](https://github.com/google/fonts/blob/main/ofl/outfit/Outfit%5Bwght%5D.ttf)
  matched the existing packaged font byte-for-byte. The archived [Outfit upstream OFL](https://github.com/Outfitio/Outfit-Fonts/blob/main/OFL.txt)
  and the [Google Fonts OFL](https://github.com/google/fonts/blob/main/ofl/outfit/OFL.txt)
  also matched byte-for-byte (4389 bytes; SHA-256
  `c676351bf8576b9aba743cd5eaa8c0e7ee0d51f805d720447b4df4ddb6a2e416`).
  The font was not changed. Preserve the full original license and attribution.
- **CleanYourTV** — the existing conservative optimization profile references
  [CleanYourTV](https://github.com/Gathin23/cleanyourtv), © 2026 Gathin, MIT
  (existing exact source notice in `docs/adb-profile-LICENSE.txt`).
  Including this notice does not certify device compatibility or authorize
  disabling system packages.

These assets do not imply that the experimental modern Wi-Fi ADB libraries
already ship in the launcher: they are a separate source-only experiment and
still require their own combined-work release review.
