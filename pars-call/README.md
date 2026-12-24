# PARS CALL

Pars Call is a **standalone Android audio/video calling app**. It has its own user accounts and does not depend on PARS CHAT.

## Current implementation

- Native Android client built with Kotlin and Jetpack Compose.
- Independent registration with a unique username, email address and password.
- Login with username + password; email is collected during registration.
- Usernames are normalized to lowercase and constrained to 4–20 characters: English letters, numbers and underscores.
- PostgreSQL enforces unique usernames and email addresses, including concurrent registrations.
- Passwords are stored as salted scrypt hashes; plaintext passwords are never stored.
- Seven-day signed Pars Call access tokens, verified by the standalone API.
- Android stores the access token encrypted with an AES-GCM key protected by Android Keystore.
- WebRTC media transport through a LiveKit SFU.
- Multi-participant room UI using LiveKit track subscriptions.
- 1080p camera capture target, H.264 preference, 2.7 Mbps / 30 fps primary video ceiling, H360/H720 simulcast layers, adaptive stream and dynacast.
- Short-lived room-scoped LiveKit access tokens minted only by the backend.
- Microphone, camera, camera switching and leave-call controls.
- GitHub Actions typechecks the API, compiles the Android debug APK and stores it as a 14-day workflow artifact.

## Authentication behavior

- Register: username + email + password.
- Login: username + password.
- Usernames are case-insensitive. For example, `Benyamin` and `benyamin` resolve to the same username.
- Username and email uniqueness are enforced by PostgreSQL constraints, not only by a client-side availability check.
- Password length is 10–128 characters.
- Password hashes use Node.js scrypt with an individual random salt.
- Access tokens expire after seven days.
- SMS is not used.

Email verification and password-reset email delivery are **not implemented yet**. The email is currently stored as a unique account recovery/contact field; do not treat an unverified email as proof of ownership.

## Important status

This is **not a production-ready calling service**. Authentication code is implemented, but deployment configuration and end-to-end testing are still required. A successful debug build is not equivalent to a tested release.

The current call-token endpoint authenticates the Pars Call account, but it does **not yet verify that the user is a member of, or has been invited to, the requested room**. Do not expose it as a production calling service until room membership and invitation authorization are enforced server-side.

Physical-device testing, call invitations, incoming-call push notifications, call history, production LiveKit deployment, TURN/TLS and restricted-network tests remain incomplete.

## Architecture

    Pars Call Android app
      ├── HTTPS -> Pars Call API
      │             ├── PostgreSQL user accounts
      │             └── Short-lived LiveKit room tokens
      └── WebRTC (DTLS-SRTP) -> LiveKit SFU
                                └── TURN / ICE connectivity

The Android client does not contain database credentials, JWT signing secrets or LiveKit API secrets.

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
3. Set `DATABASE_URL` and, when required by the database provider, `DATABASE_SSL=true`.
4. Set `PARS_CALL_JWT_SECRET` to a cryptographically random secret containing at least 32 bytes.
5. Set `LIVEKIT_URL`, `LIVEKIT_API_KEY` and `LIVEKIT_API_SECRET`.
6. Run `npm install`, `npm run typecheck`, then `npm run dev`.

The API creates the `users` table on startup. Keep `DATABASE_URL`, `PARS_CALL_JWT_SECRET` and all LiveKit secrets on the server only. Never copy them into the Android app or commit a real `.env` file.

## Quality profile and security boundaries

The Android publisher requests a 1920×1080 camera source, prefers H.264, publishes a primary layer with a 2.7 Mbps / 30 fps ceiling, and explicitly configures H360 and H720 simulcast layers in ascending resolution order. Adaptive stream and dynacast are enabled. These are configuration targets, not guarantees: camera hardware, thermal state, server capacity, packet loss, lighting, motion and receiver bandwidth all affect actual quality.

The first milestone uses the SDK's default encrypted WebRTC transport (DTLS-SRTP). Application-level end-to-end encryption (E2EE) is not enabled. Do not describe calls as application-level E2EE.

See `docs/QUALITY_PROFILE.md` and `docs/ROADMAP.md` before deployment or release.
