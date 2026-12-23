# TrueSeekr GeckoBrowser — Firefox WebExtensions Compatibility

## Engine & API Version

- **GeckoView**: `org.mozilla.geckoview:geckoview:162.0.20261218144139` (Release / Stable channel)
- **Built-in bridge**: `resource://android/assets/trueseekr_bridge/` (installed strictly via `WebExtensionController.installBuiltIn(...)` for internal `eval`, CSS injection, visibility keep-alive, and `webRequest` image capture).
- **User extensions**: Installed strictly via `WebExtensionController.install(uri)` so Mozilla's signature validation is always enforced. `installBuiltIn()` is **never** used for user-supplied or AMO extensions.

## Supported Features in TrueSeekr Extension Manager

| Capability | Implementation | Notes |
|---|---|---|
| Browse addons.mozilla.org (AMO) | `AmoApiClient` querying `https://addons.mozilla.org/api/v5/addons/search/?app=android` | Shows icon, summary, version, rating, Android compatibility badge, review link, and XPI download URL |
| Import local `.xpi` via SAF | `XpiValidator` + `GeckoExtensionManager.installFromLocalUri(...)` | Checks Zip Slip path traversal, entry count (≤ 2,000), uncompressed size (≤ 100 MB), `manifest.json` structure, and `META-INF/mozilla.sf` + `mozilla.rsa`/`cose.sig` presence |
| Signature enforcement | GeckoView `WebExtensionController.install` | Unsigned XPI files are flagged and **never** silently bypassed |
| Permission prompt & explanation | `WebExtensionController.PromptDelegate` + `ExtensionPermissionExplainer` | Translates host patterns and API permissions into plain language with risk tiers (`LOW`, `MEDIUM`, `HIGH`) |
| Enable / disable | `WebExtensionController.enable` / `disable` | Persisted by GeckoView across sessions |
| Uninstall | `WebExtensionController.uninstall` | Confirmation dialog shown; cleans up stored metadata |
| Updates | `GeckoExtensionManager.checkAllUpdates` / `update` | Uses `WebExtensionController.update` + AMO metadata |
| Extension popup UI | `ExtensionPopupDialog` hosting a dedicated `GeckoView` + `GeckoSession` | Driven by `WebExtension.ActionDelegate` and `TabDelegate` |
| Metadata persistence | `SharedPreferences("trueseekr_gecko_extensions")` | Stores source metadata and user-approved permissions separately from DataStore Backup Registry |

## Manifest V2 / V3 & Desktop Compatibility

- **Firefox for Android extensions**: Primary target. Supported through GeckoView 162's `WebExtensionController` APIs.
- **Manifest V2 & V3**: Supported to the extent implemented by GeckoView 162 (Firefox 162 platform).
- **Firefox Desktop extensions**: Best-effort only. Extensions that rely on desktop-only APIs are flagged as limited/unsupported when GeckoView reports errors or unsupported permissions. Known limitations include:
  - `sidebarAction` / side panels
  - `windows` multi-window desktop management
  - `devtools.*` panels
  - `menus` desktop context menus (mapped best-effort on mobile)
  - `nativeMessaging` to desktop host binaries
  - Desktop toolbar layout/widget APIs

## Security Rules

- User extensions are never granted elevated built-in privileges.
- `XpiValidator` rejects archives with Zip Slip entries (`..` or absolute paths), excessive size/entries, or invalid/missing `manifest.json`.
- Unsigned `.xpi` files are surfaced clearly as `Unsigned` and blocked from bypassing GeckoView's signing enforcement.
- Extension permission approvals require explicit user confirmation via `ExtensionPermissionPromptDialog`.
- Local metadata is scoped to `trueseekr_gecko_extensions` and never modifies the baseline `2seekr` workspace.

## Verification Status

- **Automated unit tests**: `XpiValidator`, `ExtensionPermissionExplainer`, `AmoApiClient` JSON parsing, and extension metadata models — covered by `GeckoViewAndExtensionsUnitTest`.
- **On-device / live network verification**: Live AMO browsing & install, signed/unsigned `.xpi` installation through GeckoView, popup rendering, enable/disable/uninstall, and persistence across app restart are **NOT VERIFIED** without an Android emulator or physical device.
