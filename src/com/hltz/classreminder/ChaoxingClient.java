package com.hltz.classreminder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.CookieHandler;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 学习通客户端：
 * 登录：AES/CBC 固定密钥 u2oh6Vu^HWe4_AES 加密账号密码 → POST passport2.chaoxing.com/fanyalogin
 * 列表：POST notice.chaoxing.com/pc/notice/getNoticeList
 * 状态：GET 作业链接 → 页面含「打回理由」=已打回；含 resultNum=已完成取分数；否则未完成
 */
public class ChaoxingClient {

    private static final String AES_KEY = "u2oh6Vu^HWe4_AES";
    private static final String UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36";

    public ChaoxingClient() {
        CookieManager cm = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        CookieHandler.setDefault(cm);
    }

    public boolean login(String user, String pass) throws Exception {
        HttpURLConnection warm = open("https://passport2.chaoxing.com/login?fid=&refer=https%3A%2F%2Fi.chaoxing.com", "GET");
        readAll(warm);
        warm.disconnect();

        String body = "fid=-1"
                + "&uname=" + URLEncoder.encode(aes(user), "UTF-8")
                + "&password=" + URLEncoder.encode(aes(pass), "UTF-8")
                + "&refer=" + URLEncoder.encode("https://i.chaoxing.com", "UTF-8")
                + "&t=true&forbidotherlogin=0&validate=&doubleFactorLogin=0&independentId=0&independentNameId=";

        HttpURLConnection post = open("https://passport2.chaoxing.com/fanyalogin", "POST");
        post.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        post.setDoOutput(true);
        OutputStream os = post.getOutputStream();
        os.write(body.getBytes("UTF-8"));
        os.flush();
        os.close();
        String resp = readAll(post);
        post.disconnect();
        return resp != null && resp.contains("\"status\":true");
    }

    /** 拉取作业通知列表（不含状态，状态需逐条 check） */
    public List<Assignment> fetchAssignments() throws Exception {
        HttpURLConnection warm = open("https://i.chaoxing.com/base", "GET");
        readAll(warm);
        warm.disconnect();

        String body = "type=2&notice_type=&lastValue=&sort=&folderUUID=&kw=&startTime=&endTime="
                + "&gKw=&gName=&year=&tag=&fidsCode=&queryFolderNoticePrevYear=&filterSenderPuids=&filterTags=";
        HttpURLConnection post = open("https://notice.chaoxing.com/pc/notice/getNoticeList", "POST");
        post.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        post.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        post.setDoOutput(true);
        OutputStream os = post.getOutputStream();
        os.write(body.getBytes("UTF-8"));
        os.flush();
        os.close();
        String resp = readAll(post);
        post.disconnect();

        List<Assignment> out = new ArrayList<>();
        if (resp == null || resp.isEmpty()) return out;

        JSONObject json = new JSONObject(resp);
        JSONObject notices = json.optJSONObject("notices");
        if (notices == null) return out;
        JSONArray list = notices.optJSONArray("list");
        if (list == null) return out;

        for (int i = 0; i < list.length(); i++) {
            JSONObject n = list.optJSONObject(i);
            if (n == null) continue;
            String content = n.optString("content", "");
            if (!content.contains("作业名称")) continue;

            Assignment a = new Assignment();
            a.idCode = n.optString("idCode", "");
            a.time = n.optString("completeTime", "");
            a.course = extract(content, "课程名称：");
            a.title = extract(content, "作业名称：");
            a.reason = extract(content, "打回理由：");
            if (content.contains("打回")) a.status = "已打回";

            String attach = n.optString("attachment", "");
            if (!attach.isEmpty()) {
                try {
                    JSONArray arr = new JSONArray(attach);
                    if (arr.length() > 0) {
                        JSONObject att = arr.optJSONObject(0);
                        JSONObject aw = att == null ? null : att.optJSONObject("att_web");
                        if (aw != null) a.workUrl = aw.optString("url", "");
                    }
                } catch (Exception ignored) { }
            }
            out.add(a);
        }
        return out;
    }

    /** 检查单条作业状态 */
    public Assignment checkStatus(Assignment a) {
        if (a.workUrl == null || a.workUrl.isEmpty()) {
            if (a.status.isEmpty()) a.status = "未完成";
            return a;
        }
        try {
            String html = "";
            String finalUrl = "";
            for (int attempt = 0; attempt < 4; attempt++) {
                try {
                    HttpURLConnection c = open(a.workUrl, "GET");
                    c.setRequestProperty("Referer", "https://i.chaoxing.com");
                    html = readAll(c);
                    finalUrl = c.getURL() == null ? "" : c.getURL().toString();
                    c.disconnect();
                } catch (Exception e) {
                    html = "";
                }
                if (html == null) html = "";
                boolean blocked = html.contains("提示页面") || html.contains("antispider") || html.length() < 15000;
                if (!blocked) break;
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException ignored) { }
            }
            if (html == null) html = "";

            // 反爬验证页 / 提示页：重试后仍失败则按未完成处理
            if (html.contains("提示页面") || html.contains("antispider") || html.length() < 15000) {
                a.status = "未完成";
                return a;
            }

            // 已完成优先：已作答 / 已批阅 / 等待教师批阅（打回后重新提交的也会命中这里）
            if (html.contains("resultNum") || html.contains("我的答案") || html.contains("正确答案")
                    || html.contains("等待教师批阅") || html.contains("待批阅")) {
                a.status = "已完成";
                Matcher m = Pattern.compile("resultNum\"[^>]*>\\s*<i[^>]*>([^<]*)</i>").matcher(html);
                if (m.find()) a.score = m.group(1).trim();
                return a;
            }

            // 打回（未重新提交）
            if (html.contains("打回理由") || html.contains("打回重做")) {
                a.status = "已打回";
                Matcher m = Pattern.compile("打回理由：?</h2>\\s*<p[^>]*>([^<]*)").matcher(html);
                if (!m.find()) m = Pattern.compile("打回理由：?([^<]{1,80})").matcher(html);
                if (m.find()) a.reason = m.group(1).trim();
                return a;
            }

            // 有「暂时保存」按钮 = 草稿未提交
            if (html.contains("暂时保存")) {
                a.status = "未完成";
                return a;
            }

            // 小组任务已提交
            if (html.contains("提交时间")) {
                a.status = "已完成";
                return a;
            }

            // 做题页但没有草稿按钮 = 已提交，等待教师批阅
            if (finalUrl.contains("/dowork")) {
                a.status = "已完成";
                return a;
            }

            a.status = "未完成";
        } catch (Exception e) {
            a.status = "未完成";
        }
        return a;
    }

    private static String extract(String text, String key) {
        int i = text.indexOf(key);
        if (i < 0) return "";
        String rest = text.substring(i + key.length());
        int j = rest.indexOf('\r');
        if (j < 0) j = rest.indexOf('\n');
        if (j < 0) j = rest.length();
        return rest.substring(0, j).trim();
    }

    private static String aes(String text) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        byte[] key = AES_KEY.getBytes("UTF-8");
        SecretKeySpec spec = new SecretKeySpec(key, "AES");
        IvParameterSpec iv = new IvParameterSpec(key);
        cipher.init(Cipher.ENCRYPT_MODE, spec, iv);
        byte[] enc = cipher.doFinal(text.getBytes("UTF-8"));
        return android.util.Base64.encodeToString(enc, android.util.Base64.NO_WRAP);
    }

    private static HttpURLConnection open(String url, String method) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
        return c;
    }

    private static String readAll(HttpURLConnection c) throws IOException {
        InputStream is;
        try {
            is = c.getInputStream();
        } catch (IOException e) {
            is = c.getErrorStream();
        }
        if (is == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        is.close();
        return new String(bos.toByteArray(), "UTF-8");
    }
}
