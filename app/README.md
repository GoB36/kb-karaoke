# KB Karaoke App Module (`com.kb.karaoke`)

โมดูลแอปพลิเคชัน Android หลักสำหรับ **KB Karaoke**

## สถาปัตยกรรมโค้ด
- `model/`
  - `SongItem.kt` — โครงสร้างข้อมูลเพลง (รองรับทั้งไฟล์ในเครื่อง `LOCAL` และ `WEBDAV`) พร้อมตัวแยกชื่อเพลง/ศิลปิน
  - `NasConfig.kt` — โครงสร้างการตั้งค่าเชื่อมต่อ NAS / WebDAV (URL, Username, Password, Root Path)
- `storage/`
  - `SongRepository.kt` — จัดเก็บคลังเพลงและค่าคอนฟิกลง `SharedPreferences` แบบถาวร (ไม่มีวันหมดอายุ)
  - `LocalScanner.kt` — สแกนไฟล์วิดีโอ/เพลงในโฟลเดอร์เครื่องหรือ USB ผ่าน Storage Access Framework (`DocumentFile`)
- `network/`
  - `WebDavClient.kt` — สแกนรายการไฟล์และโฟลเดอร์ย่อยจาก NAS / WebDAV ด้วยเมธอด `PROPFIND` ผ่าน `OkHttp`
  - `LocalAuthProxy.kt` — Local HTTP Proxy (`127.0.0.1`) สำหรับส่งต่อ `Range` และ Basic Auth ให้ LibVLC เล่นและ Seek วิดีโอจาก NAS ได้
- `player/`
  - `KaraokePlayerManager.kt` — ตัวจัดการ LibVLC 3.6.0 สำหรับเล่นวิดีโอ, สลับช่องเสียงร้อง (`Stereo` / `Left` / `Right`), เลือก Audio Track และปรับสัดส่วนภาพ
- `ui/`
  - `MainActivity.kt` — หน้าจอหลัก (รองรับมือถือ แท็บเล็ต แนวตั้ง/แนวนอน และ Android TV)
  - `SongAdapter.kt` — Adapter สำหรับแสดงรายการคลังเพลงและคิวเพลง
