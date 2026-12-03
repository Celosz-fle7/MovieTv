# MovieTv UI Character Polish Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:executing-plans` or `superpowers:subagent-driven-development` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Memberikan karakter visual yang kuat, modern, dan tidak monoton pada UI Mobile & TV (Navbar Atas, Navbar Bawah, Home, Profile, Pengaturan, dan Player) tanpa merusak sistem tema/warna yang sudah ada di Pengaturan.

**Architecture:** Memoles komponen UI yang sudah terisolasi per zone (`features/mobile/*Zone.kt` dan `features/tv/*Zone.kt` + `*SubZone.kt`) serta komponen kartu bersama (`MediaCardComponents.kt`). Fokus pada hierarki tipografi, surface layering, spacing, dan interaksi focus/press yang adaptif untuk layar landscape maupun vertical.

**Tech Stack:** Kotlin, Jetpack Compose (Mobile & TV), Android Gradle.

## Global Constraints
- Pertahankan sistem tema & style warna yang sudah ada di Pengaturan (jangan hardcode warna yang memutus tema dinamis).
- Jaga isolasi per zone (`*Zone.kt` / `*SubZone.kt`); jangan campurkan logic antar zone.
- Mendukung orientasi layar vertical dan landscape dengan safe-area & proporsi yang rapi.
- Verifikasi build (`./gradlew assembleDebug` atau compile check) setelah setiap perubahan besar.

---

### Task 1: Shared Tokens & Media Card Polish
**Files:**
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/common/MediaCardComponents.kt`
- [ ] Audit komponen kartu bersama (poster vertical, kartu landscape continue watching, badge provider, focus/press state).
- [ ] Tingkatkan kontras tipografi (judul tegas, metadata muted dengan pemisah titik/pill tipis) dan tambahkan hairline border / focus scale yang konsisten.
- [ ] Pastikan kartu adaptif untuk grid/rail di layar vertical maupun landscape.

### Task 2: Navbar Atas & Navbar Bawah (Mobile & TV)
**Files:**
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/MainActivity.kt` (atau shell navigation terkait)
- [ ] Poles Navbar Atas menjadi compact/floating dengan brand/provider switcher di kiri dan quick actions di kanan.
- [ ] Poles Navbar Bawah (Mobile) menjadi floating pill / sleek dock dengan active indicator yang tegas dan safe-area rapi untuk vertical & landscape.

### Task 3: Tampilan Home (Mobile & TV)
**Files:**
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/mobile/home/MobileHomeZone.kt`
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/tv/hero/TvHeroZone.kt`
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/tv/continuewatching/TvContinueWatchingZone.kt`
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/tv/recommended/TvRecommendedZone.kt`
- [ ] Poles Hero Section (scrim bertahap, posisi judul & CTA Play/Detail di area bawah hero, provider/genre pill ringkas).
- [ ] Variasikan ritme rail (Continue Watching landscape + progress bar tipis; katalog reguler poster vertical).

### Task 4: Profile & Pengaturan (Mobile & TV)
**Files:**
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/mobile/profile/MobileProfileZone.kt`
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/tv/profile/TvProfileZone.kt` (+ sub-zones terkait bila perlu)
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/mobile/settings/MobileSettingsZone.kt`
- [ ] Poles Profile dengan identity header yang kuat (avatar, status/provider aktif, quick stats) terpisah jelas dari history/MyList.
- [ ] Ubah Pengaturan menjadi grouped sections (panel/kartu terkelompok: Tampilan & Layar, Provider/API, Player, Sistem) yang rapi di vertical & landscape.

### Task 5: Player Overlay (Mobile & TV)
**Files:**
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/mobile/player/MobilePlayerZone.kt`
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/tv/player/TvPlayerZone.kt`
- Inspect & Modify: `app/src/main/java/com/nobuzero/stream/features/tv/player/controlbar/PlayerControlBarSubZone.kt`
- [ ] Rapikan control overlay dengan scrim halus, kontrol utama bersih di tengah/bawah, dan kontrol sekunder (Quality, Subtitle, Audio, Mirror/Aspect Ratio) terkelompok rapi tanpa menutupi video.

### Task 6: Final Verification
- [ ] Jalankan build/compile check (`./gradlew assembleDebug` atau task check yang tersedia) dan pastikan tidak ada error kompilasi atau regresi.
