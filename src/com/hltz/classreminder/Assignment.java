package com.hltz.classreminder;

/** 学习通的一条作业通知 */
public class Assignment {
    public String idCode = "";
    public String title = "";    // 作业名称
    public String course = "";   // 课程名称
    public String time = "";     // 通知时间
    public String workUrl = "";  // 作业详情链接
    public String status = "";   // 未完成 / 已完成 / 已打回
    public String score = "";    // 分数
    public String reason = "";   // 打回理由

    public boolean isDone() { return "已完成".equals(status) || "待批阅".equals(status); }
    public boolean isBack() { return "已打回".equals(status); }
    public boolean isTodo() { return "未完成".equals(status); }
}
