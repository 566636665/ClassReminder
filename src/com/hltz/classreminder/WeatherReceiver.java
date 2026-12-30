package com.hltz.classreminder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** 下雨提醒通知：上课前 60 分钟触发 */
public class WeatherReceiver extends BroadcastReceiver {
    public static final String CHANNEL = "weather_reminder";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String name = intent.getStringExtra("name");
        String room = intent.getStringExtra("room");
        String time = intent.getStringExtra("time");

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "下雨提醒", NotificationManager.IMPORTANCE_HIGH);
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }

        Intent open = new Intent(ctx, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(ctx, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = "🌧 上课时段可能下雨";
        StringBuilder sb = new StringBuilder();
        if (time != null && !time.isEmpty()) sb.append(time).append(" ");
        sb.append(name == null || name.isEmpty() ? "课程" : name);
        if (room != null && !room.isEmpty()) sb.append(" @").append(room);
        sb.append("，记得带伞");
        String text = sb.toString();

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(ctx, CHANNEL);
        } else {
            b = new Notification.Builder(ctx);
        }
        b.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(title + "\n" + text))
                .setContentIntent(content)
                .setAutoCancel(true)
                .setVibrate(new long[]{0, 300, 150, 300})
                .setPriority(Notification.PRIORITY_HIGH);

        nm.notify((int) (System.currentTimeMillis() % 100000), b.build());
    }
}
