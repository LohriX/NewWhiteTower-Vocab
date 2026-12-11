package com.dsh.schedule;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 接收「白塔单词」完成今日目标后发的星币奖励。
 * 只有持有 com.dsh.schedule.permission.REWARD（签名级）的应用才能发进这里。
 */
public class RewardReceiver extends BroadcastReceiver {

    public static final String ACTION_ADD_COIN = "com.dsh.schedule.reward.ADD_COIN";
    public static final String PERMISSION = "com.dsh.schedule.permission.REWARD";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_ADD_COIN.equals(intent.getAction())) {
            return;
        }
        int amount = intent.getIntExtra("amount", 0);
        if (amount < 1 || amount > 100) {
            return; // 越界丢弃
        }

        SharedPreferences sp = context.getSharedPreferences("schedule_store", Context.MODE_PRIVATE);
        String raw = sp.getString("schedule_v1", null);
        JSONObject o;
        try {
            o = (raw == null || raw.length() == 0) ? new JSONObject() : new JSONObject(raw);
        } catch (Exception e) {
            o = new JSONObject();
        }

        try {
            long now = System.currentTimeMillis();

            o.put("balance", o.optInt("balance", 0) + amount);

            JSONObject entry = new JSONObject();
            entry.put("t", "vocab");
            entry.put("amount", amount);
            entry.put("at", now);
            entry.put("note", "背单词完成今日目标");
            entry.put("name", "背单词 · 完成今日目标");
            entry.put("cost", -amount);          // 负数表示收入，页面按 +N 显示
            entry.put("time", new SimpleDateFormat("HH:mm", Locale.US).format(new Date(now)));

            JSONArray old = o.optJSONArray("log");
            JSONArray log = new JSONArray();
            log.put(entry);
            if (old != null) {
                for (int i = 0; i < old.length(); i++) {
                    log.put(old.get(i));
                }
            }
            o.put("log", log);

            sp.edit().putString("schedule_v1", o.toString()).apply();
        } catch (Exception e) {
            return;
        }

        try {
            ScheduleMemoWidget.refresh(context);
            ScheduleDailyWidget.refresh(context);
        } catch (Exception ignored) {
        }
    }
}
