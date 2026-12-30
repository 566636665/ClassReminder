package com.hltz.classreminder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 学习通作业通知（原生列表）：
 * 一键拉取全部作业，按 未完成 / 已完成 / 已打回 分类展示，可查看详情、可删除（本地隐藏）。
 */
public class ChaoxingActivity extends Activity {

    private static final String[] FILTERS = {"全部", "未完成", "已完成", "已打回"};
    private static final String PREF = "cx_hidden";

    private final List<Assignment> all = new ArrayList<>();
    private final Set<String> hidden = new HashSet<>();
    private final TextView[] filterBtns = new TextView[4];
    private String filter = "全部";

    private LinearLayout listContainer;
    private TextView tvStatus, tvCount;
    private Button btnRefresh;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean loading = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadHidden();
        setContentView(buildUi());
        startLoad();
    }

    // ---------------- UI ----------------

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#F5F7FB"));

        // 工具栏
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
        title.setText("学习通作业");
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
        btnRefresh.setOnClickListener(v -> {
            if (!loading) startLoad();
        });
        bar.addView(btnRefresh);

        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        // 筛选
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setPadding(dp(10), dp(10), dp(10), dp(4));
        for (int i = 0; i < FILTERS.length; i++) {
            final String f = FILTERS[i];
            TextView tv = new TextView(this);
            tv.setText(f);
            tv.setTextSize(12);
            tv.setPadding(dp(12), dp(6), dp(12), dp(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(8);
            filterRow.addView(tv, lp);
            filterBtns[i] = tv;
            tv.setOnClickListener(v -> {
                filter = f;
                updateFilterButtons();
                renderList();
            });
        }
        root.addView(filterRow);

        tvStatus = new TextView(this);
        tvStatus.setTextSize(11);
        tvStatus.setTextColor(Color.parseColor("#6B7280"));
        tvStatus.setPadding(dp(14), dp(2), dp(14), dp(2));
        root.addView(tvStatus);

        tvCount = new TextView(this);
        tvCount.setTextSize(11);
        tvCount.setTextColor(Color.parseColor("#2563EB"));
        tvCount.setPadding(dp(14), dp(2), dp(14), dp(6));
        root.addView(tvCount);

        ScrollView sv = new ScrollView(this);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, 0, 1f);
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(dp(10), 0, dp(10), dp(16));
        sv.addView(listContainer, new ViewGroup.LayoutParams(-1, -2));
        root.addView(sv, slp);

        updateFilterButtons();
        return root;
    }

    private void updateFilterButtons() {
        for (int i = 0; i < FILTERS.length; i++) {
            boolean active = FILTERS[i].equals(filter);
            filterBtns[i].setBackground(roundRect(active ? "#4F46E5" : "#FFFFFF", dp(14)));
            filterBtns[i].setTextColor(active ? Color.WHITE : Color.parseColor("#374151"));
        }
    }

    private GradientDrawable roundRect(String fill, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor(fill));
        d.setCornerRadius(radius);
        return d;
    }

    private GradientDrawable roundRectInt(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ---------------- 数据 ----------------

    private void loadHidden() {
        SharedPreferences sp = getSharedPreferences(PREF, MODE_PRIVATE);
        String s = sp.getString("ids", "");
        hidden.clear();
        if (!s.isEmpty()) {
            for (String x : s.split(",")) {
                if (!x.trim().isEmpty()) hidden.add(x.trim());
            }
        }
    }

    private void saveHidden() {
        StringBuilder sb = new StringBuilder();
        for (String x : hidden) {
            if (sb.length() > 0) sb.append(",");
            sb.append(x);
        }
        getSharedPreferences(PREF, MODE_PRIVATE).edit().putString("ids", sb.toString()).apply();
    }

    private void startLoad() {
        if (loading) return;
        loading = true;
        btnRefresh.setEnabled(false);
        tvStatus.setText("正在登录学习通…");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    ChaoxingClient client = new ChaoxingClient();
                    Store cxStore = new Store(ChaoxingActivity.this);
                    final String cxUser = cxStore.cxUser();
                    final String cxPass = cxStore.cxPass();
                    if (cxUser.isEmpty() || cxPass.isEmpty()) {
                        ui.post(() -> {
                            tvStatus.setText("请先在「设置」里填写学习通账号和密码");
                            loading = false;
                            btnRefresh.setEnabled(true);
                        });
                        return;
                    }
                    if (!client.login(cxUser, cxPass)) {
                        ui.post(() -> {
                            tvStatus.setText("登录失败，请检查账号密码");
                            loading = false;
                            btnRefresh.setEnabled(true);
                        });
                        return;
                    }
                    ui.post(() -> tvStatus.setText("登录成功，正在拉取作业…"));

                    List<Assignment> list = client.fetchAssignments();
                    final List<Assignment> visible = new ArrayList<>();
                    for (Assignment a : list) {
                        if (!hidden.contains(a.idCode)) visible.add(a);
                    }

                    ui.post(() -> {
                        all.clear();
                        all.addAll(visible);
                        renderList();
                        tvStatus.setText("正在检查作业状态 0/" + visible.size());
                    });

                    int done = 0;
                    for (Assignment a : visible) {
                        client.checkStatus(a);
                        try {
                            Thread.sleep(500);
                        } catch (InterruptedException ignored) { }
                        done++;
                        final int d = done, total = visible.size();
                        ui.post(() -> {
                            tvStatus.setText("正在检查作业状态 " + d + "/" + total);
                            renderList();
                        });
                    }

                    ui.post(() -> {
                        tvStatus.setText("已更新");
                        loading = false;
                        btnRefresh.setEnabled(true);
                        renderList();
                    });
                } catch (Exception e) {
                    final String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                    ui.post(() -> {
                        tvStatus.setText("加载失败：" + msg);
                        loading = false;
                        btnRefresh.setEnabled(true);
                    });
                }
            }
        }).start();
    }

    private void renderList() {
        listContainer.removeAllViews();

        List<Assignment> shown = new ArrayList<>();
        for (Assignment a : all) {
            if ("全部".equals(filter)) {
                shown.add(a);
            } else if ("未完成".equals(filter) && (a.isTodo() || a.status.isEmpty())) {
                shown.add(a);
            } else if ("已完成".equals(filter) && a.isDone()) {
                shown.add(a);
            } else if ("已打回".equals(filter) && a.isBack()) {
                shown.add(a);
            }
        }

        int todo = 0, done = 0, back = 0;
        for (Assignment a : all) {
            if (a.isBack()) back++;
            else if (a.isDone()) done++;
            else todo++;
        }
        tvCount.setText("共 " + all.size() + " 条 · 未完成 " + todo + " · 已完成 " + done
                + " · 已打回 " + back
                + "　（当前显示 " + shown.size() + " 条）");

        if (shown.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("没有符合条件的作业");
            empty.setTextSize(12);
            empty.setTextColor(Color.parseColor("#9CA3AF"));
            empty.setPadding(dp(4), dp(20), dp(4), dp(20));
            listContainer.addView(empty);
            return;
        }

        for (Assignment a : shown) {
            listContainer.addView(buildItem(a));
        }
    }

    private View buildItem(Assignment a) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect("#FFFFFF", dp(10)));
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        card.setLayoutParams(lp);
        card.setOnClickListener(v -> showDetail(a));

        // 第一行：状态 + 标题 + 删除
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);

        TextView badge = new TextView(this);
        badge.setText(a.status.isEmpty() ? "检查中" : a.status);
        badge.setTextSize(10);
        badge.setTextColor(Color.WHITE);
        badge.setPadding(dp(6), dp(2), dp(6), dp(2));
        badge.setBackground(roundRectInt(statusColor(a.status), dp(4)));
        row1.addView(badge);

        TextView name = new TextView(this);
        name.setText(a.title.isEmpty() ? "(无标题)" : a.title);
        name.setTextSize(13);
        name.setTextColor(Color.parseColor("#111827"));
        name.setMaxLines(2);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, -2, 1f);
        nlp.leftMargin = dp(8);
        row1.addView(name, nlp);

        TextView del = new TextView(this);
        del.setText("删除");
        del.setTextSize(11);
        del.setTextColor(Color.parseColor("#DC2626"));
        del.setPadding(dp(8), dp(2), dp(2), dp(2));
        del.setOnClickListener(v -> confirmDelete(a));
        row1.addView(del);

        card.addView(row1);

        // 第二行：课程 + 时间
        TextView meta = new TextView(this);
        meta.setText(a.course + "　" + a.time);
        meta.setTextSize(10);
        meta.setTextColor(Color.parseColor("#6B7280"));
        meta.setPadding(dp(2), dp(4), 0, 0);
        card.addView(meta);

        // 第三行：分数/打回理由
        if (a.isDone() && !a.score.isEmpty()) {
            TextView sc = new TextView(this);
            sc.setText("得分：" + a.score);
            sc.setTextSize(12);
            sc.setTextColor(Color.parseColor("#16A34A"));
            sc.setPadding(dp(2), dp(2), 0, 0);
            card.addView(sc);
        } else if (a.isBack() && !a.reason.isEmpty()) {
            TextView rs = new TextView(this);
            rs.setText("打回理由：" + a.reason);
            rs.setTextSize(11);
            rs.setTextColor(Color.parseColor("#DC2626"));
            rs.setPadding(dp(2), dp(2), 0, 0);
            card.addView(rs);
        }

        return card;
    }

    private int statusColor(String status) {
        if ("已完成".equals(status)) return Color.parseColor("#16A34A");
        if ("待批阅".equals(status)) return Color.parseColor("#2563EB");
        if ("已打回".equals(status)) return Color.parseColor("#DC2626");
        if ("未完成".equals(status)) return Color.parseColor("#F59E0B");
        return Color.parseColor("#9CA3AF");
    }

    private void showDetail(Assignment a) {
        StringBuilder sb = new StringBuilder();
        sb.append("课程：").append(a.course.isEmpty() ? "-" : a.course).append("\n");
        sb.append("作业：").append(a.title.isEmpty() ? "-" : a.title).append("\n");
        sb.append("通知时间：").append(a.time.isEmpty() ? "-" : a.time).append("\n");
        sb.append("状态：").append(a.status.isEmpty() ? "检查中" : a.status).append("\n");
        if (a.isDone() && !a.score.isEmpty()) sb.append("得分：").append(a.score).append("\n");
        if (a.isBack() && !a.reason.isEmpty()) sb.append("打回理由：").append(a.reason).append("\n");
        new AlertDialog.Builder(this)
                .setTitle("作业详情")
                .setMessage(sb.toString())
                .setPositiveButton("好", null)
                .show();
    }

    private void confirmDelete(Assignment a) {
        new AlertDialog.Builder(this)
                .setTitle("删除这条记录")
                .setMessage("只会从本 App 列表里隐藏，不会影响学习通里的数据。")
                .setPositiveButton("删除", (d, w) -> {
                    hidden.add(a.idCode);
                    saveHidden();
                    all.remove(a);
                    renderList();
                    Toast.makeText(this, "已从列表移除", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }
}
