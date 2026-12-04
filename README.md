# KB Karaoke

แอปพลิเคชันคาราโอเกะสำหรับ Android (มือถือ, แท็บเล็ต และ Android TV) พัฒนาด้วย Native Kotlin + LibVLC ใช้งานได้ฟรี 100% **ไม่มีการล็อกวันใช้งาน ไม่มีโฆษณา และไม่มีระบบจำกัดสิทธิ์**

## ฟีเจอร์หลัก
- **เล่นวิดีโอและเพลงคาราโอเกะหลากหลายนามสกุล** (`.mp4`, `.mkv`, `.avi`, `.mov`, `.mpg`, `.dat`, `.vob`, `.webm`, `.ts`, `.mp3`, `.m4a`, `.wav`) ด้วยเอนจิน LibVLC 3.6.0
- **สลับช่องเสียงร้องคาราโอเกะ:** `Stereo` / `ซ้าย (Left)` / `ขวา (Right)` และเลือก `Audio Track` ได้ทันที
- **ปรับสัดส่วนภาพ 3 แบบ:** `พอดีจอ (Fit)` / `ขยายเต็มพื้นที่ (Crop)` / `ยืดเต็มจอ (Stretch)` พร้อมโหมด **เต็มจอ (Fullscreen)**
- **รองรับแหล่งเพลง 2 รูปแบบ:**
  - **โฟลเดอร์ในเครื่อง / USB Storage** ผ่าน Storage Access Framework (Android 6–15)
  - **NAS / WebDAV / HTTP Server** ในวง LAN พร้อม Proxy สตรีมและเลื่อนเวลาเล่น (Seek) ได้
- **ระบบคลังเพลงและคิวเพลง:** ค้นหาชื่อเพลง/ศิลปินแบบเรียลไทม์, เพิ่มลงคิว, เล่นเพลงถัดไปอัตโนมัติ, จัดลำดับคิว
- **หน้าจอ Responsive & Android TV:** แนวตั้ง (วิดีโอบน-คลังล่าง), แนวนอน (วิดีโอซ้าย-คลังขวา), รองรับปุ่ม D-pad บน Android TV

## โครงสร้างโปรเจกต์
- [`app/`](app/README.md) — โมดูลหลักของแอป Android (`com.kb.karaoke`)
- [`.github/workflows/build.yml`](.github/workflows/build.yml) — GitHub Actions สำหรับ Build ไฟล์ `.apk` อัตโนมัติ

## วิธี Build เป็นไฟล์ `.apk`
### วิธีที่ 1: ผ่าน GitHub Actions (ไม่ต้องใช้คอมพิวเตอร์)
1. สร้าง Repository บน GitHub แล้วอัปโหลดโฟลเดอร์ `kb-karaoke` ขึ้นไป
2. เข้าแท็บ **Actions** บน GitHub แล้วรันเวิร์กโฟลว์ **Build KB Karaoke APK**
3. เมื่อเสร็จสิ้น ดาวน์โหลดไฟล์ `KB-Karaoke-debug.apk` จากส่วน **Artifacts** มาติดตั้งบน Android ได้ทันที

### วิธีที่ 2: ผ่าน Android Studio (บนคอมพิวเตอร์)
1. เปิดโฟลเดอร์ `kb-karaoke` ใน Android Studio
2. รอ Gradle Sync เสร็จ แล้วเลือก **Build > Build Bundle(s) / APK(s) > Build APK(s)**
