# Pars Call roadmap

## Milestone 1 — Core media foundation

- [x] Android Compose project structure
- [x] LiveKit Android SDK 2.32.0 integration
- [x] 1080p capture target, explicit H.264 preference, 2.7 Mbps publish ceiling and H360/H720 simulcast layers
- [x] Adaptive stream and dynacast
- [x] Room-scoped token issuer API scaffold with short-lived LiveKit tokens
- [x] Mic, camera, camera flip and leave-call controls
- [x] Android debug APK compiled successfully in GitHub Actions (2026-12-24)
- [x] CI workflow configured to retain the debug APK as a downloadable artifact (14 days; verify on the next run)
- [ ] Connect to the actual PARS CHAT account/session provider
- [ ] Enforce server-side call invitation / room membership authorization before issuing a room token
- [ ] Deploy LiveKit with public TLS and TURN/TLS
- [ ] Install, run and verify on at least two physical Android devices

## Milestone 2 — Incoming and outgoing calls

- [ ] Call invitation records and ringing state
- [ ] Accept, decline, cancel, busy and timeout states
- [ ] Push notification integration for background incoming calls
- [ ] Call history and missed-call status
- [ ] Contact lookup and privacy controls

## Milestone 3 — Quality and resilience

- [ ] Network-quality telemetry and reconnect UX
- [ ] Dynamic resolution / frame-rate selection by device capability
- [ ] Bluetooth, wired headset, speaker and earpiece validation
- [ ] Background/foreground call lifecycle and Android foreground service
- [ ] TURN-only and restrictive-network tests
- [ ] Battery and thermal profiling

## Milestone 4 — Advanced communication

- [ ] Screen sharing
- [ ] In-call chat and data messages
- [ ] Group call layout and active-speaker view
- [ ] Application-level E2EE with key lifecycle and device management
- [ ] Optional call recording only with explicit participant consent

## Release gates

Do not publish a production build until real account authentication and per-call authorization, token abuse controls, TLS, TURN, privacy policy, abuse reporting/blocking, permission handling, and multi-device QA are complete.

The current token API verifies a configured HS256 bearer token and issues a room-scoped LiveKit token. It does **not** yet prove that the authenticated user belongs to or was invited to the requested room. Do not expose this endpoint as a production calling service until that authorization check is backed by the real PARS CHAT data/session layer.

The repository's default main branch is currently only a placeholder; Pars Call lives on feature/pars-call-foundation as a standalone scaffold. It has not been merged into the parent PARS CHAT Android application.
