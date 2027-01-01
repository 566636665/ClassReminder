package com.hltz.classreminder;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 成绩查询独立界面：一键查询、列表展示、一键导出 CSV */
public class ScoreActivity extends Activity {

    private Store store;
    private LinearLayout listContainer;
    private TextView tvStatus, tvSummary;
    private Button btnQuery, btnExport;
    private final List<Score> scores = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new Store(this);
        setContentView(buildUi());
        renderList();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int color(String s) {
        return Color.parseColor(s);
    }

    private GradientDrawable roundRect(String fill, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color(fill));
        d.setCornerRadius(radius);
        return d;
    }

    private GradientDrawable gradient(int start, int end, int radius) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{start, end});
        d.setCornerRadius(radius);
        return d;
    }

    private GradientDrawable borderRect(String fill, String stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color(fill));
        d.setCornerRadius(dp(8));
        d.setStroke(dp(1), color(stroke));
        return d;
    }

    private View buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(color("#F5F7FB"));
        sv.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(14), dp(14), dp(20));
        sv.addView(root, new ViewGroup.LayoutParams(-1, -2));

        // 顶部渐变标题卡
        LinearLayout titleCard = new LinearLayout(this);
        titleCard.setOrientation(LinearLayout.VERTICAL);
        titleCard.setBackground(gradient(0xFF4F46E5, 0xFF7C3AED, dp(18)));
        titleCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        titleCard.setElevation(dp(5));
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(-1, -2);
        tclp.bottomMargin = dp(10);
        root.addView(titleCard, tclp);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleCard.addView(titleRow, new LinearLayout.LayoutParams(-1, -2));

        TextView back = new TextView(this);
        back.setText("‹ 返回");
        back.setTextSize(14);
        back.setTextColor(Color.WHITE);
        back.setPadding(0, dp(6), dp(10), dp(6));
        back.setOnClickListener(v -> finish());
        titleRow.addView(back);

        TextView title = new TextView(this);
        title.setText("成绩查询");
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(Color.WHITE);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView account = new TextView(this);
        account.setText(store.account().isEmpty() ? "未登录" : store.account());
        account.setTextSize(11);
        account.setTextColor(Color.parseColor("#E0E7FF"));
        titleRow.addView(account);

        // 一键查成绩
        btnQuery = new Button(this);
        btnQuery.setText("一键查成绩");
        btnQuery.setAllCaps(false);
        btnQuery.setTextSize(16);
        btnQuery.setTextColor(Color.WHITE);
        btnQuery.setBackground(roundRect("#2563EB", dp(12)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(48));
        blp.topMargin = dp(12);
        btnQuery.setLayoutParams(blp);
        btnQuery.setOnClickListener(v -> doQuery());
        root.addView(btnQuery);

        tvStatus = new TextView(this);
        tvStatus.setTextSize(12);
        tvStatus.setTextColor(color("#6B7280"));
        tvStatus.setText("点击上方按钮，自动登录教务系统拉取全部成绩。");
        tvStatus.setPadding(dp(2), dp(10), dp(2), dp(4));
        root.addView(tvStatus);

        tvSummary = new TextView(this);
        tvSummary.setTextSize(12);
        tvSummary.setTextColor(color("#2563EB"));
        tvSummary.setPadding(dp(2), 0, dp(2), dp(6));
        root.addView(tvSummary);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer, new LinearLayout.LayoutParams(-1, -2));

        btnExport = new Button(this);
        btnExport.setText("导出成绩 CSV");
        btnExport.setAllCaps(false);
        btnExport.setTextSize(14);
        btnExport.setTextColor(color("#2563EB"));
        btnExport.setBackground(borderRect("#FFFFFF", "#2563EB"));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, dp(44));
        elp.topMargin = dp(14);
        btnExport.setLayoutParams(elp);
        btnExport.setOnClickListener(v -> exportCsv());
        root.addView(btnExport);

        TextView tip = new TextView(this);
        tip.setText("导出的 CSV 保存到应用私有目录，可用文件管理器打开；也可复制到电脑用 Excel 打开。");
        tip.setTextSize(10);
        tip.setTextColor(color("#9CA3AF"));
        tip.setPadding(dp(2), dp(8), dp(2), 0);
        root.addView(tip);

        return sv;
    }

    private void renderList() {
        listContainer.removeAllViews();
        if (scores.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("暂无成绩，点「一键查成绩」获取。");
            empty.setTextSize(12);
            empty.setTextColor(color("#9CA3AF"));
            empty.setPadding(dp(4), dp(16), dp(4), dp(16));
            listContainer.addView(empty);
            return;
        }

        // 表头
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setPadding(dp(12), dp(6), dp(12), dp(6));
        header.addView(headText("课程", 1f), weightLp(1f));
        header.addView(headText("学分", 0.8f), weightLp(0.8f));
        header.addView(headText("成绩", 0.8f), weightLp(0.8f));
        listContainer.addView(header);

        for (Score s : scores) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(roundRect("#FFFFFF", dp(10)));
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(5);
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> showDetail(s));

            LinearLayout nameBox = new LinearLayout(this);
            nameBox.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(this);
            name.setText(s.name);
            name.setTextSize(13);
            name.setTextColor(color("#111827"));
            name.setMaxLines(2);
            nameBox.addView(name);
            String subTxt = (s.nature.isEmpty() ? "" : s.nature)
                    + (s.gpa.isEmpty() ? "" : (s.nature.isEmpty() ? "" : " · ") + "绩点 " + s.gpa);
            if (!subTxt.isEmpty()) {
                TextView sub = new TextView(this);
                sub.setText(subTxt);
                sub.setTextSize(10);
                sub.setTextColor(color("#9CA3AF"));
                nameBox.addView(sub);
            }
            row.addView(nameBox, weightLp(1f));

            TextView credit = new TextView(this);
            credit.setText(s.credit);
            credit.setTextSize(12);
            credit.setTextColor(color("#6B7280"));
            row.addView(credit, weightLp(0.8f));

            TextView score = new TextView(this);
            score.setText(s.score == null || s.score.isEmpty() ? "—" : s.score);
            score.setTextSize(17);
            score.setGravity(Gravity.CENTER);
            score.setTextColor(scoreColor(s.score));
            row.addView(score, weightLp(0.8f));

            listContainer.addView(row);
        }
    }

    private LinearLayout.LayoutParams weightLp(float w) {
        return new LinearLayout.LayoutParams(0, -2, w);
    }

    private View headText(String text, float w) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11);
        tv.setTextColor(color("#9CA3AF"));
        return tv;
    }

    private int scoreColor(String sc) {
        String t = sc == null ? "" : sc.trim();
        if (t.isEmpty()) return color("#9CA3AF");
        try {
            double v = Double.parseDouble(t);
            if (v >= 90) return color("#16A34A");
            if (v >= 80) return color("#2563EB");
            if (v >= 70) return color("#0EA5E9");
            if (v >= 60) return color("#F59E0B");
            return color("#DC2626");
        } catch (Exception e) {
            if (t.contains("不及格") || t.contains("未通过") || t.contains("不通过")) return color("#DC2626");
            if (t.contains("优秀")) return color("#16A34A");
            if (t.contains("良好")) return color("#2563EB");
            if (t.contains("中等")) return color("#0EA5E9");
            if (t.contains("及格") || t.contains("通过")) return color("#F59E0B");
            return color("#6B7280");
        }
    }

    /** 成绩汇总：门数 / 总学分 / 加权平均分 / 平均学分绩点 / 不及格门数 */
    private String summary(List<Score> list) {
        double creditSum = 0, weighted = 0;
        double gpaWeighted = 0, gpaCredits = 0;
        int fail = 0;
        for (Score s : list) {
            double credit = parseNum(s.credit);
            double sc = scoreValue(s.score);
            if (sc >= 0 && credit > 0) {
                weighted += sc * credit;
                creditSum += credit;
            }
            double gpa = parseNum(s.gpa);
            if (gpa > 0 && credit > 0) {
                gpaWeighted += gpa * credit;
                gpaCredits += credit;
            }
            String t = s.score == null ? "" : s.score.trim();
            if (t.contains("不及格") || t.contains("未通过") || t.contains("不通过")) fail++;
            else {
                double v = parseNum(t);
                if (!t.isEmpty() && v >= 0 && v < 60) fail++;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("共 ").append(list.size()).append(" 门");
        if (creditSum > 0) sb.append(" · 总学分 ").append(fmtNum(creditSum));
        if (weighted > 0 && creditSum > 0) sb.append(" · 加权平均分 ").append(fmtNum(weighted / creditSum));
        if (gpaCredits > 0) sb.append(" · 平均绩点 ").append(fmtNum(gpaWeighted / gpaCredits));
        if (fail > 0) sb.append(" · 不及格 ").append(fail).append(" 门");
        return sb.toString();
    }

    private double parseNum(String s) {
        if (s == null) return -1;
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return -1;
        }
    }

    /** 成绩转数值：数字直接用；等级制换算为典型分数 */
    private double scoreValue(String s) {
        if (s == null) return -1;
        String t = s.trim();
        if (t.isEmpty()) return -1;
        try {
            return Double.parseDouble(t);
        } catch (Exception e) {
            if (t.contains("优秀")) return 95;
            if (t.contains("良好")) return 85;
            if (t.contains("中等")) return 75;
            if (t.contains("及格") || t.contains("通过")) {
                if (t.contains("不及格") || t.contains("不通过") || t.contains("未通过")) return 40;
                return 65;
            }
            if (t.contains("不及格") || t.contains("不通过") || t.contains("未通过")) return 40;
            return -1;
        }
    }

    private String fmtNum(double v) {
        if (Math.abs(v - Math.round(v)) < 0.005) return String.valueOf(Math.round(v));
        return String.format(java.util.Locale.CHINA, "%.2f", v);
    }

    private void showDetail(Score s) {
        StringBuilder sb = new StringBuilder();
        sb.append("课程性质：").append(s.nature.isEmpty() ? "-" : s.nature).append("\n");
        sb.append("学分：").append(s.credit.isEmpty() ? "-" : s.credit).append("\n");
        sb.append("考试类型：").append(s.examType.isEmpty() ? "-" : s.examType).append("\n");
        sb.append("开课学期：").append(s.term.isEmpty() ? "-" : s.term).append("\n");
        sb.append("绩点：").append(s.gpa.isEmpty() ? "-" : s.gpa);
        new AlertDialog.Builder(this)
                .setTitle(s.name + "  " + s.score)
                .setMessage(sb.toString())
                .setPositiveButton("好", null)
                .show();
    }

    // ---------------- 查询 ----------------

    private void doQuery() {
        final String acc = store.account();
        final String pwd = store.password();
        if (acc.isEmpty() || pwd.isEmpty()) {
            toast("请先在课表页填好账号密码并同步一次");
            return;
        }

        btnQuery.setEnabled(false);
        btnExport.setEnabled(false);
        tvStatus.setText("正在登录教务系统…");
        tvSummary.setText("");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    LoginClient client = new LoginClient();
                    client.login(acc, pwd);
                    setStatus("登录成功，正在拉取成绩…");

                    String html = client.fetchScores("");
                    List<Score> parsed = ScoreParser.parse(html);
                    if (parsed == null || parsed.isEmpty()) {
                        // 再试一次带当前学期参数
                        parsed = new ArrayList<>();
                    }

                    final List<Score> result = parsed;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnQuery.setEnabled(true);
                            btnExport.setEnabled(true);
                            if (result.isEmpty()) {
                                tvStatus.setText("没有解析到成绩。可能是成绩尚未发布，或接口返回格式变化。");
                                return;
                            }
                            scores.clear();
                            scores.addAll(result);
                            renderList();
                            tvStatus.setText("查询成功。");
                            tvSummary.setText(summary(result));
                        }
                    });
                } catch (final Exception e) {
                    final String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnQuery.setEnabled(true);
                            btnExport.setEnabled(true);
                            tvStatus.setText("查询失败：" + msg);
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

    // ---------------- 导出 ----------------

    private void exportCsv() {
        if (scores.isEmpty()) {
            toast("还没有成绩，先点「一键查成绩」");
            return;
        }
        try {
            String ts = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.CHINA).format(new Date());
            File dir = getExternalFilesDir(null);
            if (dir == null) dir = getFilesDir();
            File f = new File(dir, "成绩_" + ts + ".csv");

            FileWriter fw = new FileWriter(f);
            fw.write('\uFEFF'); // BOM，让 Excel 正确识别 UTF-8
            fw.write("课程名称,课程性质,学分,成绩,考试类型,开课学期,绩点\n");
            for (Score s : scores) {
                fw.write(s.toCsv());
                fw.write("\n");
            }
            fw.close();

            final String path = f.getAbsolutePath();
            new AlertDialog.Builder(this)
                    .setTitle("导出成功")
                    .setMessage("已保存到：\n" + path + "\n\n共 " + scores.size() + " 条成绩。")
                    .setPositiveButton("好", null)
                    .show();
        } catch (Exception e) {
            toast("导出失败：" + e.getMessage());
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
