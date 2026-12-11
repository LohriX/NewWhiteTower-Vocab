# 白塔单词 · NewWhiteTower-Vocab

独立安卓背单词 App（单文件 HTML + 极薄 WebView 壳）。

**完成今日目标，计划表自动加星币**（每天一次）。计划表在另一个仓库：
[NewWhiteTower-plan](https://github.com/LohriX/NewWhiteTower-plan) —— 两个仓库各自独立更新。

- 包名 `com.dsh.vocab` · versionName 1.1 · minSdk 24 / target 34
- 产物：[vocab/Vocab.apk](vocab/Vocab.apk)（61 KB）+ [vocab/vocab.html](vocab/vocab.html)（电脑网页版）
- 无第三方库、无网络权限、不打包音频（用系统 TTS）

## 功能

- **今日**：单词卡（单词 / 音标 / 例句 / 释义可点开），「认识 / 不认识」两个大按钮，自动发音开关；例句可点开看译文。
- **今日目标与奖励**：奖励多少星币（1–100）、每天新词数 / 复习数、11 档复习间隔逐档可调（分钟 / 小时 / 天），另有轻松 / 标准 / 紧凑预设。
- **词书**：多词书、CSV 导入、切换、删除；同名文件再导入会合并去重。
- **错词**：答「不认识」自动进错词本，可展开重学，支持**新建文件夹**分组（改名、删除、归类）。
- **统计**：今日与累计正答率、连续打卡、最近 7 天、**月历**（朱底=当天达标）。
- **设置**：发音语速、整份 JSON 备份导出 / 导入。

## 安装

1. 先从 [NewWhiteTower-plan](https://github.com/LohriX/NewWhiteTower-plan) 装 `计划表.apk`（1.6 覆盖旧版，数据不动）；
2. 再装 `vocab/Vocab.apk`；
3. 打开单词 App → 词书页导入 CSV → 今日页开始背。

两个 App **同一签名**，否则计划表的签名级权限不生效、星币发不过去。

## 词书 CSV

```
单词,音标,释义,例句,例句译文
abandon,/əˈbændən/,v. 放弃；抛弃,He abandoned the plan.,他放弃了这个计划。
```

第 5 列（例句译文）可省略；逗号或制表符分隔，UTF-8，字段可用双引号包裹。

## 构建

```powershell
cd vocab
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

复用同级 `android-build/tools`（JDK17 + Android SDK 34）与 `android-build/signing/release.jks`，
脚本会自动设 JAVA_HOME。

## 发布说明

本机连 github.com 的 443 会被重置，所以仓库是用 GitHub API 推的：
`python sync-github.py vocab "说明"` 会把源码打成一次 commit 推上来（见本机 tools 里的 sync 脚本）。
