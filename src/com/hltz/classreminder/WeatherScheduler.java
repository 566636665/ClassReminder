package com.hltz.classreminder;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 下雨提醒调度：对今天/明天有课且上课时段可能下雨的课，
 * 在上课前 60 分钟设置闹钟，触发后弹出下雨提醒通知。
 */
public class WeatherScheduler {

    private static final int[] HOURS = {8, 10, 14, 15, 19};
    private static final int[] MINS = {30, 20, 0, 50, 0};
    private static final int LEAD_MINUTES = 60;

    public static int scheduleAll(Context ctx, Map<String, Integer> rain) {
        Store store = new Store(ctx);
        if (!store.weatherEnabled() || rain == null || rain.isEmpty()) return 0;

        List<Course> courses = store.loadCourses();
        String startStr = store.semesterStart();
        if (courses.isEmpty() || startStr.isEmpty()) return 0;

        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return 0;

        Calendar start = parseStart(startStr);
        if (start == null) return 0;

        Calendar now = Calendar.getInstance();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
        int count = 0;

        for (int d = 0; d < 2; d++) {
            Calendar day = (Calendar) now.clone();
            day.add(Calendar.DAY_OF_MONTH, d);
            int dow = day.get(Calendar.DAY_OF_WEEK);
            int iso = dow == Calendar.SUNDAY ? 7 : dow - 1;
            String date = sdf.format(day.getTime());
            int week = ReminderScheduler.weekOf(start, day);

            for (int i = 0; i < courses.size(); i++) {
                Course c = courses.get(i);
                if (c.dayOfWeek != iso) continue;
                if (!ScheduleParser.weekIncluded(c.weeks, week)) continue;

                int idx = Math.min(HOURS.length - 1, Math.max(0, (c.startSection - 1) / 2));
                int h = HOURS[idx];
                int m = MINS[idx];

                boolean hit = false;
                int startMin = h * 60 + m;
                for (int t = startMin; t < startMin + 90; t += 60) {
                    String key = date + " " + String.format(Locale.CHINA, "%02d", t / 60);
                    Integer p = rain.get(key);
                    if (p != null && p >= 50) { hit = true; break; }
                }
                if (!hit) continue;

                Calendar alarm = (Calendar) day.clone();
                alarm.set(Calendar.HOUR_OF_DAY, h);
                alarm.set(Calendar.MINUTE, m);
                alarm.set(Calendar.SECOND, 0);
                alarm.set(Calendar.MILLISECOND, 0);
                alarm.add(Calendar.MINUTE, -LEAD_MINUTES);

                if (alarm.before(now)) continue;
                if (alarm.getTimeInMillis() - now.getTimeInMillis() < 5 * 60 * 1000L) continue;

                Intent it = new Intent(ctx, WeatherReceiver.class);
                it.putExtra("name", c.name);
                it.putExtra("room", c.room);
                it.putExtra("time", String.format(Locale.CHINA, "%02d:%02d", h, m));

                int req = 9000 + i * 10 + d;
                PendingIntent pi = PendingIntent.getBroadcast(ctx, req, it,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

                if (Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.getTimeInMillis(), pi);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.getTimeInMillis(), pi);
                }
                count++;
            }
        }
        return count;
    }

    private static Calendar parseStart(String s) {
        try {
            String[] p = s.split("-");
            Calendar c = Calendar.getInstance();
            c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]), 0, 0, 0);
            c.set(Calendar.MILLISECOND, 0);
            return c;
        } catch (Exception e) {
            return null;
        }
    }
}
