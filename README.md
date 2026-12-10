# MiSplit（切图）

一款 **HyperOS UI 风格的图片切分 Android App**，基于 Jetpack Compose 与 [Miuix](https://github.com/compose-miuix-ui/miuix) 打造，深度适配小米澎湃 OS 深色与浅色模式，支持长图横纵自由切分、宫格切图、多自由选区与原版裁切体验。

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-green.svg)](https://developer.android.com)
[![UI: Miuix](https://img.shields.io/badge/UI-Miuix%20(HyperOS)-007AFF.svg)](https://compose-miuix-ui.github.io/miuix/zh_CN/)

---

## 界面预览

| 首页与导图 | 切分编辑界面 | 导出与多选分享 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/screenshot-1.jpg" width="240" alt="预览 1" /> | <img src="docs/screenshots/screenshot-2.jpg" width="240" alt="预览 2" /> | <img src="docs/screenshots/screenshot-3.jpg" width="240" alt="预览 3" /> |

---

## 核心功能

- **多途径快捷导入**：支持直接打开应用选择图片，也支持在小米相册等任意应用中通过 **「分享」** 或 **「用其他应用打开」** 传入图片，自动修正 EXIF 方向。
- **横纵自由切分**：支持 **纵向 / 横向** 切分（2~9 份），画布内分割线可直接 120fps 跟手拖动调整每块大小，实时显示占比与输出像素分辨率，带均分微磁吸与非线性弹簧动效。
- **宫格切图**：内置 **4 宫格 / 9 宫格 / 16 宫格 / 25 宫格**，支持单独拖动每一条网格线微调，并可搭配 `1:1` 等画幅一键制作朋友圈九宫格。
- **自由选区（上限 9 个）**：支持在同一张图片上自由添加最多 **9 个** 独立选区，支持点选、拖拽移动、拉动四角四边缩放、复制与删除。
- **完整裁切编辑能力**：
  - **旋转**：90° 快捷旋转 + `-45° ~ +45°` 1:1 跟手条纹刻度尺微调（自动内接缩放防黑边，拖动时显示度数胶囊与 0° 原点）。
  - **镜像**：水平镜像翻转。
  - **画幅**：支持 `自由`、`全屏`、`横向全屏`、`1:1`、`3:4`、`4:3`、`9:16`、`16:9`、`2:3`、`3:2`、`电影 (2.39:1)`。
  - **历史与对比**：支持 50 步撤销/重做、一键还原、长按对比原图。
- **灵活保存与分享**：高分辨率无损渲染切分结果，支持在导出面板中逐张勾选或全选，一键 **保存到相册（`Pictures/MiSplit`）**、**分享已选** 或 **全部发送**。
- **HyperOS 体验细节**：完整适配浅色与深色模式、默认 MiSans 字体与 Miuix `TextStyles` 排版规范、X 轴线性马达触感反馈，以及切屏后台会话留存。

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
