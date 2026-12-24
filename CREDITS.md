# 上游作者与来源

本项目是下游实验，不是完整的 iDroid 镜像。原项目：[tiann/iDroid](https://github.com/tiann/iDroid)，维护者 [tiann](https://github.com/tiann)，原始版权归每次提交的作者所有。

> Copyright (C) 2026 the iDroid authors (each commit's author, in the git history).

本地参考版本：[648bf35baa699f8a814e8c61c16670a692cc7757](https://github.com/tiann/iDroid/tree/648bf35baa699f8a814e8c61c16670a692cc7757)。[完整贡献者列表](https://github.com/tiann/iDroid/graphs/contributors) · [上游版权与第三方说明](https://github.com/tiann/iDroid/blob/648bf35baa699f8a814e8c61c16670a692cc7757/README.md#license)。

## 文件级来源

以下作者来自对应版本的 GitHub 文件提交历史，并非替代完整版权记录。此处改动由 lxm0130 的实验项目整理，使用 Codex 辅助开发。

- [guest/audio/idroid_audio.c](https://github.com/tiann/iDroid/commits/648bf35baa699f8a814e8c61c16670a692cc7757/guest/audio/idroid_audio.c)：Cris、Everett、kam、menghuanshiguang、MSedge、RandOm、Roi Wang、weishu。保留原有 SPDX；将输出 UID 及传输类型调整为 HDMI。Info.plist 来自同目录；构建脚本改自 [scripts/build-audio.sh](https://github.com/tiann/iDroid/blob/648bf35baa699f8a814e8c61c16670a692cc7757/scripts/build-audio.sh)。
- [guest/installer/idroid-installd.m](https://github.com/tiann/iDroid/commits/648bf35baa699f8a814e8c61c16670a692cc7757/guest/installer/idroid-installd.m)：王克斌、御坂114514号、Everett、kam、RandOm、Roi Wang、Ronald Baker、WaterT、weishu。参考其容器及注册流程，以 C 和 Objective-C runtime 编写 tvOS 一次性助手；inst.plist 取自上游安装器权限清单的子集。
- [IpaPayload.java](https://github.com/tiann/iDroid/commits/648bf35baa699f8a814e8c61c16670a692cc7757/app/src/dev/idroid/panel/IpaPayload.java)：王克斌、E.M.T。TV Drop 修改包名及 plist 读取方法可见性。
- 本仓库使用 GPL-3.0-or-later。保留原始许可、版权及商标归属。FFmpeg、Android SDK、Zig、JDK 和 Apple SDK 为外部依赖，未打包。Apple、Google、Sony、Firecore 等均未背书本项目。
