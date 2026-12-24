# PARS CALL

Pars Call is the real-time audio/video calling module scaffold for PARS CHAT.

## Current implementation

- Native Android client built with Kotlin and Jetpack Compose.
- WebRTC media transport through a LiveKit SFU.
- Multi-participant room UI using LiveKit track subscriptions.
- 1080p camera capture target, H.264 preference, 2.7 Mbps / 30 fps primary video ceiling, H360/H720 simulcast layers, adaptive stream and dynacast.
- Short-lived room-scoped LiveKit access tokens minted only by the backend.
- Microphone, camera, camera switching and leave-call controls.
- Token API verifies a configured PARS CHAT HS256 bearer session.
- GitHub Actions compiles the Android debug APK and stores it as a 14-day workflow artifact.

## Important status

This is **not a production-ready calling service** and is not yet merged into the parent PARS CHAT Android application. The repository's default main branch remains a placeholder; the implementation is isolated on feature/pars-call-foundation.

The Android project compiles in CI, but a debug build is not equivalent to a tested release. Physical-device testing, actual account integration, call invitations, incoming-call push notifications, call history, production LiveKit deployment, TURN/TLS and restricted-network tests remain incomplete.

The current API checks that a bearer session is valid, then mints a token for the room name sent by the client. It does **not** yet verify that the user is a member of, or has been invited to, that room. Do not expose it as a production endpoint until this room-authorization check is implemented against the actual PARS CHAT backend.

## Architecture

    PARS CHAT Android app
      └── Pars Call UI / LiveKit Android SDK
            ├── HTTPS -> Pars Call token API
            └── WebRTC (DTLS-SRTP) -> LiveKit SFU
                                      ├── TURN / ICE connectivity
                                      └── Audio/video tracks

The SFU forwards encrypted WebRTC media packets and adapts video layers to subscriber bandwidth. It is preferable to a full mesh for rooms with more than a few participants. The Android client does not contain LiveKit API secrets.

## Repository layout

- android/: standalone Android Studio project for the Pars Call feature.
- server/: token issuer API. It must be integrated with PARS CHAT's real authentication and call-membership provider before production.
- docs/ROADMAP.md: feature stages and release gates.
- docs/QUALITY_PROFILE.md: media profile rationale and deployment checklist.

## Local setup

### Android client

Open android/ in Android Studio. Use JDK 17+ and Android SDK 36. Configure the token API URL through a Gradle property:

    parsCallApiUrl=https://YOUR_API_HOST

The client reads a session token from the PARS CHAT session contract:

- SharedPreferences file: pars_chat_session
- Key: access_token

This is only an integration seam. The current repository does not include the parent app's authentication implementation. Do not paste a LiveKit API secret into the Android app.

### Token API

1. Copy server/.env.example to server/.env.
2. Set LIVEKIT_URL, LIVEKIT_API_KEY, and LIVEKIT_API_SECRET.
3. Configure PARS_CHAT_JWT_SECRET to match the real PARS CHAT HS256 session-signing key, or replace the verifier in server/src/server.ts with the actual PARS CHAT authentication verifier.
4. Implement call invitation / room membership authorization before issuing room tokens.
5. Run npm install and npm run dev.

The sample HS256 verifier is an adapter contract, not proof that the existing PARS CHAT authentication already uses HS256.

## Quality profile and security boundaries

The Android publisher requests a 1920×1080 camera source, prefers H.264, publishes a primary layer with a 2.7 Mbps / 30 fps ceiling, and explicitly configures H360 and H720 simulcast layers in ascending resolution order. Adaptive stream and dynacast are enabled. These are configuration targets, not guarantees: camera hardware, thermal state, server capacity, packet loss, lighting, motion and receiver bandwidth all affect actual quality.

The first milestone uses the SDK's default encrypted WebRTC transport (DTLS-SRTP). Application-level end-to-end encryption (E2EE) is not enabled. Do not describe calls as application-level E2EE.

See docs/QUALITY_PROFILE.md and docs/ROADMAP.md before any deployment or release.
