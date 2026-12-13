# 白塔单词

独立安卓背单词 App（单文件 HTML + 极薄 WebView 壳），与「计划表」联动：
**完成今日目标，计划表加星币（每天一次）**。

- 包名 `com.dsh.vocab` · versionName 1.4.0 · minSdk 24 / target 34
- 产物：`Vocab.apk`（约 1.0 MB，含三本内置词书）+ `vocab.html`（电脑网页版）
- 无第三方库、无网络权限、不打包音频（用系统 TTS）

## 功能

- **结构**：打开就是「今日概览」——待学新词、待复习、当前单元进度、今日已背/正答率/连续天数，一个大按钮开始背词。
  其余页面（词书、错词本、统计、设置）都收进左上角侧边栏，背词时只留一张卡片。
- **背词**：单词卡（单词 / 音标 / 例句 / 释义可点开），三档评价「不认识 / 模糊 / 认识」，自动发音；
  例句可点开看译文、可单独朗读；卡片右上角「熟」（标熟）与扬声器。
- **单元制**：词书按 **50 词一个单元**切开，每天只从当前单元取新词；当前单元学完自动进下一个单元。
  词书详情页能看到全部单元和每个单元的进度。
- **词书详情页**：整本书的单元列表 + 词表（未学 / 待复习 / 本轮通过 / 已标熟 四种状态点），
  点任意一个词进**单词详情**（音标、释义、例句译文、答对/答错/模糊次数、上次学习时间、发音、标熟）。
- **背词方式**（设置里切）：**英→中 / 中→英 / 混合**；中→英 可开「拼写」，手打英文后检查对错。
  释义按词性排版，**每个词性的第一义项加粗**（常用义），词性用朱红小字。
- **复习（固定两段式）**：
  - 当天学的新词，**第二天复习一次**；
  - 答错的词进错词本，**留在当天队列里隔几个词再考一次**（不计入已完成），连错 3 次才「今天先放过」；
  - 「模糊」算今日进度，当天再考一次，但不进错词本、也不算错；
  - 复习答对 → 这个词**本轮就算过了**，不再排期；
  - 整本过完一轮，**自动从第一课开始下一轮**（已标熟的词不再参与）。
- **标熟**：背词时点右上角「熟」，这个词立刻跳出队列，之后不再出现在新词和复习里，后续每一轮也跳过；
  词书页会显示「已标熟 N」，点开可以逐个取消。（参考百词斩的「斩」与不背单词的「标熟」。）
- **词书**：三本内置词书一键导入（四级 4544 词 / 六级 3991 词 / 考研英语二 5047 词，都带音标、释义、例句与译文）；
  也可以导入自己的 CSV；同名文件再导入会合并去重。
- **错词**：答「不认识」自动进错词本，可展开重学，支持**新建文件夹**分组（改名、删除、归类）。
- **统计**：今日与累计正答率、连续打卡、本轮已学、已标熟、词表词数、最近 7 天、**月历**（朱底=当天达标）。
- **今日目标与奖励**：奖励多少星币（1–100）、每天新词数 / 复习上限；复习节奏是固定的，页面上只做说明。
- **设置**：发音语速、整份 JSON 备份导出 / 导入。

## 目录

```
app/
  AndroidManifest.xml
  assets/index.html                     # 全部界面与逻辑（手机/电脑共用）
  assets/wordbooks/                     # 内置词书（cet4 / cet6 / kaoyan2 + 许可证）
  src/com/dsh/vocab/MainActivity.java    # WebView 壳 + Store + TTS + 读内置词书 + 导入导出 + 发星币
  res/                                   # 图标、strings
build.ps1                                # 构建（复用 ../android-build/tools 与 signing/release.jks）
make_icons.py                            # 重新生成图标（朱红底 + 米白「词」）
sample/四级核心-示例.csv                  # 24 词小样（含例句译文）
_check/smoke.js                          # 无浏览器冒烟测试
_check/builtin.js                        # 内置词书解析测试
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

内置词书来自 [KyleBing/english-vocabulary](https://github.com/KyleBing/english-vocabulary)（BSD 3-Clause），
只抽出五列并去重，词表本身没删改；原文见 `app/assets/wordbooks/LICENSE.txt`。

## 数据与规则

```js
word.stage   0 = 没学，1 = 待次日复习，2 = 本轮通过
word.mastered  标熟（永远跳过）
book.round   第几轮
```

- 新词答对：stage 0 → 1，`due = now + 24h`。
- 复习答对：stage 1 → 2，`due = 0`。
- 答错：stage = 1，`due = now + 10 分钟`，同时重新排进当天复习队列。
- 每天队列：新词取 `stage == 0 && !mastered` 的前 N 个；复习取 `stage == 1 && due <= now` 的前 M 个。
- 队列清空（含本来就没有）即算完成今日目标，但至少答过一个词才会去发星币。
- 一轮结束（没有 `stage < 2` 的非熟词）后，下次安排任务时自动开始新一轮，把非熟词重置为未学。

## 自测

```
node _check/smoke.js     → ALL PASS
node _check/builtin.js   → 三本词书 4544 / 3991 / 5047 词，解析 30–60ms
```

覆盖：CSV/TSV 解析（引号、逗号、BOM、第 5 列译文）、去重、固定复习规则、答错回队列、标熟跳过、
轮次自动重开、完成目标与奖励金额、错词本文件夹、月历翻页、目标页、备份还原。

界面用 Chrome 无头截图逐页校对（`_check/shots.py`）。

已知限制：网页版 `vocab.html` 只存 localStorage、内置词书走 fetch（双击本地文件打不开时请手动导入 CSV），
星币只在安卓端发。
