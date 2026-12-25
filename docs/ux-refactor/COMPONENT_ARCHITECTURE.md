# TrueSeekr GeckoBrowser — Component Architecture (`COMPONENT_ARCHITECTURE.md`)

> สถานะ: **Design Deliverable (Phase 1 — รออนุมัติก่อนเริ่ม Phase 2)**
> อ้างอิง Source Code จริง: `EterOverseer/Trueseekr-GeckoBrowser` commit `d2ffc7b`

## 1. หลักการสถาปัตยกรรม

- **ห้ามเปลี่ยน Business Logic / Persistence / Engine:** Room v8, Backup Schema v8 (เพิ่มเฉพาะ Preference ใหม่ที่ลงทะเบียนใน `BackupSettingsRegistry`), GeckoView `162.0.20261218144139`, WebExtensions, MediaSession/ForegroundService, `GlobalProcessCenter`, `GlobalJobScheduler`, SHA-256/SAF guards ของ Duplicate Scanner ต้องคงเดิมทั้งหมด
- **Single Source of Truth สำหรับ Design Tokens:** ย้ายสี รัศมีมุม spacing และ typography style กลางเข้าสู่ `app/src/main/java/com/example/ui/design/` และ `app/src/main/java/com/example/ui/theme/` ไม่ hardcode สี hex ใน Composable ใหม่
- **แยกไฟล์ใหญ่ตามหน้าที่ (Modularization without Breaking Public API):** รักษาชื่อ Composable entry points เดิมไว้เพื่อลดผลกระทบต่อ `MainActivity.kt` และ Robolectric test suites ที่มีอยู่ 269 tests

---

## 2. โครงสร้างแพ็กเกจใหม่ (`ui/design` และ `ui/theme`)

```text
app/src/main/java/com/example/ui/
├── theme/
│   ├── Color.kt                 # Neutral + semantic base palettes (Light, Dark, AMOLED)
│   ├── ThemePresets.kt          # [NEW] 13 accent presets + ThemeMode (LIGHT, DARK, AMOLED)
│   ├── Theme.kt                 # TrueSeekrBrowserTheme(themeMode, accentPreset, reducedMotion)
│   ├── Type.kt                  # Anuphan + JetBrains Mono + numeric display styles
│   └── ExtendedColors.kt        # [NEW] LocalTrueSeekrColors (success, warning, info, seekLine, cardBorder)
└── design/
    ├── DesignTokens.kt          # [NEW] Radii (Dock 24, Sheet 28, Card 16-22, Chip 12), spacing 8dp grid
    ├── MotionTokens.kt          # [NEW] Durations, springs, LocalReducedMotion CompositionLocal
    ├── Surfaces.kt              # [NEW] TsCard, TsSectionCard, TsSheetHeader, TsDivider
    ├── Badges.kt                # [NEW] TsStatusChip, TsMonoCounter, TsMetricTile
    ├── Buttons.kt               # [NEW] TsPrimaryButton, TsDestructiveButton, TsIconAction (min 48.dp)
    ├── Progress.kt              # [NEW] TsSeekLine, TsProgressBar (determinate/indeterminate), TsRingIndicator
    ├── ThemePreview.kt          # [NEW] Live preview card + CircularRevealThemeHost
    └── EmptyAndError.kt         # [NEW] TsEmptyState, TsErrorState
```

---

## 3. DataStore & Backup Registry Additions (เฉพาะที่ผู้ใช้เลือก YES)

| Setting | DataStore Key (`BrowserPreferences.Keys`) | `BrowserSettingsState` Field | Default | `BackupSettingsRegistry` Key |
|---|---|---|---|---|
| Theme Mode | `theme_mode` (`LIGHT` / `DARK` / `AMOLED`) | `themeMode: ThemeMode` | `DARK` *(AMOLED เป็นตัวเลือก ยังไม่บังคับเป็น default)* | `themeModeId` |
| Theme Accent Preset | `theme_accent_preset` | `themeAccentPreset: ThemeAccentPreset` | `SEA_GLASS` (`#82C1B4`) | `themeAccentPresetId` |
| Reduced Motion (YES) | `reduced_motion_enabled` | `reducedMotionEnabled: Boolean` | `false` | `reducedMotionEnabled` |

### กฎ Migration & Backward Compatibility
1. **`dark_theme_enabled` เดิม:** ยังคงอ่านได้เพื่อ migrate ครั้งแรกถ้า `theme_mode` ยังไม่เคยถูกตั้ง (`true → DARK`, `false → LIGHT`) และยังคง key เดิมใน `BackupSettingsRegistry` เพื่อรองรับ Backup v1–v8 เก่าอย่างปลอดภัย
2. **Navbar Height Migration (`52dp → 60dp`):**
   - ไฟล์จริง: `app/src/main/java/com/example/browser/BrowserBarLayoutConfig.kt` บรรทัด 66–71 (`BarHeightRegistry`, `defaultHeightDp = 52`) และ `app/src/main/java/com/example/data/prefs/BrowserPreferences.kt` บรรทัด 209–217 และ 349–357
   - Key เดิม: `bar_height_button_bar_dp` (backupKey: `barHeightButtonBarDp`) และ `BAR_DESIGN_CONFIG` (`h=button_bar:<N>`)
   - **ข้อเท็จจริงจากโค้ด:** `BrowserPreferences.setBarDesignConfig()` (บรรทัด 349–357) บันทึก `Keys.BAR_HEIGHT_KEYS` **ทุกแถบพร้อมกัน** ทุกครั้งที่มีการบันทึก Bar Design Config ดังนั้นจึง **ไม่สามารถอนุมานได้ว่าค่า `52dp` ที่ถูกบันทึกอยู่เป็นค่าที่ผู้ใช้ตั้งเองหรือเป็นค่า Default เดิม**
   - **แนวทางที่อนุมัติ:**
     - **Preserve** ค่าความสูงที่ถูกบันทึกอยู่ของผู้ใช้เดิมทั้งหมด (ทั้งใน `bar_height_button_bar_dp` และ `BAR_DESIGN_CONFIG`)
     - **`60dp`** ใช้เฉพาะกับ **ผู้ใช้ใหม่** (ยังไม่มีค่าบันทึกใน DataStore / `BAR_DESIGN_CONFIG`) หรือเมื่อผู้ใช้กด **Reset to Default** อย่างชัดเจนเท่านั้น
     - **ห้ามเขียนทับค่าที่มีอยู่โดยไม่มีข้อมูลยืนยันเจตนาของผู้ใช้**
3. **Verification Gate:** `BackupSettingsRegistry.findUncoveredPrefKeys(BrowserPreferences.declaredPreferenceKeyNames())` ต้องคืนค่า `emptySet()` เสมอ
4. **ไม่เพิ่ม Keys สำหรับรายการ DEFER:** ไม่มี key ใหม่สำหรับ Recently Closed Tabs, About, หรือ Additional Haptics

---

## 4. Duplicate Delete Progress — ใช้ API เดิมของ `GlobalProcessCenter`

> **ห้ามสร้าง Scheduler, ProcessCenter หรือ Database Schema ใหม่** — Room DB v8 (`BrowserEntities.kt:200`, `BrowserDatabase.kt:125`), `ProcessJobRecord` (`ProcessCenterModels.kt:196–229`) และ `GlobalProcessCenter` รองรับ `skippedItems` อยู่แล้วครบถ้วน

### 4.1 API เดิมที่มีอยู่แล้ว (Verified from Source)
- **`GlobalProcessCenter.updateProgress(...)`** (`GlobalProcessCenter.kt:847–885`): รับ `completedItems`, `totalItems`, `failedItems`, **`skippedItems: Int? = null`**, `warningItems`, `currentStage`, `currentFile`, `progressPercent`, `checkpointJson` และคำนวณ `progressPercent` จาก **`(nextDone + nextFailed + nextSkipped) / nextTotal`** โดยอัตโนมัติเมื่อไม่ระบุ `progressPercent`
- **`GlobalProcessCenter.completeJob(...)`** (`GlobalProcessCenter.kt:924–974`) และ **`completeCancelledJobSafely(...)`** (`GlobalProcessCenter.kt:894–922`): รับ **`skippedItems: Int? = null`** อยู่แล้ว
- **`ProcessJobRecord`** (`ProcessCenterModels.kt:213, 224–225`): มี `val skippedItems: Int = 0` และ `val processedCount: Int get() = completedItems + failedItems + skippedItems` อยู่แล้ว

### 4.2 ปัญหาที่ยืนยันในโค้ด (`CbzDuplicateScanner.kt` & `DuplicateScannerScreen.kt`)
1. `DuplicateScannerScreen.kt` (771 บรรทัด) แยกเฉพาะ `isScanning`, `errorMessage`, empty, และรายการกลุ่ม ไม่มี UI สำหรับ `state.isDeleting` (ระหว่างลบมีแค่ปุ่มถูกปิด)
2. `CbzDuplicateScanner.kt` บรรทัด 1515–1524 ส่ง progress ไป `processCenter.updateProgress(...)` ก่อน revalidation เท่านั้น ยังไม่ได้ส่ง **`skippedItems`** และยังไม่อัปเดตหลังประมวลผลแต่ละไฟล์ (กรณี Skip / Delete / Failed)
3. `CbzDuplicateScanner.kt` บรรทัด 1510 (`!isSafUriWithinTree`) และ 1540 (`!stillValid` — SHA-256/size mismatch หรือ unreadable) บวกเข้า `failed++` ทั้งที่เป็นกรณีถูกข้ามอย่างปลอดภัย (log บรรทัด 1548 ยังเขียนว่า `"Skipped changed or unreadable duplicate"`)
4. `CbzDuplicateScanner.kt` บรรทัด 1597–1652 (`completeJob`) ยังไม่ได้ส่ง `skippedItems = skipped`
5. `CbzDuplicateScanner.kt` บรรทัด 1668–1671 เรียก `openAndScan(forceRescan = false)` ทันทีเมื่อ `deleted > 0` ทำให้ `deleteSummary` หาย/ถูกแทนที่ด้วยรอบสแกนใหม่ก่อนผู้ใช้จะได้อ่านรายงาน
6. `MainActivity.kt` วาด `BrowserSheet.PROCESS_CENTER` ใต้ `DuplicateScannerDialog`

### 4.3 กฎการจำแนกผล (Classification Rules) — อนุมัติแล้ว

| เงื่อนไขระหว่างประมวลผลไฟล์ | ประเภทผลลัพธ์ | Counter | `GlobalProcessCenter` Field |
|---|---|---|---|
| SAF Tree Validation ไม่ผ่าน (`!isSafUriWithinTree`) | **Skipped** | `skipped++` | `skippedItems` |
| SHA-256 / Size ไม่ตรง หรืออ่านไฟล์ไม่ได้ (`!stillValid`) | **Skipped** | `skipped++` | `skippedItems` |
| `DocumentsContract.deleteDocument()` คืน `false` หรือเกิด exception | **Failed** | `failed++` | `failedItems` |
| `DocumentsContract.deleteDocument()` คืน `true` | **Deleted** | `deleted++` | `completedItems` |
| Entry ไม่อยู่ใน cache (`entry == null`, defensive guard) | **Failed** | `failed++` | `failedItems` |

- **Update Progress หลังประมวลผลแต่ละไฟล์ทุกกรณี** (ทั้ง Deleted, Skipped และ Failed) โดยส่ง `completedItems = deleted`, `skippedItems = skipped`, `failedItems = failed`, `totalItems = entriesToDelete.size`, `currentFile = entry.displayName` และบันทึก `logEvent(...)` ตามผลจริง
- **จำนวนไฟล์ที่ประมวลผลแล้ว** = **`Deleted + Skipped + Failed`** (ตรงกับ `ProcessJobRecord.processedCount` เดิม)
- **แสดง `currentFile` และ Recent Activity จริง** ทั้งในหน้า Duplicate Delete และ Process Center
- **คงเงื่อนไขความปลอดภัยเดิม 100%:** Confirm dialog ก่อนลบ, `isSafUriWithinTree(lastRootUri, entry.docUriString)`, copy temp file ตรวจ `sizeBytes` + `ImageInspector.sha256Hex`, เก็บไฟล์ไว้อย่างน้อย 1 ไฟล์ต่อกลุ่ม
- **ขยาย `DuplicateDeleteProgress` & `DuplicateDeleteSummary` (UI state เท่านั้น ไม่เพิ่ม DB schema):**
  ```kotlin
  data class DuplicateDeleteProgress(
      val phase: String, // "Revalidating" | "Deleting"
      val processedCount: Int, // deletedCount + skippedCount + failedCount
      val totalCount: Int,
      val deletedCount: Int,
      val skippedCount: Int,
      val failedCount: Int,
      val reclaimedBytes: Long,
      val currentFileName: String,
      val recentLogs: List<String>, // bounded tail (e.g., last 8-12 entries)
  )

  data class DuplicateDeleteSummary(
      val deletedCount: Int,
      val reclaimedBytes: Long,
      val skippedCount: Int = 0, // outside SAF tree, SHA-256/size mismatch, unreadable
      val failedCount: Int = 0,  // DocumentsContract.deleteDocument failed / entry missing
      val skippedReasons: List<String> = emptyList(),
  )
  ```
- **แยก UI ใน `DuplicateScannerScreen.kt` เป็น 4 ขั้นชัดเจน:** Scan → Review → Delete (live counters + `currentFile` + Recent Activity + Pause/Resume/Cancel with confirmation/เปิด Process Center ชั้นบนสุด; เมื่อกด **Pause/Resume** จาก Process Center หน้า Duplicate ต้องอัปเดตสถานะ `Paused`/`Running` พร้อมกัน) → Report (ค้างไว้จนผู้ใช้กดปิดเอง ทั้งกรณี Completed, Completed with Warnings, และ **Cancelled** ซึ่งแสดงจำนวน `Deleted / Skipped / Failed` ที่เกิดก่อนยกเลิกและไม่ปล่อยให้หน้า Delete ค้างเปล่า — **ไม่ auto-scan ทับ Report**)

---

## 5. ProcessBar Success Feedback — การออกแบบตามโค้ดจริง

ใน `SmartNavigationModels.kt` มี `MiniProcessWidgetState.Completed(jobName)` และ `computeMiniProcessWidgetState(...)` อยู่แล้ว แต่ `miniProcessStateToIndicator(...)` ปัจจุบันส่ง `ProcessButtonIndicator.NONE` สำหรับ `Completed`

**แนวทาง Phase 2:**
- เพิ่ม `ProcessButtonIndicator.SUCCESS` (แสดงไอคอนเช็ค/วงแหวนสี `success` ชั่วคราวเมื่อ `activeCount == 0` และ `GlobalProcessCenter` มีงานจบจริงล่าสุด)
- **กฎเหล็ก:**
  1. หากมีงานอื่นกำลังทำงาน (`activeCount > 0`) → **แสดงสถานะ Running เสมอ** ห้ามถูก Success บัง
  2. ใช้เฉพาะสถานะจริงจาก `GlobalProcessCenter` (`COMPLETED` ที่เพิ่งเสร็จ) **ห้ามสร้าง Success หรือ Progress ปลอม**
  3. หากเปิด `Reduced Motion` → เปลี่ยนสถานะทันทีโดยไม่มี animation ขยาย/หมุน
  4. หลังหมดช่วงเวลาแสดงผลชั่วคราว (เช่น ~2.8–3.5s) กลับสู่ `Idle`

---

## 6. แผนแยกไฟล์ใหญ่ (Incremental Refactoring)

| ไฟล์ใหญ่เดิม (บรรทัด) | เป้าหมายการแยก (เฉพาะเมื่อเข้าสู่ Phase ของหน้านั้น) |
|---|---|
| `SettingsScreenRedesign.kt` (2,519) | `ThemePresetPickerSection.kt`, `SettingsAppearanceSection.kt`, `SettingsNavigationSection.kt` (ไม่ลบ logic เดิม) |
| `MangaLibraryScreen.kt` (2,134) | คง coordinator เดิม; ย้าย card/header/mini-process bar ไปใช้ `ui/design` |
| `DuplicateScannerScreen.kt` (771) | `DuplicateScanView.kt`, `DuplicateDeleteView.kt`, `DuplicateReportView.kt` |
| `ProcessCenterScreen.kt` (798) | `ProcessJobCard.kt` (expandable workflow + inline logs), คง `ProcessCenterLogsAndHistory.kt` |
| `BrowserBars.kt` (1,016) | คง 6-button layout & `SmartNavigationButton.kt`; เพิ่ม `TsSeekLine` ขอบบน Navbar |

---

## 7. ลำดับ Implementation Phase 2 (ทีละ Phase — หยุดรอ Test + Commit ทุก Phase)

> **กฎทุก Phase:** ตรวจ Source Code & Impact → Implement เฉพาะ Scope นั้น → Build Debug APK → Run Unit & Robolectric Tests ที่เกี่ยวข้อง (+ แก้ Fail ให้เป็น 0) → Commit แยกบน **Feature Branch ที่แตกจาก `main`** (ห้าม commit/push ลง `main`)

| Phase | ชื่อ Phase | Scope หลัก | Gate / Acceptance Check |
|---|---|---|---|
| **P2.1** | Token, Theme Presets & Backup Registry | `ui/theme/*`, `ui/design/DesignTokens.kt`, `MotionTokens.kt`, `ThemePresets.kt` (13 presets × Light/Dark/AMOLED, default = Dark Sea Glass), `reduced_motion_enabled`, `BackupSettingsRegistry` | `BackupSettingsRegistry.findUncoveredPrefKeys(...)` ว่าง, WCAG contrast tests, APK build + tests ผ่าน |
| **P2.2** | Shared Design Components | `ui/design/{Surfaces,Badges,Buttons,Progress,ThemePreview,EmptyAndError}.kt` (min touch target `48.dp`) | Robolectric UI tests สำหรับ component states (incl. determinate/indeterminate progress) |
| **P2.3** | Dock, Seek Line & Navbar 60dp | `BrowserBarLayoutConfig.kt` (`defaultHeightDp: 52 → 60` เฉพาะผู้ใช้ใหม่/Reset, **Preserve ค่าเดิมทุกแถบที่ถูกบันทึกไว้โดย `setBarDesignConfig()`**), `BrowserBars.kt` (Dock 24dp, Seek line, labels ≥11sp, real `@mipmap/ic_launcher_round` for Menu), `SmartNavigationModels.kt` + `MiniProcessWidget.kt` (ProcessBar Success Feedback จริง), `Reduced Motion` wired | Tests: preserved saved heights, 6-button order, long-press `none`, ProcessBar Idle/Queued/Running/Multi/Paused/Success/Error |
| **P2.4** | Duplicate Delete 4-Stage UX & Z-Order | `CbzDuplicateScanner.kt` (ใช้ `GlobalProcessCenter` `updateProgress`/`completeJob`/`skippedItems` เดิม, update หลังทุกไฟล์, แยก `Skipped` [SAF/SHA-256/Size] vs `Failed` [delete fail], ไม่ auto-rescan ทับ Report, ไม่เพิ่ม DB schema), `DuplicateScannerScreen.kt` (4 ขั้น), ย้าย `ProcessCenterScreen` ขึ้นบนสุดใน `MainActivity.kt` | Tests: SAF fail → `skipped`, SHA-256 mismatch → `skipped`, delete fail → `failed`, delete ok → `deleted`, Report ค้างจนปิด, Z-order เปิด Process Center เหนือ Duplicate และกลับหน้าเดิมได้ |
| **P2.5** | Process Center UX | `ProcessCenterScreen.kt`, `ProcessJobCard.kt` (expandable workflow + inline Activity Log + filter, Pause → Paused + Resume, Cancel confirmation dialog + consistent state sync, Queue/History detail navigation, monospace big numerals, indeterminate เมื่อไม่รู้ total) | Tests: closing never cancels jobs, 3 tabs (`Active`/`Queue`/`History`), Pause/Resume/Cancel confirmation sync, no fake `%` |
| **P2.6** | Browser Chrome & Sheets | `StartPage.kt`, `TabStripBar.kt`, `BrowserSheets.kt` (Tabs/Bookmarks/History/Downloads/Shield/Menu), `WebLongPressSheet.kt`, `BrowserMediaPlayerSheet.kt` | Tests: Bookmark tree (`Local`/`Private`), Tab groups, Address bar order `Shield → URL → Bookmark → Refresh/Stop` |
| **P2.7** | Manga Screens | `MangaLibraryScreen.kt`, `MangaReaderScreen.kt`, `MangaCaptureSheet.kt`, `QuickConverterSheet.kt`, `CbzReformatSheet.kt`, `ReFixSheet.kt`, `SeriesEditSheet.kt`, `ExcluderMangaViewerScreen.kt`, `EnhancementCenterScreen.kt` | Tests: Excluder hidden in library selector, library mini widget opens Process Center above library |
| **P2.8** | Settings & Extensions Polish | `SettingsScreenRedesign.kt` (Theme Preset Grid 13 ชุด + Light/Dark/AMOLED + Live Preview + Circular Reveal + Reduced Motion toggle), `ExtensionManagerSheet.kt` (`Installed` / `Browse AMO` / `Import XPI` + Detail/Options — theme tokens เท่านั้น ไม่แตะ Extension Popup bug) | Full `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` ผ่านทั้งหมด |
