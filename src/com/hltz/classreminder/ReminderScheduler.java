package com.hltz.classreminder;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;
import java.util.List;

/** 闹钟调度：按课表在「上课前 N 分钟」触发精确闹钟，并按教学周过滤。 */
public class ReminderScheduler {

    /** 第 1-2 / 3-4 / 5-6 / 7-8 / 9-10 / 11-12 节的上课时间 */
    private static final int[] HOURS = {8, 10, 14, 15, 19, 20};
    private static final int[] MINS = {30, 20, 0, 50, 0, 30};
    private static final int DAYS_AHEAD = 14;

    public static int scheduleAll(Context ctx) {
        Store store = new Store(ctx);
        List<Course> courses = store.loadCourses();
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null || courses.isEmpty()) return 0;

        Calendar start = parseStart(store.semesterStart());
        int minutes = store.advanceMinutes();
        Calendar now = Calendar.getInstance();
        int count = 0;

        for (int d = 0; d < DAYS_AHEAD; d++) {
            Calendar day = (Calendar) now.clone();
            day.add(Calendar.DAY_OF_MONTH, d);
            int iso = toIso(day.get(Calendar.DAY_OF_WEEK));
            int week = (start == null) ? -1 : weekOf(start, day);

            for (int i = 0; i < courses.size(); i++) {
                Course c = courses.get(i);
                if (c.dayOfWeek != iso) continue;
                if (week > 0 && !ScheduleParser.weekIncluded(c.weeks, week)) continue;

                int idx = clamp((c.startSection - 1) / 2);
                Calendar alarm = (Calendar) day.clone();
                alarm.set(Calendar.HOUR_OF_DAY, HOURS[idx]);
                alarm.set(Calendar.MINUTE, MINS[idx]);
                alarm.set(Calendar.SECOND, 0);
                alarm.set(Calendar.MILLISECOND, 0);
                alarm.add(Calendar.MINUTE, -minutes);
                if (alarm.before(now)) continue;

                Intent it = new Intent(ctx, AlarmReceiver.class);
                it.putExtra("name", c.name);
                it.putExtra("room", c.room);
                it.putExtra("teacher", c.teacher);
                it.putExtra("minutes", minutes);
                it.putExtra("classTime", String.format("%02d:%02d", HOURS[idx], MINS[idx]));

                int req = i * 100 + d;
                PendingIntent pi = PendingIntent.getBroadcast(
                        ctx, req, it,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

                if (Build.VERSION.SDK_INT >= 31) {
                    if (am.canScheduleExactAlarms()) {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.getTimeInMillis(), pi);
                    } else {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.getTimeInMillis(), pi);
                    }
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, alarm.getTimeInMillis(), pi);
                }
                count++;
            }
        }
        return count;
    }

    static Calendar parseStart(String s) {
        if (s == null || s.isEmpty()) return null;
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

    /** 某天属于第几教学周（第一周从学期开始日算起） */
    static int weekOf(Calendar start, Calendar day) {
        Calendar a = (Calendar) day.clone();
        a.set(Calendar.HOUR_OF_DAY, 0);
        a.set(Calendar.MINUTE, 0);
        a.set(Calendar.SECOND, 0);
        a.set(Calendar.MILLISECOND, 0);
        long diff = a.getTimeInMillis() - start.getTimeInMillis();
        int days = (int) Math.round(diff / 86400000.0);
        return Math.floorDiv(days, 7) + 1;
    }

    private static int toIso(int calendarDay) {
        return calendarDay == Calendar.SUNDAY ? 7 : calendarDay - 1;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(HOURS.length - 1, v));
    }
}
