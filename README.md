# Sigma SMSRouter

Author: Nixon Nicholas (see [NOTICE](NOTICE)).

Native Android (Kotlin) rewrite of the old React Native SMS Forwarder. Forwards incoming SMS to an HTTPS webhook
and/or to other phone numbers, **even when the app is closed or in the background**.

## What's new in 2.1
Redesigned screen: status banner, 3-step setup checklist with one-tap fixes, plain-language labels, inline validation and a readable activity log.

## Why it works in the background
- `SmsReceiver` is declared in `AndroidManifest.xml` for `SMS_RECEIVED`, so Android starts the app for each SMS.
- The receiver only hands the message to WorkManager (expedited, network-constrained, exponential retry),
  which survives Doze and process death. The old app polled the inbox from a JS timer.
- Multipart SMS are joined into one message.

## Setup on the phone
1. Install the APK from the GitHub Release page and open the app once (an app that was never opened, or was Force-stopped, receives no broadcasts).
2. Tap "Grant SMS & notification permissions".
3. Tap "Allow background running (battery)" -> Allow. On Xiaomi/Oppo/Vivo/Samsung also enable Autostart / "No restrictions" in system settings.
4. Enter an HTTPS webhook URL, optionally filters, and Save. Use "Send test webhook" to check.

## Webhook payload (POST, JSON)
`{"sender":"HDFCBK","body":"Your OTP is 482913","timestamp":1764500000000,"device":"Pixel 9"}`
Optional auth: a bare token is sent as `Authorization: Bearer <token>`; `X-Api-Key: abc` sends that header.

## Releasing
Push a tag (`git tag v2.1 && git push origin v2.1`). GitHub Actions builds, signs and attaches the APK to a GitHub Release.
Required repo secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Never commit the keystore.

## Build
`./gradlew assembleDebug` (JDK 17+). Signed release: `./gradlew assembleRelease` with the signing env vars set.

## Limits
- Debug-signed, for internal use. `RECEIVE_SMS` is a restricted permission on Google Play.
- Webhook must be HTTPS. Do not Force-stop the app. Android only.

## Email forwarding (v2.3)
Fill in the **Email** card to get each SMS in an inbox. It sends through your own SMTP account:
Gmail: server `smtp.gmail.com`, port `465`, your address as username and a Google **App Password** as password.
Port 465 uses SSL; any other port uses STARTTLS. Each message is emailed once even if the webhook has to retry.
The SMTP password is stored on the phone only (app data, not backed up).


## v3.0 (SmsForwarderNex)
A full rebuild of the app around destinations, rules and a message log:
- **Destinations:** email (SMTP), phone number, webhook (method, auth, headers, payload template). Test and on/off per destination.
- **Rules:** All SMS, or sender / keyword / banking triggers (all selected must match), each routed to one or more destinations.
- **Pipeline:** the manifest receiver saves the message first, the rule engine creates one delivery per destination, and one WorkManager job per delivery sends it. Retries are per destination.
- **Logs:** Successful / Failed / Pending filters, message details, plain-language errors and a Retry button.
- **Settings:** theme, failure notifications, permissions, SMTP account, retention, formatting, clear logs.
- Secrets (tokens, SMTP password) are stored encrypted with Android Keystore. v2 settings migrate automatically.
- Release files are named `SMSBridgeNex-<version>.apk` (the app was called SmsForwarderNex before v3.5).

## v3.3

- **Email provider presets** (Settings > Email account): pick Gmail, Outlook / Office 365, Yahoo, Zoho or Other and the server and port are filled in. Each preset has short help and a link to create an app password.
- **Clearer email setup**: the email destination form now has a "Set up email account" button that opens Settings.
- **Choose from contacts** on the phone-number destination, using Android's built-in contact chooser (no contacts permission needed).

## v3.4

- Email account fields are excluded from Android/Google autofill, which could overwrite the saved username with an old saved login.
- Unsaved text in any form is kept when you leave the app and come back.
- Saving the email account checks the username is a full email address (for Gmail/Outlook/Yahoo/Zoho), requires a password, and removes stray spaces from app passwords.

## v3.5

- Renamed to **SMSBridge Nex** (launcher name, in-app title, email sender name). Release files are `SMSBridgeNex-<version>.apk`. The package name is unchanged, so it installs over earlier versions and keeps your settings.
- New logo used as the launcher icon and in the app header.

## v3.6

- New logo: white network on a Testsigma-purple background, used for the launcher icon and in the app header.

## v3.7

- The email account card shows "Password saved" (with the password field marked optional) so a hidden saved password no longer looks lost.

## v3.7.1: rename to Sigma SMSRelay
- The app is now **Sigma SMSRelay** (launcher name, in-app title, email sender name). Release files are `SigmaSMSRelay-<version>.apk`. The package name is unchanged, so it installs over earlier versions and keeps your settings.
- Name checks still pending: Indian trademark registry (classes 9 and 42), Play Store and App Store, domains, Testsigma brand and legal review.

## v3.7.2
- Settings has a new About card. **View details** opens a popup describing the app, with the version and author.

## v3.8
- **Forwards with the screen off or locked.** A wake lock is held while a message is received and sent.
- **Always-on option** (Settings → Reliability): a quiet foreground notification keeps the app running, and it restarts after a reboot or update.
- **Reliability check** in Settings: SMS access, battery unrestricted and notifications, with buttons to fix each.
- Message Details now shows whether each SMS arrived with the screen on or off, locked, or in Doze.

## Rename to Sigma SMSRouter
- The app is now **Sigma SMSRouter** (launcher name, in-app title, About popup, email sender name). Release files are `SigmaSMSRouter-<version>.apk`. The package name is unchanged, so it installs over earlier versions and keeps your settings.
- Name checks still pending: Indian trademark registry (classes 9 and 42), Play Store and App Store, domains, Testsigma brand and legal review.
