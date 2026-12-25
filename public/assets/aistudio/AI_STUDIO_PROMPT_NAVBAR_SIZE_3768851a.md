# Task: make the bottom navbar match the approved mockup exactly

Edit the existing project (checked against commit 34ac131). Only the navbar's size and styling change. Reply to me in Thai.

Reference: section B of `navbar-media.html` (attached). Treat 1 CSS px there as 1dp. The mockup's colors are replaced by the app theme.

## Why it looks different now
- `BarHeightRegistry` default for BUTTON_BAR is 72, but saved values are preserved, so existing installs still use the old height (my phone renders about 55dp with no labels).
- `BrowserBottomBar` also differs in padding, pill size, radius, border and elevation.

## 1. Saved height
Migrate once: if the saved button bar height is exactly the old default (52), set it to 72. Keep any other value the user chose. Record that the migration ran so it never repeats. Also apply it when restoring an old backup.

## 2. Exact values in `BrowserBottomBar` (at 72dp height)
| Part | Value |
|---|---|
| Bar height | 72dp (still follows the user's setting) |
| Side margin | 8dp |
| Gap below the bar | 12dp above the system navigation inset |
| Bar corner radius | 28dp |
| Bar color | `surfaceContainerHigh`, flat: no border, `tonalElevation = 0`, `shadowElevation = 0` |
| Inner horizontal padding | 8dp |
| Pill height | 56dp (bar height − 16) |
| Pill corner radius | 28dp (fully round) |
| Pill width | min(104dp, max(92dp, inner width − 48dp × 5)) for 6 buttons; on narrow screens never let other items go below 38dp |
| Pill content | 22dp icon, 7dp gap, 13.5sp semibold label |
| Other items | share the remaining width equally, 56dp high |
| Icons | 22dp, same line weight for all; app icon 26dp |
| Media circle | 58dp, 5dp background ring, center 3dp above the bar's top edge |
| Capsule | 64dp high, 11dp above the bar, same 8dp side margin |

- Labels show when the bar height is 56dp or more. Below that, keep icon-only.
- Font scaling must not clip the label; ellipsize it instead.

## 3. Check
- Keep Custom Layout, long press, the pill animation and the media states working.
- Render the bar at 360dp wide and 72dp high and compare it with section B. List any value you could not match and why.
- Build and run tests; add a test for the height migration (52 → 72 once, other values untouched).
