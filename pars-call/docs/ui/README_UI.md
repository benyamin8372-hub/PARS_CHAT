# Pars Call Premium UI

This folder documents the native Jetpack Compose presentation layer added under
`android/app/src/main/java/com/bentech/parscall/ui`.

## Design system

- `theme/ParsCallColors.kt`: the single source of truth for the dark palette.
- `theme/ParsCallTypography.kt`: display, heading, body, label and tabular timer scales.
- `theme/ParsCallSpacing.kt`: spacing and corner-radius tokens.
- `theme/ParsCallMotion.kt`: shared timings and the expressive spring easing.
- `theme/ParsCallTheme.kt`: Material 3 color, type and shape integration.

UI code should reference `ParsCallColors`, `ParsCallTypography`,
`ParsCallSpacing` and `ParsCallMotion`; additional color literals do not belong
in screen or component implementations.

## Components

The reusable component package contains frosted glass cards, gradient glow
buttons, pulsing rings, a decorative waveform, a swipe-confirm control, call
timer, network-quality chip, numeric keypad and avatar treatment.

The waveform is a visual activity indicator. It is not a voiceprint and does
not identify a speaker.

## Screens

| Screen | Responsibility |
| --- | --- |
| `ActiveCallScreen` | Connected-call presentation, six call controls, network status, reconnect banner and failure retry dialog |
| `DialerScreen` | Numeric input surface, settings and contacts entry callbacks, and call action |
| `IncomingCallScreen` | Incoming caller identity, ringtone preview, reminder/contact actions and swipe answer/decline |
| `SplashScreen` | Brand entry animation and timed navigation callback |
| `RingtonesScreen` | Ringtone category selection, preview controls and current selection panel |
| `SettingsScreen` | Account, call, privacy, appearance and about sections |

All screen APIs are callback-driven. They do not create network requests,
start a LiveKit room, persist preferences or navigate by themselves. See
`INTEGRATION.md` before connecting them to application state.

## Typography assets

The current repository does not contain Vazirmatn or Inter font binaries.
The type system therefore uses Android sans-serif and monospace fallbacks so
that the project remains buildable without introducing unverified binary
assets. To ship the requested families, add licensed Vazirmatn Persian and
Inter Latin font files to `res/font`, define the corresponding Compose
`FontFamily` resources, and assign them to `persianFamily` and
`latinFamily` in `ParsCallTypography.kt`. Keep the monospace family for
numeric call duration.

## Product boundaries

Pars Call is a calling product, not a messenger. The incoming-call secondary
action is caller information rather than a message composer. No chat, inbox,
message history or text-delivery functionality is introduced.

The record control is only a UI callback. A recording implementation must
remain unavailable until every participant has explicitly consented and the
app has completed the applicable privacy and legal review.
