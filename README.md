# tvOS on iDroid Lab

**基于 [tiann/iDroid](https://github.com/tiann/iDroid) 的独立实验项目。原项目由 [@tiann](https://github.com/tiann) 和 [iDroid 贡献者](https://github.com/tiann/iDroid/graphs/contributors) 开发。** 本仓库由 [@lxm0130](https://github.com/lxm0130) 整理、适配与实机验证，不是上游官方发行版。详见 [作者、源文件与许可证](CREDITS.md)。

在 Xperia 1 VII 上，让 iDroid 的 tvOS 客户系统安装自编译应用、输出 HDMI 音频，并通过 Android 外接屏播放视频。实测基线为 iDroid 0.12.0、tvOS 27.3、Android 16、Adreno 830。

## 从哪里开始

| 模块 | 入口 | 状态 |
|---|---|---|
| TV Drop | [手机选包、无线 ADB 助手、注册器](outputs/ipa/) · [操作说明](INSTALL.md) | 手机选择 → 容器注册 → 重启后主屏幕启动，已完成实测 |
| 原生应用 | [Sync Lab](outputs/tvinstall/) · [LaunchServices 诊断](outputs/native/) | UIKit scene、1920×1080 前台窗口 |
| 音频 | [虚拟声卡源代码](guest/audio/) · [构建脚本](scripts/build-tv-audio.sh) · [路由探针](outputs/route/) | HDMI 输出已验证，源码重建版本待复测 |
| 图像桥接 | [tvOS NV12 发送端](work/gpu.c) · [Android GLES 接收端](work/Gpu.java) | 本机 TCP + 三块 SSBO；不是跨系统零复制 |
| 媒体库 | [WebDAV、MKV、HLS 实验](outputs/mkv/) · [原生 HLS 探针](work/hls.c) | 分段读取及短片播放；非完整播放器 |
| 指标 | [实测说明与限制](RESULTS.md) · [重新统计](scripts/metrics.py) | 保留相对时间戳，不含原始设备日志 |

![Drop Test 在外接屏启动](outputs/ipa/launch.png)

## 边界

- 这是一套增量工具和实验记录，不包含 iDroid 主程序、Apple 固件、系统资源、商业 IPA、影片或个人账号。请从上游获取 iDroid。
- **未验证原生 Infuse。** TV Drop 支持一部分自编译、已签名且未加密的 tvOS 应用，不实现 App Store 登录、购买验证或 DRM 处理。
- 除 TV Drop 外，work 下部署脚本是清理了环境参数的实验快照。部分依赖本机生成物、特定系统版本和显示层编号，不能当一键安装脚本。先阅读代码、备份，再在隔离测试环境运行。
- 历史脚本里的 DEVICE_SERIAL、DEVICE_IP、SESSION_TOKEN、dav.example.org 和全零显示 ID 均为占位符。不要提交真实值。

[GPL-3.0-or-later](LICENSE) · [署名与变更说明](CREDITS.md)
