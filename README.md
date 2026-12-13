<div align="center">
  <img src="docs/icon.png" alt="RAutoClick" width="88" height="88" />
  <h1>RAutoClick</h1>
  <p>在 Android 上自动点击固定位置，或在选定的矩形内随机点击。通过悬浮面板随时开始、暂停和停止。</p>
  <p>
    <img alt="Java" src="https://img.shields.io/badge/Java-ED8B00" />
    <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-7452B3" />
    <img alt="Android Gradle Plugin 8.13.0" src="https://img.shields.io/badge/AGP-8.13.0-4285F4" />
    <img alt="Version 1.0.0" src="https://img.shields.io/badge/Version-1.0.0-0F766E" />
    <a href="LICENSE"><img alt="The Unlicense" src="https://img.shields.io/badge/License-Unlicense-7452B3" /></a>
  </p>
  <p><a href="README_EN.md">English</a> · <a href="https://github.com/rurikacy/RAutoClick/releases/tag/v1.0.0">下载 v1.0.0</a></p>
</div>

---

## 使用方法

1. 在 Android 8.0 及以上设备安装并打开应用。进入「权限与系统设置」，允许显示悬浮窗，并在辅助功能中开启「RAutoClick 点击服务」。
2. 设置固定次数和点击间隔（毫秒），或打开「无限点击」。如需让每次等待的时间略有不同，打开「不等间隔」并设置随机浮动百分比。
3. 打开目标应用，点悬浮图标展开面板。点「选区」拖出矩形并保存。只想点一个位置时，先在主页关闭「区域内随机点击」，再用面板的「定点」选择位置。
4. 确认紫色标记对准目标，把面板拖到点击范围外，点「开始」。点「暂停」可稍后继续，点「停止」结束本轮。

面板自动收起时，连点会继续。点「关闭」会停止连点并保留图标。固定次数全部完成后，紫色计时器显示距上次完成的时间（分:秒）。无限点击时不显示计时器。

## 技术原理

应用使用 Java 和 Android 公开 API。`FloatingControlService` 通过 `WindowManager` 显示悬浮控件，展开时用不接收触摸事件的独立图层标记点击位置。

`ClickController` 按设置选择坐标，交给 `ClickAccessibilityService` 调用 `dispatchGesture()` 模拟点按。一次手势完成后才开始等待下一次点击。应用无需 Root，未申请网络权限，辅助功能服务未启用窗口内容读取。

## 编译

使用 JDK 17、Android SDK Platform 35 和 Build-Tools 35.0.0。在项目根目录运行 `.\gradlew.bat assembleDebug`（Windows）或 `sh gradlew assembleDebug`（macOS / Linux）。安装包位于 `app/build/outputs/apk/debug/app-debug.apk`。
