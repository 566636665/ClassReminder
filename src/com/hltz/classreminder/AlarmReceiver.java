package com.hltz.classreminder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** 收到闹钟后弹出「还有 N 分钟上课」通知 */
public class AlarmReceiver extends BroadcastReceiver {
    public static final String CHANNEL = "class_reminder";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String name = intent.getStringExtra("name");
        String room = intent.getStringExtra("room");
        String teacher = intent.getStringExtra("teacher");
        int minutes = intent.getIntExtra("minutes", 20);
        String classTime = intent.getStringExtra("classTime");

        NotificationManager nm =
                (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "上课提醒", NotificationManager.IMPORTANCE_HIGH);
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }

        Intent open = new Intent(ctx, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(
                ctx, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = (name == null || name.isEmpty() ? "课程" : name)
                + " · " + minutes + " 分钟后上课";

        StringBuilder text = new StringBuilder();
        if (room != null && !room.isEmpty()) text.append("教室：").append(room);
        if (classTime != null && !classTime.isEmpty()) {
            if (text.length() > 0) text.append("　");
            text.append(classTime).append(" 上课");
        }
        if (teacher != null && !teacher.isEmpty()) {
            if (text.length() > 0) text.append("　");
            text.append(teacher);
        }

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(ctx, CHANNEL);
        } else {
            b = new Notification.Builder(ctx);
        }
        b.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text.toString())
                .setStyle(new Notification.BigTextStyle().bigText(title + "\n" + text))
                .setContentIntent(content)
                .setAutoCancel(true)
                .setVibrate(new long[]{0, 300, 150, 300})
                .setPriority(Notification.PRIORITY_HIGH);

        nm.notify((int) (System.currentTimeMillis() % 100000), b.build());

        // 触发后立刻把后续课重新排一遍，避免课程表更新后旧闹钟失效
        ReminderScheduler.scheduleAll(ctx);
    }
}
