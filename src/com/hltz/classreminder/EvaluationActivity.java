package com.hltz.classreminder;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 一键评教：
 * 1. 用设置里的教务账号自动登录
 * 2. 拉取待评课程列表（显示 已提交 / 待评）
 * 3. 评语可自己写，或点「AI 评价」生成一条
 * 4. 「一键评教」= 所有待评课程所有指标填满分 + 评语，正式提交（issubmit=1，不可修改）
 */
public class EvaluationActivity extends Activity {

    private static final String[] AI_COMMENTS = {
            "老师教学认真负责，备课充分，讲解清晰，课堂氛围好，收获很多。",
            "老师讲课生动有趣，重点突出，耐心答疑，课程内容很有价值。",
            "老师专业功底扎实，教学思路清晰，注重与学生的互动，受益匪浅。",
            "课程安排合理，老师讲课细致，示例丰富，学习体验很好。",
            "老师备课充分，课件内容充实，课堂节奏把握得当，学习效果很好。",
            "老师授课思路清晰，深入浅出，能把难点讲明白，很喜欢这门课。",
            "老师认真负责，课后答疑及时，对学生的提问很有耐心。",
            "课堂氛围轻松活跃，老师善于引导思考，课程内容实用性强。",
            "老师讲课条理清楚，重点难点突出，配合案例讲解效果好。",
            "老师知识面广，教学经验丰富，课程内容充实，学习收获很大。",
            "老师教学态度严谨，课堂管理有序，作业与反馈及时。",
            "老师注重理论与实践结合，课堂互动多，学习兴趣被很好地调动起来。",
            "老师声音洪亮、讲解细致，课堂内容安排合理，整体体验很好。",
            "老师对课程内容把握准确，讲解通俗易懂，适合同学们学习。",
            "老师亲和力强，关心学生，课堂气氛融洽，课程收获颇丰。",
            "老师上课认真投入，知识点讲解透彻，能够调动大家的学习积极性。",
            "老师教学方式灵活，善于使用多种形式辅助教学，课堂效果很好。",
            "课程内容设计合理，老师讲解仔细，重点明确，学习起来轻松高效。",
            "老师责任心强，备课认真，讲授内容充实，期待后续还能继续学习。",
            "老师授课准备充分，解答问题详细，课堂互动良好，整体评价很高。",
            "老师讲课通俗易懂，结构清晰，课后也能及时给予帮助和指导。",
            "老师教学认真，课堂内容充实有趣，能感受到老师对课程的用心。",
            "老师课堂组织良好，讲解耐心细致，学习氛围浓厚，收获很多。",
            "老师教学水平高，注重启发式教学，课堂生动，知识点掌握牢固。"
    };

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<EvaluationClient.EvalCourse> courses = new ArrayList<>();
    private EvaluationClient client;
    private EditText etComment;
    private LinearLayout listBox;
    private TextView tvStatus;
    private Button btnAi, btnAll;
    private boolean loading = false;
    private boolean evaluating = false;
    private int aiIdx = -1;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(buildUi());
        startLoad();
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
        title.setText("一键评教");
        title.setTextColor(Color.WHITE);
        title.setTextSize(16);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        tvStatus = new TextView(this);
        tvStatus.setTextSize(12);
        tvStatus.setTextColor(Color.parseColor("#6B7280"));
        tvStatus.setPadding(dp(14), dp(10), dp(14), dp(4));
        root.addView(tvStatus);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), 0, dp(12), dp(16));

        LinearLayout selRow = new LinearLayout(this);
        selRow.setOrientation(LinearLayout.HORIZONTAL);
        selRow.setGravity(Gravity.CENTER_VERTICAL);
        selRow.setPadding(0, dp(4), 0, dp(4));
        content.addView(selRow, new LinearLayout.LayoutParams(-1, -2));

        TextView btnSelAll = new TextView(this);
        btnSelAll.setText("全选待评");
        btnSelAll.setTextSize(11);
        btnSelAll.setTextColor(Color.parseColor("#4F46E5"));
        btnSelAll.setPadding(0, dp(4), dp(14), dp(4));
        btnSelAll.setOnClickListener(v -> selectAll(true));
        selRow.addView(btnSelAll);

        TextView btnSelNone = new TextView(this);
        btnSelNone.setText("清空选择");
        btnSelNone.setTextSize(11);
        btnSelNone.setTextColor(Color.parseColor("#6B7280"));
        btnSelNone.setPadding(0, dp(4), dp(14), dp(4));
        btnSelNone.setOnClickListener(v -> selectAll(false));
        selRow.addView(btnSelNone);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(listBox, new LinearLayout.LayoutParams(-1, -2));

        TextView cLabel = new TextView(this);
        cLabel.setText("评语（自己写，或点下方「AI 评价」自动生成一条）");
        cLabel.setTextSize(11);
        cLabel.setTextColor(Color.parseColor("#4B5563"));
        cLabel.setPadding(0, dp(14), 0, dp(4));
        content.addView(cLabel);

        etComment = new EditText(this);
        etComment.setHint("请输入评语…");
        etComment.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etComment.setMinLines(3);
        etComment.setTextSize(13);
        etComment.setBackground(roundRect("#FFFFFF", dp(10)));
        etComment.setPadding(dp(10), dp(8), dp(10), dp(8));
        content.addView(etComment, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(-1, -2);
        brlp.topMargin = dp(10);
        content.addView(btnRow, brlp);

        btnAi = new Button(this);
        btnAi.setText("✨ AI 评价");
        btnAi.setAllCaps(false);
        btnAi.setTextSize(13);
        btnAi.setTextColor(Color.parseColor("#4F46E5"));
        btnAi.setBackground(roundRect("#EEF2FF", dp(10)));
        LinearLayout.LayoutParams ailp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        ailp.rightMargin = dp(8);
        btnRow.addView(btnAi, ailp);
        btnAi.setOnClickListener(v -> onAi());

        btnAll = new Button(this);
        btnAll.setText("一键评教（满分+提交）");
        btnAll.setAllCaps(false);
        btnAll.setTextSize(13);
        btnAll.setTextColor(Color.WHITE);
        btnAll.setBackground(roundRect("#4F46E5", dp(10)));
        btnRow.addView(btnAll, new LinearLayout.LayoutParams(0, dp(44), 1.5f));
        btnAll.setOnClickListener(v -> onAll());

        TextView tip = new TextView(this);
        tip.setText("说明：所有评分指标会自动填满分，评语使用你填写（或 AI 生成）的内容。提交后教务系统不允许修改，请确认后再提交。");
        tip.setTextSize(10);
        tip.setTextColor(Color.parseColor("#9CA3AF"));
        tip.setLineSpacing(dp(2), 1f);
        tip.setPadding(0, dp(12), 0, 0);
        content.addView(tip);

        sv.addView(content, new ViewGroup.LayoutParams(-1, -2));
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

    // ---------------- 逻辑 ----------------

    private void startLoad() {
        if (loading) return;
        loading = true;
        btnAll.setEnabled(false);
        Store st = new Store(this);
        final String acc = st.account();
        final String pwd = st.password();
        if (acc.isEmpty() || pwd.isEmpty()) {
            tvStatus.setText("请先在「设置」里填写教务系统学号 / 密码");
            loading = false;
            btnAll.setEnabled(true);
            return;
        }
        tvStatus.setText("正在登录教务系统…");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    client = new EvaluationClient();
                    client.login(acc, pwd);
                    ui.post(() -> tvStatus.setText("正在读取评教列表…"));
                    final List<EvaluationClient.EvalCourse> list = client.fetchCourses();
                    ui.post(() -> {
                        courses.clear();
                        courses.addAll(list);
                        renderList();
                        loading = false;
                        btnAll.setEnabled(true);
                        if (list.isEmpty()) tvStatus.setText("没有找到可评课程（评教可能未开放）");
                    });
                } catch (Exception e) {
                    final String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                    ui.post(() -> {
                        tvStatus.setText("加载失败：" + msg);
                        loading = false;
                        btnAll.setEnabled(true);
                    });
                }
            }
        }).start();
    }

    private void renderList() {
        if (listBox == null) return;
        listBox.removeAllViews();
        int todo = 0, done = 0;
        for (EvaluationClient.EvalCourse c : courses) {
            if (c.submitted) done++;
            else todo++;
        }
        updateSelCount();

        for (final EvaluationClient.EvalCourse c : courses) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(roundRect("#FFFFFF", dp(10)));
            card.setPadding(dp(8), dp(8), dp(10), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(6);
            card.setLayoutParams(lp);

            CheckBox cb = new CheckBox(this);
            cb.setChecked(c.selected && !c.submitted);
            cb.setEnabled(!c.submitted);
            cb.setPadding(dp(2), dp(2), dp(2), dp(2));
            cb.setOnCheckedChangeListener((v, checked) -> {
                c.selected = checked;
                updateSelCount();
            });
            card.addView(cb);

            TextView name = new TextView(this);
            name.setText(c.name + "\n" + c.teacher + "  ·  总评分 " + c.score + "分");
            name.setTextSize(12);
            name.setTextColor(Color.parseColor("#111827"));
            card.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView tag = new TextView(this);
            tag.setText(c.submitted ? "已提交" : "待评");
            tag.setTextSize(10);
            tag.setTextColor(Color.WHITE);
            tag.setPadding(dp(6), dp(2), dp(6), dp(2));
            tag.setBackground(roundRect(c.submitted ? "#16A34A" : "#F59E0B", dp(4)));
            card.addView(tag);

            listBox.addView(card);
        }
    }

    private void updateSelCount() {
        int sel = 0;
        for (EvaluationClient.EvalCourse c : courses) {
            if (!c.submitted && c.selected) sel++;
        }
        int todo = 0, done = 0;
        for (EvaluationClient.EvalCourse c : courses) {
            if (c.submitted) done++;
            else todo++;
        }
        if (tvStatus != null) {
            tvStatus.setText("共 " + courses.size() + " 门 · 待评 " + todo + " · 已选 " + sel + " · 已提交 " + done);
        }
        if (btnAll != null && !evaluating) {
            btnAll.setText(sel > 0 ? "一键评教（已选 " + sel + " 门）" : "一键评教（满分+提交）");
        }
    }

    private void selectAll(boolean on) {
        for (EvaluationClient.EvalCourse c : courses) {
            if (!c.submitted) c.selected = on;
        }
        renderList();
    }

    private void onAi() {
        if (AI_COMMENTS.length == 0) return;
        int idx;
        do {
            idx = new Random().nextInt(AI_COMMENTS.length);
        } while (AI_COMMENTS.length > 1 && idx == aiIdx);
        aiIdx = idx;
        etComment.setText(AI_COMMENTS[idx]);
        etComment.setSelection(etComment.getText().length());
        toast("已生成 AI 评语，可自行修改");
    }

    private void onAll() {
        if (evaluating) return;
        final String comment = etComment.getText().toString().trim();
        if (comment.isEmpty()) {
            toast("请先填写评语，或点「AI 评价」生成");
            return;
        }
        final List<EvaluationClient.EvalCourse> todo = new ArrayList<>();
        for (EvaluationClient.EvalCourse c : courses) {
            if (!c.submitted && c.selected) todo.add(c);
        }
        if (todo.isEmpty()) {
            toast("请先勾选要评的课程（左边复选框）");
            return;
        }
        StringBuilder names = new StringBuilder();
        for (EvaluationClient.EvalCourse c : todo) {
            names.append("· ").append(c.name).append("\n");
        }
        new AlertDialog.Builder(this)
                .setTitle("确认提交 " + todo.size() + " 门课程")
                .setMessage("将把以下课程的所有指标填满分并正式提交：\n" + names
                        + "\n评语：" + comment
                        + "\n\n提交后教务系统不允许修改，是否继续？")
                .setPositiveButton("提交已选", (d, w) -> doEvaluate(todo, comment))
                .setNegativeButton("取消", null)
                .show();
    }

    private void doEvaluate(final List<EvaluationClient.EvalCourse> todo, final String comment) {
        evaluating = true;
        btnAll.setEnabled(false);
        btnAi.setEnabled(false);
        tvStatus.setText("正在评教 0/" + todo.size() + "…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                int ok = 0, fail = 0;
                for (int i = 0; i < todo.size(); i++) {
                    EvaluationClient.EvalCourse c = todo.get(i);
                    try {
                        String resp = client.evaluate(c, comment);
                        if (resp != null && resp.contains("成功")) {
                            c.submitted = true;
                            ok++;
                        } else {
                            fail++;
                        }
                    } catch (Exception e) {
                        fail++;
                    }
                    final int cur = i + 1;
                    final int fOk = ok, fFail = fail;
                    ui.post(() -> {
                        renderList();
                        tvStatus.setText("正在评教 " + cur + "/" + todo.size() + "…（成功 " + fOk + " / 失败 " + fFail + "）");
                    });
                    try {
                        Thread.sleep(400);
                    } catch (InterruptedException ignored) { }
                }
                final int fOk = ok, fFail = fail;
                ui.post(() -> {
                    evaluating = false;
                    btnAll.setEnabled(true);
                    btnAi.setEnabled(true);
                    renderList();
                    tvStatus.setText("完成：成功 " + fOk + " 门，失败 " + fFail + " 门");
                    toast("评教完成：成功 " + fOk + " 门" + (fFail > 0 ? "，失败 " + fFail + " 门" : ""));
                });
            }
        }).start();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
