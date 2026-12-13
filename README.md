# 白塔单词 · NewWhiteTower-Vocab

独立安卓背单词 App（单文件 HTML + 极薄 WebView 壳）。

**完成今日目标，计划表自动加星币**（每天一次）。计划表在另一个仓库：
[NewWhiteTower-plan](https://github.com/LohriX/NewWhiteTower-plan) —— 两个仓库各自独立更新。

- 包名 `com.dsh.vocab` · versionName 1.6.0 · minSdk 24 / target 34
- 产物：[vocab/Vocab.apk](vocab/Vocab.apk)（约 1.0 MB，含三本内置词书）+ [vocab/vocab.html](vocab/vocab.html)
- 无第三方库、无网络权限、不打包音频（用系统 TTS）

## 功能

- **结构**：打开是「今日概览」（待学 / 待复习 / 当前单元 / 今日数据 + 开始背词），其余页面收进左上角侧边栏。
- **背词**：单词卡（单词 / 音标 / 例句 / 释义可点开），三档「不认识 / 模糊 / 认识」，例句看译文、读例句，右上角「熟」+ 发音。
- **单元制**：每 50 词一个单元，每天只从当前单元取新词，学完自动进下一单元；词书详情页有单元进度和整张词表，
  点任意词看单词详情（音标、释义、例句、答对/答错/模糊次数、发音、标熟）。
- **背词方式**：英→中 / 中→英 / 混合；中→英 可开拼写，手打英文检查对错；释义按词性排版，每个词性首义加粗。
- **复习是固定的两段式**：新词第二天复习一次；答错的词留在当天队列隔几个词再考（连错 3 次才放过）；
  「模糊」算进度、当天再考一次、不进错词本；
  复习答对即本轮通过；**整本过完一轮自动从第一课开始下一轮**。
- **标熟**：点「熟」的词立刻跳出队列，以后不再出现在新词、复习和任何一轮里；词书页可查看并取消。
- **三本内置词书**：四级 4544 词 / 六级 3991 词 / 考研英语二 5047 词，带音标、释义、例句与译文（一键导入）；
  也可导入自己的 CSV。内置词书放在 assets 根目录（aapt2 在 Windows 上会把子目录写成反斜杠，安卓读不到），由 Java 端分块 push 给页面。
- **错词本**：自动收集、可重学，支持新建文件夹分组。
- **统计**：连续打卡、本轮已学、已标熟、学习时长、掌握度分布、可点开的月历。
- **今日目标与奖励**：奖励星币 1–100、每日新词数 / 复习上限，可自行调整。

## 安装

1. 先从 [NewWhiteTower-plan](https://github.com/LohriX/NewWhiteTower-plan) 装 `计划表.apk`（1.6 覆盖旧版，数据不动）；
2. 再装 `vocab/Vocab.apk`；
3. 打开单词 App → 词书页点「四级核心词汇」导入 → 今日页开始背。

两个 App **同一签名**，否则计划表的签名级权限不生效、星币发不过去。

## 内置词书

数据来自 [KyleBing/english-vocabulary](https://github.com/KyleBing/english-vocabulary)（BSD 3-Clause）：
只抽出「单词 / 音标 / 释义 / 例句 / 例句译文」五列并去重，词表本身没删改，
许可原文见 `vocab/app/assets/LICENSE.txt`。

## 构建

```powershell
cd vocab
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

复用同级 `android-build/tools`（JDK17 + Android SDK 34）与 `android-build/signing/release.jks`，
脚本会自动设 JAVA_HOME。

## 发布说明

本机连 github.com 的 443 会被重置，所以仓库是用 GitHub API 推的：
`python sync-github.py vocab "说明"` 会把源码打成一次 commit 推上来。
