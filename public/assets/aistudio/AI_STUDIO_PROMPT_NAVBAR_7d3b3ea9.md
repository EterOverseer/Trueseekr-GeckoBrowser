# Task: New bottom navbar + media player + process ring (TrueSeekr GeckoBrowser)

You are editing the existing TrueSeekr GeckoBrowser project in this workspace (Kotlin, Jetpack Compose, Material 3, GeckoView). Change only what this task needs. Reply to me in Thai.

Attached visual references (interactive HTML mockups, simulated data):
- `navbar-media.html`: section B = navbar, pill, circle, capsule. Section A = the expanded player layout.
- `process-ring.html`: design 1 (comet ring) only.

Where the mockups and this text differ, this text wins.

## 0. Before writing code
1. Read the current code: `browser/BrowserActionRegistry.kt`, `browser/BrowserBarLayoutConfig.kt`, `browser/SmartNavigationModels.kt`, `ui/components/BrowserBars.kt`, `ui/components/SmartNavigationButton.kt`, `ui/components/SmartNavigationEditor.kt`, `ui/components/LayoutCustomizationScreens.kt`, `ui/components/BrowserMediaPlayerSheet.kt`, `media/BrowserMediaController.kt`, `MainActivity.kt`, and the related tests.
2. Tell me in a short plan which files you will change, then implement. If the code does not match this description, say so instead of guessing.

## 1. Default buttons
New default bottom bar (max 6 stays):
`BACK, FORWARD, HOME, TABS, MEDIA_PLAYER, MENU` (MENU = the app-icon button, labelled "Setting").

- `PROCESS_CENTER` leaves the default bar. It stays in the menu and stays selectable in Custom Layout.
- MENU tap: the existing menu (unchanged).
- MENU long press default: `PROCESS_CENTER` (was NONE). All other long-press defaults stay NONE.
- Migration: move a saved layout to the new defaults only if its buttons, order, short press, long press and display modes are all still the old defaults. Keep every customised layout exactly as saved. Backup and restore must keep working with old backups.

## 2. Custom Layout must keep working (hard requirement)
- Every button can still be added, removed, reordered and given any short-press and long-press action. The new look is a skin over the existing Smart Navigation config, not a hard-coded list of 6 items.
- Reuse the existing press handling in `SmartNavigationButton` (short vs long press, touch slop, hold indicator, haptics setting, TalkBack onClick/onLongClick, keyboard).
- All features below follow the button's action id, not its position.
- Navigation profiles and the live preview in the editor must show the new look.

## 3. Navbar look
- Floating rounded rectangle: 8dp side margin, radius 28dp, default height 72dp. Respect the user's configured height; scale the pill with it and hide labels when the height is under 56dp. Block order and position rules in `BrowserBarDesignConfig` stay the same.
- Colors come from the app theme (`MaterialTheme.colorScheme`): bar = surface container, pill and player = primary, content on them = onPrimary. Do not hard-code blue. Support AMOLED black backgrounds.
- Selected item: a primary-colored pill (92 to 104dp wide, 56dp high) with icon + label. Other items are icon only and share the remaining width. Keep touch targets 48dp high and as close to 48dp wide as the screen allows; 6 buttons must fit at 320dp width.
- The pill starts on Home and moves to the last tapped destination button (Home, Tabs, Menu, or other screens/sheets). Momentary actions (Back, Forward, Reload, toggles) never take the pill: they show a short circular flash and the icon nudges in its direction.
- Pill motion: the leading edge is stiffer than the trailing edge, so it stretches. Spring leading (stiffness 520, damping ratio 0.79), trailing (230, 0.89). Item widths (420, 0.83).

## 4. Media player states
`NONE → CIRCLE → CAPSULE → DECK`, plus `HIDDEN`.
Drive them from the real `BrowserMediaUiState` from `BrowserMediaController`. No mock progress, title or duration.

### NONE (no active media)
Media button looks and behaves as it does today (probe the active tab, open the existing sheet).

### Media starts → CIRCLE
A primary-colored blob bulges out of the bar at the Media button and settles as a 58dp circle, center 3dp above the bar's top edge, with a 5dp ring of background color around it. About 620ms later it opens into CAPSULE (only the first time for a new media session, not on every resume).
- Inside the circle: a moving equalizer (decorative, it does not analyse audio; it stops when paused) and a progress ring from real position/duration.
- Spring for the rise: stiffness 230, damping ratio 0.49.
- The goo effect (blur + alpha threshold) needs API 31+. minSdk is 26, so on older versions use a plain scale + translate spring.

### CIRCLE gestures
- Tap: open CAPSULE.
- Long press: run the Media button's long-press action from Custom Layout.
- **Drag down on the equalizer: hide.** The circle follows the finger downward. Release past 40dp (or a downward fling) sinks it into the bar → HIDDEN. Otherwise it springs back. Once the finger passes touch slop, cancel the pending tap and long press.
- Add a TalkBack custom action "ซ่อนตัวเล่นสื่อ" that does the same.

### HIDDEN
Music keeps playing. The Media button reappears in the bar with a small primary-colored indicator. Tapping it brings the circle back. A new media session also brings it back.

### CAPSULE
Full bar width, 64dp high, about 11dp above the bar: equalizer, title, time, previous, play/pause, next, collapse (→ CIRCLE), thin progress line. While paused, collapse becomes a close (✕) button that stops the media.
- Tap the artwork/title area: open DECK.

### DECK (layout of mockup A, colors of the navbar)
The navbar itself stretches upward by about 162dp as one rounded container; the button row stays at the bottom and keeps working.
- Row 1: 56dp spinning disc with progress ring, title, source host, close (stops media), collapse (→ CAPSULE).
- Row 2: seek bar drawn as waveform-style bars (decorative shape, real position). Disabled when `supportsSeek` is false.
- Row 3: elapsed time, previous, play/pause, next, total time. Disable previous/next when not available (use the same rules as the existing sheet).
- Add a button that opens the existing `BrowserMediaPlayerSheet`, so queue, speed and playback settings are not lost.
- Back gesture collapses DECK → CAPSULE → CIRCLE.
- Spring for height: stiffness 230, damping ratio 0.76. The disc decelerates smoothly when paused.

### Layout rules
- The player is an overlay. It must not resize or re-layout the GeckoView, and it must not block touches on the web page outside its own shape.
- Hide it in fullscreen video and when the keyboard is open.
- If the user removed Media from the bar in Custom Layout, do not show the circle; existing media controls behave as before. Keep the existing "show mini controls" setting working.

## 5. Process ring on the Setting (MENU) button: comet ring
44dp ring (radius 18dp, stroke 3dp) around the 24dp app icon. Use real state from `GlobalProcessCenter` / `ProcessButtonIndicator`; never fake percentages.

| State | Look |
|---|---|
| Idle | no ring |
| One running job | arc = real progress, tail in 3 opacity steps (35%, 65%, 100%), white head that pulses gently |
| Progress unknown | short arc rotating 0.8 turns per second |
| Several jobs | ring split into one segment per job (up to 6, then one arc), count badge |
| Warning / needs attention | full amber ring, "!" badge |
| Error | full red ring, "×" badge, one 450ms shake |
| Job just finished successfully | full green ring, icon pops once, 8 sparks for 800ms, then idle. This is a one-time UI effect, not a new stored state |

- When Setting is the selected pill, draw the ring in onPrimary and show the percentage as the label while a job with known progress runs.
- The TalkBack description includes the state, count and percentage.
- If the user keeps a Process Center button on the bar, its existing widget stays as it is.

## 6. Accessibility and performance
- Respect the system "remove animations" setting and the app's process-widget animation setting: no blob, spin, equalizer, sparks or pulsing; state changes become instant or a short fade.
- Run animations only while something is visible and changing. Animate in the draw / graphicsLayer phase to avoid recomposing the whole bar every frame.
- State must never rely on color alone.

## 7. Do not
- Do not create a new process center, scheduler, media controller or browser engine.
- Do not remove features, change Room schema, or change unrelated screens.

## 8. Done when
- The project builds and unit tests pass. Update tests that assume the old default bar or height, and add tests for: new defaults, migration (untouched vs customised), MENU long press, hide/restore of the circle.
- List what you could not verify without a real device.
