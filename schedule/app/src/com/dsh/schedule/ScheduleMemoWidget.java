package com.dsh.schedule;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** 备忘小组件：始终显示最近两条备忘（第二条为空时显示占位提示）。 */
public class ScheduleMemoWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateWidget(context, appWidgetManager, id);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, android.os.Bundle newOptions) {
        updateWidget(context, appWidgetManager, appWidgetId);
    }

    public static void refresh(Context context) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            ComponentName cn = new ComponentName(context, ScheduleMemoWidget.class);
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
        RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_memo_layout);

        SharedPreferences sp = context.getSharedPreferences("schedule_store", Context.MODE_PRIVATE);
        String raw = sp.getString("schedule_v1", null);

        String m1 = "";
        String m2 = "";
        if (raw != null) {
            try {
                JSONObject o = new JSONObject(raw);
                JSONArray arr = o.optJSONArray("memos");
                if (arr != null) {
                    if (arr.length() > 0) {
                        m1 = arr.getJSONObject(0).optString("text", "");
                    }
                    if (arr.length() > 1) {
                        m2 = arr.getJSONObject(1).optString("text", "");
                    }
                }
            } catch (Exception ignored) {
            }
        }

        rv.setTextViewText(R.id.widget_memo_title, "备忘");
        rv.setTextViewText(R.id.widget_memo_1, m1.length() == 0 ? "还没有备忘" : m1);
        rv.setTextViewText(R.id.widget_memo_2, m2.length() == 0 ? "（暂无更多备忘）" : m2);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        Intent memo = new Intent(context, MainActivity.class);
        memo.putExtra("tab", "memo");
        memo.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(context, 1, memo, flags);
        rv.setOnClickPendingIntent(R.id.widget_memo_root, pi);

        mgr.updateAppWidget(widgetId, rv);
    }
}
