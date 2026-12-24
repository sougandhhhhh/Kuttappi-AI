# DayKeeper - Personal Event & Reminder Assistant

A production-quality, offline-first Android application for personal event and reminder management. Built for a single busy user with voice input, reliable notifications, and a calm, accessible design.

## Features

### Core Features
- **Home Dashboard**: Today's events, next upcoming event, overdue reminders
- **Event Management**: Create, edit, delete events with title, date/time, location, notes, categories
- **Recurring Events**: Daily, weekly, monthly, yearly with custom rules
- **Multiple Reminders**: Per-event reminders with presets (at event, 15m, 1h, 1d, 1w before)
- **Calendar Views**: Month and week views with event indicators

### Voice Assistant
- **Speech Recognition**: Android SpeechRecognizer with English (en-US, en-IN) and Malayalam (ml-IN) support
- **Natural Language Parsing**: Extracts title, date, time, location, reminders from speech
- **Relative Date Resolution**: "today", "tomorrow", "next Monday", "in 3 days"
- **Confirmation Flow**: Review and edit parsed fields before saving
- **Offline-First**: Works without internet where device supports offline recognition

### Reminder Engine
- **AlarmManager**: Exact alarms for precise timing where permission allows
- **Fallback**: Inexact alarms when exact permission denied
- **Boot Recovery**: Restores all alarms after device restart
- **Timezone Handling**: Recalculates reminders on timezone/clock changes
- **Snooze/Complete/Dismiss**: Rich notification actions
- **Diagnostics**: Permission status and delivery health checks

### Data & Privacy
- **Offline-First**: All data stored locally in Room database
- **No Login Required**: No accounts, no cloud sync required
- **Backup/Restore**: Export/import to JSON with validation
- **Encrypted Backup**: Optional AES-256 encryption for backups

### Accessibility & Design
- **Large Touch Targets**: 52-60dp minimum
- **Readable Text**: 16-18sp body text, scalable
- **High Contrast**: WCAG AA compliant colors
- **TalkBack Support**: Full screen reader compatibility
- **Light/Dark Themes**: System-aware with manual override
- **Calm Minimal Design**: Navy/blue accent, no distracting animations

## Tech Stack

| Component | Technology |
|-----------|------------|
| Language | Kotlin 2.0 |
| UI | Jetpack Compose + Material 3 |
| Architecture | MVVM + Repository + Clean Architecture |
| Database | Room + SQLite |
| Preferences | DataStore (Preferences) |
| DI | Hilt |
| Async | Coroutines + Flow |
| Voice | Android SpeechRecognizer |
| Reminders | AlarmManager + NotificationManager |
| Background | WorkManager (deferrable only) |
| Build | Gradle Kotlin DSL |
| Testing | JUnit, Turbine, Robolectric, Compose Testing |

## Requirements

- Android 8.0 (API 26) or higher
- Microphone permission for voice input
- Notification permission (Android 13+)
- Exact alarm permission for precise reminders

## Building the Project

### Prerequisites

1. **JDK 17+** (Eclipse Temurin or Microsoft Build of OpenJDK)
2. **Android Studio** (latest stable) with Android SDK
3. **Android SDK** API 34 + Build Tools 34.0.0

### Setup

```bash
# Clone the repository
git clone <repository-url>
cd DayKeeper

# Set environment variables (Windows PowerShell)
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.x.x-hotspot"
$env:ANDROID_HOME = "C:\Users\<username>\AppData\Local\Android\Sdk"

# Build debug APK
./gradlew assembleDebug

# Run tests
./gradlew test

# Build release APK (requires signing config)
./gradlew assembleRelease
```

### Android Studio

1. Open project in Android Studio
2. Wait for Gradle sync
3. Create/Select emulator (Pixel 8 API 34 recommended)
4. Run `app` configuration

### Physical Device Testing (Recommended for Notifications)

1. Enable Developer Options → USB Debugging
2. Connect via USB
3. Select device in Android Studio
4. Grant all requested permissions
5. Test notifications, alarms, voice input

## Project Structure

```
app/src/main/java/com/daykeeper/
├── DayKeeperApplication.kt          # Hilt Application
├── data/
│   ├── local/
│   │   ├── dao/                     # Room DAOs
│   │   ├── entity/                  # Room Entities
│   │   ├── converter/               # Type Converters
│   │   └── DayKeeperDatabase.kt     # Room Database
│   ├── repository/                  # Repository Implementations
│   └── remote/                      # Future: Cloud sync
├── domain/
│   ├── model/                       # Domain Models (Event, Category, Reminder, RepeatRule)
│   ├── repository/                  # Repository Interfaces
│   └── usecase/                     # Use Cases
├── reminder/
│   ├── scheduler/                   # AlarmManager scheduling
│   ├── notification/                # Notification building
│   └── receiver/                    # Broadcast Receivers
├── voice/
│   ├── recognition/                 # SpeechRecognizer wrapper
│   └── parser/                      # Natural language parsing
├── ui/
│   ├── home/                        # Home dashboard
│   ├── calendar/                    # Month/Week calendar
│   ├── event/                       # Event form
│   ├── voice/                       # Voice assistant
│   ├── reminder/                    # Reminder management
│   ├── settings/                    # Settings
│   ├── common/                      # Shared UI components
│   └── theme/                       # Material3 theming
├── util/                            # Utilities (Time, Preferences)
└── di/                              # Hilt Modules
```

## Key Implementation Details

### Alarm Scheduling Strategy

```kotlin
// Exact alarms for:
// - At-event-time reminders
// - Reminders within 1 hour
// Inexact fallback (setWindow) for:
// - Other reminders
// - When exact permission denied
```

### Voice Parsing Pipeline

1. SpeechRecognizer → transcript
2. VoiceParser → ParsedEventFields (title, date, time, location, reminders, etc.)
3. Ambiguity detection → clarification prompts
4. Confirmation screen → editable fields
5. Save → Event + Reminders → AlarmManager

### Recurrence Calculation

- `RepeatRule` sealed class with Daily/Weekly/Monthly/Yearly variants
- `getNextOccurrence(after: Instant)` computes next occurrence
- Handles month-end dates, leap years, timezone changes
- Count/until limits supported

### Timezone Handling

- All timestamps stored as UTC `Instant`
- Display converted to device timezone
- `TIMEZONE_CHANGED` broadcast triggers alarm reschedule
- `DATE_CHANGED` / `TIME_SET` also handled

## Testing

```bash
# Unit tests
./gradlew test

# Instrumented tests (requires device/emulator)
./gradlew connectedAndroidTest

# Specific test class
./gradlew test --tests "com.daykeeper.voice.parser.VoiceParserTest"

# With coverage
./gradlew jacocoTestReport
```

### Test Coverage Areas

- Voice parsing (English/Malayalam)
- Recurrence calculations
- Reminder scheduling logic
- Timezone shift handling
- Database persistence
- Notification workflows

## Known Limitations

| Limitation | Mitigation |
|------------|------------|
| Exact alarm permission may be denied | Inexact fallback + diagnostics screen |
| Offline speech recognition not on all devices | Graceful degradation to online-only |
| Manufacturer battery optimization kills alarms | Guidance screen + WorkManager backup checks |
| Malayalam speech recognition accuracy varies | Manual entry always available |
| No cloud sync in v1 | Export/import for manual backup |

## Future Enhancements

- Google Calendar sync (optional)
- Encrypted cloud backup
- Morning briefing notification
- Natural language event editing
- Widget for home screen
- Wear OS companion

## License

Proprietary - Personal use only

## Support

For issues or questions, check the diagnostics screen in Settings or review the implementation progress in `IMPLEMENTATION_PROGRESS.md`.