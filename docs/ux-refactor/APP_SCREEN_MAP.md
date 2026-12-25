# TrueSeekr GeckoBrowser — App Screen Map (`APP_SCREEN_MAP.md`)

> สถานะ: **Design Deliverable (Phase 1 — ยังไม่เริ่มแก้โค้ด Phase 2)**
> อ้างอิง Source Code จริง: `EterOverseer/Trueseekr-GeckoBrowser` branch `main` commit `d2ffc7b` (ตรวจสอบผ่าน GitHub API และไฟล์จริงใน workspace)

## 1. Navigation & Layering Hierarchy (ลำดับชั้นการซ้อนจริงใน `MainActivity.kt`)

`MainActivity.kt` (1,449 บรรทัด) จัดการหน้าจอและ Overlay ด้วย state ใน `BrowserViewModel` โดยไม่ใช้ NavHost แบบ route string ลำดับชั้นจากล่างขึ้นบนปัจจุบัน:

| ลำดับ (ล่าง → บน) | Destination / Overlay | Trigger / State Flag | ไฟล์โค้ดหลัก (บรรทัด) |
|---|---|---|---|
| 1 | Primary Browser Viewport + Top/Bottom Bars | `activeTab`, `barDesignConfig` | `MainActivity.kt`, `WebContentViewport.kt` (262), `BrowserBars.kt` (1,016), `TabStripBar.kt` (706), `StartPage.kt` (533) |
| 2 | `BrowserSheet.*` (`when (state.activeSheet)`) | `state.activeSheet` | `MainActivity.kt` (~835–855) |
| 2a | `TABS` | `BrowserSheet.TABS` | `BrowserSheets.kt` (1,681) |
| 2b | `BOOKMARKS` (+ Folder Tree `Local` / `Private`) | `BrowserSheet.BOOKMARKS` | `BrowserSheets.kt` (1,681), `BookmarkFolderTree.kt` (930) |
| 2c | `HISTORY` | `BrowserSheet.HISTORY` | `BrowserSheets.kt` (1,681) |
| 2d | `DOWNLOADS` | `BrowserSheet.DOWNLOADS` | `BrowserSheets.kt` (1,681) |
| 2e | `SHIELD` (AdBlock / Privacy) | `BrowserSheet.SHIELD` | `BrowserSheets.kt` (1,681) |
| 2f | `SETTINGS` | `BrowserSheet.SETTINGS` | `SettingsScreenRedesign.kt` (2,519) |
| 2g | `CUSTOM_LAYOUT` / `CUSTOM_DESIGN` | `BrowserSheet.CUSTOM_LAYOUT` / `CUSTOM_DESIGN` | `LayoutCustomizationScreens.kt` (1,129), `SmartNavigationEditor.kt` (705) |
| 2h | `PROCESS_CENTER` ⚠️ **ปัญหา z-order** | `BrowserSheet.PROCESS_CENTER` | `ProcessCenterScreen.kt` (798), `ProcessCenterLogsAndHistory.kt` (743) |
| 2i | `EXTENSIONS` (`showGlobalDialogs = false`) | `BrowserSheet.EXTENSIONS` | `ExtensionManagerSheet.kt` (1,088), `ExtensionDialogs.kt` (440) |
| 3 | `BrowserMenuSheet` (Overflow Menu) | `state.activeSheet == MENU` | `BrowserSheets.kt` (1,681) |
| 4 | `MangaLibraryScreen` | `libraryState.isLibraryOpen` | `MangaLibraryScreen.kt` (2,134), `MangaLibraryCoordinator.kt` (540) |
| 5 | Extension Global Dialogs (`ExtensionPermissionPromptDialog`, `ExtensionPopupDialog`) | `pendingExtensionPrompt`, `activeExtensionPopup` | `ExtensionDialogs.kt` (440), `MainActivity.kt` (~993–1006) |
| 6 | `BrowserOverlayDialogs` | รวม dialog ด้านล่าง | `MainActivity.kt` (~1013+) |
| 6a | `DuplicateScannerDialog` (ทับ `PROCESS_CENTER`!) | `duplicateScannerState.isOpen` | `DuplicateScannerScreen.kt` (771), `CbzDuplicateScanner.kt` (1,942) |
| 6b | `CompareAndDeleteScreen` (ฝังในแท็บของ Duplicate Manager) | `compareAndDeleteState` | `CompareAndDeleteScreen.kt` (740), `CompareAndDeleteCoordinator.kt` (1,278) |
| 6c | `BrowserMediaPlayerSheet` | `mediaState.isExpandedSheetOpen` | `BrowserMediaPlayerSheet.kt` (456), `BrowserMediaController.kt` (959) |
| 6d | Manga Tool Sheets & Reader | coordinators แยกแต่ละตัว | ดูหมวด 3 |

### ⚠️ ข้อกำหนดแก้ Z-Order ใน Phase 2
**ปัญหาที่ยืนยันจากโค้ดจริง:** `ProcessCenterScreen` ถูกวาดใน `when (state.activeSheet)` (ชั้น 2h) แต่ `MangaLibraryScreen` (ชั้น 4) และ `DuplicateScannerDialog` (ชั้น 6a) ถูกวาด **หลังจาก** `when` ทำให้เวลากดเปิด Process Center จากแถบ Mini Widget ใน Library หรือ Duplicate Manager หน้า Process Center จึงถูกบังอยู่ด้านหลัง

**แนวทางแก้ใน Phase 2:** ย้าย `ProcessCenterScreen` ออกจาก `when (state.activeSheet)` ไปเป็น **Top-Level Overlay Layer** เหนือ `MangaLibraryScreen` และ `BrowserOverlayDialogs` (แต่อยู่ใต้ Permission/Popup Dialog ที่ต้องตอบทันที และไม่ทับ `SnackbarHost` สำคัญ) โดยยังคงเปิดด้วย `BrowserSheet.PROCESS_CENTER` หรือ overlay state เดียวกัน และปิดแล้วไม่ยกเลิกงานเบื้องหลัง

---

## 2. Primary Browser Screens & Bars

| หน้าจอ / แถบ | ไฟล์จริง | หน้าที่หลัก (ห้ามเสีย) | ขอบเขต UX Refactor Phase 2 |
|---|---|---|---|
| Start / Home Page | `StartPage.kt` (533) | ช่องค้นหา/URL, Shortcut เว็บ, สถานะ Shields | พื้นเรียบไม่มี gradient ตกแต่ง, ไอคอนแอป, การ์ด 16–22dp, ใช้ semantic tokens |
| Tab Strip Bar | `TabStripBar.kt` (706) | แสดงแท็บ/กลุ่มแท็บ, สลับ/ปิด/สร้างแท็บ | ปรับโทนพื้นผิว & contrast, คง `bar_height_tab_strip_dp` (default 48dp) |
| Address Bar | `BrowserBars.kt` (1,016) | Shield → URL → Bookmark → Refresh/Stop (ไม่มีปุ่ม Back/Forward บนแถบ) | ปรับรูปทรง chip/container, คง `bar_height_address_bar_dp` (default 54dp) |
| Bottom Dock / Navbar (6 ปุ่ม) | `BrowserBars.kt` (1,016), `SmartNavigationButton.kt` (420), `MiniProcessWidget.kt` (665) | `back`, `forward`, `home`, `tabs`, `process_center`, `menu` (ใช้ Launcher Icon จริง `@mipmap/ic_launcher_round`), long press default `none`, 4 widget modes, 3 widget sizes | มุม Dock 24dp, Seek line ขอบบน, ความสูง default `52 → 60dp` (**Preserve ค่าเดิมทั้งหมดที่บันทึกไว้; ใช้ 60dp เฉพาะผู้ใช้ใหม่หรือ Reset to Default**), ป้ายใต้ไอคอน 11sp+, สถานะ Success สั้น ๆ บน ProcessBar, เคารพ Reduced Motion |
| Web Content Viewport | `WebContentViewport.kt` (262), `GeckoBrowserEngine.kt` (843) | GeckoView rendering, pull-to-refresh, fullscreen | **ไม่แตะ engine/session logic** |
| Web Long-Press Sheet | `WebLongPressSheet.kt` (407) | เปิดในแท็บใหม่, คัดลอกลิงก์, บันทึกรูป/สแกนมังงะ | ใช้ sheet radius 28dp และ surface tokens |
| Tab Switcher & Tab Groups | `BrowserSheets.kt` (1,681), `TabGroupManager.kt` (442) | สลับแท็บ, จัดกลุ่ม, ยืนยันก่อนออกจากกลุ่ม | ปรับการ์ด/spacing/tokens, **ไม่เพิ่มหน้ารายการแท็บที่เพิ่งปิด (DEFER)** |
| Bookmarks (+ Folder Tree) | `BrowserSheets.kt` (1,681), `BookmarkFolderTree.kt` (930) | Root folders `Local` & `Private`, ย้าย/สร้าง/ลบโฟลเดอร์ | ปรับการ์ด/hierarchy/tokens, คง Room v8 & Backup v8 |
| History & Downloads | `BrowserSheets.kt` (1,681), `DownloadController.kt` (158) | ค้นหา/ลบประวัติ, รายการดาวน์โหลด | ปรับ list rows & monospace timestamps |
| Shield / AdBlock Sheet | `BrowserSheets.kt` (1,681), `AdFilterController.kt` (462) | เปิด/ปิด global/per-site, blocking log | ปรับ typography/tokens & monospace counters |
| Media Player Sheet | `BrowserMediaPlayerSheet.kt` (456), `BrowserMediaService.kt` (355) | Playback controls, background audio, queue | ปรับ surface tokens, **ไม่แตะ MediaSession/ForegroundService** |
| Initial Setup | `InitialSetupScreen.kt` (482) | ตั้งค่าโฟลเดอร์เริ่มต้น SAF | ปรับโทนพื้นเรียบ & tokens |

---

## 3. Manga & File Management Screens

| หน้าจอ | ไฟล์ UI | Coordinator / Engine | ขอบเขต UX Refactor Phase 2 |
|---|---|---|---|
| Manga Library | `MangaLibraryScreen.kt` (2,134) | `MangaLibraryCoordinator.kt` (540), `CbzLibraryScanner.kt` (965) | ปรับการ์ด/grid/list, คง Excluder hidden rule & folder selector, แถบ Mini Widget เปิด Process Center ได้เหนือหน้านี้ |
| Manga Reader | `MangaReaderScreen.kt` (759) | — | ปรับ chrome/overlay controls tokens โดยไม่รบกวนการอ่านภาพ |
| Manga Capture Sheet | `MangaCaptureSheet.kt` (846), `MangaFormAndProgress.kt` (704) | `MangaCaptureCoordinator.kt` (1,355), `MangaWebScanner.kt` (432) | ปรับฟอร์ม/progress typography ด้วย JetBrains Mono |
| Quick Converter | `QuickConverterSheet.kt` (1,683) | `QuickConverterCoordinator.kt` (2,088) | แยก UI ย่อยตาม `COMPONENT_ARCHITECTURE.md`, ปรับ progress & tokens |
| CBZ Reformat | `CbzReformatSheet.kt` (813) | `CbzReformatCoordinator.kt` (935) | ปรับ progress & tokens |
| ReFix | `ReFixSheet.kt` (957) | `ReFixCoordinator.kt` (1,965) | ปรับ progress & tokens |
| Series Edit / Move / CAS | `SeriesEditSheet.kt` (859), `SeriesMoveCasDialogs.kt` (593) | `SeriesEditCoordinator.kt` (646), `SeriesMoveCasCoordinator.kt` (1,184) | ปรับ form/dialog tokens |
| Quick Move Failed | `QuickMoveFailedDialog.kt` (277) | `QuickMoveFailedCoordinator.kt` (1,188) | ปรับ dialog tokens |
| Excluder Manga Viewer | `ExcluderMangaViewerScreen.kt` (866) | `ExcluderViewerCoordinator.kt` (785) | ปรับ header/grid/tokens |
| Enhancement Center | `EnhancementCenterScreen.kt` (1,143), `MangaEnhancementPreview.kt` (438) | `MangaEnhancementManager.kt` (760) | ปรับ card/preview/tokens |
| **Duplicate Manager** ⭐ | `DuplicateScannerScreen.kt` (771), `CompareAndDeleteScreen.kt` (740) | `CbzDuplicateScanner.kt` (1,942), `CompareAndDeleteCoordinator.kt` (1,278) | **UX 4 ขั้น (Scan → Review → Delete → Report)**: ใช้ API `GlobalProcessCenter` เดิม (`updateProgress`/`completeJob`/`skippedItems`), Update progress หลังทุกไฟล์, แยก `Deleted` / `Skipped` (SAF/SHA-256/Size) / `Failed` (delete fail), ค้าง Report จนปิดเอง (คง guard & keep ≥1 เดิมทั้งหมด) |

---

## 4. Process Center, Settings & Extensions Screens

| หน้าจอ | ไฟล์ UI | Backing Class | ขอบเขต UX Refactor Phase 2 |
|---|---|---|---|
| **Process Center** ⭐ | `ProcessCenterScreen.kt` (798), `ProcessCenterLogsAndHistory.kt` (743) | `GlobalProcessCenter.kt` (1,409), `GlobalJobScheduler.kt` (428) | 3 แท็บที่แสดง (`Active`, `Queue`, `History` — ซ่อน `LOGS` โดยตั้งใจและย้าย Log ไปอยู่ใน Expandable Job Card), Pause/Resume/Cancel (มี Confirmation), ตัวเลขใหญ่ JetBrains Mono, indeterminate เมื่อไม่รู้ total, ย้าย z-order อยู่ชั้นบนสุด |
| Settings | `SettingsScreenRedesign.kt` (2,519) | `BrowserPreferences.kt` (495), `BackupSettingsRegistry.kt` (784) | แยกหมวดย่อย, เพิ่ม **Theme Preset Grid (13 ชุด + Light / Dark / AMOLED Pure Black)** พร้อมตัวอย่างสด + circular reveal, เพิ่มสวิตช์ **Reduced Motion**, **ไม่เพิ่มหน้า About (DEFER)** |
| Layout & Smart Nav Editor | `LayoutCustomizationScreens.kt` (1,129), `SmartNavigationEditor.kt` (705) | `BrowserBarLayoutConfig.kt` (284), `SmartNavigationModels.kt` (341) | ใช้ `60dp` เฉพาะผู้ใช้ใหม่หรือ Reset to Default, **Preserve ค่าเดิมทุกแถบที่ถูกบันทึกโดย `setBarDesignConfig()`**, คง Profiles (`default`, `reading`, `custom`) |
| Extensions Manager | `ExtensionManagerSheet.kt` (1,088), `ExtensionDialogs.kt` (440) | `GeckoExtensionManager.kt` (1,308) | 3 แท็บ (`Installed`, `Browse AMO`, `Import XPI`) + Detail / Options UI — ปรับ theme tokens เท่านั้น (**ปัญหา Extension Popup แยกเป็น Bug Fix ต่างหาก**) |

---

## 5. สิ่งที่พักไว้ (DEFER) และนอกขอบเขต (Out of Scope)

- **Recently Closed Tabs Page — DEFER** (โค้ด `RecentlyClosedTabsStore.kt` 230 บรรทัดยังคงไว้ตามเดิม ไม่เพิ่มหน้าใหม่รอบนี้)
- **About Page — DEFER**
- **Additional Tap / Completion Haptics — DEFER** (คง `HapticFeedbackType.LongPress` เดิมใน `SmartNavigationButton.kt`)
- **Extension Popup Bug Fix — SEPARATE TASK** (ไม่รวมใน UX Refactor Phase 2)
