# PARS CALL

Pars Call is the real-time audio/video calling module planned for PARS CHAT.

## Phase 1 foundation

- Native Android client built with Kotlin and Jetpack Compose.
- WebRTC media transport through a LiveKit SFU.
- One-to-one and multi-participant rooms using the same room model.
- 1080p camera capture target, H.264 preference, 2.7 Mbps primary video ceiling, H360/H720 simulcast layers, adaptive stream and dynacast.
- Short-lived room-scoped access tokens minted only by the backend.
- Microphone, camera, camera switching and leave-call controls.
- A separate token issuer service that verifies a PARS CHAT session before issuing a LiveKit token.

## Architecture

    PARS CHAT Android app
      └── Pars Call UI / LiveKit Android SDK
            ├── HTTPS -> Pars Call token API
            └── WebRTC (DTLS-SRTP) -> LiveKit SFU
                                      ├── TURN / ICE connectivity
                                      └── Audio/video tracks

The SFU forwards encrypted WebRTC media packets and adapts video layers to subscriber bandwidth. It is preferable to a full mesh for rooms with more than a few participants. The server-side media layer can be self-hosted or managed; the Android client does not contain LiveKit API secrets.

## Repository layout

- android/: standalone Android Studio project for the Pars Call feature.
- server/: token issuer API. It must be integrated with PARS CHAT's real authentication provider before production.
- docs/ROADMAP.md: feature stages and release gates.
- docs/QUALITY_PROFILE.md: media profile rationale and deployment checklist.

## Local setup

### Android client

Open android/ in Android Studio. Use JDK 17+ and Android SDK 36. Configure the token API URL through a Gradle property:

    parsCallApiUrl=https://YOUR_API_HOST

The client reads a session token from the PARS CHAT session contract:

- SharedPreferences file: pars_chat_session
- Key: access_token

This is an integration seam for the parent PARS CHAT app. Do not paste a LiveKit API secret into the Android app.

### Token API

1. Copy server/.env.example to server/.env.
2. Set LIVEKIT_URL, LIVEKIT_API_KEY, and LIVEKIT_API_SECRET.
3. Configure PARS_CHAT_JWT_SECRET to match the real PARS CHAT HS256 session-signing key, or replace the verifier in server/src/server.ts with the actual PARS CHAT authentication verifier.
4. Run npm install and npm run dev.

The token endpoint intentionally rejects requests without a verified PARS CHAT session. The sample HS256 verifier is an adapter contract, not proof that the existing PARS CHAT authentication already uses HS256.

## Quality and limits

The Android publisher requests a 1920×1080 camera source, prefers H.264, publishes a primary layer with a 2.7 Mbps / 30 fps ceiling, and explicitly configures H360 and H720 simulcast layers in ascending resolution order. Adaptive stream and dynacast are enabled. These are configuration targets, not guarantees: camera hardware, thermal state, server capacity, packet loss, lighting, motion and receiver bandwidth all affect actual quality.

See docs/QUALITY_PROFILE.md for the rationale and deployment checklist.

The first milestone uses the SDK's default encrypted WebRTC transport (DTLS-SRTP). Application-level end-to-end encryption (E2EE) is not yet enabled in this scaffold; it must be designed and enabled consistently on all participants before describing calls as E2EE.

## Status

Scaffold committed on feature/pars-call-foundation. A successful build, real-account authentication integration, production LiveKit deployment, TURN reachability tests, incoming-call push notifications and device QA are still required before release.
