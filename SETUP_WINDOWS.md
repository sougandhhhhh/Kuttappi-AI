# Windows Development Setup for DayKeeper

This guide walks through setting up the development environment on Windows 11 for building DayKeeper.

## 1. Install JDK 17+

### Option A: Eclipse Temurin (Recommended)
1. Download from: https://adoptium.net/temurin/releases/?version=17
2. Select: Windows x64, JDK, .msi installer
3. Run installer, accept defaults
4. Verify: Open PowerShell and run `java -version`

### Option B: Microsoft Build of OpenJDK
1. Download from: https://learn.microsoft.com/en-us/java/openjdk/download
2. Select: Windows x64, JDK 17, .msi
3. Run installer

### Set JAVA_HOME
```powershell
# Find installation path (typically)
# C:\Program Files\Eclipse Adoptium\jdk-17.x.x-hotspot

[Environment]::SetEnvironmentVariable("JAVA_HOME", "C:\Program Files\Eclipse Adoptium\jdk-17.x.x-hotspot", "User")
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.x.x-hotspot"
```

## 2. Install Android Studio

1. Download from: https://developer.android.com/studio
2. Run installer (default options)
3. On first launch:
   - Choose "Standard" setup
   - Download Android SDK (API 34)
   - Download Android SDK Build-Tools 34.0.0
   - Download Android Emulator
   - Download Platform Tools

### Set ANDROID_HOME
```powershell
# Default location
[Environment]::SetEnvironmentVariable("ANDROID_HOME", "$env:LOCALAPPDATA\Android\Sdk", "User")
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"

# Add to PATH
[Environment]::SetEnvironmentVariable("PATH", $env:PATH + ";$env:ANDROID_HOME\platform-tools;$env:ANDROID_HOME\emulator;$env:ANDROID_HOME\cmdline-tools\latest\bin", "User")
```

## 3. Create Emulator

1. Open Android Studio → Device Manager
2. Create Device → Pixel 8 (or Pixel 7)
3. System Image: API 34 (Android 14) - Google Play or AOSP
4. Finish → Launch to verify

## 4. Enable USB Debugging on Physical Device

1. Settings → About Phone → Tap "Build Number" 7 times
2. Settings → System → Developer Options → USB Debugging → On
3. Settings → System → Developer Options → "Install via USB" → On (for some manufacturers)
4. Connect via USB → Allow USB Debugging prompt on phone

## 5. Verify Installation

```powershell
# Check Java
java -version
# Should show: openjdk version "17.x.x"

# Check Android SDK
$env:ANDROID_HOME
# Should show path to SDK

# Check adb
adb version
# Should show Android Debug Bridge version

# Check emulator
emulator -list-avds
# Should show your AVD name
```

## 6. Build DayKeeper

```powershell
cd C:\Users\kpsou\OneDrive\Desktop\myAchan

# Clean build
./gradlew clean

# Build debug APK
./gradlew assembleDebug

# Run tests
./gradlew test

# Install on connected device
./gradlew installDebug
```

## 7. Useful Commands

```powershell
# List connected devices
adb devices

# View logcat
adb logcat | Select-String "DayKeeper"

# Uninstall app
adb uninstall com.daykeeper.debug

# Grant permissions manually
adb shell pm grant com.daykeeper.debug android.permission.RECORD_AUDIO
adb shell pm grant com.daykeeper.debug android.permission.POST_NOTIFICATIONS
adb shell pm grant com.daykeeper.debug android.permission.SCHEDULE_EXACT_ALARM

# Open app settings
adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:com.daykeeper.debug

# Request exact alarm permission
adb shell am start -a android.settings.REQUEST_SCHEDULE_EXACT_ALARM -d package:com.daykeeper.debug

# Request ignore battery optimizations
adb shell am start -a android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS -d package:com.daykeeper.debug
```

## 8. Performance Optimization for 16GB RAM / RTX 3050

The `gradle.properties` is already configured with:
- 4GB heap for Gradle daemon
- Parallel execution enabled
- Configuration cache enabled
- File system watching enabled
- R8 full mode

### Additional Android Studio Settings

1. **Settings → Build, Execution, Deployment → Compiler**
   - ✓ Build project automatically
   - ✓ Compile independent modules in parallel

2. **Settings → Build, Execution, Deployment → Gradle**
   - ✓ Offline work (for faster builds without network)

3. **Help → Edit Custom VM Options** (studio64.exe.vmoptions)
```
-Xms2g
-Xmx4g
-XX:ReservedCodeCacheSize=1g
-XX:+UseG1GC
-XX:SoftRefLRUPolicyMSPerMB=50
-Dfile.encoding=UTF-8
```

## 9. Troubleshooting

### "Could not find or load main class org.gradle.wrapper.GradleWrapperMain"
```powershell
./gradlew wrapper --gradle-version 8.7
```

### "SDK location not found"
```powershell
# Create local.properties in project root
echo "sdk.dir=$env:ANDROID_HOME" > local.properties
```

### "Permission denied" for gradlew
```powershell
# In PowerShell as Administrator
icacls gradlew /grant Everyone:F
# Or use gradlew.bat instead
```

### Emulator won't start / HAXM issues
1. Enable Virtualization in BIOS
2. Windows Features → Hyper-V → Off (if using HAXM)
3. Or use Windows Hypervisor Platform (WHPX) with Android Emulator 30+

### Build fails with "Out of Memory"
- Increase Gradle heap in gradle.properties: `-Xmx6g`
- Reduce parallel workers: `org.gradle.workers.max=2`

### Voice recognition not working
- Test on physical device (emulator may not have microphone)
- Grant RECORD_AUDIO permission
- Check if SpeechRecognizer.isRecognitionAvailable() returns true

### Notifications not showing
- Grant POST_NOTIFICATIONS (Android 13+)
- Check notification channels in Settings → Apps → DayKeeper → Notifications
- Verify exact alarm permission for precise reminders
- Disable battery optimization for the app

## 10. Useful Tools

### scrcpy (Screen Mirroring)
```powershell
# Install via scoop (if available)
scoop install scrcpy

# Or download from https://github.com/Genymobile/scrcpy/releases
# Run: scrcpy
```

### Android Studio Profiler
- View → Tool Windows → Profiler
- Monitor CPU, Memory, Network, Energy

### Database Inspector
- View → Tool Windows → App Inspection → Database Inspector
- Inspect Room database in real-time

## 11. Release Build Configuration

Create `local.properties` in project root:
```properties
sdk.dir=C:\\Users\\kpsou\\AppData\\Local\\Android\\Sdk
release.keystore.file=../keystore/release.keystore
release.keystore.password=your_keystore_password
release.key.alias=your_key_alias
release.key.password=your_key_password
```

Generate keystore:
```powershell
keytool -genkeypair -v -keystore release.keystore -alias daykeeper -keyalg RSA -keysize 2048 -validity 10000
```

Build release:
```powershell
./gradlew assembleRelease
```

APK location: `app/build/outputs/apk/release/app-release.apk`