# Pars Call roadmap

## Milestone 1 — Core media foundation

- [x] Android Compose project structure
- [x] LiveKit Android client dependency
- [x] 1080p capture target, explicit H.264 preference, 2.7 Mbps publish ceiling and H360/H720 simulcast layers
- [x] Adaptive stream and dynacast
- [x] Room-scoped token issuer API skeleton
- [x] Mic, camera, camera flip and leave-call controls
- [ ] Connect to the actual PARS CHAT account/session provider
- [ ] Deploy LiveKit with TLS and TURN/TLS
- [ ] Compile, run and verify on at least two physical Android devices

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

Do not publish a production build until account authentication, token authorization, rate limits, TLS, TURN, privacy policy, abuse reporting/blocking, permission handling, and multi-device QA are complete.
