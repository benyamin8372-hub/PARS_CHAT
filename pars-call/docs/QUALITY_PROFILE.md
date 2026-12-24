# Pars Call media quality profile

This profile targets high-quality conversational video while preserving lower-resolution streams for constrained subscribers.

## Android publisher profile

The Android client uses LiveKit Android SDK 2.32.0.

| Setting | Value |
| --- | --- |
| Camera capture target | 1920 × 1080 |
| Primary publish target | 1080p, up to 30 fps |
| Primary video bitrate ceiling | 2.7 Mbps |
| Preferred codec | H.264 |
| Simulcast extra layers | H360, then H720 |
| Simulcast | Enabled |
| Dynacast | Enabled |
| Adaptive stream | Enabled |
| Audio DTX / RED | Enabled |

The 1080p source is the primary track. The two additional simulcast layers are ordered from smaller to larger, as required by the Android SDK. Layers above the source resolution are ignored, and only two additional layers are accepted.

H.264 is requested as the preferred codec. Actual hardware encoder availability and performance vary by device; validate a representative range of physical Android devices. Do not claim hardware acceleration solely because H.264 is selected.

The 2.7 Mbps ceiling is a starting profile for conversational camera video, not a universal optimum. WebRTC congestion control may send less. Real quality depends on motion, lighting, packet loss, device thermal state and receiver bandwidth. Tune from measurements rather than forcing every participant to use 5 Mbps.

## Why some proposed tweaks are not enabled

- Capturing at 15 fps and then describing the stream as 30 fps through interpolation does not restore real motion detail. It can add processing and latency; keep capture and encode frame-rate policy aligned until device tests justify a different profile.
- Manually increasing the keyframe interval to 6–10 seconds is not enabled. Keyframes are important for joining, recovery and stream switching; changing the interval without measured evidence can make recovery worse.
- Do not add a host-network IPv4 include range unless the deployment actually uses host networking and the operator has identified the real node/interface CIDRs. A guessed CIDR can prevent ICE connectivity.

## Server deployment requirements

The application repository does not yet contain a production LiveKit deployment. Before deployment:

1. Choose a real deployment environment and public DNS name.
2. Configure TLS for the LiveKit signaling endpoint.
3. Configure TURN/TLS with a valid certificate and reachable public DNS.
4. Open the selected UDP media relay range and the required TURN/TLS port in the provider firewall.
5. Verify ICE connectivity from mobile networks and restrictive NATs.
6. If using Kubernetes host networking, set rtc.ips.includes only to the actual routable IPv4 ranges for that deployment, after checking the chosen LiveKit release notes.
7. Keep API keys and secrets in server-side secret storage; never commit them or bundle them into the Android app.

No IP ranges, TURN domain, certificate paths or firewall rules are hard-coded here because the production host and network have not yet been selected.
