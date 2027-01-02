# Secure browser control feasibility, source-only

Independent experiment. No launcher integration, real ADB commands, external/cloud signaling, deployment, STUN/TURN relay, or physical-device interaction. The TV browser page is a **test stand-in for trusted native Android code**; do not host the TV-side key generation as HTTP JavaScript in production.

## Design

1. The native TV would generate a two-minute, single-use 256-bit QR bootstrap secret, random session ID, and a DataChannel-only WebRTC offer with SHA-256 DTLS fingerprint and only local host ICE candidates. The QR carries these as a **URL fragment** on a fixed, independently verified HTTPS static frontend origin. The fragment must never be transmitted to an external server. No analytics, service workers, remote scripts, storage, or cloud signaling. The existing launcher QR encoder allows just 78 bytes; a new larger QR encoder/compression and real scan usability test are required. The fixture's synthetic QR URL was 649 bytes; actual SDP/QR size needs real ICE candidates.
2. The phone loads the trusted HTTPS static frontend, checks its fixed origin and secure context, immediately removes QR fragment from URL/history, validates the offer and fingerprint, and creates a DataChannel-only answer with no STUN/TURN. WebCrypto HKDF derives separate AES-256-GCM keys for answer signaling and later phone-to-TV control; per-frame random nonce and associated data bind version, exact session ID, expiry, offer digest and purpose. The TV rejects tamper, wrong secret, wrong role, stale/replayed or concurrent duplicate answer, malformed schema, public and server-reflexive/relay ICE candidates. Four invalid answer attempts close the TV session.
3. Mixed-content/PNA browser restrictions are avoided in this candidate design by a user-clicked **new local HTTP courier tab**, with noopener/noreferrer. The courier receives exclusively the encrypted answer in its own fragment, removes it, and POSTs ciphertext to the same explicit private-IP TV endpoint. The courier is assumed hostile: it cannot recover QR secret, SDP answer, code, or forge another answer. It has no opener and no cross-origin access to the secure frontend. The answer can be dropped, causing a failed session, not a downgrade. The local HTTP endpoint must be bounded and per-session, not a general relay. No pairing code is ever placed in HTTP requests or URLs.
4. Only when the genuine DTLS WebRTC DataChannel opens does the trusted HTTPS page display the code input. It accepts a six-digit code and distinct explicitly displayed system pairing and data ports (not 5555). This one-use control frame is also AES-GCM protected using a purpose-separated key. TV native code decrypts only after the authenticated answer and authorized DataChannel, validates expiry/schema, then uses its own loopback Wi-Fi ADB transport. No arbitrary host or command. The experiment merely verifies a dummy proof; it cannot reach adbd. The UI clears the input, closes channels and drops references on channel close/expiry; JavaScript garbage collection is not deterministic, so do not claim cryptographic memory erasure.
5. The QR secret physically authenticates the TV offer fingerprint and answer envelope; native TV and trusted static page are the trust boundary. A malicious trusted HTTPS origin itself could steal the fragment or code, so review hosting/configuration, pin the origin at build time, forbid any external scripts or analytics, use valid HTTPS, strict CSP, no-referrer and no-store, and never permit HTTP fallback. Production should require an explicit on-TV user confirmation before actual ADB pairing and keep read-only scope until the exact firmware/permissions are validated.

## Tests and limitations

Run WebCrypto security unit tests:

```sh
node --test experiments/secure-browser-control/protocol.test.mjs
```

All five tests passed: trusted HTTPS/private endpoint/host-only candidates, authenticated encrypted answer and control, tag/secret/session/expiry/role/fingerprint tamper, bounded one-use/replay controls and failed attempts. These are protocol tests, not WebRTC interoperation.

Local browser harness requires Node 24, OpenSSL and Chromium/Playwright. The installation helper downloads exact open-source test packages and verifies SHA-256/SHA-512 checksums before extracting, without package install scripts:

```sh
bash experiments/secure-browser-control/install-test-browser.sh /tmp/lgtv-browser-fixture
export NODE_PATH=/tmp/lgtv-browser-fixture/node_modules
export CHROMIUM=/tmp/lgtv-browser-fixture/chromium
CRYPTO_ONLY=1 node experiments/secure-browser-control/browser-test.mjs
node experiments/secure-browser-control/browser-test.mjs
```

The test servers bind 127.0.0.1 only, on 9443 HTTPS and 9444 HTTP, generate a one-day disposable TLS certificate and pin only that SPKI for the test browser. No blanket certificate bypass. The secure frontend's CSP denies external scripts/fetches, forms, framing and injected inline scripts; the fixture verifies an attempted inline injection fails. The actual browser HTTPS crypto/courier mock passed with locally extracted Chromium 158.0.8127.0 (npm package @sparticuz/chromium 158.0.1, Playwright 1.62.1). It verified real secure context/WebCrypto, tamper rejection, an actual separate HTTP courier tab with no opener, QR-fragment removal, no QR secret or dummy code in captured HTTP traffic. In explicitly labeled CRYPTO_ONLY mode, control proof is conveyed in process, not through RTC; never claim it established a DataChannel.

Full actual browser WebRTC test is mandatory: it gathers real local host ICE candidates, opens a genuine DTLS DataChannel, requires selected host-to-host ICE via getStats, sends the encrypted dummy control proof on that channel, and checks no code/secret in HTTP traffic or unexpected HTTP URLs. Test flag TEST_DIRECT_ICE=1 disables mDNS hiding only for the disposable Chromium test to permit direct host ICE on the local runner. It does not configure STUN/TURN or allow public/relay candidates. In this execution sandbox the first full attempt timed out gathering ICE and the direct-ICE retry completed with **zero host candidates**. Network interface enumeration was denied (netlink/hostname errors). Hence full RTC remains UNVERIFIED locally; the test fails, never falls back to pretending success. The experimental workflow runs it separately on a hosted runner after the crypto mock, and independently attempts real Android TV API34 pairing. Neither test deploys anything, and no artifacts or unredacted logs/QR screenshots are uploaded.

## iOS Safari and rollout gate

Even when Chromium host-only CI passes, validate actual iPhone Safari HTTPS secure context, new-tab return/ICE lifecycle, local-network access permission, mDNS/IPv6 candidates, QR size/scan, HMAC/AEAD tamper and expiry, on-screen TV pairing code while Settings remains active, and no cloud signaling. Also validate real AOSP wireless pairing in a disposable official API34 emulator using the independent ADB fixture. Do not combine browser channel and ADB transport into the shipping launcher until both pass independently.

The user need not install a native iOS companion if this flow works. A verified static HTTPS project origin and local-only signaling still require the user's approval before hosting/publishing a new external frontend or enabling any new cloud service. No hosted signaling service, no TURN/STUN or cloud secret relay is authorized here. If Safari cannot maintain peer connectivity with the local courier, stop and discuss a trusted signed native companion or an explicitly approved redesign; never send the short-lived pairing code through ordinary HTTP or an unapproved relay.
