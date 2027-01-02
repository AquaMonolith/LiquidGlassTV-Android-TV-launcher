# Experimental ADB fixture dependency and source inventory (2027-01-02)

**Not a release/distribution approval.** All binary builds here are disposable local fixtures. Do not copy their APKs into the public launcher or release assets. No real-device ADB code or key is used. Notices copied from identified upstream sources; exact file hashes are in NOTICE-SHA256.txt.

## SPAKE2 Java 3.0.0

- Source: https://github.com/MuntashirAkon/spake2-java/tree/3.0.0 and complete pinned archive https://codeload.github.com/MuntashirAkon/spake2-java/tar.gz/refs/tags/3.0.0 SHA-256 `fdd42db8e4945b4e1bbba41691ae469010961a94d3ce36869552b1a75415bdab`.
- Copyright 2021 Muntashir Al-Islam. Upstream declares LGPL-3.0, explicitly unaudited, and credits a modified/simplified EdDSA-Java library (CC0). Preserve upstream README/credits, LGPL-3.0, GPL-3.0 as incorporated by LGPL, and CC0-1.0 texts in notices/spake2/.
- `spake2-java-3.0.0.patch` is the exact applied source modification, with dated notice in changed files. Six production debug statements including ephemeral scalar/DH are removed; 15 statements in the *upstream host vectors* that print synthetic messages/keys are removed with assertions unchanged. Mutable local random scalar bytes, password hash and scalar copies, DH shared bytes and redundant digest clone are cleared or avoided; context destroy remains. JVM, Android provider and immutable objects may retain copies; **no guarantee of physical memory erasure**, no claim that the dependency is audited.
- `prepare-spake-source.sh` verifies the original archive byte-for-byte, applies the patch with zero fuzz, and checks both pure-Java library and host-vector sources for direct stdout/stderr/stack trace prints. This tree plus the unmodified upstream archive, build scripts, test vectors and patch constitutes the exact library corresponding-source material for our internal fixture.
- LGPL-3.0 §4 combined-work conditions still require review before distributing an APK that dex-links SPAKE2: prominent notice, GPL/LGPL texts, allow modification/reverse engineering for debugging these modifications, and either suitable shared-library mechanism or corresponding application code + minimal corresponding source and practical relinking. Installation information where applicable must also be addressed, including signed-APK limitations and the ability to rebuild/re-sign/install a modified version. These materials help document the library source; they do **not** establish that the launcher as a combined work satisfies those obligations. Do not ship an LGPL-containing Android binary until the distribution method and obligations are resolved.

## Conscrypt 2.10.0

- Version/release: https://github.com/google/conscrypt/releases/tag/2.10.0
- Exact source tree: https://github.com/google/conscrypt/tree/2.10.0
- Complete source archive link: https://codeload.github.com/google/conscrypt/tar.gz/refs/tags/2.10.0
- JVM-only `conscrypt-openjdk-uber-2.10.0.jar` SHA-256 `69bf993353dd86d493b3bf07152aa124a5de0adad92bec11ee77c10f9d78e59b`; Android-only `conscrypt-android-2.10.0.aar` SHA-256 `ac0f6c1b6ae6625603b8f68bb1dd5b9120115d97f2428e98679bf97c3e520551`. Both downloaded from Maven Central using pinned checksums. Neither artifact includes complete license/notice files.
- Apache-2.0. The official NOTICE identifies modified Netty and Apache Harmony portions. Corresponding exact source-tag texts copied from `https://raw.githubusercontent.com/google/conscrypt/2.10.0/{LICENSE,NOTICE,licenses/LICENSE.netty.txt,licenses/LICENSE.harmony.txt}` into notices/conscrypt/. Preserve these notices and copyright attribution for any future binary distribution.
- AAR contains arm64-v8a, armeabi-v7a, x86, x86_64 native JNI libraries. Verify ABI compatibility, ELF alignment and actual APK footprint before any future delivery. No native binary from this experiment enters production.

### Vendored BoringSSL

The pinned JVM jar manifest and `org/conscrypt/conscrypt.properties` **inside both** JVM jar and Android AAR's nested classes.jar identify BoringSSL commit `3dc4b63808921e914a3fb1fa61869abc3938781b` (Conscrypt 2.10.0 release notes list BoringSSL version 0.20261105.0). This is the exact native upstream source reference for both binaries, not a mutable HEAD.

- https://github.com/google/boringssl/tree/3dc4b63808921e914a3fb1fa61869abc3938781b
- https://codeload.github.com/google/boringssl/tar.gz/3dc4b63808921e914a3fb1fa61869abc3938781b
- Upstream root LICENSE copied exactly from that commit (Apache-2.0 plus support-code text). The commit's recursive tree identifies third_party/fiat/LICENSE, benchmark/LICENSE, googletest/LICENSE, wycheproof_testvectors/LICENSE; all copied to notices/boringssl/ conservatively. This list preserves known notices and is not an attestation of which test helper is linked into the published native binaries. Root text explicitly marks some TLS test suite code as not in libcrypto/libssl. Confirm actual native build dependency graph and notice completeness before distribution; no claim that listing root licenses establishes complete binary-level compliance.

## Test-only JUnit and Hamcrest

JUnit 4.13.2 (Eclipse Public License-1.0 contained in jar) and Hamcrest Core 1.3 (BSD license contained in jar). Their license texts extracted from the exact pinned jars into notices/tests/. These are local host/instrumentation test dependencies, not runtime launcher features.

## Reproducible corresponding source kit

Use `make-spake-source-kit.sh /absolute/path/to/pinned/spake.tar.gz /empty/output-directory` to preserve the full modified upstream source tree, original pinned archive, exact patch/notices and experiment source/build scripts. This source kit must not ship fixture keys, APKs, user pairing codes or binary signing credentials. It is not a licence opinion or permission to distribute; no public binary distribution is performed here.
