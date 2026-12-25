# TrueSeekr GeckoBrowser — Motion Specification (`MOTION_SPECIFICATION.md`)

> สถานะ: **Design Deliverable (Phase 1 — รออนุมัติก่อนเริ่ม Phase 2)**
> สิทธิ์ที่เลือกใช้ใน Phase 2:
> - **Reduced Motion:** ✅ **YES** (Preference `reduced_motion_enabled`, ลงทะเบียน `BackupSettingsRegistry`)
> - **ProcessBar Success Feedback:** ✅ **YES** (ใช้สถานะจริงจาก `GlobalProcessCenter` เท่านั้น)
> - **Additional Tap / Completion Haptics:** ⛔ **DEFER** (คงเฉพาะ `HapticFeedbackType.LongPress` เดิมใน `SmartNavigationButton.kt`)

## 1. Timing & Easing Tokens (`MotionTokens.kt`)

| Token | Duration | Easing / Spring | การใช้งาน |
|---|---|---|---|
| `PRESS_DOWN` | `90ms` | `FastOutLinearInEasing` | กดปุ่ม Navbar / Card ย่อเหลือ `scale = 0.90f` |
| `PRESS_RELEASE` | `180ms` | `spring(dampingRatio = 0.65f, stiffness = 500f)` | ปล่อยนิ้วคืน `scale = 1.0f` |
| `STATE_CROSSFADE` | `160ms` | `FastOutSlowInEasing` | สลับไอคอน / badge / status chip |
| `SEEK_LINE_LERP` | `220ms` | `LinearOutSlowInEasing` | ขยับ Seek line ขอบบน Navbar ตาม progress จริง |
| `SHEET_ENTER` | `260ms` | `CubicBezier(0.2f, 0.0f, 0.0f, 1.0f)` | เปิด Sheet / Process Center / Duplicate Manager |
| `SHEET_EXIT` | `200ms` | `CubicBezier(0.4f, 0.0f, 1.0f, 1.0f)` | ปิด Sheet |
| `CARD_EXPAND` | `220ms` | `spring(dampingRatio = 0.85f, stiffness = 420f)` | ขยาย/หดการ์ดใน Process Center |
| `THEME_REVEAL` | `420ms` | `FastOutSlowInEasing` | Circular reveal เมื่อกด "ใช้ธีมนี้" จากพิกัดจุดแตะ |
| `SUCCESS_HOLD` | `3000ms` | Constant display → fade `200ms` | แสดงสถานะ Success ชั่วคราวบนปุ่ม ProcessBar หลังงานจบจริง |

---

## 2. พฤติกรรมของปุ่ม Navbar 6 ปุ่ม

| ปุ่ม | กดแตะ (Tap) | Active Pill | ท่าสั้น ๆ (Micro-motion) | Long Press |
|---|---|---|---|---|
| **Back** | ย่อ `0.90f` | — | ขยับซ้าย `-3dp` แล้วคืน `0dp` (disabled: alpha `0.38f`, ไม่มี motion) | `none` (default) |
| **Forward** | ย่อ `0.90f` | — | ขยับขวา `+3dp` แล้วคืน `0dp` | `none` (default) |
| **Home** | ย่อ `0.90f` | Accent container pill | กระดิกเบา `1.0f → 1.06f → 1.0f` | `none` (default) |
| **Tabs** | ย่อ `0.90f` | Accent container pill | ตัวเลขจำนวนแท็บ crossfade + subtle bump `1.08f` เมื่อจำนวนเปลี่ยน | `none` (default) |
| **ProcessBar** | ย่อ `0.90f` | Accent container pill | เปลี่ยนตาม 7 สถานะด้านล่าง (ยังคง 4 display modes & 3 sizes เดิม) | `none` (default) |
| **Menu (App Icon)** | ย่อ `0.90f` | Accent container pill | หมุนอ่อน `0° → 12° → 0°` | `none` (default) |

### Hold Progress Indicator (คงของเดิม)
- ใช้ `smart_nav_show_hold_indicator` และ `smart_nav_haptics_enabled` เดิมใน `SmartNavigationButton.kt`
- **Haptic:** คงเฉพาะ `HapticFeedbackType.LongPress` เดิม (**ไม่เพิ่ม** haptic ตอนแตะหรือจบงาน — DEFER)

---

## 3. ProcessBar & Seek Line — 7 สถานะจริงจาก `GlobalProcessCenter`

| สถานะ | Seek Line (ขอบบน Navbar, สูง `2dp`) | วงแหวน / ตัวบ่งชี้บนปุ่ม ProcessBar | Motion ปกติ | เมื่อ Reduced Motion = ON |
|---|---|---|---|---|
| **Idle** | **ซ่อน (`alpha = 0`)** | ไอคอนปกติ ไม่มีจุดสี | ไม่มี | ไม่มี |
| **Queued (รอคิวเท่านั้น)** | **ซ่อน** (ยังไม่เริ่มทำงาน) | ไอคอนปกติ หรือ badge `warning` ในหน้า Process Center | Fade `160ms` | สลับทันที |
| **Running (1 งาน, รู้ `%`)** | แถบสี `primary` กว้างตาม `%` จริง | วงแหวนสี `primary` ตามมุม `%` จริง | Smooth lerp `220ms` | กระโดดตามค่า `%` จริงทันที |
| **Running (ไม่รู้ `%` / indeterminate)** | เส้น `primary` เคลื่อนวน | วงแหวน `primary` หมุนช้า | Loop `1400ms` linear | แสดงเส้น/วงแหวนนิ่งโปร่ง `0.7f` (ไม่หมุนวน) |
| **Multiple Jobs (`activeCount > 1`)** | แถบ `primary` ใช้ progress รวมจริง | วงแหวน `primary` + ตัวเลข `activeCount` (`JetBrains Mono`) | Crossfade badge `160ms` | สลับทันที |
| **Paused / Waiting for User** | เส้นสี `warning` ค้างที่ `%` ล่าสุด | วงแหวนสี `warning` (ไม่ใช้สีแดง) | Fade นิ่ง `160ms` | สลับทันที |
| **Success (ชั่วคราว ~3s)** ⭐ | เส้น `success` เต็ม `100%` แล้วจางหาย | เช็ค/วงแหวนสี `success` (`#6EE0A8` / `#146B48`) | Scale-in `0.85 → 1.0` + hold `3000ms` + fade `200ms` | แสดงเช็ค `success` นิ่ง `3000ms` แล้วกลับ Idle |
| **Error** | เส้นสี `error` ค้างชั่วคราว | วงแหวน/จุดสี `error` | Crossfade `160ms` | สลับทันที |

**กฎสำคัญสำหรับ ProcessBar & Process Center State Sync:**
- แสดง `Success` เฉพาะเมื่อ `activeCount == 0` และมี job ที่จบเป็น `ProcessJobStatus.COMPLETED` จริงใน `GlobalProcessCenter` (**ห้ามใช้ Success Override ที่แยกจาก Job State** · กรณี `COMPLETED_WITH_WARNINGS` / `FAILED` ไม่แสดง green Success)
- ถ้ามี job อื่นกำลังรัน/พักอยู่ หรือมี job ใหม่เริ่มขึ้นระหว่างช่วง `3000ms` → **ยกเลิก Success ทันที** และแสดงสถานะของงานจริงที่เหลืออยู่
- กด **Pause** → Job Card และ **หน้า Duplicate Manager** ที่เปิดค้างอยู่เปลี่ยนเป็น `Paused` พร้อมกัน + ปุ่มเปลี่ยนเป็น **Resume** + Seek Line/วงแหวนเปลี่ยนเป็นสี `warning` พร้อมบันทึก log
- กด **Resume** → ทั้ง Process Center และ Duplicate Manager กลับเป็น `Running` พร้อมกัน
- กด **Cancel** → แสดง Confirmation Dialog ก่อนเสมอ เมื่อยืนยันจึงเปลี่ยนสถานะเป็น `Cancelled`, ย้ายงานไป **History**, อัปเดต **ProcessBar**, และเปลี่ยนหน้า **Duplicate Manager** เป็นสรุปสถานะ `Cancelled` (`Deleted / Skipped / Failed` ก่อนยกเลิก + จำนวนที่ยังไม่ถูกแตะต้อง)
- ห้ามแสดง `Success` หรือ `%` ปลอมเมื่อ `totalItems <= 0` หรือยังไม่มีผลจาก coordinator

---

## 4. Circular Reveal เมื่อเปลี่ยน Theme Preset

- จุดศูนย์กลาง: ตำแหน่งปุ่ม **"ใช้ธีมนี้"** ที่ผู้ใช้แตะ (`Offset(x, y)`)
- รัศมีสุดท้าย: ระยะทางไกลสุดไปยัง 4 มุมหน้าจอ
- Duration: `420ms` (`FastOutSlowInEasing`)
- **เมื่อ Reduced Motion = ON:** เปลี่ยนสีทันทีโดยไม่มีวงกลมขยาย (Instant swap `0ms`)

---

## 5. ข้อกำหนด Reduced Motion (YES — App-Wide)

เมื่อผู้ใช้เปิด `ลดการเคลื่อนไหว` (`reduced_motion_enabled = true`) **หรือ** ระบบ Android ตั้งค่า Animator duration scale = `0`:
1. `LocalReducedMotion.current` เป็น `true` ทั้งต้นไม้ Compose
2. ปิด Circular Reveal, scale bounce, rotation micro-motion, shimmer และ indeterminate spinning loop
3. Sheet / Expandable Card / Tab transitions เปลี่ยนเป็น `0ms` instant swap (หรือ crossfade สั้นมาก ≤ `60ms` หากจำเป็น)
4. **ไม่ทำให้ Navigation, Click, BackHandler, Long Press หรือ Process Center ทำงานช้าลงหรือพัง**
5. คงค่าที่ผู้ใช้ตั้งไว้ใน DataStore และ Backup/Restore ผ่าน `BackupSettingsRegistry`

---

## 6. การจับภาพแท็บสำหรับ Animation ย่อ/ขยาย (Tab Thumbnail — Deferred Note)

ฟีเจอร์จับภาพแท็บเพื่อทำ transition ย่อ/ขยายเข้า Tab Switcher ต้องทดสอบ performance และ memory บน GeckoView จริงก่อน (หลีกเลี่ยง `PixelCopy` ที่อาจบล็อกหรือคืนภาพดำกับ `SurfaceView`) จึง **ยังไม่บังคับใน Phase 2** และควรทดลองแยกต่างหากหลังจบ Phase 2
