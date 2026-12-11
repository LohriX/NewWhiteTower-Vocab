package com.dsh.schedule;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 日课+奖励小组件（4×2）：左侧日课进度与待办，右侧奖励余额与一件奖励。 */
public class ScheduleDailyWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateWidget(context, appWidgetManager, id);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, Bundle newOptions) {
        updateWidget(context, appWidgetManager, appWidgetId);
    }

    public static void refresh(Context context) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            ComponentName cn = new ComponentName(context, ScheduleDailyWidget.class);
            int[] ids = mgr.getAppWidgetIds(cn);
            if (ids != null) {
                for (int id : ids) {
                    updateWidget(context, mgr, id);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void updateWidget(Context context, AppWidgetManager mgr, int widgetId) {
        RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_daily_layout);

        SharedPreferences sp = context.getSharedPreferences("schedule_store", Context.MODE_PRIVATE);
        String raw = sp.getString("schedule_v1", null);

        String coin = "星币";
        int balance = 0;
        int total = 0;
        int done = 0;
        String item1 = "";
        String rewardName = "";
        int rewardCost = 0;

        String todayKey = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());

        if (raw != null) {
            try {
                JSONObject o = new JSONObject(raw);
                balance = o.optInt("balance", 0);
                coin = o.optString("coin", "星币");
                JSONObject plans = o.optJSONObject("plans");
                if (plans != null) {
                    JSONArray arr = plans.optJSONArray(todayKey);
                    if (arr != null) {
                        total = arr.length();
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject p = arr.optJSONObject(i);
                            if (p == null) {
                                continue;
                            }
                            if (p.optBoolean("done", false)) {
                                done++;
                            } else if (item1.length() == 0) {
                                item1 = p.optString("text", "");
                            }
                        }
                    }
                }
                JSONArray rewards = o.optJSONArray("rewards");
                if (rewards != null && rewards.length() > 0) {
                    JSONObject r = rewards.optJSONObject(0);
                    if (r != null) {
                        rewardName = r.optString("name", "");
                        rewardCost = r.optInt("cost", 0);
                    }
                }
            } catch (Exception ignored) {
            }
        }

        rv.setTextViewText(R.id.widget_daily_prog, total == 0 ? "今日 · 0 条" : "完成 " + done + " / " + total);
        rv.setTextViewText(R.id.widget_daily_item,
                total == 0 ? "点此写下今日计划" : (done == total ? "全部完成" : "○ " + item1));
        rv.setTextViewText(R.id.widget_daily_balance, "◆ " + balance);
        rv.setTextViewText(R.id.widget_daily_reward,
                rewardName.length() == 0 ? "奖励铺空空" : rewardName + " · " + rewardCost);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }

        Intent daily = new Intent(context, MainActivity.class);
        daily.putExtra("tab", "daily");
        daily.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent piDaily = PendingIntent.getActivity(context, 1, daily, flags);
        rv.setOnClickPendingIntent(R.id.widget_daily_left, piDaily);
        rv.setOnClickPendingIntent(R.id.widget_daily_item, piDaily);

        Intent reward = new Intent(context, MainActivity.class);
        reward.putExtra("tab", "reward");
        reward.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent piReward = PendingIntent.getActivity(context, 2, reward, flags);
        rv.setOnClickPendingIntent(R.id.widget_daily_right, piReward);
        rv.setOnClickPendingIntent(R.id.widget_daily_reward, piReward);

        mgr.updateAppWidget(widgetId, rv);
    }
}
