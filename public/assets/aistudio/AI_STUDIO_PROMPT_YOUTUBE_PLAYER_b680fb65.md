# Task: drag a YouTube tab into the Media Player (TrueSeekr GeckoBrowser)

Edit the existing project (checked against commit 7636f27). Change only what this task needs. Reply to me in Thai.

Reference: attached `youtube-player.html` (approved animation, simulated data; press "ดูสาธิต"). Where it and this text differ, this text wins.

## 0. First
Read `ui/BrowserViewModel.kt`, `browser/engine/GeckoBrowserEngine.kt`, `ui/components/WebContentViewport.kt`, `ui/components/TabStripBar.kt`, `ui/components/FloatingMediaPlayer.kt`, `media/BrowserMediaController.kt`, `media/BrowserMediaService.kt`. Then give me a short plan, including any part you think GeckoView cannot do, before you implement.

## 1. The media tab
- A YouTube tab (youtube.com, m.youtube.com, music.youtube.com, youtu.be) can be moved into the Media Player. It keeps the same GeckoSession: no reload, playback continues from the same position.
- While it is the media tab it is not shown in the tab strip, tab organizer or tab count, and normal tab actions ("close all", grouping) do not affect it.
- If it was the active tab, activate the neighbouring tab. If it was the only tab, open a start page.
- Only one media tab. Dropping a second one returns the first to the strip, paused.
- Persist the media tab id in preferences. Do not change the Room schema. After an app restart it comes back in the player, paused.
- A GeckoSession can be attached to only one GeckoView at a time: release it from the browser viewport before attaching it to the player view.

## 2. Drag and drop
- Long press a tab in the strip (system long-press timeout) lifts it, with haptic. Moving sideways only reorders.
- Dragging below the strip turns it into a small video card (about 150×84dp, a captured snapshot, not the live view) that follows the finger, tilting up to 9 degrees.
- The Media button rises from the navbar as a 64dp drop target with a rotating dashed ring. Hint text: "ลากมาที่ปุ่มเพลง".
- Within about 95dp: the card shrinks to about 104×58dp, is pulled toward the target, the ring pulses, hint "ปล่อยเพื่อเล่นใน Player".
- Drop: the card spins once while shrinking into the circle (about 420ms), then the navbar stretches up into the deck and the video grows from the circle into the deck's 16:9 area. Easing: cubic-bezier(0.25, 1.25, 0.4, 1).
- A non-YouTube tab over the target: hint "Media Player รับเฉพาะแท็บ YouTube", the target shakes, the tab goes back.
- Releasing anywhere else cancels and restores the tab.
- If the Media button was removed from the bar in Custom Layout, drag-to-player is not offered.
- Accessibility: provide the same action without dragging ("เล่นใน Media Player" as a TalkBack custom action and as an item in the tab organizer).

## 3. Player with a media tab
States stay as now (circle, capsule, deck, hidden). Deck layout: live video 16:9 on top, title, "youtube.com · แท็บของ Media Player", real seek bar, then: browse, return to tab, previous, play/pause, next, collapse.
- The circle shows a thumbnail of the video with the equalizer over it.
- Collapse keeps audio playing. Screen off and background playback must keep working as they do now.
- Close (✕, where the player already has one) returns the tab to the strip, paused. It does not delete the tab.

### Browse button (magnifier icon)
- The player grows to fill the area below the tab strip and shows the normal, full YouTube page of the media session: the user can search, scroll and pick another video.
- A "เสร็จ" button returns to the compact deck. Audio continues.
- Back gesture: page history first, then back to the compact deck.
- Links that open a new window become normal tabs.

### Return button (box with up arrow)
The video flies back to the strip and the tab is restored next to the current tab.

## 4. Video-only view in the compact deck
The compact deck should show only the video, not the whole page. Preferred: a small built-in WebExtension content script that makes the video element fill the viewport in compact mode and removes that styling in browse mode. Do not block or remove YouTube ads or controls as part of this task. If the styling cannot be applied, show the page as it is rather than a blank area.

## 5. Animation notes
- Set the player's GeckoView to the TextureView backend (`GeckoView.BACKEND_TEXTURE_VIEW`) so it can be animated and clipped. Animate snapshots during transitions and swap to the live view when they end.
- Respect "remove animations": no flying or spinning, state changes are instant.

## 6. Done when
The project builds and tests pass. Add tests for: moving a tab into the player and back, the media tab being excluded from strip, count and "close all", replacing the media tab, and restore after restart. List what I must check on a real device.
