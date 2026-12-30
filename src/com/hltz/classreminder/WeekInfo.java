package com.hltz.classreminder;

/** 教学周信息：第几周 + 该周周一日期 */
public class WeekInfo {
    public int index;
    public String date = "";
    public String label = "";

    @Override
    public String toString() {
        return label + (date.isEmpty() ? "" : "（" + date + "）");
    }
}
