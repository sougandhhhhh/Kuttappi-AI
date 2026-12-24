# scrcpy Setup for DayKeeper Testing on Windows

scrcpy lets you mirror and control your Android phone from your Windows PC - perfect for testing notifications, voice input, and alarms without staring at a small screen.

---

## 📥 Installation Options

### Option 1: Scoop (Recommended - Easiest Updates)
```powershell
# Install Scoop if not already installed
Set-ExecutionPolicy -ExecutionPolicy RemoteSigned -Scope CurrentUser
irm get.scoop.sh | iex

# Install scrcpy
scoop install scrcpy
```

### Option 2: Chocolatey
```powershell
# Install Chocolatey if not already installed
Set-ExecutionPolicy Bypass -Scope Process -Force
[System.Net.ServicePointManager]::SecurityProtocol = [System.Net.ServicePointManager]::SecurityProtocol -bor 3072
iex ((New-Object System.Net.WebClient).DownloadString('https://community.chocolatey.org/install.ps1'))

# Install scrcpy
choco install scrcpy
```

### Option 3: Manual Download (No Package Manager)
1. Download latest release: https://github.com/Genymobile/scrcpy/releases/latest
2. Get `scrcpy-win64-vX.XX.zip`
3. Extract to `C:\Tools\scrcpy` (or any folder)
4. Add to PATH:
   ```powershell
   [Environment]::SetEnvironmentVariable("PATH", $env:PATH + ";C:\Tools\scrcpy", "User")
   ```

---

## 🔧 Prerequisites

### On Your Android Phone:
1. **Enable Developer Options**: Settings → About Phone → Tap "Build Number" 7 times
2. **Enable USB Debugging**: Settings → System → Developer Options → USB Debugging → ON
3. **Enable "Install via USB"** (some manufacturers): Developer Options → Install via USB → ON
4. **Disable USB Debugging Security** (Xiaomi/Redmi): Developer Options → USB Debugging (Security settings) → OFF

### On Windows:
- ADB must be in PATH (installed with Android Studio Platform Tools)
- USB cable (prefer USB 3.0 / high-quality cable)

---

## 🚀 Quick Start

### 1. Connect Phone via USB
```powershell
# Verify connection
adb devices
# Should show: <serial>    device
```

### 2. Launch scrcpy
```powershell
# Basic usage
scrcpy

# With options for testing DayKeeper
scrcpy --max-fps 60 --video-bit-rate 8M --audio-bit-rate 128K --stay-awake --window-title "DayKeeper Test"
```

### 3. Useful Flags for DayKeeper Testing

| Flag | Purpose |
|------|---------|
| `--stay-awake` | Keeps screen on while connected (critical for alarm testing) |
| `--window-title "DayKeeper"` | Names window for easy identification |
| `--max-fps 60` | Smooth 60fps (default 30) |
| `--video-bit-rate 8M` | Higher quality video |
| `--audio-bit-rate 128K` | Better audio for voice testing |
| `--no-audio` | Disable audio if not needed |
| `--record daykeeper-test.mp4` | Record testing session |
| `--fullscreen` | Start in fullscreen |
| `--always-on-top` | Keep window above others |
| `--show-touches` | Show touch indicators for demos |

---

## 🎯 DayKeeper-Specific Testing Workflows

### Test Voice Input (Microphone)
```powershell
# Forward phone microphone to PC (requires scrcpy v2.0+)
scrcpy --audio-source=mic --audio-bit-rate=128K

# Or use phone mic directly, just mirror screen
scrcpy --stay-awake
```

### Test Notifications & Alarms
```powershell
# Keep screen on during alarm testing
scrcpy --stay-awake --window-title "DayKeeper Alarm Test"

# Record notification behavior
scrcpy --stay-awake --record notification-test.mp4
```

### Test in Background (App Switching)
```powershell
# Don't lock to app - allow home button, app switching
scrcpy --stay-awake

# Lock to DayKeeper only (kiosk mode)
scrcpy --stay-awake --app-id com.daykeeper.debug
```

---

## ⌨️ Keyboard Shortcuts (While scrcpy Running)

| Shortcut | Action |
|----------|--------|
| `Ctrl+H` | Home button |
| `Ctrl+B` | Back button |
| `Ctrl+S` | App switcher (Recent apps) |
| `Ctrl+M` | Menu (overflow) |
| `Ctrl+P` | Power button (screen on/off) |
| `Ctrl+V` | Paste clipboard from PC to phone |
| `Ctrl+Shift+V` | Copy phone clipboard to PC |
| `Ctrl+F` | Toggle fullscreen |
| `Ctrl+G` | Resize window to 1:1 (pixel perfect) |
| `Ctrl+X` | Cut (in text fields) |
| `Ctrl+C` | Copy |
| `Ctrl+A` | Select all |
| `Mouse right-click` | Back button |
| `Mouse middle-click` | Home button |
| `Mouse scroll` | Scroll |
| `Drag & drop APK` | Install APK |

---

## 🔌 Wireless Mode (After Initial USB Setup)

```powershell
# 1. Connect via USB first
adb tcpip 5555

# 2. Disconnect USB, find phone IP
adb shell ip route | grep wlan0
# or Settings → About Phone → Status → IP Address

# 3. Connect wirelessly
adb connect 192.168.x.x:5555

# 4. Run scrcpy wirelessly
scrcpy --stay-awake
```

**Note**: Wireless adds latency - use USB for voice/alarm testing.

---

## 🐛 Troubleshooting

### "scrcpy not recognized"
```powershell
# Restart PowerShell after installation
# Or add to PATH manually
$env:PATH += ";C:\Tools\scrcpy"
```

### "adb devices shows unauthorized"
- Check phone for "Allow USB Debugging" dialog
- Try: `adb kill-server && adb start-server`
- Revoke USB debugging authorizations on phone → re-enable

### "ERROR: Could not find any device"
```powershell
# Check ADB
adb devices -l

# Try different USB cable/port
# Enable "File Transfer" mode on phone USB notification
```

### Low FPS / Lag
```powershell
# Reduce bitrate
scrcpy --video-bit-rate 2M --max-fps 30

# Disable audio
scrcpy --no-audio

# Use USB 3.0 cable, avoid hubs
```

### Audio Not Working
- scrcpy audio requires Android 10+ (API 29+)
- For voice testing, use phone's mic directly
- Check Windows sound settings: Input Device → "scrcpy" or phone

### Window Too Small
```powershell
# Resize to specific dimensions
scrcpy --max-size 1920 --window-x 100 --window-y 100
```

---

## 📱 Testing DayKeeper Checklist with scrcpy

### Voice Assistant Test
- [ ] Open Voice tab
- [ ] Tap microphone button
- [ ] Speak: "Meeting with Ravi next Monday at 10 AM. Remind me 1 hour before."
- [ ] Verify transcript appears
- [ ] Verify parsed fields on confirmation screen
- [ ] Edit any field
- [ ] Tap "Save Event"
- [ ] Verify event appears on Home screen

### Notification Test
- [ ] Create event with reminder "1 minute from now"
- [ ] Wait for notification
- [ ] Verify notification appears in scrcpy
- [ ] Test actions: Snooze 10m, Complete, Dismiss
- [ ] Verify snooze creates new notification

### Alarm Precision Test
- [ ] Set reminder for exact time (e.g., 14:30:00)
- [ ] Observe exact trigger time
- [ ] Check diagnostics screen: Settings → Diagnostics → Run Diagnostics

### Boot Recovery Test
- [ ] Set reminder for 5 minutes future
- [ ] Reboot phone: `adb reboot`
- [ ] After boot, open scrcpy
- [ ] Verify reminder still fires

### Timezone Test
- [ ] Set reminder for tomorrow 10 AM
- [ ] Change timezone: Settings → Date/Time → Set time zone
- [ ] Verify reminder recalculates (check notification time)

### Theme & Text Size Test
- [ ] Settings → Theme → Toggle Light/Dark/System
- [ ] Settings → Text Size → Increase to 150%
- [ ] Verify all screens scale properly

---

## 🎥 Recording Test Sessions

```powershell
# Record full test session
scrcpy --record daykeeper-full-test-$(Get-Date -Format "yyyyMMdd-HHmmss").mp4 --stay-awake

# Record only last 30 seconds (when bug occurs)
scrcpy --record bug-repro.mp4 --record-format=mp4 --stay-awake
```

---

## 🔗 Useful Links

- [scrcpy GitHub](https://github.com/Genymobile/scrcpy)
- [scrcpy Documentation](https://github.com/Genymobile/scrcpy/blob/master/README.md)
- [ADB Commands Reference](https://developer.android.com/studio/command-line/adb)
- [Android USB Debugging Guide](https://developer.android.com/studio/debug/dev-options)

---

## 📋 Quick Reference Card

```powershell
# Daily driver command for DayKeeper testing
scrcpy --stay-awake --window-title "DayKeeper" --max-fps 60 --video-bit-rate 8M --show-touches

# For recording demos
scrcpy --stay-awake --record demo-$(Get-Date -Format "HHmmss").mp4 --window-title "DayKeeper Demo"

# Wireless (after USB setup)
adb tcpip 5555 && adb connect <phone-ip>:5555 && scrcpy --stay-awake
```

Save as `test-daykeeper.ps1` and run with `./test-daykeeper.ps1`