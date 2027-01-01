package com.hltz.classreminder;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 通知中心：App 系统更新通知。
 * - 开启 App 时静默检查 version.json，发现新版本会记录更新通知，入口亮红点
 * - 进入本页视为已读（红点消失）
 * - 点「立即更新」用 App 内置下载（DownloadManager），完成后自动弹出安装
 */
public class NoticeActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout listBox;
    private TextView tvStatus;
    private Button btnRefresh;
    private boolean loading = false;
    private boolean checking = false;
    private long downloadId = -1;
    private BroadcastReceiver downloadReceiver;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(buildUi());

        Store st = new Store(this);
        // 进入通知页视为已读
        if (st.updateRemoteCode() > 0) {
            st.setUpdateSeenCode(st.updateRemoteCode());
        }
        render();

        downloadReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (id != -1 && id == downloadId) {
                    DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    Uri uri = dm != null ? dm.getUriForDownloadedFile(id) : null;
                    if (uri != null) {
                        installApk(uri);
                    } else {
                        toast("下载失败或被取消");
                    }
                }
            }
        };
        IntentFilter df = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(downloadReceiver, df, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(downloadReceiver, df);
        }
        startCheck();
    }

    @Override
    protected void onDestroy() {
        if (downloadReceiver != null) {
            try {
                unregisterReceiver(downloadReceiver);
            } catch (Exception ignored) { }
            downloadReceiver = null;
        }
        super.onDestroy();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#F5F7FB"));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Color.parseColor("#4F46E5"));
        bar.setPadding(dp(10), dp(10), dp(10), dp(10));

        TextView back = new TextView(this);
        back.setText("‹ 返回");
        back.setTextColor(Color.WHITE);
        back.setTextSize(14);
        back.setPadding(0, dp(4), dp(10), dp(4));
        back.setOnClickListener(v -> finish());
        bar.addView(back);

        TextView title = new TextView(this);
        title.setText("通知");
        title.setTextColor(Color.WHITE);
        title.setTextSize(16);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        btnRefresh = new Button(this);
        btnRefresh.setText("刷新");
        btnRefresh.setAllCaps(false);
        btnRefresh.setTextSize(12);
        btnRefresh.setTextColor(Color.WHITE);
        btnRefresh.setBackground(roundRect("#3F37C9", dp(8)));
        btnRefresh.setPadding(dp(12), dp(2), dp(12), dp(2));
        btnRefresh.setOnClickListener(v -> startCheck());
        bar.addView(btnRefresh);
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        tvStatus = new TextView(this);
        tvStatus.setTextSize(12);
        tvStatus.setTextColor(Color.parseColor("#6B7280"));
        tvStatus.setPadding(dp(14), dp(10), dp(14), dp(4));
        root.addView(tvStatus);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(12), dp(4), dp(12), dp(16));
        sv.addView(listBox, new ViewGroup.LayoutParams(-1, -2));
        root.addView(sv);
        return root;
    }

    private GradientDrawable roundRect(String fill, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor(fill));
        d.setCornerRadius(radius);
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    private int appVersionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    /** 从 GitHub 读取 version.json（多源回退：raw / jsDelivr / API） */
    private static String fetchVersionJson() {
        String[] urls = {
                "https://raw.githubusercontent.com/566636665/ClassReminder/main/version.json",
                "https://cdn.jsdelivr.net/gh/566636665/ClassReminder@main/version.json",
                "https://api.github.com/repos/566636665/ClassReminder/contents/version.json"
        };
        for (String u : urls) {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(10000);
                c.setInstanceFollowRedirects(true);
                c.setRequestProperty("User-Agent", "ClassReminder/Android");
                java.io.InputStream is = c.getInputStream();
                java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
                is.close();
                c.disconnect();
                String body = new String(bos.toByteArray(), "UTF-8");
                if (u.contains("api.github.com")) {
                    org.json.JSONObject o = new org.json.JSONObject(body);
                    String content = o.optString("content", "");
                    body = new String(android.util.Base64.decode(content, android.util.Base64.DEFAULT), "UTF-8");
                }
                if (body.contains("versionCode")) return body;
            } catch (Exception ignored) { }
        }
        return null;
    }

    /** 检查更新并刷新通知内容 */
    private void startCheck() {
        if (checking) return;
        checking = true;
        loading = true;
        btnRefresh.setEnabled(false);
        tvStatus.setText("正在检查更新…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String body = fetchVersionJson();
                try {
                    if (body != null) {
                        org.json.JSONObject o = new org.json.JSONObject(body);
                        final int code = o.optInt("versionCode", 0);
                        final String name = o.optString("versionName", "");
                        final String url = o.optString("apkUrl", "");
                        final String notes = o.optString("releaseNotes", "");
                        Store s2 = new Store(NoticeActivity.this);
                        if (code > appVersionCode()) {
                            s2.setUpdateNotice(code, name, url, notes);
                        } else {
                            s2.clearUpdateNotice();
                        }
                    }
                } catch (Exception ignored) { }
                ui.post(() -> {
                    checking = false;
                    loading = false;
                    btnRefresh.setEnabled(true);
                    render();
                });
            }
        }).start();
    }

    private void render() {
        if (listBox == null) return;
        listBox.removeAllViews();
        Store st = new Store(this);
        final int cur = appVersionCode();
        final int remote = st.updateRemoteCode();
        final String remoteName = st.updateRemoteName();
        final String remoteUrl = st.updateRemoteUrl();
        final String notes = st.updateNotes();

        // 当前版本卡片
        TextView curCard = new TextView(this);
        curCard.setText("当前版本：v" + appVersion() + "（" + cur + "）");
        curCard.setTextSize(12);
        curCard.setTextColor(Color.parseColor("#6B7280"));
        curCard.setPadding(dp(4), dp(4), dp(4), dp(10));
        listBox.addView(curCard);

        if (remote > cur) {
            tvStatus.setText("发现新版本");
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(roundRect("#FFFFFF", dp(12)));
            card.setPadding(dp(14), dp(14), dp(14), dp(14));

            TextView title = new TextView(this);
            title.setText("发现新版本 v" + remoteName);
            title.setTextSize(17);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setTextColor(Color.parseColor("#4F46E5"));
            card.addView(title);

            TextView sub = new TextView(this);
            sub.setText("当前 v" + appVersion() + " → 最新 v" + remoteName);
            sub.setTextSize(11);
            sub.setTextColor(Color.parseColor("#9CA3AF"));
            sub.setPadding(0, dp(4), 0, dp(8));
            card.addView(sub);

            if (notes != null && !notes.trim().isEmpty()) {
                TextView noteView = new TextView(this);
                noteView.setText(notes);
                noteView.setTextSize(13);
                noteView.setTextColor(Color.parseColor("#111827"));
                noteView.setLineSpacing(dp(3), 1f);
                noteView.setPadding(0, 0, 0, dp(10));
                card.addView(noteView);
            }

            TextView btnUpdate = new TextView(this);
            btnUpdate.setText("立即更新");
            btnUpdate.setTextSize(15);
            btnUpdate.setTypeface(null, android.graphics.Typeface.BOLD);
            btnUpdate.setGravity(Gravity.CENTER);
            btnUpdate.setTextColor(Color.WHITE);
            btnUpdate.setBackground(roundRect("#4F46E5", dp(10)));
            btnUpdate.setPadding(0, dp(12), 0, dp(12));
            btnUpdate.setOnClickListener(v -> startDownloadUpdate(remoteUrl, remoteName));
            card.addView(btnUpdate);

            listBox.addView(card);

            TextView tip = new TextView(this);
            tip.setText("点击「立即更新」会在 App 内下载新版 APK，下载完成后自动弹出安装界面（覆盖安装，数据不丢失）。");
            tip.setTextSize(10);
            tip.setTextColor(Color.parseColor("#9CA3AF"));
            tip.setPadding(dp(4), dp(10), dp(4), 0);
            listBox.addView(tip);
        } else {
            tvStatus.setText(loading ? "正在检查更新…" : "已是最新版本");
            TextView ok = new TextView(this);
            ok.setText("已是最新版本 v" + appVersion());
            ok.setTextSize(14);
            ok.setTextColor(Color.parseColor("#16A34A"));
            ok.setGravity(Gravity.CENTER);
            ok.setPadding(0, dp(24), 0, dp(24));
            listBox.addView(ok);

            TextView tip = new TextView(this);
            tip.setText("有新版本时会在这里显示更新通知，并在课表页「🔔 通知」按钮上亮起小红点。");
            tip.setTextSize(10);
            tip.setTextColor(Color.parseColor("#9CA3AF"));
            tip.setPadding(dp(4), dp(10), dp(4), 0);
            listBox.addView(tip);
        }
    }

    // ---------------- 内置下载 ----------------

    private void startDownloadUpdate(String url, String versionName) {
        if (url == null || url.isEmpty()) {
            toast("下载地址为空，请稍后重试");
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                new AlertDialog.Builder(this)
                        .setTitle("需要允许安装应用")
                        .setMessage("在接下来的页面里开启「允许安装未知应用」，然后回到 App 再次点击「立即更新」即可。")
                        .setPositiveButton("去设置", (d, w) -> {
                            try {
                                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + getPackageName())));
                            } catch (Exception e) {
                                toast("无法打开设置");
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
                return;
            }
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (dm == null) {
                toast("系统下载管理器不可用");
                return;
            }
            if (downloadId != -1) {
                try { dm.remove(downloadId); } catch (Exception ignored) { }
            }
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle("课程表 v" + versionName);
            req.setDescription("正在下载新版本…");
            req.setMimeType("application/vnd.android.package-archive");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, "ClassReminder-update.apk");
            downloadId = dm.enqueue(req);
            toast("开始下载新版本，完成后会自动弹出安装");
        } catch (Exception e) {
            toast("下载失败：" + e.getMessage());
        }
    }

    private void installApk(Uri uri) {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW);
            it.setDataAndType(uri, "application/vnd.android.package-archive");
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(it);
        } catch (Exception e) {
            toast("无法启动安装，请到通知栏查看下载");
        }
    }
}
