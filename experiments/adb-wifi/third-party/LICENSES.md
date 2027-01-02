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

## Native link closure and NDK toolchain audit (2027-01-02)

Both the Conscrypt tag archive and referenced BoringSSL archive were fetched from the exact URLs above and SHA-256 pinned for repeatability:

- Conscrypt source archive: `b68b093e6f55e331b5d7c462ec16517310608035cf8dca22d16511b4af67a619`.
- BoringSSL source archive: `ffbe1ec87c755dba418d64e8454f59f312655a6cd853c25e6a14aff512daa60f`.

The [Conscrypt 2.10.0 Android Gradle configuration](https://github.com/google/conscrypt/blob/2.10.0/android/build.gradle) targets only conscrypt_jni, uses NDK 27.3.13750724, c++_static and four ABIs. Its [CMake target](https://github.com/google/conscrypt/blob/2.10.0/android/CMakeLists.txt) links Android log, BoringSSL ssl and crypto. The exact [BoringSSL CMakeLists](https://github.com/google/boringssl/blob/3dc4b63808921e914a3fb1fa61869abc3938781b/CMakeLists.txt) links ssl→crypto and crypto includes target fipsmodule/source and generated assembly; the exact [generated source list](https://github.com/google/boringssl/blob/3dc4b63808921e914a3fb1fa61869abc3938781b/gen/sources.cmake) contains Fiat-Crypto. Its other benchmark, googletest, Wycheproof vectors and test targets are not in that normal JNI target closure. Preserve all five BoringSSL notice texts conservatively. This source-level trace is not a bit-for-bit native linker map.

The exact published AAR was inspected using `audit-android-native.py`: all four JNI ELF files contain Android note API 21, NDK r27d/13750724, only platform libc, libdl, liblog, libm DT_NEEDED, and 16384-byte minimum LOAD alignment. Since Gradle explicitly uses c++_static, the NDK LLVM runtime (libc++, libc++abi, compiler-rt and related support) cannot be omitted from notice review. No claim that all upstream toolchain programs are statically linked: the aggregate toolchain notices contain licenses for many unrelated tools. Do not conflate their licenses with the JNI binary's own exact linked-object set.

The [official NDK r27d distribution](https://github.com/android/ndk/wiki/unsupported-downloads) is a 663956036-byte Linux archive, published SHA-1 `22105e410cf29afcf163760cc95522b9fb981121`, LLVM clang-r522817d. `fetch-ndk-notices.py` extracts only the exact five notice/source members from the official fixed archive (HTTP byte ranges, size, member name, CRC and individual SHA-256 asserted; no execution or download of NDK binaries). It extracts the complete original NOTICES and clang_source_info.md, which identifies LLVM base revision `3c92011b600bdf70424e2547594dd461fe411a41` plus Android patch revisions.

| Original NDK text | bytes | SHA-256 |
|---|---:|---|
| NOTICE | 522923 | 4d5224d1c0b54ffa88b0dc0088191638fdbb7227835095dfb98f7f66b416a323 |
| NOTICE.toolchain | 806124 | cbe3237be53c0a819f8df6aac5358fdee848eee3b6571b4e2ca20767ebd7465e |
| toolchain NOTICE | 130424 | f96f763beb66a7ba7a667647fc64c0226ace875e590c831fdd9579ec1c1d91e1 |
| sysroot NOTICE | 501406 | d5f5557f82bc42ce657d0513ba9a7d0c55e64eb99d4998994d92f2b5c2b1fb3c |
| clang_source_info.md | 16590 | 5c8a07e442b511e7749ccedc3005e3006bd9b688a0d396c4216307ec4c8c7ca4 |

The corresponding-source kit can include these exact verified files via NDK_NOTICE_DIR, and the disposable fixture builder embeds them when supplied. NDK plus prior Conscrypt/Netty/Harmony/Chromium/BoringSSL/SPAKE/JUnit/Hamcrest texts are conserved; future APK release still needs prominent user-facing notices, license/legal review of actual combined work, and a verified independent native build/link map if precise runtime object attribution is required. No public APK is approved by this audit.

## Practical LGPL source substitution, relinking and installation

The fixture's application source is MIT (project root LICENSE) and is included with corresponding modified SPAKE source, original upstream archive and patch in the source kit. The independent recipient may edit and recompile the LGPL Java source and modify application source for debugging; no permission from original signer or developer required. Setting SPAKE_SOURCE_TREE to a recipient's edited tree in the fixture builder builds their library in DEX alongside the full application source; setting PROBE_SIGNING_KEYSTORE supplies a separately created recipient-controlled fixture key. This is an explicit source-based relink path for a **test fixture**, not a promise that a modified APK can update a differently signed installed application. The original app's private signing key is never requested or distributed.

`relink-android-probe.sh` builds the pinned and harmlessly modified library variants using the same recipient-controlled test signing certificate; the modified source implements an innocuous public marker that the Android runtime fixture verifies by calling it, before running the actual TLS/PAKE mock suite. The install exercise updates original→modified→original on a disposable emulator and verifies all suites pass; only original pinned code is allowed to attempt the real system pairing test. For a recipient modifying an installed binary signed by another signer, Android may require uninstalling the test app and reinstalling under their own certificate. This fixture has no valuable user data; never instruct users to uninstall the production launcher or share a release private key. A future launcher APK embedding the LGPL library needs a reviewed installation/relink procedure for its own signed app/data and combined work.

## Verified fixture results versus the production combined-work gate

The Android API34 TV emulator in CI run 53318068641 confirmed the practical exercise: recipient-owned signing key, original + modified source-built APKs, actual execution of the new method in modified SPAKE2 class, 14 provider tests before replacement, 14 after replacement, 14 after installing the original again. Only the actual platform pairing stage was blocked at virtual Wi-Fi association. The fixture is intentionally separate from the distributed launcher and its signing key.

For a future public launcher containing the modern client (not in this branch), release remains conditional on combined-work and installation review:

1. Identify exact source commit, dependency/type/build variant and all APK contents (including static C++ runtime and any generated/relinked package). Retain MIT application license and exact notices from the pinned hashes, independently check APK's embedded notice assets against collected source.
2. Surface prominent LGPL use and GPL/LGPL terms, prior third-party attribution and complete notices in a usable on-device licenses screen and release/download page. Include immutable accessible complete corresponding modified/unmodified LGPL source and patch, application source/build inputs suitable for replacing library code, exact artifact version mapping; no paywall or release-private signing material. Test rebuilding from a fresh source kit rather than relying on our workspace.
3. Document recipients' actual ability to modify and debug the library, rebuild and sign with their own key, and install the result. Android signing does not permit a differently signed APK to update the official package in place. Do not weaken updater signature validation or ask for the publisher's signing key; if relying on uninstall/reinstall or alternate application ID, test a user-safe settings export/restore and installation on a spare supported device. Determine the applicable LGPL/GPL installation-information obligations for the actual combined distribution, including any product-specific signing/access limitations, before publishing.
4. Preserve the exact tested production source and notices, do not add restrictions forbidding library modification or reverse engineering for debugging those modifications. Obtain legal/compliance review for the chosen distribution and native graph; fixture success demonstrates feasibility, not a blanket licensing opinion.
5. No real-device pairing or package mutation until the separate approved secure phone-to-TV diagnostic and actual supported Android TV interoperability are verified. A PHONE-only platform test is independent evidence but not a substitute.

No public binary is released from these experiments; do not mark these production-only checklist entries complete on the strength of fixture tests.
