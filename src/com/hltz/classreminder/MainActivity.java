package com.hltz.classreminder;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String[] PALETTE = {
            "#FBE3E3", "#DCE7FD", "#DDEEF2", "#FCEBD5",
            "#E3E0F7", "#F9E0FA", "#E5F0DC", "#FDE8E0"
    };
    private static final String[] PALETTE_DARK = {
            "#3A2A2A", "#2A3142", "#243A3E", "#3A3326",
            "#302A42", "#3A2A3C", "#283A2A", "#3A2E28"
    };
    private static final String[] WD = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};

    // 署名：只写在程序里，不在界面展示
    private static final String HIDDEN_CREDIT = "本项目由华立学生黄智远与 AI 协作完成";

    private EditText etAccount, etPassword, etAdvance, etQweather, etQweatherHost, etCxUser, etCxPass;
    private CheckBox cbCustom;
    private boolean customAdvance = false;
    private Button btnSync;
    private TextView tvStatus, tvWeekTip, tvWeather, tvNoticeDot;
    private Spinner spTerm, spWeek;
    private LinearLayout gridContainer, settingsPanel;
    private final CheckBox[] dayBoxes = new CheckBox[7];
    private boolean[] dayVisible = {true, true, true, true, true, true, true};
    private boolean weekOnly = false;
    private boolean weekendAuto = false;
    private boolean darkMode = false;
    private boolean weatherEnabled = true;
    private List<WeekInfo> weeks = new ArrayList<>();
    private int selectedWeek = -2;
    private Store store;
    private long downloadId = -1;
    private BroadcastReceiver downloadReceiver;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new Store(this);
        weekendAuto = store.weekendAuto();
        customAdvance = store.customAdvance();
        darkMode = store.darkMode();
        weatherEnabled = store.weatherEnabled();
        setContentView(buildUi());
        initUi();

        createChannel();
        requestNotifPermission();
        ensureExactAlarm();
        ReminderScheduler.scheduleAll(this);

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

        silentCheckUpdate();

        // 每次打开 App 也刷新一次天气闹钟（不依赖同步）
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    java.util.Map<String, Integer> rain = new WeatherClient().fetchHourlyProb();
                    WeatherScheduler.scheduleAll(MainActivity.this, rain);
                } catch (Exception ignored) { }
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateNoticeDot();
    }

    private void updateNoticeDot() {
        if (tvNoticeDot != null) {
            boolean show = store != null && store.updateRemoteCode() > store.updateSeenCode();
            tvNoticeDot.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    /** 静默检查系统更新：有新版则记录更新通知并点亮红点 */
    private void silentCheckUpdate() {
        if (store == null) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String body = fetchVersionJson();
                    if (body == null) return;
                    org.json.JSONObject o = new org.json.JSONObject(body);
                    final int code = o.optInt("versionCode", 0);
                    final String name = o.optString("versionName", "");
                    final String url = o.optString("apkUrl", "");
                    final String notes = o.optString("releaseNotes", "");
                    Store s2 = new Store(MainActivity.this);
                    if (code > appVersionCode()) {
                        s2.setUpdateNotice(code, name, url, notes);
                    } else {
                        s2.clearUpdateNotice();
                    }
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateNoticeDot();
                        }
                    });
                } catch (Exception ignored) { }
            }
        }).start();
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

    private void initUi() {
        etAccount.setText(store.account());
        etPassword.setText(store.password());
        tvStatus.setText(store.lastSync().isEmpty()
                ? "尚未同步。填好账号密码后点下方按钮。"
                : "上次同步：" + store.lastSync());

        // 没有课表时自动展开设置面板，方便第一次同步
        if (store.loadCourses().isEmpty()) {
            settingsPanel.setVisibility(View.VISIBLE);
        }

        weeks = store.loadWeeks();
        setupSpinners();
        renderGrid();
    }

    private int c(String light, String dark) {
        return Color.parseColor(darkMode ? dark : light);
    }

    // ---------------- 检查更新 ----------------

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

    private void checkUpdate() {
        toast("正在检查更新…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String body = fetchVersionJson();
                int remoteCode = 0;
                String remoteName = "";
                String apkUrl = "https://github.com/566636665/ClassReminder/raw/main/dist/ClassReminder.apk";
                try {
                    if (body != null) {
                        org.json.JSONObject o = new org.json.JSONObject(body);
                        remoteCode = o.optInt("versionCode", 0);
                        remoteName = o.optString("versionName", "");
                        String u = o.optString("apkUrl", "");
                        if (!u.isEmpty()) apkUrl = u;
                    }
                } catch (Exception ignored) { }
                final int fCode = remoteCode;
                final String fName = remoteName;
                final String fUrl = apkUrl;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (fCode <= 0) {
                            toast("检查更新失败，请检查网络后重试");
                            return;
                        }
                        int cur = appVersionCode();
                        if (fCode > cur) {
                            store.setUpdateNotice(fCode, fName, fUrl, "");
                            updateNoticeDot();
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("发现新版本 v" + fName)
                                    .setMessage("当前版本：v" + appVersion() + "\n最新版本：v" + fName
                                            + "\n\n点击「下载更新」将在 App 内下载 APK，下载完成后自动弹出安装界面（覆盖安装即可，数据不会丢失）。")
                                    .setPositiveButton("下载更新", (d, w) -> startDownloadUpdate(fUrl, fName))
                                    .setNegativeButton("取消", null)
                                    .show();
                        } else {
                            toast("已是最新版本 v" + appVersion());
                        }
                    }
                });
            }
        }).start();
    }

    /** 内置下载新版 APK（DownloadManager），完成后自动弹出系统安装界面 */
    private void startDownloadUpdate(String url, String versionName) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                new AlertDialog.Builder(this)
                        .setTitle("需要允许安装应用")
                        .setMessage("在接下来的页面里开启「允许安装未知应用」，然后回到 App 再次点击「检查更新」即可。")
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

    /** 动态读取安装包版本号，避免界面写死 */
    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "3.6";
        }
    }

    // ---------------- UI ----------------

    private android.view.View buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(c("#F5F7FB", "#0B0D10"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(14), dp(14), dp(18));
        sv.addView(root, new ViewGroup.LayoutParams(-1, -2));

        // ===== 顶部渐变标题卡 =====
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackground(gradientCards("#4F46E5", "#7C3AED", dp(20)));
        header.setPadding(dp(16), dp(14), dp(14), dp(12));
        header.setElevation(dp(6));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.bottomMargin = dp(10);
        root.addView(header, hlp);

        tvWeather = new TextView(this);
        tvWeather.setTextSize(12);
        tvWeather.setTextColor(Color.parseColor("#92400E"));
        tvWeather.setBackground(roundRect("#FEF3C7", dp(10)));
        tvWeather.setPadding(dp(12), dp(8), dp(12), dp(8));
        tvWeather.setVisibility(View.GONE);
        LinearLayout.LayoutParams wlpWeather = new LinearLayout.LayoutParams(-1, -2);
        wlpWeather.bottomMargin = dp(8);
        root.addView(tvWeather, wlpWeather);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(titleRow, new LinearLayout.LayoutParams(-1, -2));

        TextView title = new TextView(this);
        title.setText("课程表");
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(Color.WHITE);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView btnScore = new TextView(this);
        btnScore.setText("📊 成绩");
        btnScore.setTextSize(12);
        btnScore.setTextColor(Color.WHITE);
        btnScore.setPadding(dp(8), dp(4), dp(8), dp(4));
        btnScore.setOnClickListener(v -> startActivity(new android.content.Intent(this, ScoreActivity.class)));
        titleRow.addView(btnScore);

        TextView btnChaoxing = new TextView(this);
        btnChaoxing.setText("📚 学习通");
        btnChaoxing.setTextSize(12);
        btnChaoxing.setTextColor(Color.WHITE);
        btnChaoxing.setPadding(dp(8), dp(4), dp(8), dp(4));
        btnChaoxing.setOnClickListener(v -> startActivity(new android.content.Intent(this, ChaoxingActivity.class)));
        titleRow.addView(btnChaoxing);

        TextView btnSettings = new TextView(this);
        btnSettings.setText("⚙ 设置");
        btnSettings.setTextSize(12);
        btnSettings.setTextColor(Color.WHITE);
        btnSettings.setPadding(dp(8), dp(4), dp(8), dp(4));
        titleRow.addView(btnSettings);

        TextView btnRefreshTop = new TextView(this);
        btnRefreshTop.setText("🔄 刷新");
        btnRefreshTop.setTextSize(12);
        btnRefreshTop.setTextColor(Color.WHITE);
        btnRefreshTop.setPadding(dp(8), dp(4), dp(2), dp(4));
        btnRefreshTop.setOnClickListener(v -> doSync());
        titleRow.addView(btnRefreshTop);

        TextView headerSub = new TextView(this);
        headerSub.setText("v" + appVersion() + " · 课表 · 提醒 · 成绩 · 学习通");
        headerSub.setTextSize(11);
        headerSub.setTextColor(Color.parseColor("#E0E7FF"));
        headerSub.setPadding(0, dp(4), 0, 0);
        header.addView(headerSub);

        // ===== 设置面板（默认折叠）=====
        settingsPanel = new LinearLayout(this);
        settingsPanel.setOrientation(LinearLayout.VERTICAL);
        settingsPanel.setVisibility(View.GONE);
        settingsPanel.setBackground(roundRect(darkMode ? "#1A1D23" : "#FFFFFF", dp(14)));
        settingsPanel.setPadding(dp(12), dp(6), dp(12), dp(10));
        settingsPanel.setElevation(dp(3));

        CheckBox cbDark = new CheckBox(this);
        cbDark.setText("深色模式（可选）");
        cbDark.setTextSize(12);
        cbDark.setTextColor(c("#4B5563", "#9CA3AF"));
        cbDark.setChecked(darkMode);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(6);
        settingsPanel.addView(cbDark, dlp);
        cbDark.setOnCheckedChangeListener((buttonView, isChecked) -> {
            darkMode = isChecked;
            store.setDarkMode(isChecked);
            setContentView(buildUi());
            initUi();
            settingsPanel.setVisibility(View.VISIBLE);
        });

        CheckBox cbWeather = new CheckBox(this);
        cbWeather.setText("下雨提醒（可选）");
        cbWeather.setTextSize(12);
        cbWeather.setTextColor(c("#4B5563", "#9CA3AF"));
        cbWeather.setChecked(weatherEnabled);
        LinearLayout.LayoutParams wlpW = new LinearLayout.LayoutParams(-1, -2);
        wlpW.topMargin = dp(2);
        settingsPanel.addView(cbWeather, wlpW);
        cbWeather.setOnCheckedChangeListener((buttonView, isChecked) -> {
            weatherEnabled = isChecked;
            store.setWeatherEnabled(isChecked);
            if (!isChecked && tvWeather != null) {
                tvWeather.setVisibility(View.GONE);
            } else {
                renderGrid();
            }
        });

        addLabel(settingsPanel, "学号 / 账号", dp(10));
        etAccount = addField(settingsPanel, "请输入学号", InputType.TYPE_CLASS_TEXT);

        addLabel(settingsPanel, "密码", dp(10));
        etPassword = addField(settingsPanel, "请输入密码",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        addLabel(settingsPanel, "和风天气 Key（可选，精确到小时的下雨提醒）", dp(10));
        etQweather = addField(settingsPanel, "在 console.qweather.com 免费申请后填入", InputType.TYPE_CLASS_TEXT);
        etQweather.setText(store.qweatherKey());

        addLabel(settingsPanel, "和风天气 Host（可选，专属接口域名）", dp(10));
        etQweatherHost = addField(settingsPanel, "如 xxxx.re.qweatherapi.com", InputType.TYPE_CLASS_TEXT);
        etQweatherHost.setText(store.qweatherHost());

        addLabel(settingsPanel, "学习通账号（可选，作业列表用）", dp(10));
        etCxUser = addField(settingsPanel, "学习通手机号 / 账号", InputType.TYPE_CLASS_TEXT);
        etCxUser.setText(store.cxUser());

        addLabel(settingsPanel, "学习通密码（可选）", dp(10));
        etCxPass = addField(settingsPanel, "学习通密码",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etCxPass.setText(store.cxPass());

        addLabel(settingsPanel, "提前多少分钟提醒", dp(10));

        cbCustom = new CheckBox(this);
        cbCustom.setText("自定义提前时间（默认关闭，固定提前 20 分钟）");
        cbCustom.setTextSize(11);
        cbCustom.setTextColor(c("#4B5563", "#9CA3AF"));
        cbCustom.setChecked(customAdvance);
        LinearLayout.LayoutParams calp = new LinearLayout.LayoutParams(-1, -2);
        calp.topMargin = dp(4);
        settingsPanel.addView(cbCustom, calp);

        etAdvance = addField(settingsPanel, "默认 20", InputType.TYPE_CLASS_NUMBER);
        int savedAdvance = store.advanceMinutes() > 0 ? store.advanceMinutes() : 20;
        etAdvance.setText(String.valueOf(savedAdvance));
        etAdvance.setVisibility(customAdvance ? View.VISIBLE : View.GONE);

        cbCustom.setOnCheckedChangeListener((buttonView, isChecked) -> {
            customAdvance = isChecked;
            store.setCustomAdvance(isChecked);
            etAdvance.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            if (isChecked) {
                if (etAdvance.getText().toString().trim().isEmpty()) {
                    etAdvance.setText("20");
                }
                store.setAdvanceMinutes(parseAdvance());
            } else {
                store.setAdvanceMinutes(20);
            }
        });

        btnSync = new Button(this);
        btnSync.setText("保存并同步课表");
        btnSync.setAllCaps(false);
        btnSync.setTextSize(15);
        btnSync.setTextColor(Color.WHITE);
        btnSync.setBackground(gradientCards("#2563EB", "#4F46E5", dp(12)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(46));
        blp.topMargin = dp(14);
        btnSync.setLayoutParams(blp);
        btnSync.setOnClickListener(v -> doSync());
        settingsPanel.addView(btnSync);

        Button btnCheckUpdate = new Button(this);
        btnCheckUpdate.setText("🔄 检查更新");
        btnCheckUpdate.setAllCaps(false);
        btnCheckUpdate.setTextSize(13);
        btnCheckUpdate.setTextColor(c("#374151", "#D1D5DB"));
        btnCheckUpdate.setBackground(roundRect(darkMode ? "#2A2F38" : "#EEF2F7", dp(10)));
        LinearLayout.LayoutParams culp = new LinearLayout.LayoutParams(-1, dp(42));
        culp.topMargin = dp(8);
        btnCheckUpdate.setLayoutParams(culp);
        btnCheckUpdate.setOnClickListener(v -> checkUpdate());
        settingsPanel.addView(btnCheckUpdate);

        tvStatus = new TextView(this);
        tvStatus.setTextSize(12);
        tvStatus.setTextColor(c("#374151", "#D1D5DB"));
        tvStatus.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-1, -2);
        stlp.topMargin = dp(10);
        settingsPanel.addView(tvStatus, stlp);

        btnSettings.setOnClickListener(v -> {
            settingsPanel.setVisibility(settingsPanel.getVisibility() == View.VISIBLE
                    ? View.GONE : View.VISIBLE);
        });

        // ===== 课表区（首屏）=====
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams frlp = new LinearLayout.LayoutParams(-1, -2);
        frlp.topMargin = dp(6);
        root.addView(filterRow, frlp);

        TextView termLabel = new TextView(this);
        termLabel.setText("学期");
        termLabel.setTextSize(12);
        termLabel.setTextColor(c("#6B7280", "#9CA3AF"));
        filterRow.addView(termLabel);

        spTerm = new Spinner(this);
        filterRow.addView(spTerm, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView weekLabel = new TextView(this);
        weekLabel.setText("周次");
        weekLabel.setTextSize(12);
        weekLabel.setTextColor(c("#6B7280", "#9CA3AF"));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
        wlp.leftMargin = dp(10);
        filterRow.addView(weekLabel, wlp);

        spWeek = new Spinner(this);
        filterRow.addView(spWeek, new LinearLayout.LayoutParams(0, -2, 1f));

        tvWeekTip = new TextView(this);
        tvWeekTip.setTextSize(11);
        tvWeekTip.setTextColor(c("#2563EB", "#60A5FA"));
        LinearLayout.LayoutParams wtlp = new LinearLayout.LayoutParams(-1, -2);
        wtlp.topMargin = dp(2);
        root.addView(tvWeekTip, wtlp);

        // 周末自动切换（默认关闭）
        CheckBox cbWeekendAuto = new CheckBox(this);
        cbWeekendAuto.setText("周末自动切换到下一周");
        cbWeekendAuto.setTextSize(11);
        cbWeekendAuto.setTextColor(c("#4B5563", "#9CA3AF"));
        cbWeekendAuto.setChecked(weekendAuto);
        LinearLayout.LayoutParams walp = new LinearLayout.LayoutParams(-1, -2);
        walp.topMargin = dp(0);
        root.addView(cbWeekendAuto, walp);
        cbWeekendAuto.setOnCheckedChangeListener((buttonView, isChecked) -> {
            weekendAuto = isChecked;
            store.setWeekendAuto(isChecked);
            selectedWeek = -2;
            setupSpinners();
            renderGrid();
        });

        // 星期选择
        LinearLayout dayWrap = new LinearLayout(this);
        dayWrap.setOrientation(LinearLayout.VERTICAL);
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = row * 4; i < 7 && i < row * 4 + 4; i++) {
                CheckBox cb = new CheckBox(this);
                cb.setText(WD[i]);
                cb.setTextSize(10);
                cb.setTextColor(c("#374151", "#D1D5DB"));
                cb.setChecked(dayVisible[i]);
                final int idx = i;
                cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    dayVisible[idx] = isChecked;
                    renderGrid();
                });
                dayBoxes[i] = cb;
                line.addView(cb);
            }
            dayWrap.addView(line);
        }
        root.addView(dayWrap);

        // 周一至周五快捷开关
        LinearLayout weekRow = new LinearLayout(this);
        weekRow.setOrientation(LinearLayout.HORIZONTAL);
        weekRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams wrlp = new LinearLayout.LayoutParams(-1, -2);
        root.addView(weekRow, wrlp);

        CheckBox cbWeek = new CheckBox(this);
        cbWeek.setText("周一至周五");
        cbWeek.setTextSize(11);
        cbWeek.setTextColor(c("#374151", "#D1D5DB"));
        cbWeek.setChecked(weekOnly);
        weekRow.addView(cbWeek);

        TextView weekHint = new TextView(this);
        weekHint.setText("默认关闭，开启时展开");
        weekHint.setTextSize(10);
        weekHint.setTextColor(c("#9CA3AF", "#6B7280"));
        LinearLayout.LayoutParams whlp = new LinearLayout.LayoutParams(-2, -2);
        whlp.leftMargin = dp(6);
        weekRow.addView(weekHint, whlp);

        cbWeek.setOnCheckedChangeListener((buttonView, isChecked) -> {
            weekOnly = isChecked;
            for (int i = 0; i < 7; i++) {
                boolean sel = isChecked ? (i < 5) : true;
                dayVisible[i] = sel;
                dayBoxes[i].setChecked(sel);
                dayBoxes[i].setEnabled(!isChecked || i < 5);
            }
            renderGrid();
        });

        if (weekOnly) {
            for (int i = 5; i < 7; i++) dayBoxes[i].setEnabled(false);
        }

        LinearLayout.LayoutParams gclp = new LinearLayout.LayoutParams(-1, -2);
        gclp.topMargin = dp(6);
        gridContainer = new LinearLayout(this);
        gridContainer.setOrientation(LinearLayout.VERTICAL);
        gridContainer.setBackground(roundRect(darkMode ? "#14171C" : "#FFFFFF", dp(12)));
        gridContainer.setPadding(dp(5), dp(5), dp(5), dp(5));
        root.addView(gridContainer, gclp);

        // 设置面板放到课表下面
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(-1, -2);
        splp.topMargin = dp(14);
        root.addView(settingsPanel, splp);

        TextView tips = new TextView(this);
        tips.setText("提示：设置「自启动」并把电池策略设为「不限制」，提醒才不会被系统杀掉。点课程格子可看完整信息。");
        tips.setTextSize(10);
        tips.setTextColor(c("#9CA3AF", "#6B7280"));
        tips.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(14);
        root.addView(tips, tlp);

        // ===== 底部按钮：通知（带红点）+ 一键评教（显眼大按钮） =====
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams arlp = new LinearLayout.LayoutParams(-1, -2);
        arlp.topMargin = dp(14);
        root.addView(actionRow, arlp);

        FrameLayout noticeWrap = new FrameLayout(this);
        LinearLayout.LayoutParams nwlp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        nwlp.rightMargin = dp(8);
        actionRow.addView(noticeWrap, nwlp);

        TextView btnNotice = new TextView(this);
        btnNotice.setText("🔔 通知");
        btnNotice.setTextSize(14);
        btnNotice.setGravity(Gravity.CENTER);
        btnNotice.setTextColor(c("#4F46E5", "#A5B4FC"));
        btnNotice.setBackground(roundRect(darkMode ? "#1E1B4B" : "#EEF2FF", dp(12)));
        btnNotice.setOnClickListener(v -> startActivity(new Intent(this, NoticeActivity.class)));
        noticeWrap.addView(btnNotice, new FrameLayout.LayoutParams(-1, dp(46)));

        tvNoticeDot = new TextView(this);
        tvNoticeDot.setText("●");
        tvNoticeDot.setTextSize(11);
        tvNoticeDot.setTextColor(Color.parseColor("#EF4444"));
        FrameLayout.LayoutParams dlpDot = new FrameLayout.LayoutParams(-2, -2);
        dlpDot.gravity = Gravity.TOP | Gravity.END;
        dlpDot.topMargin = dp(3);
        dlpDot.rightMargin = dp(8);
        noticeWrap.addView(tvNoticeDot, dlpDot);
        updateNoticeDot();

        TextView btnEval = new TextView(this);
        btnEval.setText("📝 一键评教");
        btnEval.setTextSize(15);
        btnEval.setTypeface(null, android.graphics.Typeface.BOLD);
        btnEval.setGravity(Gravity.CENTER);
        btnEval.setTextColor(Color.WHITE);
        btnEval.setBackground(gradientCards("#4F46E5", "#7C3AED", dp(12)));
        btnEval.setElevation(dp(3));
        btnEval.setOnClickListener(v -> startActivity(new Intent(this, EvaluationActivity.class)));
        actionRow.addView(btnEval, new LinearLayout.LayoutParams(0, dp(46), 1.3f));

        return sv;
    }

    private void addLabel(LinearLayout parent, String text, int topMargin) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTextColor(c("#4B5563", "#9CA3AF"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = topMargin;
        tv.setLayoutParams(lp);
        parent.addView(tv);
    }

    private EditText addField(LinearLayout parent, String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setTextSize(14);
        e.setSingleLine(true);
        e.setBackground(roundRect(darkMode ? "#1A1D23" : "#FFFFFF", dp(10)));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        e.setTextColor(c("#111827", "#E5E7EB"));
        e.setHintTextColor(c("#9CA3AF", "#6B7280"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        parent.addView(e, lp);
        return e;
    }

    private GradientDrawable roundRect(String color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor(color));
        d.setCornerRadius(radius);
        return d;
    }

    private GradientDrawable gradientCards(String start, String end, int radius) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.parseColor(start), Color.parseColor(end)});
        d.setCornerRadius(radius);
        return d;
    }

    private GradientDrawable borderRect(String fill, String stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor(fill));
        d.setCornerRadius(dp(5));
        d.setStroke(dp(1), Color.parseColor(stroke));
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ---------------- 提前 / 学期 / 周次 ----------------

    private int parseAdvance() {
        try {
            int v = Integer.parseInt(etAdvance.getText().toString().trim());
            if (v < 1) v = 1;
            if (v > 120) v = 120;
            return v;
        } catch (Exception e) {
            return 20;
        }
    }

    private void setupSpinners() {
        String term = store.xnxq().isEmpty() ? "2026-2027-1" : store.xnxq();

        ArrayAdapter<String> termAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, new String[]{term}) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(c("#111827", "#E5E7EB"));
                tv.setTextSize(13);
                return tv;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(position, convertView, parent);
                tv.setTextColor(c("#111827", "#E5E7EB"));
                return tv;
            }
        };
        termAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spTerm.setAdapter(termAdapter);

        if (selectedWeek == -2) {
            Calendar now = Calendar.getInstance();
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(now.getTime());
            int cur = ScheduleParser.currentWeekIndex(weeks, today);
            int dow = now.get(Calendar.DAY_OF_WEEK);
            boolean weekend = (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY);
            int target = cur;
            if (weekendAuto && weekend && cur > 0 && cur < weeks.size()) target = cur + 1;
            selectedWeek = target > 0 ? target : -1;

            if (weekendAuto && weekend && target > 0 && target <= weeks.size()) {
                tvWeekTip.setText("今天是" + (dow == Calendar.SATURDAY ? "周六" : "周日")
                        + "，已自动切换到下一周课表：" + weeks.get(target - 1).label);
            } else if (cur > 0 && cur <= weeks.size()) {
                tvWeekTip.setText("当前是" + weeks.get(cur - 1).label);
            } else {
                tvWeekTip.setText(weeks.isEmpty() ? "同步后可选择周次" : "");
            }
        } else {
            tvWeekTip.setText(selectedWeek > 0 && selectedWeek <= weeks.size()
                    ? "正在查看：" + weeks.get(selectedWeek - 1).label
                    : "显示全部周次");
        }

        final List<String> labels = new ArrayList<>();
        labels.add("全部");
        for (WeekInfo w : weeks) labels.add(w.label);

        ArrayAdapter<String> weekAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, labels) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(c("#111827", "#E5E7EB"));
                tv.setTextSize(13);
                return tv;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(position, convertView, parent);
                tv.setTextColor(c("#111827", "#E5E7EB"));
                return tv;
            }
        };
        weekAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        final boolean[] first = {true};
        spWeek.setAdapter(weekAdapter);
        int pos = (selectedWeek >= 1 && selectedWeek <= weeks.size()) ? selectedWeek : 0;
        spWeek.setSelection(pos, false);
        spWeek.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedWeek = (position == 0) ? -1 : position;
                if (first[0]) {
                    first[0] = false;
                    return;
                }
                if (position == 0) {
                    tvWeekTip.setText("显示全部周次");
                } else if (position <= weeks.size()) {
                    tvWeekTip.setText("正在查看：" + weeks.get(position - 1).label);
                }
                renderGrid();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });
    }

    // ---------------- 课表网格 ----------------

    private void renderGrid() {
        gridContainer.removeAllViews();

        List<Integer> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            if (dayVisible[i]) days.add(i + 1);
        }

        List<Course> all = store.loadCourses();
        List<Course> list = new ArrayList<>();
        for (Course c : all) {
            if (selectedWeek >= 1 && !ScheduleParser.weekIncluded(c.weeks, selectedWeek)) continue;
            list.add(c);
        }

        if (days.isEmpty()) {
            addEmptyText("至少选择一个星期");
            return;
        }
        if (all.isEmpty()) {
            addEmptyText("暂无课表，同步后会显示在这里。");
            return;
        }
        if (list.isEmpty()) {
            addEmptyText(selectedWeek >= 1 && selectedWeek <= weeks.size()
                    ? weeks.get(selectedWeek - 1).label + "没有课"
                    : "暂无课表");
            return;
        }

        List<ScheduleParser.KbRow> rows = store.loadKbRows();
        if (rows.isEmpty()) {
            rows = deriveRows(all);
        }

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(32)));
        header.setBackground(roundRect(darkMode ? "#1A1D23" : "#F1F5F9", dp(8)));
        final String weekBase = weekBaseDate();
        header.addView(headCell("节次"), weightLp(1.0f));
        for (int d : days) {
            String dateTxt = weekBase.isEmpty() ? "" : mmdd(dateAdd(weekBase, d - 1));
            header.addView(headCellDay(WD[d - 1], dateTxt), weightLp(1f));
        }
        gridContainer.addView(header);
        header.setOnClickListener(v -> showWeekDateDialog(weekBase));

        for (ScheduleParser.KbRow r : rows) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, dp(52));
            rowLp.topMargin = dp(2);
            row.setLayoutParams(rowLp);

            row.addView(sectionCell(r), weightLp(1.0f));
            for (int d : days) {
                List<Course> matches = findCourses(list, d, r.startSection);
                row.addView(courseCell(matches), weightLp(1f));
            }
            gridContainer.addView(row);
        }

        // 教务系统备注
        String remark = store.loadRemark();
        if (remark != null && !remark.isEmpty()) {
            TextView rmk = new TextView(this);
            rmk.setText("备注：" + remark);
            rmk.setTextSize(9);
            rmk.setTextColor(c("#6B7280", "#9CA3AF"));
            rmk.setPadding(dp(4), dp(6), dp(4), dp(2));
            gridContainer.addView(rmk);
        }

        updateWeather(weekBase, list);
    }

    /** 当前查看周的周一日期（yyyy-MM-dd）；全部模式时按今天推算当前周 */
    private String weekBaseDate() {
        String start = store.semesterStart();
        if (start == null || start.isEmpty()) return "";
        int week = selectedWeek;
        if (week < 1) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
                Date s = sdf.parse(start);
                long diff = (System.currentTimeMillis() - s.getTime()) / (7L * 24 * 3600 * 1000);
                week = (int) diff + 1;
            } catch (Exception ignored) { }
            if (week < 1) week = 1;
        }
        return dateAdd(start, (week - 1) * 7);
    }

    private static String dateAdd(String ymd, int days) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
            Date d = sdf.parse(ymd);
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            c.add(Calendar.DAY_OF_MONTH, days);
            return sdf.format(c.getTime());
        } catch (Exception e) {
            return "";
        }
    }

    private static String mmdd(String ymd) {
        if (ymd != null && ymd.length() >= 10) return ymd.substring(5);
        return "";
    }

    /** 表头：星期 + 日期（两行，点开可看本周全部日期） */
    private View headCellDay(String wd, String date) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);

        TextView t1 = new TextView(this);
        t1.setText(wd);
        t1.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 10);
        t1.setGravity(Gravity.CENTER);
        t1.setTextColor(c("#6B7280", "#9CA3AF"));
        box.addView(t1);

        if (date != null && !date.isEmpty()) {
            TextView t2 = new TextView(this);
            t2.setText(date);
            t2.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 8);
            t2.setGravity(Gravity.CENTER);
            t2.setTextColor(c("#9CA3AF", "#6B7280"));
            box.addView(t2);
        }
        return box;
    }

    private void showWeekDateDialog(String base) {
        if (base == null || base.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            sb.append(WD[i]).append("：").append(dateAdd(base, i)).append("\n");
        }
        new AlertDialog.Builder(this)
                .setTitle("本周日期")
                .setMessage(sb.toString().trim())
                .setPositiveButton("好", null)
                .show();
    }

    /** 上课时段下雨预警：逐小时精确判断，失败时降级为每日天气，仍失败则显示提示 */
    private void updateWeather(final String weekBase, final List<Course> list) {
        if (tvWeather == null) return;
        if (!weatherEnabled) {
            tvWeather.setVisibility(View.GONE);
            return;
        }
        if (weekBase == null || weekBase.isEmpty()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                String msg = "";
                String err = "";
                try {
                    java.util.Map<String, Integer> rain = new java.util.HashMap<>();
                    String qkey = store.qweatherKey();
                    String qhost = store.qweatherHost();
                    if (qkey != null && !qkey.isEmpty() && qhost != null && !qhost.isEmpty()) {
                        try {
                            rain = new WeatherClient().fetchQWeatherHourly(qkey, qhost);
                        } catch (Exception ignored) { }
                    }
                    if (rain == null || rain.isEmpty()) {
                        rain = new WeatherClient().fetchHourlyProb();
                    }
                    if (rain != null && !rain.isEmpty()) {
                        int[][] slots = {{8, 30}, {10, 20}, {14, 0}, {15, 50}, {19, 0}};
                        List<String> rainy = new ArrayList<>();
                        for (Course c : list) {
                            if (c.dayOfWeek < 1 || c.dayOfWeek > 7) continue;
                            int idx = Math.min(slots.length - 1, Math.max(0, (c.startSection - 1) / 2));
                            int h = slots[idx][0];
                            int m = slots[idx][1];
                            String date = dateAdd(weekBase, c.dayOfWeek - 1);
                            if (date.isEmpty()) continue;

                            int startMin = h * 60 + m;
                            int endMin = startMin + 90;
                            boolean hit = false;
                            for (int t = startMin; t < endMin; t += 60) {
                                String key = date + " " + String.format(Locale.CHINA, "%02d", t / 60);
                                Integer p = rain.get(key);
                                if (p != null && p >= 50) { hit = true; break; }
                            }
                            if (hit) {
                                String label = WD[c.dayOfWeek - 1] + " "
                                        + String.format(Locale.CHINA, "%02d:%02d", h, m) + "-"
                                        + String.format(Locale.CHINA, "%02d:%02d", endMin / 60, endMin % 60);
                                if (!rainy.contains(label)) rainy.add(label);
                            }
                        }
                        StringBuilder sb = new StringBuilder();
                        for (String s : rainy) {
                            if (sb.length() > 0) sb.append("、");
                            sb.append(s);
                        }
                        msg = sb.length() == 0 ? "" : "🌧 上课时段可能下雨：" + sb + "，记得带伞";
                    } else {
                        java.util.Map<String, String> daily = new WeatherClient().fetchDailyWeather();
                        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date());
                        String tomorrow = dateAdd(today, 1);
                        List<String> rainyDays = new ArrayList<>();
                        for (Course c : list) {
                            if (c.dayOfWeek < 1 || c.dayOfWeek > 7) continue;
                            String date = dateAdd(weekBase, c.dayOfWeek - 1);
                            if (date.isEmpty()) continue;
                            String type = daily.get(date);
                            if (type != null && type.contains("雨")) {
                                String dayLabel;
                                if (date.equals(today)) dayLabel = "今天";
                                else if (date.equals(tomorrow)) dayLabel = "明天";
                                else dayLabel = WD[c.dayOfWeek - 1];
                                String label = dayLabel + "有雨(" + type + ")";
                                if (!rainyDays.contains(label)) rainyDays.add(label);
                            }
                        }
                        StringBuilder sb = new StringBuilder();
                        for (String s : rainyDays) {
                            if (sb.length() > 0) sb.append("、");
                            sb.append(s);
                        }
                        msg = sb.length() == 0 ? "" : "🌧 " + sb + "，上课记得带伞";
                    }
                } catch (Exception e) {
                    err = "天气获取失败（" + e.getClass().getSimpleName() + "）";
                }
                final String finalMsg = msg;
                final String finalErr = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!finalErr.isEmpty()) {
                            tvWeather.setText("⚠ " + finalErr + "，不影响课表");
                            tvWeather.setVisibility(View.VISIBLE);
                        } else {
                            tvWeather.setText(finalMsg);
                            tvWeather.setVisibility(finalMsg.isEmpty() ? View.GONE : View.VISIBLE);
                        }
                    }
                });
            }
        }).start();
    }

    /** 旧数据没有保存节次行时，按课程自身节次推导 */
    private List<ScheduleParser.KbRow> deriveRows(List<Course> courses) {
        java.util.TreeSet<Integer> starts = new java.util.TreeSet<>();
        for (Course c : courses) {
            if (c.startSection > 0) starts.add(c.startSection);
        }
        List<ScheduleParser.KbRow> rows = new ArrayList<>();
        for (int s : starts) {
            ScheduleParser.KbRow r = new ScheduleParser.KbRow();
            r.startSection = s;
            r.endSection = s + 1;
            r.label = s + "-" + (s + 1) + "节";
            rows.add(r);
        }
        return rows;
    }

    private void addEmptyText(String text) {
        TextView empty = new TextView(this);
        empty.setText(text);
        empty.setTextSize(12);
        empty.setTextColor(c("#9CA3AF", "#6B7280"));
        empty.setPadding(dp(8), dp(14), dp(8), dp(14));
        gridContainer.addView(empty);
    }

    private LinearLayout.LayoutParams weightLp(float w) {
        return new LinearLayout.LayoutParams(0, -1, w);
    }

    private View headCell(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 10);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(c("#6B7280", "#9CA3AF"));
        return tv;
    }

    private View sectionCell(ScheduleParser.KbRow r) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(borderRect(darkMode ? "#1A1D23" : "#F8FAFC",
                darkMode ? "#2A2F38" : "#EEF2F7"));

        TextView t1 = new TextView(this);
        t1.setText(r.startSection + "-" + r.endSection + "节");
        t1.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 9);
        t1.setGravity(Gravity.CENTER);
        t1.setTextColor(c("#374151", "#D1D5DB"));

        String time = r.timeText == null ? "" : r.timeText;
        // 时间拆两行（开始 / 结束），窄屏不截断，也不受系统字体缩放影响
        time = time.replace("-", "\n");

        TextView t2 = new TextView(this);
        t2.setText(time);
        t2.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 7);
        t2.setGravity(Gravity.CENTER);
        t2.setLineSpacing(dp(1), 1f);
        t2.setTextColor(c("#9CA3AF", "#6B7280"));

        box.addView(t1);
        box.addView(t2);
        return box;
    }

    private View courseCell(List<Course> matches) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(2), dp(2), dp(2), dp(2));

        if (matches == null || matches.isEmpty()) {
            box.setBackground(borderRect(darkMode ? "#14171C" : "#FFFFFF",
                    darkMode ? "#1F242B" : "#F1F5F9"));
            return box;
        }

        Course c = matches.get(0);
        String fill = (darkMode ? PALETTE_DARK : PALETTE)[Math.abs(c.name.hashCode()) % PALETTE.length];
        box.setBackground(borderRect(fill, darkMode ? "#2A2F38" : "#FFFFFF"));
        box.setOnClickListener(v -> showDetail(c));

        TextView name = new TextView(this);
        name.setText(c.name);
        name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 8);
        name.setTextColor(c("#1F2937", "#E5E7EB"));
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);

        TextView room = new TextView(this);
        room.setText(shortRoom(c.room));
        room.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 7);
        room.setTextColor(c("#6B7280", "#9CA3AF"));
        room.setMaxLines(1);
        room.setEllipsize(TextUtils.TruncateAt.END);

        box.addView(name);
        box.addView(room);

        if (matches.size() > 1) {
            TextView more = new TextView(this);
            more.setText("+" + (matches.size() - 1));
            more.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 7);
            more.setTextColor(c("#9CA3AF", "#6B7280"));
            box.addView(more);
        }
        return box;
    }

    private static String courseKey(Course c) {
        return c.name + "|" + c.dayOfWeek + "|" + c.startSection + "|" + c.endSection + "|" + c.weeks;
    }

    /** 区间重叠匹配：课程占用节次与该行有交集就显示（修复 7-8 节等边界课程漏显） */
    private List<Course> findCourses(List<Course> list, int day, int startSec) {
        List<Course> out = new ArrayList<>();
        int rowEnd = startSec + 1;
        for (Course c : list) {
            if (c.dayOfWeek != day) continue;
            int cs = c.startSection;
            int ce = c.endSection > 0 ? c.endSection : cs;
            if (cs <= rowEnd && ce >= startSec) out.add(c);
        }
        return out;
    }

    /** 教室简称：教学楼 → "2教-401"，实验楼 → "4实-605"，其它（篮球场等）原样 */
    private String shortRoom(String room) {
        if (room == null || room.isEmpty()) return "";
        String r = room.replace("（", "(").replace("）", ")").trim();

        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\\d+教)\\s*[-－]\\s*(\\d+[A-Za-z]?)").matcher(r);
        if (m.find()) return m.group(1) + "-" + m.group(2);

        m = java.util.regex.Pattern
                .compile("(\\d+实)\\s*[-－]\\s*(\\d+[A-Za-z]?)").matcher(r);
        if (m.find()) return m.group(1) + "-" + m.group(2);

        m = java.util.regex.Pattern.compile("(\\d+教)").matcher(r);
        if (m.find()) return m.group(1);

        m = java.util.regex.Pattern.compile("(\\d+实)").matcher(r);
        if (m.find()) return m.group(1);

        int idx = r.lastIndexOf('-');
        if (idx > 0) r = r.substring(idx + 1).trim();
        return r;
    }

    private void showDetail(Course c) {
        StringBuilder sb = new StringBuilder();
        sb.append("教师：").append(c.teacher.isEmpty() ? "-" : c.teacher).append("\n");
        sb.append("教室：").append(c.room.isEmpty() ? "-" : c.room).append("\n");
        sb.append("节次：第 ").append(c.startSection).append("-").append(c.endSection).append(" 节\n");
        sb.append("周次：").append(c.weeks.isEmpty() ? "-" : c.weeks);
        new AlertDialog.Builder(this)
                .setTitle(c.name)
                .setMessage(sb.toString())
                .setPositiveButton("知道了", null)
                .show();
    }

    // ---------------- 同步 ----------------

    private void doSync() {
        String accTmp = etAccount.getText().toString().trim();
        String pwdTmp = etPassword.getText().toString();
        if (accTmp.isEmpty()) accTmp = store.account();
        if (pwdTmp.isEmpty()) pwdTmp = store.password();
        final String acc = accTmp;
        final String pwd = pwdTmp;
        final int advance = customAdvance ? parseAdvance() : 20;

        if (acc.isEmpty() || pwd.isEmpty()) {
            toast("请先填写账号和密码");
            return;
        }
        store.setAccount(acc);
        store.setPassword(pwd);
        store.setAdvanceMinutes(advance);
        if (etQweather != null) {
            store.setQweatherKey(etQweather.getText().toString().trim());
        }
        if (etQweatherHost != null) {
            store.setQweatherHost(etQweatherHost.getText().toString().trim());
        }
        if (etCxUser != null) {
            store.setCxUser(etCxUser.getText().toString().trim());
        }
        if (etCxPass != null) {
            store.setCxPass(etCxPass.getText().toString().trim());
        }

        btnSync.setEnabled(false);
        tvStatus.setText("正在登录教务系统…");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    LoginClient client = new LoginClient();
                    client.login(acc, pwd);
                    setStatus("登录成功，正在读取学期信息…");

                    String mainNew = client.fetchMainNew();
                    final String sjms = ScheduleParser.extractSjms(mainNew);
                    final String xnxq = ScheduleParser.extractXnxq(mainNew);
                    final String start = ScheduleParser.extractFirstWeekDate(mainNew);
                    final List<WeekInfo> weekList = ScheduleParser.extractWeeks(mainNew);
                    if (sjms.isEmpty() || xnxq.isEmpty()) {
                        throw new IOException("未能读取学期信息（页面结构可能已变化）");
                    }

                    setStatus("正在拉取全部课表…");
                    String kbHtml = client.fetchKbHtml(sjms, xnxq, "all");
                    final ScheduleParser.KbResult kbResult = ScheduleParser.parseKbHtml(kbHtml);
                    final List<Course> result = new ArrayList<>(kbResult.courses);

                    // 逐周补齐：教务系统的「全部周」不含临时调课，必须按周再拉一遍
                    final java.util.Set<String> seenKeys = new java.util.HashSet<>();
                    for (Course c : result) seenKeys.add(courseKey(c));
                    for (int wi = 0; wi < weekList.size(); wi++) {
                        WeekInfo w = weekList.get(wi);
                        final int cur = wi + 1;
                        final int total = weekList.size();
                        setStatus("正在检查第 " + cur + "/" + total + " 周…");
                        try {
                            String weekHtml = client.fetchKbHtml(sjms, xnxq, w.date);
                            ScheduleParser.KbResult wr = ScheduleParser.parseKbHtml(weekHtml);
                            for (Course c : wr.courses) {
                                if (seenKeys.add(courseKey(c))) {
                                    result.add(c);
                                }
                            }
                        } catch (Exception ignored) { }
                    }

                    if (result.isEmpty()) {
                        throw new IOException("课表解析结果为空");
                    }

                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnSync.setEnabled(true);
                            store.saveCourses(result);
                            store.saveKbMeta(kbResult.rows, kbResult.remark);
                            store.setSjms(sjms);
                            store.setXnxq(xnxq);
                            store.setSemesterStart(start);
                            store.saveWeeks(weekList);
                            weeks = weekList;
                            selectedWeek = -2;
                            setupSpinners();
                            int n = ReminderScheduler.scheduleAll(MainActivity.this);
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        java.util.Map<String, Integer> rain = new WeatherClient().fetchHourlyProb();
                                        WeatherScheduler.scheduleAll(MainActivity.this, rain);
                                    } catch (Exception ignored) { }
                                }
                            }).start();
                            String ts = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date());
                            store.setLastSync(ts);
                            StringBuilder sb = new StringBuilder();
                            sb.append("同步成功：").append(result.size()).append(" 个上课时段，已排 ")
                                    .append(n).append(" 个提醒。");
                            if (!start.isEmpty()) {
                                sb.append("\n学期：").append(xnxq).append("，第 1 周从 ").append(start).append(" 开始");
                            }
                            sb.append("\n提前 ").append(advance).append(" 分钟提醒。");
                            tvStatus.setText(sb.toString());
                            renderGrid();
                            // 同步成功后自动收起设置面板，让课表满屏
                            settingsPanel.setVisibility(View.GONE);
                        }
                    });
                } catch (final Exception e) {
                    final String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnSync.setEnabled(true);
                            tvStatus.setText("同步失败：" + msg + "\n请检查账号密码，或稍后再试。");
                        }
                    });
                }
            }
        }).start();
    }

    private void setStatus(final String s) {
        ui.post(new Runnable() {
            @Override
            public void run() {
                tvStatus.setText(s);
            }
        });
    }

    // ---------------- 权限 ----------------

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel ch = new NotificationChannel(
                        AlarmReceiver.CHANNEL, "上课提醒", NotificationManager.IMPORTANCE_HIGH);
                ch.enableVibration(true);
                nm.createNotificationChannel(ch);
            }
        }
    }

    private void requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    private void ensureExactAlarm() {
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) { }
            }
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
