# Kuttappi AI

**Latest Version:** `v2.6.1` (`versionCode = 25`) — [Download APK](https://github.com/sougandhhhhh/Kuttappi-AI/releases/tag/v2.6.1)

A Malayalam voice-first personal scheduling assistant for Android, designed to be fast, reliable, and effortless for everyday family use across phones and tablets.

---

## Features

### Voice-First AI Assistant (Home)
- **Walkie-talkie hold-to-talk:** Press and hold to speak naturally; release to hear Kuttappi reply in Malayalam.
- **Native Malayalam, Manglish & Code-Switching:** Understands everyday spoken Malayalam, Malabar/Kozhikode & Kerala dialects, fraction slang (`അര` / `:30`, `കാൽ` / `:15`, `മുക്കാൽ` / `:45`), and time-of-day cues (`രാവിലെ`, `ഉച്ചയ്ക്ക്`, `വൈകിട്ട്`, `രാത്രി`).
- **Always-Malayalam Voice Replies:** Responds concisely in natural Malayalam in both English and Malayalam UI modes.
- **Confirmation Before Action:** Never saves, updates, or deletes without explicit user confirmation:
  - **Create / Edit:** Repeats date, event name, time, location, and alert details before saving.
  - **Delete (Single):** Confirms only the **time and event name**.
  - **Delete (Multiple):** Confirms only the **event names**.
  - **Delete (Timeline):** Summarizes only the **timeline** (e.g. everything left today, today, tomorrow, today & tomorrow, or a specific date).
- **Animated Mascot States:** Dedicated reactions for Idle, Listening, Processing, Speaking, Success (3s), and Error.

### Manual Add / Edit Event
- Clean single-form event creation and editing with title, date, time, required location, and **Alert Details** (`No / Yes` | `വേണ്ട / വേണം` toggles for Alarm and Notification).
- Presets for `10`, `20`, and `30` minutes before the event, plus a custom digital timer (defaults to 1 hour before and cannot exceed event time).
- Preserves previously saved alert timings when editing and includes an **Unsave Event** option.

### Calendar & Upcoming
- **Monthly Calendar:** Swipe left/right between months, upcoming-first sorting, dimmed `Ended` / `കഴിഞ്ഞു` badges for past events, and direct Edit/Delete controls.
- **Upcoming:** Chronological agenda with `TODAY` and `TOMORROW` headers, timeframe filter dropdown (default: next 7 days), and Alarm/Notification status badges.
- **Tablet & Phone Responsive:** Flexible date badges (`25 / DEC`) and layouts that scale cleanly across phone, tablet, and font sizes.
- **Portrait Locked:** Always stays in vertical orientation.

### Reliable Alarms & Notifications
- Full-screen ringing `AlarmRingActivity` that wakes the screen even over other apps or while locked.
- Respects silent/vibrate mode (shows the alarm popup without sound when muted).
- Sleek compact custom notification layout with app logo, event name, location, and time.
- Exact alarms via `AlarmManager`, reboot recovery (`BOOT_COMPLETED`), and timezone/clock change handling.

### Live 4-Device Sync & Auto-Updates
- **Offline-First + Live Cloud Sync:** Local **Room** database synced across devices via **Neon Postgres** serverless function (`kuttappisync`).
- **In-App Updater:** Checks GitHub Releases on resume and notifies users when a newer APK is available.
- **Bilingual & Themeable:** Light theme default, English UI default (navbar always English), instant English ↔ Malayalam toggle with dynamic event translation, and Dark mode toggle.

---

## Two-Set Gemini AI Architecture

All models share the same canonical versioned instructions (`KuttappiInstructions.kt`, `kuttappi-ml-gemini-v2.0`) with independent failover and exponential backoff:

| Role | Primary Set | Fallback Set |
|------|-------------|--------------|
| Live Voice Conversation | `gemini-4-live` | `gemini-3.8-live` |
| Structured Reasoning | `gemini-3.5-flash-lite` | `gemini-3.1-flash-lite` |
| Safety Net (Reasoning) | `gemini-3-flash-preview` | — |

---

## Tech Stack

| Component | Technology |
|-----------|------------|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Architecture | MVVM + Clean Architecture + Hilt |
| Local Storage | Room + SQLite |
| Cloud Sync | Neon Postgres + Neon Functions |
| AI | Google Gemini API (Two-Set routing) |
| Voice Output | Android `TextToSpeech` (Malayalam) |
| Scheduling | `AlarmManager` + `NotificationManager` + `WorkManager` |
| Updates | GitHub Releases API |
| Build | Gradle Kotlin DSL |

---

## Local Setup

1. **Prerequisites:** JDK 17+, Android SDK API 34+, Android Studio.
2. **Configure `local.properties`** (never commit this file):
   ```properties
   sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
   gemini.api.key=YOUR_GEMINI_API_KEY
   kuttappi.sync.url=YOUR_NEON_FUNCTION_URL
   kuttappi.sync.token=YOUR_SYNC_TOKEN
   ```
3. **Build APK:**
   ```powershell
   .\gradlew.bat :app:assembleDebug --no-daemon --console=plain
   ```
   Output: `app/build/outputs/apk/debug/app-debug.apk`

> **Security Note:** Never hardcode or commit API keys, sync tokens, or database URLs. Keep local credentials in untracked `local.properties`. For public production distribution, issue short-lived tokens from a backend proxy.

---

## Recent Releases

| Version | Highlights |
|---------|------------|
| **v2.6.1** (`25`) | Concise voice delete confirmations (single: time + name; multi: names only; timeline: timeline only) & bulk/timeline deletion with Neon sync. |
| **v2.6.0** (`24`) | Removed intro subtitle, switched intro wordmark to geometric sans-serif with normal spacing, responsive intro scaling, and tablet-safe `25 / DEC` date badges. |
| **v2.5.0** (`23`) | Clock-app alarm wake lock, silent/vibrate mode respect (popup without sound), compact custom notification layout, and concise greeting replies. |
| **v2.4.0** (`22`) | Voice-mode event editing and deletion with repeat-back confirmation and live Neon sync. |
| **v2.3.0** (`21`) | Sleek 3s intro animation, Calendar upcoming-first sorting with `Ended` badges, and Upcoming `TODAY` / `TOMORROW` headers. |
| **v2.2.0** (`20`) | Two-Set Gemini AI architecture (`gemini-4-live` / `gemini-3.5-flash-lite` + fallback set) with independent failover. |
| **v2.1.x** | Full spoken Malayalam month names, `ഒരു മണി`, redesigned event cards, Edit Event flow, and exact reaction matching. |
| **v2.0.0** | Migrated from Groq to Gemini-only AI architecture. |

---

## License

Proprietary — Personal family use.
