package com.hltz.classreminder;

/** 一门课的成绩记录 */
public class Score {
    public String name = "";      // 课程名称
    public String nature = "";    // 课程性质
    public String credit = "";    // 学分
    public String score = "";     // 成绩
    public String examType = "";  // 考试/考查
    public String term = "";      // 开课学期
    public String gpa = "";       // 绩点

    public String toCsv() {
        return csv(name) + "," + csv(nature) + "," + csv(credit) + "," + csv(score)
                + "," + csv(examType) + "," + csv(term) + "," + csv(gpa);
    }

    private static String csv(String s) {
        if (s == null) return "";
        String v = s.replace("\"", "\"\"");
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v + "\"";
        }
        return v;
    }
}
