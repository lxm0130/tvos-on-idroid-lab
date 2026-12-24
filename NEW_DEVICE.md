# 新手机从零配置指南（iDroid + tvOS 音频修复 + TV Drop 2.0）

本文档记录如何把一台全新的 Android 手机配置到与实测主机相同的状态（含 **48 kHz HDMI 声音修复** 与 **免电脑版 TV Drop 2.0**）。

已实测通过的设备组合：
- **Xperia 1 VII（`XQ-FS72`）** · Android 16 (SDK 36) · iDroid `0.12.0` (`versionCode=1498`) · tvOS 27.3
- **Xperia 1 IV（`XQ-CT72`）** · Android 14 (SDK 34) · Snapdragon `SM8450` · iDroid `0.12.0` (`versionCode=1498`) · tvOS 27.3

> 仓库不含 iDroid 主程序、Apple 固件或预编译驱动二进制。`iDroidAudio.driver` 需从你已配好的设备导出，或在 macOS 上按 [scripts/build-tv-audio.sh](scripts/build-tv-audio.sh) 编译。

---

## 步骤 1：安装 iDroid（可调试版）与 TV Drop 2.0

连接新手机 ADB（USB 或无线调试 `IP:端口`）后执行：

~~~powershell
$target = "192.168.1.xxx:5555"
adb connect $target
adb -s $target install .\idroid-0.12.0.apk
adb -s $target install .\TV-Drop.apk
~~~

验证 `dev.idroid.panel` 是否为 **debuggable（可调试）** 版本：

~~~powershell
adb -s $target shell run-as dev.idroid.panel id
~~~

预期输出包含 `uid=...`。若报 `package not debuggable`，请更换为可调试版 iDroid 构建。

---

## 步骤 2：在手机上完成 tvOS 初始化

打开手机上的 **iDroid**，按向导下载并初始化 **tvOS 27.3**，直到可以进入 Apple TV 主屏幕。

此时官方默认初始化环境中**尚无 `files/tv/root/Library/Audio/Plug-Ins/HAL/iDroidAudio.driver/`**，`ikernel.log` 不会出现 `audio link` / `speaker:` 行，因此系统无声音。

---

## 步骤 3：部署 48 kHz HDMI 音频驱动

使用本仓库提供的 [scripts/setup-tv-audio.ps1](scripts/setup-tv-audio.ps1)：

### 方式 A：直接从已配好的第一台手机迁移（无需 macOS）

~~~powershell
pwsh -NoProfile -ExecutionPolicy Bypass -File .\scripts\setup-tv-audio.ps1 `
  -ExportFrom 192.168.1.239:5555 `
  -Target 192.168.1.234:5555
~~~

也可以分两步先导出到本地目录，再部署到多台手机：

~~~powershell
pwsh -NoProfile -ExecutionPolicy Bypass -File .\scripts\setup-tv-audio.ps1 `
  -ExportFrom 192.168.1.239:5555 `
  -DriverDir .\iDroidAudio.driver

pwsh -NoProfile -ExecutionPolicy Bypass -File .\scripts\setup-tv-audio.ps1 `
  -Target 192.168.1.234:5555 `
  -DriverDir .\iDroidAudio.driver
~~~

### 方式 B：在 macOS 从源码编译

使用 [guest/audio/idroid_audio.c](guest/audio/idroid_audio.c)、[guest/audio/Info.plist](guest/audio/Info.plist) 与 [scripts/build-tv-audio.sh](scripts/build-tv-audio.sh) 编译出 `iDroidAudio.driver` 后，再用上述 `-Target` 命令部署。

### 验证成功标志

脚本会自动校验 SHA-256、重启 iDroid 并轮询 `files/tv/ikernel.log`，看到以下三行即表示成功：

~~~text
ikernel: audio link on /data/user/0/dev.idroid.panel/files/tv/audio.sock
ikernel: speaker: 48000 Hz, 2 channels, 32 bits
ikernel: volume link on /data/user/0/dev.idroid.panel/files/tv/volume.sock
~~~

随后在 tvOS 主屏幕或设置中移动焦点，即可听到系统提示音。

---

## 步骤 4：启用 TV Drop 2.0 免电脑安装

1. 在新手机开启「开发者选项 → 无线调试」。若需固定为 `5555` 端口，可在电脑执行一次 `adb -s $target tcpip 5555`（手机重启后通常需重开）。
2. 打开 **TV Drop 2.0**（默认地址 `127.0.0.1:5555`），点击 **「连接并检测 iDroid」**。
3. 首次连接时在系统弹窗勾选「一律允许」并点击 **「允许」**。
4. 之后即可脱离电脑直接选包安装、覆盖更新、查看已装应用、一键恢复 `launchd.plist` 与查看诊断日志。详见 [README.md](README.md)。

---

## 已知问题与排查

- **Kodi 21.3 无法用 iDroid 自带触控遥控操作**：iDroid 遥控发送 UIKit 焦点事件，而 Kodi 自绘 OpenGL ES 皮肤依赖 `GCController` / 键盘 / 网络遥控。从 `kodi.log` 已确认 Kodi 21.3 默认启用了 **UDP EventServer（9777）** 与 **JSON-RPC（9090）**，且 tvOS 与 Android 共享 `127.0.0.1` 回环网络，可通过 Android 端向 `127.0.0.1:9777` / `9090` 发送控制指令。
- **Kodi 唤醒后无声音（`AVAudioSession 561015905`）**：切后台/休眠恢复时 `kodi.log` 会出现 `AVAudioSession setActive YES failed: 561015905` 导致 `CAAudioUnitSink::setupAudio()` 反复失败，属于运行时音频会话问题，需重启应用或从上游音频会话层排查。
- **外接屏 GPU 桥接分辨率**：[work/Gpu.java](work/Gpu.java) 硬编码了 `1920×1080` 与 `2848×1600`，不同机型/显示器需手动调整。
