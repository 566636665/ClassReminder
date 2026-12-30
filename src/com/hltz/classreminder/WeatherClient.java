package com.hltz.classreminder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

/**
 * 天气客户端：用 open-meteo 免费接口（无需 key），取逐小时降水概率。
 * 默认坐标用云浮校区附近。
 */
public class WeatherClient {

    private static final double LAT = 22.93;
    private static final double LON = 111.58;

    /** 返回 "yyyy-MM-dd HH" -> 降水概率(%)，失败自动重试一次 */
    public Map<String, Integer> fetchHourlyProb() {
        try {
            return fetchHourlyProbOnce();
        } catch (Exception e) {
            try {
                Thread.sleep(800);
                return fetchHourlyProbOnce();
            } catch (Exception ignored) {
                return new HashMap<>();
            }
        }
    }

    private Map<String, Integer> fetchHourlyProbOnce() throws Exception {
        String url = "https://api.open-meteo.com/v1/forecast?latitude=" + LAT + "&longitude=" + LON
                + "&hourly=precipitation_probability,weathercode&timezone=Asia%2FShanghai&forecast_days=8";
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) ClassReminder/3.3");
        String body = readAll(c);
        c.disconnect();

        Map<String, Integer> out = new HashMap<>();
        if (body == null || body.isEmpty()) return out;

        JSONObject json = new JSONObject(body);
        JSONObject hourly = json.optJSONObject("hourly");
        if (hourly == null) return out;

        JSONArray times = hourly.optJSONArray("time");
        JSONArray probs = hourly.optJSONArray("precipitation_probability");
        JSONArray codes = hourly.optJSONArray("weathercode");
        if (times == null || probs == null) return out;

        for (int i = 0; i < times.length(); i++) {
            String t = times.optString(i, "");
            if (t.length() < 13) continue;
            String key = t.substring(0, 13); // yyyy-MM-dd HH
            int prob = probs.optInt(i, 0);
            int code = codes == null ? 0 : codes.optInt(i, 0);
            // 雨/阵雨/雷雨
            boolean rainy = (code >= 51 && code <= 67) || (code >= 80 && code <= 82) || (code >= 95);
            if (rainy) prob = Math.max(prob, 70);
            out.put(key, prob);
        }
        return out;
    }

    /** 和风天气逐小时（24小时），返回 "yyyy-MM-dd HH" -> 降水概率(%) */
    public Map<String, Integer> fetchQWeatherHourly(String key, String host) throws Exception {
        String h = host == null ? "" : host.trim();
        if (h.startsWith("https://")) h = h.substring(8);
        if (h.startsWith("http://")) h = h.substring(7);
        if (h.endsWith("/")) h = h.substring(0, h.length() - 1);
        String url = "https://" + h + "/v7/weather/24h?location=" + LON + "," + LAT + "&key=" + key;
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) ClassReminder/3.9");
        String body = readAll(c);
        c.disconnect();

        Map<String, Integer> out = new HashMap<>();
        if (body == null || body.isEmpty()) return out;

        JSONObject json = new JSONObject(body);
        JSONArray hourly = json.optJSONArray("hourly");
        if (hourly == null) return out;

        for (int i = 0; i < hourly.length(); i++) {
            JSONObject o = hourly.optJSONObject(i);
            if (o == null) continue;
            String fxTime = o.optString("fxTime", "");
            if (fxTime.length() < 13) continue;
            String k = fxTime.substring(0, 13).replace('T', ' ');
            int pop = o.optInt("pop", 0);
            String text = o.optString("text", "");
            if (text.contains("雨")) pop = Math.max(pop, 70);
            out.put(k, pop);
        }
        return out;
    }

    /** 兜底数据源：中国天气网每日预报（国内可访问），返回 ymd -> 天气描述 */
    public Map<String, String> fetchDailyWeather() throws Exception {
        String url = "http://t.weather.itboy.net/api/weather/city/101280901";
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(12000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) ClassReminder/3.7");
        String body = readAll(c);
        c.disconnect();

        Map<String, String> out = new HashMap<>();
        if (body == null || body.isEmpty()) return out;
        JSONObject json = new JSONObject(body);
        JSONObject data = json.optJSONObject("data");
        if (data == null) return out;
        JSONArray arr = data.optJSONArray("forecast");
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String ymd = o.optString("ymd", "");
            String type = o.optString("type", "");
            if (!ymd.isEmpty()) out.put(ymd, type);
        }
        return out;
    }

    private static String readAll(HttpURLConnection c) throws Exception {
        InputStream is;
        try {
            is = c.getInputStream();
        } catch (Exception e) {
            is = c.getErrorStream();
        }
        if (is == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        is.close();
        return new String(bos.toByteArray(), "UTF-8");
    }
}
