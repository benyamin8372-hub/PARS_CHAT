# Pars Call roadmap

Pars Call is a standalone product. Its account system and API are independent of PARS CHAT.

## Milestone 1 — Core media foundation

- [x] Android Compose project structure
- [x] LiveKit Android SDK 2.32.0 integration
- [x] 1080p capture target, explicit H.264 preference, 2.7 Mbps publish ceiling and H360/H720 simulcast layers
- [x] Adaptive stream and dynacast
- [x] Mic, camera, camera flip and leave-call controls
- [x] Android debug APK compiled successfully in GitHub Actions (2026-12-24)

## Milestone 2 — Standalone accounts

- [x] PostgreSQL-backed standalone user accounts
- [x] Unique, case-insensitive usernames (4–20 characters)
- [x] Email + password registration
- [x] Username + password login
- [x] Salted scrypt password hashing
- [x] Signed, seven-day Pars Call access tokens
- [x] Android encrypted token storage using Android Keystore
- [x] Remove all PARS CHAT session dependencies
- [x] Email ownership verification code (single-use, 30-minute expiry)
- [x] Password-reset email code (single-use, 30-minute expiry)
- [x] Cloudflare Email Sending API integration (deployment configuration still required)
- [x] Validation tests for username, email and password rules

## Milestone 3 — Direct calling

- [x] Invite a user by unique username
- [x] Incoming and outgoing invitation APIs
- [x] Accept, decline, cancel, timeout and end-call states
- [x] Server verifies accepted call membership before minting LiveKit tokens
- [x] Foreground incoming invitation polling in Android
- [x] Recent call history UI
- [x] User block/unblock and abuse-report submission
- [ ] Moderator dashboard and report-review process
- [ ] Firebase Cloud Messaging for background/terminated incoming calls
- [x] Concurrent invitation and duplicate-accept integration tests
- [ ] Load tests under many simultaneous callers
- [ ] Call history UI and missed-call status
- [x] Basic privacy controls, user blocking and abuse-report submission

## Milestone 4 — Production deployment and quality

- [ ] Provision production PostgreSQL and deploy the API over HTTPS
- [ ] Onboard a Cloudflare Email Sending domain; configure SPF/DKIM and verify real inbox delivery
- [ ] Deploy LiveKit with public TLS and TURN/TLS
- [ ] Store production secrets in the hosting provider's secret manager
- [x] PostgreSQL-backed API integration tests in GitHub Actions
- [ ] Concurrency/load tests for simultaneous invitations and call acceptance
- [ ] Install and verify on at least two physical Android devices
- [ ] Network-quality telemetry and reconnect UX
- [ ] Bluetooth, wired headset, speaker and earpiece validation
- [x] Android foreground service and persistent active-call notification (device validation pending)
- [ ] TURN-only and restrictive-network tests
- [ ] Battery and thermal profiling
- [ ] Signed release build and release QA

## Milestone 5 — Advanced communication

- [ ] Screen sharing
- [ ] In-call chat and data messages
- [ ] Group call layout and active-speaker view
- [ ] Application-level E2EE with key lifecycle and device management
- [ ] Optional call recording only with explicit participant consent

## Release gates

Do not publish a production build until real email delivery and recovery, per-call authorization, token abuse controls, TLS, TURN, privacy policy, abuse reporting/blocking, permission handling, and multi-device QA are complete.

The API source is implemented but has not been deployed against a live database or LiveKit host. Account authentication, call invitation logic and room authorization are code-complete at the API layer; real infrastructure and physical-device validation remain pending.

The repository's default `main` branch remains a placeholder. Pars Call is developed on `feature/pars-call-foundation` as a standalone app; there is no requirement to merge it into the PARS CHAT Android application.
