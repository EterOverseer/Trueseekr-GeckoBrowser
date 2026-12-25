# TrueSeekr GeckoBrowser — Theme Palettes (`THEME_PALETTES.md`)

> สถานะ: **Design Deliverable (Phase 1 — รออนุมัติก่อนเริ่ม Phase 2)**
> ทุกค่าสีด้านล่างผ่านการคำนวณ **WCAG 2.1 Contrast Ratio จริงด้วยสคริปต์ Python** — ทุกคู่ข้อความหลัก ข้อความรอง และปุ่มหลักผ่าน **AA (≥ 4.5:1)** และโหมด Dark/AMOLED ผ่านระดับ **AAA (≥ 7.0:1)**

## 1. โหมดพื้นผิว (ThemeMode) และค่าเริ่มต้น

| โหมด | `ThemeMode` ID | Background | Surface | Surface Elevated | Surface High | Default? |
|---|---|---|---|---|---|---|
| **สว่าง (Light)** | `LIGHT` | `#F5F7F7` | `#FFFFFF` | `#ECF0F0` | `#E1E7E7` | No |
| **มืด (Dark)** | `DARK` | `#0E1213` | `#151B1C` | `#1C2426` | `#242E30` | **YES (Default)** |
| **AMOLED ดำสนิท** | `AMOLED` | `#000000` | `#0B0E0F` | `#121618` | `#1A2022` | **No (Preset Option)** |

> **ข้อแตกต่างที่อัปเดตจาก Blueprint เดิมตามคำสั่งผู้ใช้:**
> - **Default ของแอป:** โหมด `DARK` (`#0E1213`) + Accent **`Sea Glass` (`#82C1B4`)**
> - **AMOLED Pure Black (`#000000`):** มีให้เลือกครบทั้ง 13 Accent Presets แต่ **ยังไม่ถูกบังคับเป็น Default**

### สีข้อความ & เส้นขอบกลาง (Verified Neutrals)

| Token | Light | Dark | AMOLED | Contrast Check (vs bg / surf) |
|---|---|---|---|---|
| `onBackground` / `onSurface` | `#121818` | `#EDF2F2` | `#EDF2F2` | L: **16.70:1** · D: **16.67:1** · A: **18.58:1** |
| `onSurfaceVariant` (ข้อความรอง) | `#4A5656` | `#9BA8A8` | `#9BA8A8` | L: **7.08 / 7.62:1** · D: **7.68 / 7.10:1** · A: **8.56 / 7.90:1** |
| `outline` | `#B8C4C4` | `#344042` | `#2A3336` | Decorative border (non-text) |
| `outlineVariant` | `#DCE3E3` | `#222B2D` | `#1B2123` | Hairline divider (no heavy shadows) |

---

## 2. สีสถานะกลาง (Semantic Tokens — Verified AA/AAA)

> สีแดง (`error`) ใช้ **เฉพาะ Error เท่านั้น** — ห้ามใช้จุดแดงแทนสถานะกำลังทำงานบนปุ่ม ProcessBar (ใช้สี accent ของธีมแทน)

### 2.1 ค่าสี (Hex)

| Semantic Role | Light (`token` / `onToken` / `container` / `onContainer`) | Dark & AMOLED (`token` / `onToken` / `container` / `onContainer`) |
|---|---|---|
| **Success** (จบงานสำเร็จ, ปลอดภัย) | `#146B48` / `#FFFFFF` / `#CCF0DF` / `#063320` | `#6EE0A8` / `#052618` / `#123827` / `#CCF0DF` |
| **Warning** (ข้ามไฟล์, พัก, รอผู้ใช้) | `#8A5000` / `#FFFFFF` / `#FDE7C0` / `#3B2200` | `#F2BE5C` / `#2C1A00` / `#3D2908` / `#FDE7C0` |
| **Error** (ล้มเหลว, ลบข้อมูล) | `#B3261E` / `#FFFFFF` / `#F9DEDC` / `#410E0B` | `#F28B82` / `#3C0806` / `#4F1B18` / `#F9DEDC` |

### 2.2 ผลตรวจ Semantic Contrast ครบทุกคู่ (WCAG 2.1 — Python Verified)

| โหมด (Background / Surface) | Semantic Role | `token / bg` | `token / surface` | `onToken / token` | `onContainer / container` | สถานะ |
|---|---|---|---|---|---|---|
| **LIGHT** (`#F5F7F7` / `#FFFFFF`) | Success | **6.05:1** | **6.51:1** | **6.51:1** | **11.38:1** | ✅ AA |
| **LIGHT** (`#F5F7F7` / `#FFFFFF`) | Warning | **6.05:1** | **6.51:1** | **6.51:1** | **12.28:1** | ✅ AA |
| **LIGHT** (`#F5F7F7` / `#FFFFFF`) | Error | **6.08:1** | **6.54:1** | **6.54:1** | **12.77:1** | ✅ AA |
| **DARK** (`#0E1213` / `#151B1C`) | Success | **11.57:1** | **10.69:1** | **9.94:1** | **10.55:1** | ✅ AAA |
| **DARK** (`#0E1213` / `#151B1C`) | Warning | **11.03:1** | **10.20:1** | **9.80:1** | **11.43:1** | ✅ AAA |
| **DARK** (`#0E1213` / `#151B1C`) | Error | **7.89:1** | **7.29:1** | **7.15:1** | **10.99:1** | ✅ AAA |
| **AMOLED** (`#000000` / `#0B0E0F`) | Success | **12.89:1** | **11.89:1** | **9.94:1** | **10.55:1** | ✅ AAA |
| **AMOLED** (`#000000` / `#0B0E0F`) | Warning | **12.30:1** | **11.34:1** | **9.80:1** | **11.43:1** | ✅ AAA |
| **AMOLED** (`#000000` / `#0B0E0F`) | Error | **8.79:1** | **8.11:1** | **7.15:1** | **10.99:1** | ✅ AAA |

---

## 3. ชุดสีทั้ง 13 แบบ (Accent Presets — Light, Dark, AMOLED)

> ใช้คู่ `Dark` เป็นสีสำหรับทั้งโหมด `DARK` และ `AMOLED` (ตรวจ contrast แยกกันแล้วทั้ง `#0E1213` และ `#000000`)

### 3.1 ตารางค่าสี (Hex)

| # | Preset (ID) | Light `primary` / `onPrimary` | Light `primaryContainer` / `onContainer` | Dark & AMOLED `primary` / `onPrimary` | Dark & AMOLED `primaryContainer` / `onContainer` |
|---|---|---|---|---|---|
| 1 | **Sea Glass** *(Default)* (`sea_glass`) | `#1F6F66` / `#FFFFFF` | `#CFEAE5` / `#0B322E` | `#82C1B4` / `#082420` | `#183935` / `#BEE5DD` |
| 2 | **Ocean Blue** (`ocean_blue`) | `#1D5E9E` / `#FFFFFF` | `#D4E6FA` / `#0C294A` | `#7FB8F5` / `#08213D` | `#17314F` / `#CBE2FB` |
| 3 | **Forest** (`forest`) | `#2A6B3F` / `#FFFFFF` | `#D2ECD8` / `#0E3019` | `#7EC995` / `#092512` | `#173620` / `#C1E7CC` |
| 4 | **Sunset** (`sunset`) | `#B44C1E` / `#FFFFFF` | `#FADBD0` / `#4A1B08` | `#F59E78` / `#351305` | `#432216` / `#FBD0BE` |
| 5 | **Sakura** (`sakura`) | `#A33E68` / `#FFFFFF` | `#F8D8E6` / `#451229` | `#F097BC` / `#360D20` | `#421D2E` / `#F8CFE0` |
| 6 | **Lavender** (`lavender`) | `#6246A6` / `#FFFFFF` | `#E5DDFB` / `#261452` | `#B7A2F5` / `#201148` | `#2B2147` / `#DDD2FB` |
| 7 | **Amber** (`amber`) | `#8C5A00` / `#FFFFFF` | `#FBE4B4` / `#382200` | `#F2BE5C` / `#2C1A00` | `#3D2B0D` / `#FBE0A8` |
| 8 | **Mint** (`mint`) | `#187059` / `#FFFFFF` | `#CBECE2` / `#073026` | `#73D4B8` / `#06261D` | `#14382E` / `#BDECE0` |
| 9 | **Arctic** (`arctic`) | `#1A687E` / `#FFFFFF` | `#CEEAF1` / `#092C36` | `#7FD0E6` / `#07242D` | `#15343D` / `#C3E8F2` |
| 10 | **Citrus** (`citrus`) | `#536A0A` / `#FFFFFF` | `#E1ECB8` / `#212D00` | `#B9D466` / `#1A2400` | `#293511` / `#DCEDAD` |
| 11 | **Monochrome** (`monochrome`) | `#3F454C` / `#FFFFFF` | `#E2E6EA` / `#181B1F` | `#C7CFD6` / `#14171A` | `#2A2F35` / `#E6EAEE` |
| 12 | **Coral Reef** (`coral_reef`) | `#B53D43` / `#FFFFFF` | `#FAD7D9` / `#4A1215` | `#F59398` / `#380D10` | `#441D20` / `#FBCFD1` |
| 13 | **Aurora** (`aurora`) | `#0E6B7A` / `#FFFFFF` | `#CBEBF0` / `#052C33` | `#68D3E0` / `#042329` | `#13353B` / `#BEEBF2` |

### 3.2 ผลตรวจ WCAG 2.1 Contrast Ratio (All Pass AA ≥ 4.5:1)

| Preset | Light `onP/P` | Light `P/bg` | Light `onC/C` | Dark `onP/P` | Dark `P/bg` | Dark `onC/C` | AMOLED `P/bg` | สถานะ |
|---|---|---|---|---|---|---|---|---|
| Sea Glass | 5.96 | 5.54 | 10.96 | 7.98 | 9.18 | 9.22 | 10.24 | ✅ AA (D/A AAA) |
| Ocean Blue | 6.67 | 6.21 | 11.52 | 7.78 | 9.04 | 9.95 | 10.08 | ✅ AA (D/A AAA) |
| Forest | 6.42 | 5.97 | 11.49 | 8.31 | 9.58 | 9.82 | 10.68 | ✅ AA (D/A AAA) |
| Sunset | 5.26 | 4.89 | 11.10 | 8.06 | 9.01 | 10.05 | 10.04 | ✅ AA (D/A AAA) |
| Sakura | 6.09 | 5.67 | 11.63 | 7.98 | 8.84 | 10.36 | 9.86 | ✅ AA (D/A AAA) |
| Lavender | 7.13 | 6.63 | 12.32 | 7.69 | 8.52 | 10.41 | 9.50 | ✅ AA (D/A AAA) |
| Amber | 5.87 | 5.46 | 12.07 | 9.80 | 11.03 | 10.54 | 12.30 | ✅ AA (D/A AAA) |
| Mint | 6.00 | 5.58 | 11.40 | 9.09 | 10.62 | 9.93 | 11.84 | ✅ AA (D/A AAA) |
| Arctic | 6.32 | 5.87 | 11.69 | 9.29 | 10.83 | 10.15 | 12.07 | ✅ AA (D/A AAA) |
| Citrus | 6.12 | 5.69 | 11.73 | 9.78 | 11.37 | 10.40 | 12.67 | ✅ AA (D/A AAA) |
| Monochrome | 9.69 | 9.01 | 13.77 | 11.42 | 11.95 | 11.16 | 13.32 | ✅ AAA ทั้งหมด |
| Coral Reef | 5.66 | 5.26 | 11.37 | 7.71 | 8.53 | 10.36 | 9.51 | ✅ AA (D/A AAA) |
| Aurora | 6.17 | 5.74 | 11.79 | 9.38 | 10.75 | 10.22 | 11.98 | ✅ AA (D/A AAA) |

---

## 4. กฎการนำไปใช้ใน Compose (`Theme.kt`)

1. ใช้ `MaterialTheme.colorScheme` สำหรับ token มาตรฐาน M3 และ `LocalTrueSeekrColors.current` สำหรับ `success`, `warning`, `seekLine`, `dockSurface`
2. **ห้ามใช้ gradient ตกแต่ง** ใน Hero / Card / Navbar — แยกชั้นด้วยโทนพื้นผิว (`background → surface → surfaceContainer → surfaceContainerHigh`) และ hairline border 1dp (`outlineVariant`)
3. **Typography floor:** ห้ามต่ำกว่า `11.sp` (`labelSmall`), เนื้อหาหลัก `14.sp–15.sp` (`bodyMedium` / `bodyLarge`), ตัวเลข/ชื่อไฟล์ใน Process Center & Report ใช้ `JetBrainsMonoFamily` (`fontFeatureSettings = "tnum"`)
4. **Live Theme Preview:** หน้า Theme Preset ใน Settings แสดงตัวอย่างสด (Address Bar, Card, Primary Button, Settings Row, 6-Button Navbar) และ apply จริงเมื่อผู้ใช้กด **"ใช้ธีมนี้"** พร้อม Circular Reveal จากจุดแตะ (ปิด reveal เมื่อ `Reduced Motion = true`)
