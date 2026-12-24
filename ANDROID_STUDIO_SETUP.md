# Android Studio Setup & DayKeeper Test Guide

Complete setup from zero to testing DayKeeper on your laptop with scrcpy.

---

## 📥 Step 1: Install Android Studio (5-10 min)

### Download
1. Go to: **https://developer.android.com/studio**
2. Click **"Download Android Studio"** (Windows 64-bit)
3. Run the installer (`android-studio-2024.x.x.x.x-windows.exe`)

### Installation Wizard
```
☑ Standard Install
☑ Android SDK (API 34)
☑ Android SDK Platform-Tools
☑ Android Emulator
☑ Android SDK Build-Tools 34.0.0
☐ Performance (Intel HAXM) - optional if using AMD
```
- **Install Location**: Default `C:\Program Files\Android\Android Studio`
- **SDK Location**: Default `C:\Users\<username>\AppData\Local\Android\Sdk`

### First Launch
1. Open Android Studio
2. **"Do not import settings"** → OK
2. **Standard Setup** → Next
3. **UI Theme**: Darcula (dark) or Light
4. **Verify Settings** → Finish
5. **Downloads** - wait for SDK components to finish

---

## ☕ Step 2: Install JDK 17 (Required for AGP 8.x)

### Option A: Via Android Studio (Easiest)
```
File → Settings → Build, Execution, Deployment → Build Tools → Gradle
Gradle JDK: "Download JDK" → Select "17" → Eclipse Temurin
```

### Option B: Manual (If Option A fails)
1. Download: https://adoptium.net/temurin/releases/?version=17
2. Windows x64 → JDK → .msi installer
3. Run installer

### Set JAVA_HOME (PowerShell as Admin)
```powershell
# Find actual path first:
dir "C:\Program Files\Eclipse Adoptium\jdk-17*"

# Set permanently (replace with your actual path)
[Environment]::SetEnvironmentVariable("JAVA_HOME", "C:\Program Files\Eclipse Adoptium\jdk-17.0.12+7-hotspot", "User")

# Verify
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.12+7-hotspot"
java -version
# Should show: openjdk version "17.0.12"
```

---

## 📱 Step 3: Configure Android SDK

### In Android Studio
```
Tools → SDK Manager → SDK Platforms
☑ Android 14.0 (API 34) - "Android SDK Platform 34"
☑ Android 13.0 (API 33) - optional for testing

SDK Tools tab:
☑ Android SDK Build-Tools 34.0.0
☑ Android Emulator
☑ Android SDK Platform-Tools
☑ Android SDK Command-line Tools (latest)
☑ Google Play Services (for emulator)
```
Click **Apply** → **OK** → Wait for download.

### Set ANDROID_HOME (PowerShell as Admin)
```powershell
[Environment]::SetEnvironmentVariable("ANDROID_HOME", "$env:LOCALAPPDATA\Android\Sdk", "User")
[Environment]::SetEnvironmentVariable("PATH", $env:PATH + ";$env:LOCALAPPDATA\Android\Sdk\platform-tools;$env:LOCALAPPDATA\Android\Sdk\emulator;$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin", "User")

# Verify
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
adb version
# Should show: Android Debug Bridge version 1.0.41
```

---

## 📂 Step 4: Open DayKeeper Project

### In Android Studio
```
File → Open → Navigate to: C:\Users\kpsou\OneDrive\Desktop\myAchan
→ Select folder → OK
```

### Wait for Gradle Sync
- Bottom right: "Gradle Sync" → Wait for completion (1-3 min first time)
- If prompted: "Trust Project" → Trust
- If SDK missing: Click "Install missing SDK" links

### Verify Build
```powershell
# In Android Studio Terminal (bottom tab)
./gradlew tasks --all | Select-String "assembleDebug"
# Should show: assembleDebug - Assembles a debug build
```

---

## 📱 Step 5: Create Emulator (Optional - for automated tests)

```
Tools → Device Manager → Create Device
→ Phone → Pixel 8 (or Pixel 7)
→ Next
→ System Image: "TiramisuPrivacySandbox" (API 34, Google APIs) → Download → Finish
→ Next → Finish
→ Play button ▶ to launch
```

---

## 🔌 Step 6: Connect Physical Phone (Required for Alarms/Voice/Notifications)

### On Phone:
1. **Settings → About Phone → Tap "Build Number" 7 times** → "Developer mode enabled"
2. **Settings → System → Developer Options → ON**
3. **Enable:**
   - ✅ **USB Debugging**
   - ✅ **Install via USB** (Xiaomi/Oppo/Vivo/Realme)
   - ✅ **USB Debugging (Security settings)** → OFF (Xiaomi/Redmi/POCO only)

### Connect via USB
```powershell
# Use good USB cable (data + charge, not charge-only)
# On phone: "Allow USB debugging?" → ✅ Always allow → OK

adb devices
# Should show: <serial>    device
```

---

## 🏗 Step 7: Build & Install DayKeeper

### In Android Studio Terminal
```powershell
cd C:\Users\kpsou\OneDrive\Desktop\myAchan

# Clean build
./gradlew clean

# Build debug APK
./gradlew assembleDebug

# Install on connected device
./gradlew installDebug
```

### Verify Installation
```powershell
# Check package installed
adb shell pm list packages | Select-String daykeeper
# Should show: package:com.daykeeper.debug

# Grant permissions
adb shell pm grant com.daykeeper.debug android.permission.RECORD_AUDIO
adb shell pm grant com.daykeeper.debug android.permission.POST_NOTIFICATIONS
adb shell pm grant com.daykeeper.debug android.permission.SCHEDULE_EXACT_ALARM
adb shell pm grant com.daykeeper.debug android.permission.RECEIVE_BOOT_COMPLETED
```

---

## 🖥 Step 8: Setup scrcpy (Laptop Mirroring)

```powershell
# Download scrcpy
Invoke-WebRequest -Uri "https://github.com/Genymobile/scrcpy/releases/download/v2.7/scrcpy-win64-v2.7.zip" -OutFile "scrcpy.zip"

# Extract
Expand-Archive scrcpy.zip -DestinationPath C:\Tools\scrcpy -Force

# Add to PATH
$env:PATH += ";C:\Tools\scrcpy"

# Test
scrcpy --version
```

---

## 🚀 Step 9: LAUNCH & TEST

### Terminal 1: Start scrcpy
```powershell
scrcpy --stay-awake --window-title "DayKeeper Test" --max-fps 60 --video-bit-rate 8M --show-touches
```
**Your phone screen appears on laptop.**

### Terminal 2: Monitor Logs (Optional)
```powershell
adb logcat | Select-String "DayKeeper"
```

---

## ✅ Step 10: Test DayKeeper Features

### On Mirrored Screen (scrcpy window):

#### Test 1: Voice Assistant 🎤
1. Tap **Voice** tab (bottom nav, 3rd icon)
2. Tap big **Microphone** button
3. Speak clearly: **"Meeting with Ravi next Monday at 10 AM. Remind me 1 hour before."**
4. Watch: Transcript → Confirmation Screen → Edit if needed → **Save Event**
5. Verify: Event appears on **Home** tab

#### Test 2: Manual Event Creation 📝
1. **Home** → Tap **Add Event** (blue FAB)
2. Fill:
   - Title: "Doctor Appointment"
   - Date: Tomorrow
   - Time: 2:00 PM
   - Category: Medical (red)
   - Reminders: "1 hour before" + "1 day before"
3. **Save** → Verify on Home screen

#### Test 3: Notification & Alarm ⏰
1. Create event: **"Test Alarm"** at **1 minute from now**
2. Add reminder: **"At event time"**
3. Save → Wait 1 minute
4. Verify notification appears on scrcpy
5. Test actions: **Snooze 10m**, **Complete**, **Dismiss**

#### Test 4: Calendar 📅
1. Tap **Calendar** tab (2nd icon)
2. Navigate months with arrows
3. Tap day with events → See event list
4. Tap event → Opens edit form

#### Test 5: Reminders Management 🔔
1. Tap **Reminders** tab (4th icon)
2. Tabs: Pending / Overdue / Snoozed / Done
2. Test snooze/complete on any reminder

#### Test 6: Settings ⚙️
1. Tap **Settings** tab (5th icon)
2. Toggle Theme: Light/Dark/System
3. Change Text Size: 150%
4. **Diagnostics** → Run Diagnostics → Check permissions

---

## 🔄 Advanced Tests

### Boot Recovery Test
```powershell
# 1. Create event with reminder 5 min future
# 2. Reboot phone:
adb reboot
# 3. Wait for boot, scrcpy reconnects
# 4. Verify reminder still fires
```

### Timezone Test
1. Set reminder for tomorrow 10 AM
2. Phone: Settings → Date/Time → Change timezone
3. Verify reminder recalculates

### Exact Alarm Permission
```powershell
# If notifications delayed, check:
adb shell dumpsys alarm | Select-String daykeeper
# Open exact alarm settings:
adb shell am start -a android.settings.REQUEST_SCHEDULE_EXACT_ALARM -d package:com.daykeeper.debug
```

---

## 🐛 Troubleshooting

| Issue | Fix |
|-------|-----|
| `./gradlew: Permission denied` | Use `./gradlew.bat` or `gradlew.bat` |
| `SDK location not found` | Create `local.properties`: `echo "sdk.dir=%LOCALAPPDATA%\Android\Sdk" > local.properties` |
| `Could not find com.android.tools.build:gradle:8.5.0` | File → Settings → Build → Gradle → Offline work: UNCHECK → Sync |
| `adb devices` empty | Different USB cable; enable "File Transfer" mode on phone |
| `scrcpy` laggy | `scrcpy --video-bit-rate 2M --max-fps 30 --no-audio` |
| Build fails "Out of Memory" | Edit `gradle.properties`: `org.gradle.jvmargs=-Xmx6g` |

---

## 📋 Quick Command Reference

```powershell
# Full rebuild & install
./gradlew clean assembleDebug installDebug

# Run unit tests
./gradlew test

# View logs
adb logcat -s DayKeeper

# Uninstall
adb uninstall com.daykeeper.debug

# Grant all permissions at once
adb shell pm grant com.daykeeper.debug android.permission.RECORD_AUDIO
adb shell pm grant com.daykeeper.debug android.permission.POST_NOTIFICATIONS
adb shell pm grant com.daykeeper.debug android.permission.SCHEDULE_EXACT_ALARM
adb shell pm grant com.daykeeper.debug android.permission.RECEIVE_BOOT_COMPLETED
adb shell pm grant com.daykeeper.debug android.permission.WAKE_LOCK
adb shell pm grant com.daykeeper.debug android.permission.VIBRATE

# Open app settings on phone
adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:com.daykeeper.debug
```

---

## 🎯 You're Ready!

**Run this now:**
```powershell
# 1. Terminal 1 - scrcpy
scrcpy --stay-awake --window-title "DayKeeper Test" --max-fps 60 --video-bit-rate 8M --show-touches

# 2. Terminal 2 - Build & Install (if not done)
cd C:\Users\kpsou\OneDrive\Desktop\myAchan
./gradlew assembleDebug installDebug

# 3. Test on mirrored screen!
```

Start with **Voice Assistant** - it's the most impressive feature! 🎤