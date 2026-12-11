# 白塔 · 单词与计划表

两个独立的安卓 App，**同一个签名**，所以可以互相用签名级权限通信：
背单词 App 完成今日目标，计划表 App 自动加星币。

| 目录 | App | 包名 | 版本 | 产物 |
|---|---|---|---|---|
| [vocab](vocab) | 白塔单词（背单词） | `com.dsh.vocab` | 1.1 | `vocab/Vocab.apk`（61 KB） |
| [schedule](schedule) | 计划表（日课 / 备忘 / 奖励 / 番茄） | `com.dsh.schedule` | 1.6 | `schedule/PlanSchedule.apk`（62 KB） |

两个 App 都是「单文件 HTML + 极薄 WebView 壳」：界面与逻辑全在 `app/assets/index.html`，
Java 只负责 WebView、SharedPreferences 存储桥、系统 TTS、文件导入导出、发广播。

## 联动

```
白塔单词（完成今日目标）
   └─ sendBroadcast(ADD_COIN, amount=奖励星币)  ← 需要 com.dsh.schedule.permission.REWARD（signature）
        └─ 计划表 RewardReceiver：balance += amount，记一条 log，刷新小组件
```

- 奖励多少星币、每天背多少、复习间隔，都在单词 App 的「今日目标与奖励」页里自己调（1–100 星币）。
- 每天只发一次（`goalSent` 防重复）；计划表没装只提示，不影响背单词。
- **必须同签名**，否则 signature 权限不生效、广播会被系统拒绝。

## 安装

1. 先装 `schedule/PlanSchedule.apk`（1.6 覆盖旧版本，数据不动）；
2. 再装 `vocab/Vocab.apk`；
3. 打开单词 App → 词书页导入 CSV → 今日页开始背。

## 构建

各自目录下跑 `build.ps1`（需要 `android-build/tools` 里的 JDK17 + Android SDK 34，
以及 `android-build/signing/release.jks`；脚本会自动指向它们并设置 JAVA_HOME）：

```powershell
cd vocab;    powershell -ExecutionPolicy Bypass -File .\build.ps1
cd schedule; powershell -ExecutionPolicy Bypass -File .\build.ps1
```

词书 CSV 格式：

```
单词,音标,释义,例句,例句译文
abandon,/əˈbændən/,v. 放弃；抛弃,He abandoned the plan.,他放弃了这个计划。
```

第 5 列（例句译文）可省略；逗号或制表符分隔，UTF-8，字段可用双引号包裹。

## 发布说明

本机连 github.com 的 443 会被重置，所以仓库是用 GitHub API 推的：
`tools/sync.py`（需要 `GITHUB_TOKEN`）会把两个项目的源码重新打成一次 commit 推上来。
