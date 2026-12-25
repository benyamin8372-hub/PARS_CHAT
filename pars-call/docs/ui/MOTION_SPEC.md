# Motion specification

## Shared timings

| Token | Duration | Intended use |
| --- | ---: | --- |
| Fast | 150 ms | Small press and focus feedback |
| Base | 250 ms | Standard component transitions |
| Slow | 400 ms | Larger state and layout changes |
| Ring pulse | 1800 ms | Repeating caller/avatar halo |
| Waveform | 400 ms | Reversing decorative audio bars |

The expressive easing uses the specified cubic Bézier control points
`(0.34, 1.56, 0.64, 1)`. The overshoot should be reserved for short,
non-critical transitions such as keypad feedback and button emphasis.

## Screen choreography

- Active call: three staggered expanding rings behind the avatar; a 40-bar
  gold waveform; amber reconnect banner with a restrained pulsing indicator.
- Dialer: the entered identifier briefly scales up and settles on each input.
- Incoming call: avatar scales between 1.00 and 1.05 over a 2-second reversing
  cycle. Answer and decline sliders return to their resting position after a
  successful or cancelled gesture.
- Splash: gradient drift and ring pulse run while the timed navigation callback
  is pending.
- Ringtones: waveform animations are decorative previews. Playback state must
  be driven by the ringtone/audio layer when integrated.

## Performance and accessibility

Animations use Compose animation APIs and avoid ObjectAnimator. Keep repeated
animations limited to small composables, prefer transform/alpha updates over
relayout, and avoid animating large blurred surfaces every frame.

The screens should respect Android animator-duration scale and reduced-motion
preferences when connected to the app shell. In reduced-motion mode, replace
repeating avatar/ring motion with a static halo and retain state changes without
decorative travel.

Swipe confirmation uses a 70% travel threshold by default. It also exposes a
semantic click action for accessibility services, so the same answer/decline
action is available without a drag gesture.
