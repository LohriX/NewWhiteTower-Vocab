package com.dsh.vocab;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** 每天固定时间的背单词提醒。 */
public class ReminderReceiver extends BroadcastReceiver {

    public static final String CHANNEL_ID = "vocab_reminder";
    public static final int NOTIFY_ID = 1001;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            reschedule(context);
            return;
        }
        if (!MainActivity.ACTION_REMIND.equals(intent.getAction())) {
            return;
        }
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "背单词提醒", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("每天提醒背单词");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                context, 0, open,
                Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);
        b.setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle("今日单词还没背")
                .setContentText("花几分钟过一遍，别断了连续打卡")
                .setAutoCancel(true)
                .setContentIntent(pi);
        nm.notify(NOTIFY_ID, b.build());
    }

    /** 重启后把闹钟重新排上。 */
    private void reschedule(Context context) {
        android.content.SharedPreferences sp =
                context.getSharedPreferences("vocab_reminder", Context.MODE_PRIVATE);
        if (!sp.getBoolean("on", false)) {
            return;
        }
        int hour = sp.getInt("hour", 20);
        int minute = sp.getInt("minute", 0);
        android.app.AlarmManager am =
                (android.app.AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent i = new Intent(MainActivity.ACTION_REMIND).setClass(context, ReminderReceiver.class);
        android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(
                context, 0, i,
                Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, hour);
        c.set(java.util.Calendar.MINUTE, minute);
        c.set(java.util.Calendar.SECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis()) {
            c.add(java.util.Calendar.DAY_OF_YEAR, 1);
        }
        am.setInexactRepeating(android.app.AlarmManager.RTC_WAKEUP, c.getTimeInMillis(),
                android.app.AlarmManager.INTERVAL_DAY, pi);
    }
}
