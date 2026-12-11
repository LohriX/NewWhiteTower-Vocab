# 白塔单词

独立安卓背单词 App（单文件 HTML + 极薄 WebView 壳），与「计划表」联动：
**完成今日目标，计划表加星币（每天一次）**。

- 包名 `com.dsh.vocab` · versionName 1.1 · minSdk 24 / target 34
- 产物：`Vocab.apk`（约 61 KB）+ `vocab.html`（电脑网页版，双击即用）
- 无第三方库、无网络权限、不打包音频（用系统 TTS）

## 功能

- **今日**：单词卡（单词 / 音标 / 例句 / 释义遮住可点开），「认识 / 不认识」两个大按钮，自动发音开关；
  例句可点开看译文；卡片右上角扬声器随时发音。
- **今日目标与奖励**（今日页「目标设置」或设置页入口）：完成目标奖励多少星币（1–100）、
  每天新词数 / 复习数、**11 档复习间隔逐档可调**（分钟 / 小时 / 天），另有轻松 / 标准 / 紧凑三个预设。
- **词书**：多词书，导入 CSV，切换当前词书，删除；同名文件再导入会合并去重。
- **错词**：答「不认识」的词自动进错词本，可展开看释义、例句、译文，单独重学；
  支持**新建文件夹**分组（每本词书各自一套文件夹，可改名、删除，词可归类）。
- **统计**：今日与累计正答率、连续打卡、最近 7 天柱状、**月历**（朱底=当天达标，小字=当天过词量）。
- **设置**：发音开关与语速、整份 JSON 备份导出 / 导入。

## 目录

```
app/
  AndroidManifest.xml
  assets/index.html                     # 全部界面与逻辑（手机/电脑共用）
  src/com/dsh/vocab/MainActivity.java    # WebView 壳 + Store + TTS + 导入导出 + 发星币
  res/                                   # 图标、strings
build.ps1                                # 构建（复用 ../android-build/tools 与 signing/release.jks）
make_icons.py                            # 重新生成图标（朱红底 + 米白「词」）
sample/四级核心-示例.csv                  # 24 词示例词书（含例句译文）
_check/smoke.js                          # 无浏览器冒烟测试
```

## 构建

```powershell
cd D:\dsh-work\vocab-app
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

脚本会用 `..\android-build\tools` 里的 JDK17 与 Android SDK（不需要下载任何东西），
并用 `..\android-build\signing\release.jks`（alias `schedule`）签名——
**和计划表同一签名**，这是 `signature` 级权限能生效的前提。

## 联动（计划表需 1.6）

| 位置 | 改动 |
|---|---|
| 计划表 `AndroidManifest.xml` | 声明 `com.dsh.schedule.permission.REWARD`（signature）、`<uses-permission>`、`.RewardReceiver`、versionName 1.6 / versionCode 7 |
| 计划表 `RewardReceiver.java` | 收 `com.dsh.schedule.reward.ADD_COIN`，`amount` 1..100，`balance += amount`，`log` 头部插入 `{t:'vocab'}`，刷新两个小组件 |
| 计划表 `MainActivity.onResume` | 回前台时调 `window.__reloadStore()`，重新读一遍存储（否则 WebView 里的旧数据会把星币覆盖掉） |
| 计划表 `index.html` | 日志金额支持负数显示为 `+5`（`logCost`），兑换统计只算花费 |
| 白塔单词 | 当日首次完成目标 → `sendBroadcast(intent, 权限)`，金额取「完成奖励」设置；`goalSent` 防重复；计划表没装只提示不影响主流程 |

计划表同签名覆盖安装，数据不动。

## 词书 CSV

```
单词,音标,释义,例句,例句译文
abandon,/əˈbændən/,v. 放弃；抛弃,He abandoned the plan.,他放弃了这个计划。
```

- UTF-8（带不带 BOM 都行），逗号或制表符分隔，首行表头可省略/可识别。
- 第 5 列（例句译文）可省略；字段支持双引号包裹与 `""` 转义；同书内按单词去重。
- 一个文件一本词书，书名取文件名（去扩展名）；同名文件再导入会并入原书。
- 导入完成提示「+N 词」。

## 复习规则

默认间隔（1 基，可在「复习计划」里逐档改）：5 分钟 / 30 分钟 / 12 小时 / 1 天 / 2 天 /
4 天 / 7 天 / 15 天 / 30 天 / 60 天 / 120 天

- 新词 `stage = 0`；点「认识」→ `stage+1`、按新档位推后到期时间；点「不认识」→ `stage-1`、第 1 档后再来、进错词本。
- 每日队列：新词取词书里 `stage == 0` 的前 N 个；复习取 `due <= now` 的前 M 个（按到期升序）。
- 队列清空（含本来就没有）即算完成今日目标，但至少答过一个词才会去发星币。
- 改间隔只影响之后答的词，已经排好的到期时间不变。

## 自测

```
node _check/smoke.js    → ALL PASS
```

覆盖：CSV/TSV 解析（引号、逗号、BOM、第 5 列译文）、去重、今日队列、认识/不认识的 stage 与到期时间、
自定义间隔生效、完成目标与奖励金额、连续打卡、正答率、错词本文件夹过滤、月历、目标页渲染、
备份导出与导入还原。

界面用 Chrome 无头截图逐页校对（`_check/shots.py`）。

已知限制：网页版 `vocab.html` 只存 localStorage，不联动计划表（星币只在安卓端发）。
