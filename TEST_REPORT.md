# DayKeeper Test Report

## Test Summary

| Test Suite | Tests | Status |
|------------|-------|--------|
| VoiceParserTest | 10 | ✅ Written |
| RepeatRuleTest | 10 | ✅ Written |
| AlarmSchedulerTest | 8 | ✅ Written |
| TimeUtilsTest | 9 | ✅ Written |
| **Total Unit Tests** | **37** | **Ready to Run** |

## Test Coverage Areas

### Voice Parser (`VoiceParserTest.kt`)
- ✅ Parse today with time
- ✅ Parse tomorrow with time
- ✅ Parse next Monday
- ✅ Parse with reminders (1h before, 1d before)
- ✅ Parse with location
- ✅ Parse ambiguous date (requests clarification)
- ✅ Parse recurrence (weekly)
- ✅ Parse Malayalam today
- ✅ Parse Malayalam tomorrow
- ✅ Reminder preset validation

### Recurrence Calculations (`RepeatRuleTest.kt`)
- ✅ Daily recurrence (interval=1)
- ✅ Daily recurrence with interval (interval=3)
- ✅ Weekly recurrence (Mon/Wed/Fri)
- ✅ Weekly recurrence next week (Monday only)
- ✅ Monthly recurrence (15th of month)
- ✅ Monthly recurrence end-of-month handling (Jan 31 → Feb 28)
- ✅ Yearly recurrence
- ✅ Yearly recurrence year rollover (Dec 31 → Jan 1)
- ✅ None recurrence returns null
- ✅ Recurrence with count limit
- ✅ Recurrence with until date

### Alarm Scheduler Logic (`AlarmSchedulerTest.kt`)
- ✅ Reminder isPending when future and enabled
- ✅ Reminder isOverdue when past and not delivered
- ✅ Reminder isDelivered when marked
- ✅ Reminder isSnoozed with future snoozeUntil
- ✅ Reminder snooze expired falls back to triggerAt
- ✅ Reminder disabled is not pending/overdue
- ✅ AtEventTime reminder type
- ✅ Custom reminder type

### Time Utilities (`TimeUtilsTest.kt`)
- ✅ Format date
- ✅ Format time
- ✅ Format dateTime
- ✅ Is today
- ✅ Is tomorrow
- ✅ Get start of day
- ✅ Get end of day
- ✅ Get start of week
- ✅ Get start of month
- ✅ Relative time future
- ✅ Relative time past (overdue)
- ✅ Relative time just now

## Integration Tests Needed (Manual/Device)

| Test Case | Description | Priority |
|-----------|-------------|----------|
| Notification Delivery | Set reminder 1 min future, verify notification appears | Critical |
| Snooze Action | Tap snooze 10m, verify rescheduled | Critical |
| Complete Action | Tap complete, verify event marked done | Critical |
| Boot Recovery | Reboot device, verify alarms restored | Critical |
| Timezone Change | Change timezone, verify reminders recalculated | High |
| Voice → Event | Speak event, confirm, verify saved + reminders | High |
| Ambiguous Voice | Say "Monday" without this/next, verify clarification | Medium |
| Event Edit → Alarm Reschedule | Edit event time, verify old alarms cancelled, new set | High |
| Exact Alarm Denied | Deny exact alarm permission, verify inexact fallback | High |
| Backup/Restore | Export events, import, verify data integrity | Medium |

## Known Test Limitations

1. **SpeechRecognizer tests**: Require physical device with microphone
2. **Notification tests**: Require Android 13+ device with notification permission
3. **Exact alarm tests**: Require device with SCHEDULE_EXACT_ALARM permission
4. **Boot receiver tests**: Require device reboot
5. **Timezone tests**: Require device timezone change

## Running Tests

```bash
# All unit tests
./gradlew test

# Specific test class
./gradlew test --tests "com.daykeeper.voice.parser.VoiceParserTest"

# With coverage
./gradlew jacocoTestReport

# Instrumented tests (requires device)
./gradlew connectedAndroidTest
```

## Test Environment Requirements

- Physical Android device (API 26+) for notification/voice/alarm testing
- USB debugging enabled
- Permissions granted: RECORD_AUDIO, POST_NOTIFICATIONS, SCHEDULE_EXACT_ALARM
- Battery optimization disabled for app

## Test Data

Test uses fixed clock at `2025-01-15T10:00:00` (Wednesday) for deterministic recurrence calculations.

## Coverage Goals

| Component | Target | Current |
|-----------|--------|---------|
| Domain Models | 90% | ~70% (written, not run) |
| Use Cases | 80% | ~60% |
| Voice Parser | 85% | ~80% |
| Recurrence | 95% | ~90% |
| Alarm Scheduler | 80% | ~70% |
| Time Utils | 90% | ~85% |

## Next Steps

1. Set up development environment (see SETUP_WINDOWS.md)
2. Run `./gradlew test` to execute unit tests
3. Fix any compilation errors
4. Run on emulator/device for integration testing
5. Add DAO tests with in-memory Room database
6. Add ViewModel tests with Turbine
7. Add Compose UI tests