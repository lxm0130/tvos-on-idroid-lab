# TV Drop 0.1

这是**电脑辅助安装**，不是手机独立安装器。仅安装你有权使用且信任的测试包；此工具只检查签名结构，不验证发布者身份。不要在日常主力系统或开放网络上试用。

## 使用

1. 从 [Releases](https://github.com/lxm0130/tvos-on-idroid-lab/releases) 下载 TV Drop 套件，解压至 Windows。手机需已准备 iDroid tvOS，ADB 已授权，且 run-as dev.idroid.panel 可用。电脑需 Python 3、Android platform-tools；将 adb 加入 PATH。
2. 安装 TV-Drop.apk。把 DropTest.ipa 放到手机下载目录。这个 APK 是调试构建，不申请 Root；无线 ADB 是独立的高权限调试通道，安装完成后请关闭。
3. 运行 Start.cmd，输入无线 ADB 地址及预期设备序列号（可通过 adb -s 地址 shell getprop ro.serialno 在本地核对）。每次等待一个任务，最多 10 分钟。
4. 手机上打开 TV Drop，选择 IPA → 确认安装。助手读取选中包到电脑内存，验证 SHA256、路径、平台、架构和容器结构。过程中会重启 iDroid 两次。请保持连接，避免同时操作其他安装器。
5. 已有同名应用会拒绝覆盖。完成后在主屏幕打开 Drop Test，预期看到 TV DROP / tvOS READY。无图标资源时显示系统占位图。手机端重开 TV Drop 可查看结果。

只支持单主应用、单架构 ARM64、AppleTVOS、签名存在、未加密的包；压缩和解压上限各 512 MiB。不支持扩展、链接、多架构、更新或批量安装。大包可能受内存和 ADB 超时限制。

## 恢复

助手备份启动配置为 launchd.plist.tvdropbak，正常流程自动还原并核对哈希。无线中断时，先重连同一设备，在解压目录的命令行设置 TV_ADDR 与 TV_SERIAL 后运行 py -3 bridge.py restore。仅在备份存在且配置符合预期时执行。恢复不卸载已安装的应用；可在 tvOS 主屏幕尝试长按移除。若任务尚未处理且不想继续，在 Android 设置中清除 **TV Drop** 数据，不要清除 iDroid 数据。失败安装可能留下空容器。

## 源码构建（TV Drop 2.0）

在仓库根目录使用 **PowerShell 7** 运行 `outputs/ipa/build.ps1`（依赖：JDK 21、Android SDK 36、`build-tools 36.0.0`、Zig 0.14.1）。先配置 `JAVA_HOME`：

    $env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\<jdk-21-dir>"
    pwsh -NoProfile -ExecutionPolicy Bypass -File .\outputs\ipa\build.ps1

脚本会自动完成以下工作：
1. 调用 **Zig 0.14.1** 将 `outputs/ipa/installer.c` 编译为 `arm64-apple-tvos27.0` 目标并附带 `inst.plist` 权限签名，输出 `outputs/ipa/TVDropInstall` 并打入 APK 的 `assets/TVDropInstall`。
2. 编译 `Main.java`、`IpaPayload.java`、`AdbClient.java`、`Bplist.java`（兼容 `--release 8`），经 `d8`、`aapt2`、`zipalign` 打包并用本地调试签名输出 `outputs/ipa/TV-Drop.apk`（不得将 `.jks` 密钥提交仓库）。

如需单独手动编译 `TVDropInstall` 或演示应用 `DropTest`：

    cd outputs\ipa
    zig clang -target arm64-apple-tvos27.0 -O2 -c installer.c -o drop.o
    zig build-exe drop.o -target aarch64-tvos.27.0 -L. -lc -femit-bin=TVDropInstall -O ReleaseSmall --entitlements inst.plist
    py -3 bridge.py check DropTest.ipa

`installer.c` 在检测到 `/usr/libexec/TVDropInbox/.overwrite` 标记时支持安全覆盖更新（将旧 `Package.app` 暂存为 `Package.app.tvdropold`，失败自动回滚）。demo 的编译目标相同，使用 `dropapp.c` 和 `dropapp.plist`，输出 `DropTest`；按 `Payload/DropTest.app/{Info.plist,DropTest}` 结构压缩为 IPA。
