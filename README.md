# tvOS on iDroid Lab

用 **TV Drop 2.0** 在 Android 手机上**免电脑独立安装**（或通过 Windows 电脑辅助安装）自编译 / 未加密 ARM64 tvOS 应用到 iDroid 主屏幕。安装完成后，从主屏幕打开应用不需要电脑。

**[下载最新 Release](https://github.com/lxm0130/tvos-on-idroid-lab/releases)** · [TV Drop 0.1.0 套件](https://github.com/lxm0130/tvos-on-idroid-lab/releases/download/v0.1.0/TV-Drop-0.1.0.zip) · [新手机从零配置](NEW_DEVICE.md) · [故障恢复与源码构建](INSTALL.md) · [实测结果](RESULTS.md)

> **独立实验项目，非官方发行版。** 原项目 [tiann/iDroid](https://github.com/tiann/iDroid) 由 [@tiann](https://github.com/tiann) 和 [iDroid 贡献者](https://github.com/tiann/iDroid/graphs/contributors) 开发。本仓库由 [@lxm0130](https://github.com/lxm0130) 整理、适配与实机验证。详见 [上游作者和文件来源](CREDITS.md) · [GPL-3.0-or-later](LICENSE)。

## 先确认适用范围

- **已经实测**：Xperia 1 VII（Android 16）与 Xperia 1 IV（Android 14、`SM8450`），均为 iDroid `0.12.0` (`versionCode=1498`)、tvOS `27.3`。其他组合未验证。无需外接显示器即可测试安装与声音。新手机迁移步骤见 [NEW_DEVICE.md](NEW_DEVICE.md) 与 [scripts/setup-tv-audio.ps1](scripts/setup-tv-audio.ps1)。
- **安装套件只负责装应用**。它不会安装 tvOS、修改手机固件或自动启用本仓库的音频、GPU、网盘实验。
- **包格式**：仅限有权使用、可信的未加密 tvOS 真机应用，单个主应用、单架构 ARM64、包含代码签名。不支持 iPhone/iPad 包、模拟器包、多架构、扩展、符号链接或加密的 App Store 包。未验证 Infuse。压缩包与解压内容分别不得超过 512 MiB；大包可能超时。
- **请先备份**：安装会临时修改 iDroid 客户系统的启动配置并重启两次。TV Drop 是调试版，检查签名结构但不验证发布者身份，只在可信局域网和测试设备上使用。若无法使用 run-as，请停在第 2 步。

## 两种安装模式总览

| 模式 | 适用场景 | 依赖 | 特性 |
|---|---|---|---|
| **模式一：手机免电脑独立安装（TV Drop 2.0，推荐）** | 日常随时在手机上装/更新/看日志 | 手机开启本机无线调试（默认 `127.0.0.1:5555`） | 内置 ADB 客户端与 `bplist00` 引擎、内嵌 `TVDropInstall`、支持覆盖更新、可选跳过 `PlugIns/`、已装应用列表、一键恢复与诊断日志 |
| **模式二：Windows PC 辅助安装（兼容旧版）** | 无法开启 `127.0.0.1:5555` 或习惯电脑操作 | Windows + Python 3 + `adb` | 通过 `bridge.py` + `Start.cmd` 校验并推送，适合离线核对 SHA256 与大包排查 |

---

## 模式一：手机免电脑独立安装（TV Drop 2.0）

TV Drop 2.0 已内置纯 Java ADB 客户端（`AdbClient.java`）、`bplist00` 补丁引擎（`Bplist.java`）以及编译好的 `TVDropInstall`（打包在 APK `assets/` 内），**无需电脑、无需 Shizuku、无需 Termux**。

### 1. 安装 TV Drop 2.0 APK

- 从源码构建（见 [INSTALL.md](INSTALL.md) 运行 `outputs/ipa/build.ps1`）或下载 APK 后安装到手机：
  ~~~powershell
  adb install -r .\TV-Drop.apk
  ~~~
- 把需要安装的 `.ipa` 文件放入手机「下载」目录（如 `DropTest.ipa`）。

### 2. 开启手机本机无线调试端口（仅需一次或重启后）

在手机「开发者选项 → 无线调试」开启无线调试。如果本机端口不是 `5555`（例如 Android 11+ 动态端口），可在 TV Drop 界面直接修改为实际显示的 `IP:端口`；也可通过电脑执行一次：

~~~powershell
adb tcpip 5555
~~~

### 3. 在手机上授权并安装

1. 打开 **TV Drop 2.0**，默认地址为 `127.0.0.1:5555`。
2. 点击 **「连接并检测 iDroid」**。首次连接时手机会弹出调试授权提示，勾选「始终允许」并点 **「允许」**。
   - 状态显示 `已连接 · <序列号> · iDroid 就绪` 即表示可用。
3. 点击 **「选择 IPA 文件」** 选中目标 `.ipa`（支持未加密单架构 ARM64 tvOS 包，上限 512 MiB）。
4. 按需勾选两个选项：
   - **忽略 `PlugIns/` 与 `Watch/` 扩展目录**：默认开启，方便测试带有 Top Shelf 等扩展的复杂包。
   - **允许覆盖更新同名应用**：默认关闭；开启后会在写入新包前自动备份旧的 `Package.app`，失败自动回滚。
5. 点击 **「本机直接安装到 tvOS」**，保持手机解锁等待执行记录完成 1/7 ～ 7/7：
   - 自动备份 `launchd.plist` → 流式推送应用包 → 写入 `TVDropInstall` → 注入 LaunchDaemon → 重启 iDroid 并等待注册 → 自动还原原始 `launchd.plist` 并校验 SHA-256 → 再次重启 iDroid。
6. 看到 **`✓ 已注册 <Bundle ID>！`** 后，切回 iDroid 的 tvOS 主屏幕打开新应用即可。

### 4. 手机端内置工具

- **已装应用**：直接读取容器内各应用的 `Info.plist`，显示名称、版本与 Bundle ID。
- **恢复启动配置**：若上次安装意外中断，一键从 `launchd.plist.tvdropbak` 还原并清理临时文件。
- **查看诊断日志**：一键查看 `TVDropInstall.log`、`ikernel.log` 末尾 80 行以及 `kodi.log` 的关键错误行（如 `AVAudioSession 561015905`、EventServer/JSON-RPC 状态）。

---

## 模式二：Windows PC 辅助安装（兼容旧版）

如果你不想在手机端开启 `127.0.0.1:5555`，或希望通过电脑管理，仍然可以完整使用 `bridge.py` 流程（TV Drop 2.0 底部保留了 **「旧版兼容：提交给电脑助手 (job.ipa)」** 按钮）。

### 1. 准备 Windows 和手机

先按 [iDroid 官方说明](https://github.com/tiann/iDroid) 配好 tvOS，确认能进入 Apple TV 主屏幕。电脑安装 [Python 3](https://www.python.org/downloads/windows/) 和 [Android Platform-Tools](https://developer.android.com/tools/releases/platform-tools)，将 adb 所在目录加入 PATH。

下载上方的 **TV-Drop-0.1.0.zip**，不要下载 GitHub 自动生成的 Source code 压缩包。解压到一个独立文件夹，保留所有文件，尤其是无扩展名的 TVDropInstall。以下命令均在该文件夹的 **PowerShell** 中运行：

~~~powershell
adb version
py -3 --version
py -3 bridge.py check .\DropTest.ipa
~~~

第三条命令应输出 **dev.lab.tvdrop.sample**。这是离线检查，不会安装应用。

<details>
<summary>可选：核对原始 ZIP 的 SHA256</summary>

在 ZIP 所在目录运行：

~~~powershell
Get-FileHash .\TV-Drop-0.1.0.zip -Algorithm SHA256
~~~

预期值：<code>2c2a2e045cf1db9a70237b8942c1db26327707e812c566650b7379678af5c1b2</code>

</details>

### 2. 配对无线 ADB

手机和电脑连接同一可信 Wi-Fi。在手机「开发者选项 → 无线调试 → 使用配对码配对设备」查看配对地址。首次使用时运行：

~~~powershell
$pair = Read-Host '输入配对窗口中的 IP:配对端口'
adb pair $pair
~~~

按提示在电脑上输入手机显示的配对码。已配对可跳过上面两行。**回到无线调试主页**，使用主页显示的 IP 和连接端口，不要沿用配对窗口的端口，也不必固定为 5555。参见 [Android 官方无线 ADB 说明](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi)。

~~~powershell
$env:TV_ADDR = Read-Host '输入无线调试主页中的 IP:连接端口'
adb connect $env:TV_ADDR
adb devices -l
adb -s $env:TV_ADDR shell getprop ro.serialno
adb -s $env:TV_ADDR shell run-as dev.idroid.panel id
adb -s $env:TV_ADDR shell run-as dev.idroid.panel ls files/tv/root/System/Library/xpc/launchd.plist
~~~

核对型号和设备，状态应为 **device**。最后两条应显示应用 UID 和配置文件路径。如果报错，不要继续。确认无误后，在同一个窗口执行：

~~~powershell
$env:TV_SERIAL = Read-Host '输入刚才 ro.serialno 显示的序列号'
~~~

序列号只在本机使用，不要把它或配对码发到 Issue。

### 3. 安装手机端并放入示例 IPA

~~~powershell
adb -s $env:TV_ADDR install .\TV-Drop.apk
adb -s $env:TV_ADDR push .\DropTest.ipa /sdcard/Download/DropTest.ipa
~~~

第一条安装的是 **Android 选包器**，不是 tvOS 应用。第二条只把示例复制到手机「下载」目录，如已有同名文件请先备份。若已安装相同版本的 TV Drop，可跳过第一条。

### 4. 在手机上确认，在 tvOS 中启动

在同一 PowerShell 窗口启动电脑助手：

~~~powershell
.\Start.cmd
~~~

1. 手机上打开 **TV Drop → 选择 IPA 文件 → 下载 → DropTest.ipa**。
2. 检查标识符为 **dev.lab.tvdrop.sample**，点击 **「旧版兼容：提交给电脑助手 (job.ipa)」**（若为 0.1.0 版则是「确认安装」）。应用包会传至电脑内存进行复核，然后写入 iDroid。
3. 保持手机解锁、电脑助手运行和无线连接稳定。iDroid 会重启两次。不要同时运行第二个助手。
4. 电脑依次出现 **REGISTERED dev.lab.tvdrop.sample** 和 **restored**，表示已注册并恢复启动配置。返回 tvOS 主屏幕，选中新图标并按确认键。示例没有自定义图标，可能显示白色占位图。

| 选中主屏幕上的新图标 | 启动后出现 TV DROP / tvOS READY |
|---|---|
| ![主屏幕最右侧的示例图标](outputs/ipa/focus.png) | ![Drop Test 原生窗口](outputs/ipa/launch.png) |

**安装其他 IPA**：先用手机文件管理器放入自己的测试包，再重复第 4 步。每次运行助手只处理一个任务，等待约 10 分钟。相同 Bundle ID 不会覆盖安装。完成后关闭无线调试。

## 常见问题

| 现象 | 处理方法 |
|---|---|
| 找不到 adb 或 py | 检查 PATH 和 Python 启动器，重开 PowerShell 再试。 |
| 无法连接、offline、设备不匹配 | 重新核对无线调试连接端口、授权状态和序列号。更换 Wi-Fi 后重新执行第 2 步。 |
| run-as 报 package not debuggable 或找不到配置 | 当前 iDroid 版本或 tvOS 环境不符合要求。不要强行继续。 |
| 一直显示等待 | 确认已点「确认安装」，只在一个窗口运行助手。任务超时仍可能留在手机里；若要取消，清除 **TV Drop** 的应用数据，不要清除 iDroid。 |
| 安装中断、没有 restored | 不要重复安装。先重连同一台手机，按下方步骤恢复。 |
| 已注册但打不开 | 注册不代表所有框架、图形和账号服务都兼容。先用 DropTest.ipa 区分环境问题和目标应用问题。 |

**异常恢复**：只有在上一次安装中断、原助手已停止且备份仍在时，重新执行第 2 步设置两个环境变量，再在套件目录运行：

~~~powershell
py -3 bridge.py restore
~~~

恢复只还原启动配置并清理临时助手，不卸载已注册的应用。配置校验不通过时请保留备份，不要手动删除容器。更多说明见 [INSTALL.md](INSTALL.md)。

## 开发者与其他实验

| 模块 | 入口 | 验证范围 |
|---|---|---|
| TV Drop | [Android 选择器及安装助手](outputs/ipa/) · [构建方法](INSTALL.md) | 两个自编译应用注册、重启后启动 |
| 原生应用 | [Sync Lab](outputs/tvinstall/) · [LaunchServices 诊断](outputs/native/) | UIKit scene、1920×1080 窗口 |
| 音频 | [虚拟声卡](guest/audio/) · [构建脚本](scripts/build-tv-audio.sh) · [迁移与部署脚本](scripts/setup-tv-audio.ps1) · [新机配置](NEW_DEVICE.md) | 48 kHz 双声道已在 Xperia 1 VII (Android 16) 与 Xperia 1 IV (Android 14) 实测出声 |
| 图像桥接 | [NV12 发送端](work/gpu.c) · [Android GLES 接收端](work/Gpu.java) | 本机 TCP + 三块 SSBO，不是跨系统零复制 |
| 媒体库 | [WebDAV、MKV、HLS](outputs/mkv/) · [HLS 探针](work/hls.c) | 分段读取和约 4.7 秒片头，不是整片播放 |
| 指标 | [结果说明](RESULTS.md) · [统计脚本](scripts/metrics.py) | 60 秒测试数据，非端到端音画延迟测量 |

仓库不含 iDroid 主程序、Apple 固件、系统资源、商业 IPA 或影片。历史脚本为实验快照，包含环境占位符，依赖特定显示层、设备版本和本地构建产物，不能直接当安装器运行。反馈问题时请提供版本、失败步骤及脱敏错误信息。
