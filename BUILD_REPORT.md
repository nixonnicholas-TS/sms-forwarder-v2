# SMS Forwarder v2.0 - Build & Test Report

Date: 2026-11-30

## Artifact
| Item | Value |
|---|---|
| File | `SmsForwarderV2-2.0-release.apk` (2.1 MB) |
| Package | `com.testsigma.smsforwarder`, versionName 2.0, versionCode 1 |
| SDK | minSdk 26 (Android 8.0), targetSdk 35, compileSdk 36 |
| SHA-256 (APK) | `e4165a2feb7262bdccc50e1b9e80eea1f7c4c7e8c399d538e3dbd47e083db597` |
| Signature | APK Signature Scheme v2, verified. Signer `CN=SMS Forwarder, O=Testsigma, C=IN` |
| Signer cert SHA-256 | `5d566cf45185ac5d97f87ce20b8ef781d9556759bb3f4c3a0c57e0acc311283b` |
| Minify / R8 | off |

## What changed vs the old React Native app
| Area | Old (com.smsforwarder) | New |
|---|---|---|
| SMS detection | JS timer polls inbox every 5 s, newest message only | Manifest `SMS_RECEIVED` receiver, OS wakes the app per SMS |
| Background work | JS headless task in a foreground service, no wake lock, no restart | WorkManager (expedited, network constraint, exponential backoff, 5 retries) |
| Multipart SMS | Not handled | Joined into one message |
| Secrets in APK | Google OAuth client secret in JS bundle | None |
| Permissions | 16 (contacts, camera, storage, phone state...) | 8, only SMS, network, notifications, battery exemption |
| Signing | Android debug key | Dedicated release keystore |
| Webhook transport | arbitrary URL | HTTPS only (cleartext disabled) |

## Verification performed
Environment: Android emulator (Pixel 9 AVD), app installed, permissions granted, process killed with `kill -9` so it was not running.

| Test | Result |
|---|---|
| SMS "Your OTP is 482913" from HDFCBK, filter `OTP`, webhook set | Process started by the SMS broadcast, `WEBHOOK OK (200)` |
| SMS "Big sale today" from PROMO | `SKIPPED (filter did not match)` |
| Lint (debug) | 0 errors; warnings: older targetSdk/dependency versions, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (Play Store policy) |
| Release build signed and verified (`apksigner`) | Pass |

Not tested: physical device, SMS-to-number forwarding (`SEND_SMS`), the release APK on a device (it differs from the tested debug build only in signing), OEM battery managers (Xiaomi/Oppo/Vivo/Samsung), long idle/Doze periods, Android 14+ specifics.

## Known limits
- Android only. Not eligible for Google Play as is (`RECEIVE_SMS` and battery-exemption policies); distribute as a signed APK.
- App must have been opened once and must not be Force-stopped.
- Retries are bounded (5); a webhook that is down longer than that drops the message (it stays in the on-device log).
- The on-device log and settings are not encrypted; the webhook auth token is stored in plain SharedPreferences.

## Release process
Tag `vX.Y` to build and publish a signed APK via GitHub Actions. Required repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
