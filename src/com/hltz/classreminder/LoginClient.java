package com.hltz.classreminder;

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

/**
 * 教务系统网络层（协议经实测确认）。
 * 登录：POST /hlzy_jsxsd/xk/LoginToXk
 *   loginMethod=LoginToXk & userAccount=账号 & userPassword=空 & encoded=Base64(账号)%%%Base64(密码)
 * 课表：GET /hlzy_jsxsd/framework/mainV_index_loadkb.htmlx?rq=all&sjmsValue=<节次模式>&xnxqid=<学年学期>
 */
public class LoginClient {
    public static final String BASE = "https://www.hltz.net/hlzy_jsxsd";
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";

    public LoginClient() {
        CookieManager cm = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        CookieHandler.setDefault(cm);
    }

    public String login(String account, String password) throws IOException {
        HttpURLConnection warm = open(BASE + "/framework/xsMainV.htmlx", "GET");
        readAll(warm);
        warm.disconnect();

        String encoded = base64(account) + "%%%" + base64(password);
        String body = "loginMethod=LoginToXk"
                + "&userAccount=" + URLEncoder.encode(account, "UTF-8")
                + "&userPassword="
                + "&encoded=" + URLEncoder.encode(encoded, "UTF-8");

        HttpURLConnection post = open(BASE + "/xk/LoginToXk", "POST");
        post.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        post.setDoOutput(true);
        OutputStream os = post.getOutputStream();
        os.write(body.getBytes("UTF-8"));
        os.flush();
        os.close();
        String resp = readAll(post);
        post.disconnect();

        if (resp.contains("该账号不存在或密码错误") || resp.contains("密码错误")) {
            throw new IOException("账号或密码错误");
        }
        if (resp.contains("验证码")) {
            throw new IOException("登录需要验证码，请反馈更新");
        }
        return resp;
    }

    /** 个人中心主页，里面有节次模式 id、当前学年学期、周次表 */
    public String fetchMainNew() throws IOException {
        HttpURLConnection c = open(BASE + "/framework/xsMainV_new.htmlx?t1=1", "GET");
        c.setRequestProperty("Referer", BASE + "/framework/xsMainV.htmlx");
        String resp = readAll(c);
        c.disconnect();
        return resp;
    }

    /** 课表 HTML。rq 必须给具体周起始日期或 all，留空会返回「登录已失效」 */
    public String fetchKbHtml(String sjms, String xnxq, String rq) throws IOException {
        String url = BASE + "/framework/mainV_index_loadkb.htmlx?rq=" + URLEncoder.encode(rq, "UTF-8")
                + "&sjmsValue=" + URLEncoder.encode(sjms, "UTF-8")
                + "&xnxqid=" + URLEncoder.encode(xnxq, "UTF-8")
                + "&xswk=false";
        HttpURLConnection c = open(url, "GET");
        c.setRequestProperty("Referer", BASE + "/framework/xsMainV_new.htmlx?t1=1");
        c.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        c.setRequestProperty("Accept", "text/html, */*; q=0.01");
        String resp = readAll(c);
        c.disconnect();
        return resp;
    }

    /** 成绩查询：kksj 留空表示全部学期 */
    public String fetchScores(String kksj) throws IOException {
        // 先打开成绩页面，确保会话上下文正确
        HttpURLConnection page = open(BASE + "/kscj/cjcx_frm", "GET");
        page.setRequestProperty("Referer", BASE + "/framework/xsMainV.htmlx");
        readAll(page);
        page.disconnect();

        String body = "kksj=" + URLEncoder.encode(kksj == null ? "" : kksj, "UTF-8")
                + "&kcxz="
                + "&kcmc="
                + "&xsfs=all";
        HttpURLConnection post = open(BASE + "/kscj/cjcx_list", "POST");
        post.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        post.setRequestProperty("Referer", BASE + "/kscj/cjcx_frm");
        post.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        post.setDoOutput(true);
        OutputStream os = post.getOutputStream();
        os.write(body.getBytes("UTF-8"));
        os.flush();
        os.close();
        String resp = readAll(post);
        post.disconnect();
        return resp;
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

    private static String base64(String s) throws IOException {
        return android.util.Base64.encodeToString(s.getBytes("UTF-8"), android.util.Base64.NO_WRAP);
    }
}
