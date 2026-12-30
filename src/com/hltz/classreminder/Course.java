package com.hltz.classreminder;

/** 一节课（已映射为具体星期与节次区间） */
public class Course {
    public String name = "";
    public String teacher = "";
    public String room = "";
    public int dayOfWeek;      // 1=周一 ... 7=周日
    public int startSection;   // 起始小节，1 起
    public int endSection;     // 结束小节
    public String weeks = "";  // 原始周次文本，仅展示

    @Override
    public String toString() {
        return "周" + dayOfWeek + " 第" + startSection + "-" + endSection + "节  "
                + name + (room.isEmpty() ? "" : "  @" + room);
    }
}
