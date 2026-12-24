# PARS CALL

Pars Call is a **standalone Android audio/video calling app**. It has its own user accounts and does not depend on PARS CHAT.

## Implemented

- Native Android client built with Kotlin and Jetpack Compose.
- Independent registration with a unique username, email address and password.
- Login with username + password after email verification.
- Usernames normalized to lowercase and constrained to 4–20 characters: English letters, numbers and underscores.
- PostgreSQL unique constraints for usernames and email addresses.
- Salted scrypt password hashes; plaintext passwords are never stored.
- Single-use, 30-minute email verification codes and password-reset codes. Token hashes, not raw codes, are stored in PostgreSQL.
- Transactional email delivery through the Cloudflare Email Sending API.
- Seven-day signed Pars Call access tokens.
- Android stores the access token encrypted with an AES-GCM key protected by Android Keystore.
- Direct call invitations by unique username, with incoming/outgoing invitation polling.
- Accept, decline, cancel, expiry and end-call API states.
- Recent call history, user blocking/unblocking, and user-report submission APIs with an Android UI.
- Android foreground service with an ongoing call notification to keep an active call visible while the user switches apps.
- Server checks that a user is an accepted participant before issuing a short-lived LiveKit room token.
- WebRTC media transport through a LiveKit SFU.
- 1080p capture target, H.264 preference, 2.7 Mbps / 30 fps primary video ceiling, H360/H720 simulcast layers, adaptive stream and dynacast.
- GitHub Actions typechecks the API, runs validation and PostgreSQL-backed end-to-end tests, compiles the Android debug APK and stores it as a 14-day artifact.

## Authentication behavior

- Register: username + email + password.
- Login: username + password; login is blocked until the email is verified.
- Usernames are case-insensitive. For example, `Benyamin` and `benyamin` resolve to the same username.
- Password length is 10–128 characters.
- Password hashes use Node.js scrypt with an individual random salt.
- Verification and password-reset codes expire after 30 minutes and are single-use.
- Access tokens expire after seven days.
- SMS is not used.

## Call invitation behavior

- A caller enters the recipient's unique Pars Call username.
- The API creates a private call room and a 90-second invitation.
- The recipient can accept or decline. The caller can cancel a pending invitation.
- A LiveKit token is issued only after acceptance and only to one of the two invitation participants.
- The Android app polls for incoming invitations while open. Incoming-call notifications while the app is closed are not yet enabled; they require Firebase Cloud Messaging configuration and testing. Active calls use an Android foreground service and ongoing notification; physical-device lifecycle and manufacturer battery-policy tests remain required. Blocking a user prevents new invitations and closes pending/active call records; already-issued LiveKit access tokens may remain usable until they expire. Reports are stored for later review, but a moderator dashboard and review process are not yet implemented.

## Deployment requirements

This source has not yet been deployed against production infrastructure. To enable email, configure a Cloudflare Email Sending domain and its DNS authentication records, then set the Cloudflare account ID, an account API token with Email Sending permission, and a verified sender address in the server environment.

The API requires PostgreSQL, a publicly reachable LiveKit service with a secure `wss://` URL and server credentials, a strong JWT secret, and an HTTPS origin. These are server-side secrets and must never be embedded in the Android APK.

## Remaining release work

- Provision and deploy the API and PostgreSQL database.
- Onboard and verify an email sending domain; perform real inbox verification and password-reset tests.
- Deploy LiveKit with public TLS and TURN/TLS.
- Configure Firebase Cloud Messaging and test incoming calls when the app is backgrounded or terminated.
- Test concurrent registration/invitation races and recovery edge cases; verify the calling lifecycle on at least two physical Android devices.
- Add a moderator dashboard and an operational review process for submitted reports; add production monitoring.
- Create a signed release build and complete privacy/security review.

A successful CI debug build is not equivalent to a tested production release. The current WebRTC transport uses DTLS-SRTP; application-level E2EE is not enabled.

## Architecture

    Pars Call Android
      ├── HTTPS -> Pars Call API
      │             ├── PostgreSQL accounts, codes and call invitations
      │             ├── Cloudflare Email Sending API
      │             └── Short-lived LiveKit room tokens
      └── WebRTC (DTLS-SRTP) -> LiveKit SFU / TURN

## Repository layout

- `android/`: standalone Android Studio project.
- `server/`: standalone account/authentication API and LiveKit token issuer.
- `docs/ROADMAP.md`: feature stages and release gates.
- `docs/QUALITY_PROFILE.md`: media profile rationale and deployment checklist.

## Local setup

### Android client

Open `android/` in Android Studio. Use JDK 17+ and Android SDK 36. Configure the API URL through a Gradle property:

    parsCallApiUrl=https://YOUR_API_HOST

The app creates and logs into Pars Call accounts directly. It does not read a PARS CHAT session or shared preferences.

### API server

1. Provision a PostgreSQL database.
2. Copy `server/.env.example` to `server/.env`.
3. Set `DATABASE_URL`, `PARS_CALL_JWT_SECRET`, and the LiveKit URL/key/secret.
4. Onboard a sending domain with Cloudflare Email Sending; configure SPF/DKIM, then set `CLOUDFLARE_ACCOUNT_ID`, `CLOUDFLARE_EMAIL_API_TOKEN` and `EMAIL_FROM`.
5. Run `npm install`, `npm run typecheck`, `npm test`, then `npm run dev`.

The API creates its tables and indexes on startup. Keep database credentials, JWT signing key, Cloudflare email API token and LiveKit API secret on the server only. Never commit a real `.env` file.
