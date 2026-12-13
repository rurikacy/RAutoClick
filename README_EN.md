<div align="center">
  <img src="docs/icon.png" alt="RAutoClick" width="88" height="88" />
  <h1>RAutoClick</h1>
  <p>Tap a fixed point or random positions inside a rectangle on Android. Control each run from a floating panel.</p>
  <p>
    <img alt="Java" src="https://img.shields.io/badge/Java-ED8B00" />
    <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-7452B3" />
    <img alt="Android Gradle Plugin 8.13.0" src="https://img.shields.io/badge/AGP-8.13.0-4285F4" />
    <img alt="Version 1.0.0" src="https://img.shields.io/badge/Version-1.0.0-0F766E" />
    <a href="LICENSE"><img alt="The Unlicense" src="https://img.shields.io/badge/License-Unlicense-7452B3" /></a>
  </p>
  <p><a href="README.md">简体中文</a> · <a href="https://github.com/rurikacy/RAutoClick/releases/tag/v1.0.0">Download v1.0.0</a></p>
</div>

---

## Usage

1. Install the APK on Android 8.0 or later. Open **权限与系统设置** (Permissions and system settings), allow the app to display over other apps, and enable **RAutoClick 点击服务** in Accessibility.
2. Set a tap count and an interval in milliseconds, or enable **无限点击** for continuous tapping. To vary the delay, enable **不等间隔** and set the variation percentage.
3. Open the target app and tap the floating icon. Choose **选区**, drag a rectangle, and tap **保存** to save it. For a single point, turn off **区域内随机点击** on the main screen and use **定点** in the panel.
4. Check the purple marker, drag the panel clear of the target, and tap **开始** to start. Tap **暂停** to pause, **继续** to resume, or **停止** to end the run.

Automatic collapse keeps tapping active. **关闭** stops tapping and leaves the floating icon on screen. The purple timer shows minutes and seconds since the last fixed-count run finished. Continuous mode hides the timer.

## How it works

RAutoClick uses Java and public Android APIs. `FloatingControlService` displays the controls through `WindowManager`. A separate, non-touchable overlay marks the target while the panel is open.

`ClickController` selects each position and passes it to `ClickAccessibilityService`, which calls `dispatchGesture()`. The interval starts after each gesture completes. The app requires no root access or internet permission. The accessibility service has window content retrieval disabled.

## Build

Use JDK 17, Android SDK Platform 35, and Build-Tools 35.0.0. From the project root, run `.\gradlew.bat assembleDebug` on Windows or `sh gradlew assembleDebug` on macOS / Linux. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
