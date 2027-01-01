package com.hltz.classreminder;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 本地存储：账号、提前分钟数、课表、学期信息。全部只存在本机，不上传。 */
public class Store {
    private static final String NAME = "class_reminder";
    private final SharedPreferences sp;

    public Store(Context c) {
        sp = c.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public String account() { return sp.getString("account", ""); }
    public void setAccount(String v) { sp.edit().putString("account", v).apply(); }

    public String password() { return sp.getString("password", ""); }
    public void setPassword(String v) { sp.edit().putString("password", v).apply(); }

    public int advanceMinutes() { return sp.getInt("advance", 20); }
    public void setAdvanceMinutes(int v) { sp.edit().putInt("advance", v).apply(); }

    public String lastSync() { return sp.getString("lastSync", ""); }
    public void setLastSync(String v) { sp.edit().putString("lastSync", v).apply(); }

    public String semesterStart() { return sp.getString("semesterStart", ""); }
    public void setSemesterStart(String v) { sp.edit().putString("semesterStart", v).apply(); }

    public String sjms() { return sp.getString("sjms", ""); }
    public void setSjms(String v) { sp.edit().putString("sjms", v).apply(); }

    public String xnxq() { return sp.getString("xnxq", ""); }
    public void setXnxq(String v) { sp.edit().putString("xnxq", v).apply(); }

    /** 周末是否自动切换到下一周课表（默认关闭） */
    public boolean weekendAuto() { return sp.getBoolean("weekend_auto", false); }
    public void setWeekendAuto(boolean v) { sp.edit().putBoolean("weekend_auto", v).apply(); }

    /** 是否自定义提前提醒时间（默认关闭 = 固定 20 分钟） */
    public boolean customAdvance() { return sp.getBoolean("custom_advance", false); }
    public void setCustomAdvance(boolean v) { sp.edit().putBoolean("custom_advance", v).apply(); }

    /** 深色模式（手动开关，会记住） */
    public boolean darkMode() { return sp.getBoolean("dark_mode", false); }
    public void setDarkMode(boolean v) { sp.edit().putBoolean("dark_mode", v).apply(); }

    /** 下雨提醒开关（默认开启，可手动关闭） */
    public boolean weatherEnabled() { return sp.getBoolean("weather_enabled", true); }
    public void setWeatherEnabled(boolean v) { sp.edit().putBoolean("weather_enabled", v).apply(); }

    /** 和风天气 API Key / 专属 Host（可选，用户在设置中自行填写） */
    public String qweatherKey() { return sp.getString("qweather_key", ""); }
    public void setQweatherKey(String v) { sp.edit().putString("qweather_key", v == null ? "" : v.trim()).apply(); }

    public String qweatherHost() { return sp.getString("qweather_host", ""); }
    public void setQweatherHost(String v) { sp.edit().putString("qweather_host", v == null ? "" : v.trim()).apply(); }

    /** 学习通账号密码（可选，作业列表用，用户自行填写） */
    public String cxUser() { return sp.getString("cx_user", ""); }
    public void setCxUser(String v) { sp.edit().putString("cx_user", v == null ? "" : v.trim()).apply(); }

    public String cxPass() { return sp.getString("cx_pass", ""); }
    public void setCxPass(String v) { sp.edit().putString("cx_pass", v == null ? "" : v.trim()).apply(); }

    public void saveWeeks(List<WeekInfo> list) {
        JSONArray arr = new JSONArray();
        try {
            for (WeekInfo w : list) {
                JSONObject o = new JSONObject();
                o.put("index", w.index);
                o.put("date", w.date);
                o.put("label", w.label);
                arr.put(o);
            }
        } catch (Exception ignored) { }
        sp.edit().putString("weeks", arr.toString()).apply();
    }

    public List<WeekInfo> loadWeeks() {
        List<WeekInfo> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString("weeks", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                WeekInfo w = new WeekInfo();
                w.index = o.optInt("index", 0);
                w.date = o.optString("date", "");
                w.label = o.optString("label", "");
                list.add(w);
            }
        } catch (Exception ignored) { }
        return list;
    }

    public void saveCourses(List<Course> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Course c : list) {
                JSONObject o = new JSONObject();
                o.put("name", c.name);
                o.put("teacher", c.teacher);
                o.put("room", c.room);
                o.put("day", c.dayOfWeek);
                o.put("start", c.startSection);
                o.put("end", c.endSection);
                o.put("weeks", c.weeks);
                arr.put(o);
            }
        } catch (Exception ignored) { }
        sp.edit().putString("courses", arr.toString()).apply();
    }

    /** 保存课表的节次行（可动态，支持 11-12 节）和备注 */
    public void saveKbMeta(List<ScheduleParser.KbRow> rows, String remark) {
        JSONArray arr = new JSONArray();
        try {
            for (ScheduleParser.KbRow r : rows) {
                JSONObject o = new JSONObject();
                o.put("s", r.startSection);
                o.put("e", r.endSection);
                o.put("t", r.timeText);
                o.put("l", r.label);
                arr.put(o);
            }
        } catch (Exception ignored) { }
        sp.edit().putString("kb_rows", arr.toString())
                .putString("kb_remark", remark == null ? "" : remark).apply();
    }

    public List<ScheduleParser.KbRow> loadKbRows() {
        List<ScheduleParser.KbRow> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString("kb_rows", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                ScheduleParser.KbRow r = new ScheduleParser.KbRow();
                r.startSection = o.optInt("s", 0);
                r.endSection = o.optInt("e", 0);
                r.timeText = o.optString("t", "");
                r.label = o.optString("l", "");
                list.add(r);
            }
        } catch (Exception ignored) { }
        return list;
    }

    public String loadRemark() { return sp.getString("kb_remark", ""); }

    public List<Course> loadCourses() {
        List<Course> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString("courses", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Course c = new Course();
                c.name = o.optString("name", "");
                c.teacher = o.optString("teacher", "");
                c.room = o.optString("room", "");
                c.dayOfWeek = o.optInt("day", 0);
                c.startSection = o.optInt("start", 0);
                c.endSection = o.optInt("end", 0);
                c.weeks = o.optString("weeks", "");
                list.add(c);
            }
        } catch (Exception ignored) { }
        return list;
    }

    /** 系统更新通知：远程版本信息 + 已读版本号（红点 = remoteCode > seenCode） */
    public int updateRemoteCode() { return sp.getInt("update_remote_code", 0); }
    public String updateRemoteName() { return sp.getString("update_remote_name", ""); }
    public String updateRemoteUrl() { return sp.getString("update_remote_url", ""); }
    public String updateNotes() { return sp.getString("update_notes", ""); }

    public void setUpdateNotice(int code, String name, String url, String notes) {
        sp.edit()
                .putInt("update_remote_code", code)
                .putString("update_remote_name", name == null ? "" : name)
                .putString("update_remote_url", url == null ? "" : url)
                .putString("update_notes", notes == null ? "" : notes)
                .apply();
    }

    public void clearUpdateNotice() {
        sp.edit()
                .putInt("update_remote_code", 0)
                .putString("update_remote_name", "")
                .putString("update_remote_url", "")
                .putString("update_notes", "")
                .apply();
    }

    public int updateSeenCode() { return sp.getInt("update_seen_code", 0); }
    public void setUpdateSeenCode(int code) { sp.edit().putInt("update_seen_code", code).apply(); }
}
