# Pars Call roadmap

Pars Call is a standalone product. Its account system and API are independent of PARS CHAT.

## Milestone 1 — Core media foundation

- [x] Android Compose project structure
- [x] LiveKit Android SDK 2.32.0 integration
- [x] 1080p capture target, explicit H.264 preference, 2.7 Mbps publish ceiling and H360/H720 simulcast layers
- [x] Adaptive stream and dynacast
- [x] Short-lived room-scoped LiveKit token issuer scaffold
- [x] Mic, camera, camera flip and leave-call controls
- [x] Android debug APK compiled successfully in GitHub Actions (2026-12-24)
- [x] CI workflow configured to retain the debug APK as a downloadable artifact (14 days)

## Milestone 2 — Standalone accounts and authorization

- [x] PostgreSQL-backed standalone user accounts
- [x] Unique, case-insensitive usernames (4–20 characters)
- [x] Email + password registration
- [x] Username + password login
- [x] Salted scrypt password hashing
- [x] Signed, seven-day Pars Call access tokens
- [x] Android encrypted token storage using Android Keystore
- [x] Remove the PARS CHAT session dependency from the Android client and API
- [ ] Email ownership verification
- [ ] Password reset flow with a configured email provider
- [ ] Automated API tests for registration, duplicate usernames, login, rate limits and token expiry
- [ ] Enforce server-side call invitation / room membership authorization before issuing a room token

## Milestone 3 — Calling lifecycle

- [ ] Direct call invitations by unique username
- [ ] Ringing, accept, decline, cancel, busy and timeout states
- [ ] Push notification integration for background incoming calls
- [ ] Call history and missed-call status
- [ ] Contact lookup and privacy controls
- [ ] Abuse reporting and user blocking

## Milestone 4 — Quality and resilience

- [ ] Deploy LiveKit with public TLS and TURN/TLS
- [ ] Install, run and verify on at least two physical Android devices
- [ ] Network-quality telemetry and reconnect UX
- [ ] Dynamic resolution / frame-rate selection by device capability
- [ ] Bluetooth, wired headset, speaker and earpiece validation
- [ ] Background/foreground call lifecycle and Android foreground service
- [ ] TURN-only and restrictive-network tests
- [ ] Battery and thermal profiling

## Milestone 5 — Advanced communication

- [ ] Screen sharing
- [ ] In-call chat and data messages
- [ ] Group call layout and active-speaker view
- [ ] Application-level E2EE with key lifecycle and device management
- [ ] Optional call recording only with explicit participant consent

## Release gates

Do not publish a production build until real account authentication, per-call authorization, email ownership/recovery, token abuse controls, TLS, TURN, privacy policy, abuse reporting/blocking, permission handling, and multi-device QA are complete.

The standalone authentication foundation is implemented, but it has not yet been deployed against a live PostgreSQL database. The room-token API still needs server-side invitation/membership authorization; until that is implemented, it must not be exposed as a production calling service.

The repository's default `main` branch remains a placeholder. Pars Call is developed on `feature/pars-call-foundation` as a standalone app; there is no requirement to merge it into the PARS CHAT Android application.
