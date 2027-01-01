# Kestrel (Working Codename)

A lean, privacy-hardened Android browser built with Kotlin, Jetpack Compose, and Mozilla GeckoView (`arm64-v8a`), inspired by LibreWolf's defaults without carrying Fenix/Glean bloat.

> Rename `Kestrel` and `io.github.zayan64.kestrel` anytime before your first public release.

## Current Status — Phase 0 Starter
- Standalone Kotlin + Jetpack Compose + Material 3 shell
- Pre-built `org.mozilla.geckoview:geckoview-arm64-v8a` engine (no 50 GB Gecko compile needed)
- Strict ETP, GPC enabled, cleartext HTTP disabled at manifest level, zero telemetry/Google Play/Sentry/Adjust
- Separate `.nightly` debug package ID so test builds never wipe your daily driver
- GitHub Actions CI: Nightly APK on push/PR, signed Release APK + `SHA256SUMS.txt` on `v*` tag

## GitHub Secrets (for Signed Releases)
Add these under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64` — `base64 -w0 release.jks`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

## Roadmap
- [x] Phase 0: Repo scaffold, GeckoView wiring, privacy baseline, CI pipeline
- [ ] Phase 1: Tabs, downloads, bookmarks, private mode, bundled uBlock Origin
- [ ] Phase 2: In-app Privacy Shield (per-site WebGL/RFP/ETP overrides), DoH selector, clear-on-exit
- [ ] Phase 3: Lite Memory Mode (tab suspension for 4 GB RAM devices), custom search engines, extension UI
- [ ] Phase 4 (optional): Custom patched GeckoView AAR using overlay + minimal patch architecture

## License & Attribution
Not affiliated with or endorsed by Mozilla or LibreWolf. GeckoView is licensed under MPL-2.0.
