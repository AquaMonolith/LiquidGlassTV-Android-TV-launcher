# Private test hosting contract · Local Cast 0.2-dev

Not deployed. Do not provide a phone-mode test APK to the user until the three static routes are published with separate authorization, reviewed and verified from the live route. No service, account, media upload endpoint or analytics should be created. The HTTPS site only returns static source.

| Exact GET path, no query | bytes | Content-Type |
|---|---|---|
| /cast-test | index.html | text/html; charset=utf-8 |
| /cast-test/style.css | style.css | text/css; charset=utf-8 |
| /cast-test/phone.mjs | phone.mjs | text/javascript; charset=utf-8 |

Use the existing trusted origin from PhoneCastProtocol.WEB; preserve other routes unchanged. Return 404 for unrecognized paths/query and 405 for non-GET methods. Serve exact content with these headers on all three routes:

```
Content-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'none'; form-action http:; base-uri 'none'; frame-ancestors 'none'; object-src 'none'
Referrer-Policy: no-referrer
Cache-Control: no-store
X-Content-Type-Options: nosniff
X-Frame-Options: DENY
Cross-Origin-Resource-Policy: same-origin
```

No third-party script, tracking pixel, service worker, external requests or cookie dependencies. Do not add JS that reads QR fragments, file inputs, form fields or history. The sole outbound form is constructed from canonical RFC1918 IPv4 and port validated by JS. CSP cannot express an RFC1918 IPv4 range; hence its form-action allows HTTP while the small reviewed script constrains the actual address. Do not use a permissive policy on unrelated routes. Do not redirect POST to the cloud or log uploaded ciphertext or QR parameters. The local TV's ephemeral receiver accepts the form only with its own authenticated session, and the HTTPS site receives no form data.

### Physical test after authorized deployment
1. Install standalone signed **LGT Local Cast 0.2 DEV**, app ID com.liquidglasstv.localcast.browser. Existing launcher/receiver remains installed.
2. Connect iPhone and TV to same trusted Wi-Fi, no VPN, debugging OFF. Open app on TV and choose **Фото/видео с телефона • тест**. QR expires 120s from start. Do not send screenshots of QR.
3. Scan in iPhone Camera; open in Safari. Ensure existing trusted HTTPS domain, not a certificate-warning page. The fragment disappears; choose a small non-private JPEG/PNG/MP4 test file, then **Зашифровать файл**, then **Отправить на ТВ**. No account/app install.
4. Check actual TV displays the photo or plays the video. The HTTP response is not proof of delivery or render success. Do not enter credentials on it. If browser blocks the local form navigation or requests insecure exceptions, stop; report the step and exact visible message, not QR or file contents.
5. Test repeat requires a new QR. TV Stop or leaving activity closes listener and clears temporary media.

This flow is not Apple AirPlay, iPhone system Screen Mirroring, or live streaming. Chromium loopback fixture passed; actual iOS Safari HTTPS→RFC1918 HTTP form navigation remains unproven and can be blocked by browser transport policies. Use the independent native pinned TLS PC mode if needed; do not use HTTP plaintext or disable browser/OS security.
