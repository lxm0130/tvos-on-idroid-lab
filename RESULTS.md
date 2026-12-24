# Xperia 1 VII 实机记录

## 60 秒视频测试

| 模式 | Android 收到的独立时间戳 / 预期帧数 | 接收至提交中位耗时 |
|---|---:|---:|
| 720p30 | 1800 / 1800 | 4.74 ms |
| 1080p30 | 1800 / 1800 | 6.55 ms |
| 1080p60，CPU 转 RGBA | 3595 / 3600 | 14.89 ms |
| 1080p60，NV12 + GPU | 3599 / 3600 | 8.45 ms |

运行 python scripts/metrics.py 复核。timing.txt 各列为帧序号、PTS、媒体时钟、相对提交时间、接收至提交耗时，时间单位微秒。时间原点已归零。未附系统原始延迟日志。收到的帧数不等于显示器实际呈现数；未用光电或声学设备测量真实音画偏差。GPU 版测试后半段提交等待接近 16.5 ms，用户反馈观看流畅、音画同步。

最初 GPU 着色器产生绿色条纹，改为 highp int 后恢复正常。每帧从 RGBA 的 8,294,400 字节降到 NV12 的 3,110,400 字节。SSBO 三缓冲在 Android 内使用，tvOS 到 Android 仍走本机套接字。接收器固定为 1920×1080、外接屏逻辑尺寸 2848×1600，其他设备必须适配图层与尺寸。不能自动接管其他 tvOS 应用画面。

![GPU 测试画面](outputs/gpu2/dp1.png)

## 音频和媒体

- 声卡从 iOS 输出路由适配到 tvOS HDMI，实测 48 kHz 双声道。早期 44.1 kHz 及增益测试不代表当前配置。实机使用的是上游驱动的实验构建；本仓库以源码表达 UID、transport 修改，未在 macOS 重新编译复测。勿将老脚本用于其他版本的系统文件。
- WebDAV 使用只读目录浏览及 Range 探测。电脑端用 FFmpeg 转 HLS；本地 H.264/AAC 样例流复制前后哈希一致。真实 MKV 只验证了约 4.7 秒片头：1080p HEVC 4:4:4 10 位视频复制、FLAC 首音轨转 AAC，用户确认有画面和声音。无线链路有停顿，未证实整片连续播放或精确同步。
- 原生应用：Sync Lab 和 Drop Test 均已通过注册、重启后图标选择、UIKit scene active 及窗口验证。安装前后原始启动配置 SHA256 一致。未测试商业应用兼容性。

## 双机型音频迁移实测（2026-12-24）

| 设备 | 系统 | iDroid / tvOS | 部署前状态 | 部署后结果 |
|---|---|---|---|---|
| Xperia 1 VII (`XQ-FS72`) | Android 16 (SDK 36) | `0.12.0` (`1498`) / tvOS `27.3` | 基线已打补丁 | `48000 Hz, 2ch, 32-bit` 正常出声 |
| Xperia 1 IV (`XQ-CT72`, `SM8450`) | Android 14 (SDK 34) | `0.12.0` (`1498`) / tvOS `27.3` | 官方初始化无 `iDroidAudio.driver/`，无 `audio link` | 推送驱动并重启后 4 秒内出现 `audio link` / `speaker: 48000 Hz, 2 channels, 32 bits` / `volume link`，实测听到系统声音 |

- **已验证驱动 SHA256**（不含于本仓库）：
  - `iDroidAudio`：`ef4f218d037a7937ea0fbdc615883a34e8f83efe9192ff814b68946941006525`（权限 `755`）
  - `Info.plist`：`29232c5cf80a092b0d008c5174b424e9e9205ba4ae9ca2fb734fd01d341c13ad`（权限 `644`）
- **自动化工具**：[scripts/setup-tv-audio.ps1](scripts/setup-tv-audio.ps1)（支持导出、部署、SHA256 校验与日志检测）与 [NEW_DEVICE.md](NEW_DEVICE.md)。
- **Kodi 21.3 补充发现**：从 `kodi.log` 确认其默认启动了 `EventServer (UDP 9777)` 与 `JSON-RPC (TCP 9090)`，且 tvOS 与 Android 共享 `127.0.0.1`；唤醒/切后台时存在 `AVAudioSession setActive YES failed: 561015905`。
