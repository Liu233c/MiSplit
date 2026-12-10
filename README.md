# MiSplit 切图

一款 **HyperOS UI 风格的图片切分 Android App**，基于 Jetpack Compose 与 [Miuix](https://github.com/compose-miuix-ui/miuix) 打造，深度适配小米澎湃 OS 深色与浅色模式，支持长图横纵自由切分、宫格切图、多自由选区与原版裁切体验。

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-green.svg)](https://developer.android.com)
[![UI: Miuix](https://img.shields.io/badge/UI-Miuix%20(HyperOS)-007AFF.svg)](https://compose-miuix-ui.github.io/miuix/zh_CN/)

---

## 界面预览

| 可调切分大小 | 自定义选区 | 多宫格切分 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/screenshot-1.jpg" width="240" alt="预览 1" /> | <img src="docs/screenshots/screenshot-2.jpg" width="240" alt="预览 2" /> | <img src="docs/screenshots/screenshot-3.jpg" width="240" alt="预览 3" /> |

---

## 核心功能

- **快捷导入**：应用内选图，或通过系统「分享 / 打开方式」传入。
- **横纵切分**：支持 2~9 份纵向或横向切分，分割线可自由拖动调节大小。
- **宫格切图**：内置 4 / 9 / 16 / 25 宫格，网格线可单独微调。
- **自由选区**：最多添加 9 个独立选区，支持移动、缩放、复制与删除。
- **裁切编辑**：支持旋转、镜像、常用画幅、撤销/重做、还原与对比原图。
- **导出分享**：支持多选或全选，一键保存到相册或分享发送。
- **HyperOS 风格**：适配浅色/深色模式，遵循 Miuix 视觉与排版规范。

---

## 下载安装

前往本仓库的 [Releases](https://github.com/Liu233c/MiSplit/releases) 页面下载最新 APK 安装即可（要求 Android 8.0 / API 26 及以上）。

---

## 本地构建

```bash
# 克隆仓库
git clone https://github.com/Liu233c/MiSplit.git
cd MiSplit

# 运行单元测试并构建 Release APK
gradle testDebugUnitTest assembleRelease
```

构建产物位于 `app/build/outputs/apk/release/app-release.apk`。

---

## 致谢与引用

- 本项目的 UI 组件体系、颜色系统、排版规范与 HyperOS 视觉交互基于 **[Miuix](https://github.com/compose-miuix-ui/miuix)**（`top.yukonga.miuix.kmp:miuix-android`），文档地址：[Miuix 官方文档](https://compose-miuix-ui.github.io/miuix/zh_CN/guide/getting-started)。
- 本项目使用 [Jetpack Compose](https://developer.android.com/compose) 与 Kotlin 构建。

---

## 开源协议

本项目采用 [MIT License](LICENSE) 开源协议。
