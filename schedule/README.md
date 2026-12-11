# 计划表（1.6）

日课、备忘、奖励铺、番茄钟；桌面小组件两个。与「白塔单词」同签名联动。

## 1.6 相对 1.5 的改动（给背单词发星币）

1. `AndroidManifest.xml`
   - 声明 `com.dsh.schedule.permission.REWARD`（`protectionLevel="signature"`）并自用；
   - 注册 `.RewardReceiver`，`android:permission` 绑同一个权限；
   - versionName 1.6 / versionCode 7。
2. `RewardReceiver.java`（新增）
   - 收 `com.dsh.schedule.reward.ADD_COIN`，`amount` 限定 1–100，越界丢弃；
   - 读 `schedule_store / schedule_v1` → `balance += amount`；
   - 往 `log` 头部插一条 `{t:'vocab', amount, cost:-amount, note:'背单词完成今日目标'}`；
   - 刷新两个小组件。
3. `MainActivity.onResume` → `window.__reloadStore()`
   - 回到前台时重读一遍存储。少了这一步，WebView 里旧的内存数据会在下次保存时把 +5 覆盖掉。
4. `index.html`
   - `logCost()`：负数金额显示成 `+5`；兑换总览只统计花费（不改会显示 `◆-5`）。

其余逻辑与 1.5 一致，同签名覆盖安装，数据不动。

## 构建

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

产物：`PlanSchedule.apk` + `PlanSchedule.html`（同一份页面，浏览器双击可用）。
