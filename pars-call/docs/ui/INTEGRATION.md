# UI integration guide

## 1. Apply the theme

Import `com.bentech.parscall.ui.theme.ParsCallTheme` in the Activity and use
it around the Compose content. Remove or rename the old private theme wrapper
in `MainActivity.kt` to avoid name shadowing.

## 2. State ownership

Keep screen state in a ViewModel and expose immutable StateFlow values. Collect
them with lifecycle awareness in the Activity or navigation host:

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

The screen functions accept state and callbacks rather than depending on a
repository or Android Context. A Hilt-backed ViewModel can own the repositories,
permission orchestration and call lifecycle. The current Android module does
not yet declare Hilt plugins, an Application entry point or Hilt modules; add
those as a separate application-architecture change rather than pretending
these presentation files are already injected.

## 3. Active call mapping

Map LiveKit connection events to the sealed `CallUiState` model:

- Idle: no active invitation.
- Connecting: room connection is being established.
- Ringing / Outgoing: invitation is waiting for the remote participant.
- Connected: room state is connected; pass elapsed seconds and measured network
  quality.
- Reconnecting: connection recovery is in progress; pass the current attempt.
- Failed: setup or room connection failed; provide a user-safe reason and wire
  retry to the owning call coordinator.
- Ended: room is closed; preserve the final elapsed duration.

Do not show Connected based only on the API accepting an invitation. The
connected state must come from the actual LiveKit room connection event.

## 4. Incoming and outgoing flow

Drive `IncomingCallScreen` from the incoming invitation stream (polling or
FCM). Wire answer and decline to the existing invitation API. Ask Android for
required microphone/camera permissions before accepting the media session, and
end/decline the invitation if permission is denied.

The existing API addresses users by unique username. `DialerScreen` is a
presentation component that returns the entered string; it is not evidence
that PSTN or telephone-number calling exists. Keep the existing username
validation and invitation API until a separately designed call-identity
contract supports another identifier. Do not silently pass arbitrary dialpad
input to the username endpoint.

## 5. Ringtones and preferences

Connect `RingtonesScreen.onRingtoneSelected` to the ringtone repository and
persist the chosen ringtone in the app's settings store. Replace local preview
button state with the actual audio preview controller. Persist setting values
from `SettingsScreen` in DataStore and expose changes through the ViewModel;
the initial controls in this UI package are presentation state only.

## 6. Recording, privacy and scope

The Active Call record callback must not begin capture by itself. Before
implementing recording, obtain explicit consent from every participant, show a
persistent recording indicator, provide a stop control and complete a privacy
and legal review.

Pars Call remains focused on voice/video calling. The incoming secondary
action opens caller information; do not wire it to a messaging feature. Screen
sharing, group calling, E2EE and other roadmap items require their own permission,
security and media-lifecycle designs rather than being implied by these screens.

## 7. Build and preview

Open `pars-call/android` in Android Studio and inspect each `@Preview` before
connecting navigation. The repository CI workflow builds the Android debug
variant on pull requests. A successful debug build validates compilation, not
a physical two-device call, ringtone playback, microphone routing or production
media quality.
