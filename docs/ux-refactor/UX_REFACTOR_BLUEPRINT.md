# TrueSeekr: UX Refactor Blueprint

รอบ Design Phase อ้างอิง Mockup UI V2 ที่อนุมัติแล้ว และโค้ด `main` commit `d2ffc7b` ยังไม่มีการแก้โค้ดใน repo

## 1. ไฟล์ในชุดนี้

| ไฟล์ | เนื้อหา |
|---|---|
| `prototype.html` | Prototype ที่กดได้ ข้อมูลจำลองทั้งหมด |
| `UX_REFACTOR_BLUEPRINT.md` | ทิศทางและการตัดสินใจ (ไฟล์นี้) |
| `APP_SCREEN_MAP.md` | แผนผังหน้าจอและไฟล์โค้ด |
| `COMPONENT_ARCHITECTURE.md` | โครง component และลำดับ Phase 2 |
| `THEME_PALETTES.md` | ชุดสี 13 แบบและผลตรวจ contrast |
| `MOTION_SPECIFICATION.md` | Animation, haptic, Reduced Motion |

## 2. ที่ยืนยันแล้ว

| เรื่อง | ค่า |
|---|---|
| ค่าเริ่มต้นของธีม | โหมด **Dark (`#0E1213`)** + Accent **Sea Glass (`#82C1B4`)** · ส่วน **AMOLED Pure Black (`#000000`)** เป็น Theme Mode Preset ที่เลือกใช้ได้ครบทั้ง 13 ชุดสี (ดู `THEME_PALETTES.md`) |
| Navbar | 6 ปุ่ม: Back, Forward, Home, Tabs, ProcessBar, Menu (**Application Launcher Icon จริงจาก Resource**) ปรับเปลี่ยนได้ กดค้างเริ่มต้น `NONE` |
| ความสูง Navbar เริ่มต้น | `52 → 60dp` มีป้ายใต้ไอคอน · **Preserve ค่าที่ถูกบันทึกอยู่ของผู้ใช้เดิมทั้งหมด** (เพราะ `setBarDesignConfig()` บันทึกความสูงทุกแถบพร้อมกัน จึงไม่สามารถแยกได้ว่าเป็นค่าตั้งเองหรือ default เดิม) ใช้ `60dp` เฉพาะผู้ใช้ใหม่หรือ Reset to Default |
| Duplicate Delete | ใช้ `GlobalProcessCenter` API เดิม (`updateProgress`/`completeJob`/`skippedItems`) ไม่สร้าง Scheduler/ProcessCenter/DB schema ใหม่ · Update progress หลังทุกไฟล์ · ค้าง Report · แยก `Deleted` / `Skipped` / `Failed` · คง SAF/SHA-256/Size/keep≥1 เดิมทั้งหมด |

## 3. ทิศทางการออกแบบ

**Sea Glass บนพื้นดำ ที่มีเส้นงาน**

- คงจาก Mockup V2: โทน teal, ชุดสีแบบ Grid, Navbar 6 ปุ่ม, Process Center ที่เห็นรายไฟล์
- **จุดจำของแอป:** Seek line เส้นบางบนขอบ Navbar แสดง progress จริงจาก `GlobalProcessCenter` คู่กับวงแหวนรอบปุ่ม ProcessBar ไม่มีงานจะไม่แสดง
- จุดเด่นอื่นคือตัวเลขใหญ่แบบ monospace ใน Process Center และรายงานผล ส่วนที่เหลือให้เรียบ
- ฟอนต์ Anuphan (มีในแอปแล้ว) และ JetBrains Mono สำหรับตัวเลขกับชื่อไฟล์
- รูปทรง (dp): Dock 24, Sheet 28, การ์ด 16–22, Chip 12 แยกชั้นด้วยโทนพื้นผิว ไม่ใช้เงาหนา ไม่ใช้ gradient ตกแต่ง

### ที่ปรับจาก Mockup

| Mockup V2 | ที่ใช้ | เหตุผล |
|---|---|---|
| Back / Forward ทั้งบนและล่าง | ที่ Navbar อย่างเดียว | Address Bar กว้างขึ้น และตรงกับแอปจริง |
| Menu เป็นสัญลักษณ์ ☷ | ไอคอนแอปจริง | ตาม brief |
| จุดแดงบนปุ่ม Process ขณะกำลังทำ | วงแหวนสี accent สีแดงใช้เฉพาะ Error | สีแดงสื่อว่าผิดพลาด |
| ตัวอักษร 7–10px | ขั้นต่ำ 11sp เนื้อหา 14sp | อ่านได้และรองรับ Font Scaling |
| Hero มี gradient | พื้นเรียบ มีไอคอนแอป | สงบกว่าเมื่อใช้นาน |
| สีข้อความรองและปุ่มหลัก | ปรับความสว่าง | ของเดิมไม่ผ่าน contrast หลายชุด |

## 4. Component Architecture

แยกไฟล์ใหญ่ตามหน้าที่ มีชิ้นส่วนกลางใน `ui/design` และ token สีจุดเดียว Business logic, Room, GeckoView, Extension และ Process Center เดิมไม่เปลี่ยน รายละเอียดใน `COMPONENT_ARCHITECTURE.md`

## 5. Theme Presets

Sea Glass, Ocean Blue, Forest, Sunset, Sakura, Lavender, Amber, Mint, Arctic, Citrus, Monochrome, Coral Reef, Aurora แต่ละชุดมี สว่าง, มืด และ AMOLED

หน้าชุดสีมีตัวอย่างสดของ Address Bar, การ์ด, ปุ่ม, แถวการตั้งค่า และ Navbar เปลี่ยนจริงเมื่อกด "ใช้ธีมนี้" พร้อมวงกลมขยายจากจุดแตะ

## 6. Navbar และ Motion

- กดแล้วย่อเป็น 0.90 มีพื้นเลือกด้านหลัง แต่ละปุ่มมีท่าสั้น ๆ ของตัวเอง
- ProcessBar มีสถานะ Idle, Running, หลายงาน, พัก, รอผู้ใช้, สำเร็จ, ล้มเหลว
- เปลี่ยนรูปแบบปุ่มได้ครบ 4 แบบเดิม (Icon only, Mini Widget, Process Bar, Combined) และขนาด Widget 3 แบบ
- คง Hold Progress Indicator และ haptic เดิม

ตารางครบใน `MOTION_SPECIFICATION.md`

## 7. Process Center UX

- แท็บ กำลังทำ, คิว, ประวัติ (นำทางดูรายละเอียดงานได้ครบทุกแท็บ) ปิดหน้าไม่ยกเลิกงาน
- การ์ดย่อ: ชื่อ, ชนิด, สถานะ, ขั้นตอน, จำนวน, เปอร์เซ็นต์, ไฟล์ปัจจุบัน, เวลาเริ่ม, ระยะเวลา
- การ์ดขยาย: ขั้นตอนของ workflow และ Activity Log พร้อมตัวกรอง
- ปุ่มตามความสามารถของงาน: **พัก → เปลี่ยนการ์ดเป็น Paused และแสดงปุ่มทำต่อ (Resume)**, ลองใหม่, ทำขั้นตอนต่อไป, **ยกเลิก (ต้องมี Confirmation Dialog ก่อนเสมอ เมื่อยืนยันแล้วอัปเดต Job Card, Log, History และ ProcessBar ให้สอดคล้องกัน)**
- ไม่รู้เปอร์เซ็นต์ให้แสดงแบบ indeterminate ห้ามสร้างตัวเลขเอง
- เปิดได้จาก Navbar, และจากแถบ Mini Widget ใน Library กับ Duplicate Manager โดยอยู่ชั้นบนสุด (ปิดแล้วกลับหน้าเดิม)
- Log อยู่ในการ์ดของแต่ละงาน เพราะแท็บ Logs ถูกซ่อนไว้โดยตั้งใจ

## 8. Duplicate Delete UX

### สาเหตุที่มองไม่เห็นความคืบหน้า

ผลจากการอ่านโค้ด ยังไม่ได้รันบนเครื่อง

1. `DuplicateScannerScreen.kt` แยกแค่ scanning, error, ว่าง และรายการ ไม่มีสถานะ `isDeleting` ระหว่างลบมีแค่ปุ่มถูกปิด
2. Progress รายไฟล์ส่งไป `GlobalProcessCenter` อย่างเดียว (และยังไม่ส่ง `skippedItems`) หน้า Duplicate ได้แค่ข้อความเริ่มต้นครั้งเดียว
3. ลบสำเร็จอย่างน้อย 1 ไฟล์แล้ว โค้ดเรียก `openAndScan(forceRescan = false)` สรุปผลจึงหายและเริ่มสแกนใหม่เอง
4. Process Center ถูกวาดใต้หน้า Duplicate

### การใช้ API เดิมและกฎจำแนกผล (ไม่สร้าง Scheduler / ProcessCenter / DB Schema ใหม่)

- ใช้ `GlobalProcessCenter.updateProgress(..., skippedItems)`, `completeJob(..., skippedItems)` และ `ProcessJobRecord.skippedItems` ที่มีอยู่แล้วใน Room v8
- Update Progress หลังประมวลผลแต่ละไฟล์ทุกกรณี โดยนับ `Deleted + Skipped + Failed` เป็นจำนวนไฟล์ที่ประมวลผลแล้ว พร้อม `currentFile` และ Recent Activity จริง
- การจำแนกผล: **SAF Tree Validation ไม่ผ่าน → Skipped**, **SHA-256 / Size ไม่ตรง → Skipped**, **Delete Document ล้มเหลว → Failed**, **Delete สำเร็จ → Deleted**

### ที่ออกแบบ: 4 ขั้น

| ขั้น | ที่เห็น |
|---|---|
| Scan | จำนวนที่ตรวจ, ไฟล์ปัจจุบัน, พัก, ยกเลิก, ย่อไปเปิด Process Center ชั้นบนสุด |
| Review | กรองตามหมวด, เลือกอัตโนมัติเฉพาะกลุ่มที่ยืนยันแล้ว, เก็บไฟล์นี้, ดูตัวอย่าง, ขนาดรวมบนปุ่มลบ |
| Delete | ขั้น "ตรวจซ้ำ" และ "ลบ", นับ ลบแล้ว / ข้าม / ล้มเหลว, พื้นที่ที่คืน, Log สด, ปุ่มดู Process Center ชั้นบนสุด |
| Report | ค้างไว้จนผู้ใช้ปิดเอง พร้อมอธิบายไฟล์ที่ข้าม |

กฎเดิมที่ยังอยู่: ยืนยันก่อนลบ, ตรวจขนาดและ SHA-256, ลบได้เฉพาะใน CBZ Converter Path (SAF Guard), เก็บไว้อย่างน้อยกลุ่มละ 1 ไฟล์

## 9. ของใหม่ที่เสนอ (การตัดสินใจที่ยืนยันแล้ว)

| รายการ | สถานะ | หมายเหตุ |
|---|---|---|
| ชุดสีและพื้นดำสนิท | **YES** | AMOLED เป็น Preset, Default = Dark + Sea Glass |
| สวิตช์ "ลดการเคลื่อนไหว" | **YES** | ลงทะเบียน `reduced_motion_enabled` ใน `BackupSettingsRegistry` |
| หน้ารายการแท็บที่เพิ่งปิด | **DEFER** | พักไว้ ยังไม่เพิ่มหน้าใหม่ |
| หน้า About | **DEFER** | พักไว้ |
| ผลสำเร็จสั้น ๆ บนปุ่ม ProcessBar | **YES** | ใช้สถานะจริงจาก `GlobalProcessCenter` เท่านั้น |
| Haptic ตอนแตะและตอนงานจบ | **DEFER** | คง `HapticFeedbackType.LongPress` เดิม |
| ภาพแท็บสำหรับ Animation ย่อ | **DEFER** | ต้องทดลองบน GeckoView จริงก่อน |

## 10. ข้อจำกัดของ Prototype

- ข้อมูล ชื่อไฟล์ และความเร็วของงานเป็นตัวอย่าง ไม่เรียก backend ไม่แตะไฟล์
- ตัวเลือกโฟลเดอร์ แชร์ PiP และการแจ้งเตือน แสดงเป็นข้อความหรือภาพจำลอง
- ปุ่ม Back ของ Android ไม่ถูกจำลอง ให้ใช้ปุ่มย้อนกลับบนจอ
- เนื้อหาเว็บเป็นหน้าตัวอย่าง ไม่ใช่ GeckoView
- ยังไม่ได้ลองกับ TalkBack หรือบนมือถือจริง

## 11. ข้อเสนอ Phase 2 (Jetpack Compose)

1. Token, ชุดสี และ Backup Registry
2. ชิ้นส่วนกลาง
3. Dock, Seek line, Navbar 60dp
4. Duplicate Delete
5. Process Center
6. Browser
7. Manga
8. Settings และ Extensions

แต่ละขั้นจบด้วย build และเทสต์ผ่านก่อนไปต่อ รายละเอียดใน `COMPONENT_ARCHITECTURE.md` ข้อ 7 เริ่มเมื่อคุณสั่งเท่านั้น

ปัญหา Extension Popup แยกเป็นงาน Bug Fix ภายหลังตามที่ตกลง
