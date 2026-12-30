package com.hltz.classreminder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 教务系统「教学质量评价」客户端（复用 LoginClient 的 Cookie 会话）：
 * 列表：GET /xspj/xspj_find.do → xspj_list.do
 * 评价页：GET xspj_edit.do?... → 解析 hidden 参数与每个指标的满分
 * 提交：POST /xspj/xspj_save.do（issubmit=1 正式提交，提交后不可修改）
 * 协议经实测：全满分 + 评语 → 返回「提交成功」，列表「已评/是否提交」变为是。
 */
public class EvaluationClient {
    private static final String BASE = "https://www.hltz.net/hlzy_jsxsd";
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";

    public static class EvalCourse {
        public String name = "";
        public String teacher = "";
        public String score = "";
        public String editUrl = "";
        public boolean submitted = false;
        public boolean selected = false;
    }

    public EvaluationClient() {
        // 复用 LoginClient 的全局 CookieManager
        new LoginClient();
    }

    /** 登录教务系统（与课表同步同一账号） */
    public String login(String account, String password) throws IOException {
        return new LoginClient().login(account, password);
    }

    /** 拉取待评课程列表 */
    public List<EvalCourse> fetchCourses() throws IOException {
        String find = get(BASE + "/xspj/xspj_find.do");
        Matcher lm = Pattern.compile("href=\"([^\"]*xspj_list\\.do[^\"]*)\"").matcher(find);
        if (!lm.find()) throw new IOException("未找到评教入口（评教可能未开放或已结束）");
        String listHtml = get(abs(lm.group(1)));

        List<EvalCourse> out = new ArrayList<>();
        Pattern trP = Pattern.compile("<tr[^>]*>(.*?)</tr>", Pattern.DOTALL);
        Pattern tdP = Pattern.compile("<td[^>]*>(.*?)</td>", Pattern.DOTALL);
        Pattern hrP = Pattern.compile("href=\"([^\"]*xspj_edit\\.do[^\"]*)\"");
        Matcher trm = trP.matcher(listHtml);
        while (trm.find()) {
            String tr = trm.group(1);
            Matcher hm = hrP.matcher(tr);
            if (!hm.find()) continue;
            List<String> cells = new ArrayList<>();
            Matcher tdm = tdP.matcher(tr);
            while (tdm.find()) cells.add(strip(tdm.group(1)));
            if (cells.size() < 8) continue;

            EvalCourse c = new EvalCourse();
            c.name = cells.get(2);
            c.teacher = cells.get(3);
            c.score = cells.get(5);
            c.submitted = "是".equals(cells.get(7));
            c.editUrl = abs(hm.group(1));
            out.add(c);
        }
        return out;
    }

    /** 单门课：所有指标填满分 + 评语 + 正式提交（issubmit=1），返回系统响应 */
    public String evaluate(EvalCourse c, String comment) throws IOException {
        String html = get(c.editUrl);

        // 每个指标满分（hidden id="pj06fz_N" value="满分"）
        Map<String, String> full = new HashMap<>();
        Matcher fm = Pattern.compile("id=\"pj06fz_(\\d+)\"[^>]*?value=\"([^\"]+)\"").matcher(html);
        while (fm.find()) full.put(fm.group(1), fm.group(2));
        if (full.isEmpty()) {
            Matcher fm2 = Pattern.compile("value=\"([^\"]+)\"[^>]*?id=\"pj06fz_(\\d+)\"").matcher(html);
            while (fm2.find()) full.put(fm2.group(2), fm2.group(1));
        }
        if (full.isEmpty()) throw new IOException("未找到评分项");

        List<String[]> params = new ArrayList<>();
        Matcher im = Pattern.compile("<input[^>]*>", Pattern.DOTALL).matcher(html);
        while (im.find()) {
            String tag = im.group(0).replaceAll("\\s+", " ");
            Matcher nm = Pattern.compile("name=\"([^\"]+)\"").matcher(tag);
            Matcher ty = Pattern.compile("type=\"([^\"]+)\"").matcher(tag);
            Matcher vl = Pattern.compile("value=\"([^\"]*)\"").matcher(tag);
            if (!nm.find() || !ty.find()) continue;
            String name = nm.group(1);
            String type = ty.group(1);
            String value = vl.find() ? vl.group(1) : "";
            if ("hidden".equals(type)) {
                params.add(new String[]{name, value});
            }
        }

        // 评分项填满分
        for (Map.Entry<String, String> e : full.entrySet()) {
            params.add(new String[]{"pj06fz" + e.getKey(), e.getValue()});
        }
        // 评语（必填）
        params.add(new String[]{"jynr", comment});

        // 强制正式提交
        boolean hasSubmit = false;
        for (String[] p : params) {
            if ("issubmit".equals(p[0])) {
                p[1] = "1";
                hasSubmit = true;
            }
        }
        if (!hasSubmit) params.add(new String[]{"issubmit", "1"});

        StringBuilder body = new StringBuilder();
        for (String[] p : params) {
            if (body.length() > 0) body.append("&");
            body.append(URLEncoder.encode(p[0], "UTF-8")).append("=")
                    .append(URLEncoder.encode(p[1], "UTF-8"));
        }
        return post(BASE + "/xspj/xspj_save.do", body.toString(), c.editUrl);
    }

    // ---------------- HTTP ----------------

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

    private static String get(String url) throws IOException {
        HttpURLConnection c = open(url, "GET");
        c.setRequestProperty("Referer", BASE + "/xspj/xspj_find.do");
        byte[] b = readBytes(c);
        c.disconnect();
        return new String(b, "UTF-8");
    }

    private static String post(String url, String body, String referer) throws IOException {
        HttpURLConnection c = open(url, "POST");
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        c.setRequestProperty("Referer", referer);
        c.setDoOutput(true);
        OutputStream os = c.getOutputStream();
        os.write(body.getBytes("UTF-8"));
        os.flush();
        os.close();
        byte[] b = readBytes(c);
        c.disconnect();
        String utf8 = new String(b, "UTF-8");
        if (utf8.contains("成功")) return utf8;
        String gbk = new String(b, "GBK");
        return gbk.contains("成功") ? gbk : utf8;
    }

    private static byte[] readBytes(HttpURLConnection c) throws IOException {
        InputStream is;
        try {
            is = c.getInputStream();
        } catch (IOException e) {
            is = c.getErrorStream();
        }
        if (is == null) return new byte[0];
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        is.close();
        return bos.toByteArray();
    }

    private static String strip(String html) {
        String t = html.replaceAll("<[^>]+>", " ").replace("&nbsp;", " ");
        t = t.replaceAll("\\s+", " ").trim();
        return t;
    }

    private static String abs(String url) {
        if (url.startsWith("http")) return url;
        if (url.startsWith("/")) return "https://www.hltz.net" + url;
        return BASE + "/" + url;
    }
}
