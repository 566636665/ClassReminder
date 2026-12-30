package com.hltz.classreminder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 课表解析。
 * 数据来源：/hlzy_jsxsd/framework/mainV_index_loadkb.htmlx
 * 行首第一列形如：第一二节 (01,02小节) 08:30-10:00
 * 课程格子结构：
 *   <div class='item-box'><p>课程名</p>
 *     <div class='tch-name'><span>学分：3.5</span><span>01~02节</span></div>
 *     <div><span><img src='.../item1.png'>第二教学楼-2教-401</span>
 *          <span><img src='.../item3.png'>第3,5,7-18周 星期一</span></div>
 *   </div>
 * 备注行：<td>备注</td><td colspan="7">内容</td>
 */
public class ScheduleParser {

    public static class KbRow {
        public int startSection;
        public int endSection;
        public String timeText = "";
        public String label = "";
    }

    public static class KbResult {
        public List<Course> courses = new ArrayList<>();
        public List<KbRow> rows = new ArrayList<>();
        public String remark = "";
    }

    public static KbResult parseKbHtml(String html) {
        KbResult result = new KbResult();
        if (html == null || html.isEmpty()) return result;

        List<Course> out = new ArrayList<>();
        Matcher tr = Pattern.compile("<tr[^>]*>(.*?)</tr>", Pattern.DOTALL).matcher(html);
        while (tr.find()) {
            String row = tr.group(1);
            List<String> tds = new ArrayList<>();
            Matcher td = Pattern.compile("<td[^>]*>(.*?)</td>", Pattern.DOTALL).matcher(row);
            while (td.find()) tds.add(td.group(1));
            if (tds.size() < 2) continue;

            String firstText = stripTags(tds.get(0));

            // 备注行
            if (firstText.startsWith("备注")) {
                result.remark = stripTags(tds.get(1));
                continue;
            }

            int[] rowSec = parseSecText(firstText);
            if (rowSec[0] > 0) {
                KbRow kr = new KbRow();
                kr.startSection = rowSec[0];
                kr.endSection = rowSec[1];
                kr.timeText = extractTime(firstText);
                kr.label = rowSec[0] + "-" + rowSec[1] + "节";
                if (!hasRow(result.rows, kr.startSection, kr.endSection)) {
                    result.rows.add(kr);
                }
            }

            for (int i = 1; i < tds.size() && i <= 7; i++) {
                String cell = tds.get(i);
                if (cell == null || !cell.contains("item-box")) continue;

                String teacher = firstMatch(cell, "教师：([^<]*)</p>");
                String boxTeacher = firstMatch(cell, "<p>教师：([^<]*)</p>");
                if (boxTeacher.isEmpty()) boxTeacher = teacher;

                List<String> blocks = splitBlocks(cell);
                for (String b : blocks) {
                    Course c = parseBlock(b);
                    if (c == null) continue;
                    if (c.teacher.isEmpty()) c.teacher = boxTeacher;
                    if (c.startSection <= 0) {
                        c.startSection = rowSec[0];
                        c.endSection = rowSec[1];
                    }
                    if (c.dayOfWeek <= 0) c.dayOfWeek = i;
                    out.add(c);
                }
            }
        }

        // 行按节次排序
        result.rows.sort((a, b) -> Integer.compare(a.startSection, b.startSection));

        // 去重（同一时段可能重复渲染）
        List<Course> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Course c : out) {
            String key = c.name + "|" + c.dayOfWeek + "|" + c.startSection + "|"
                    + c.endSection + "|" + c.room + "|" + c.weeks;
            if (seen.add(key)) unique.add(c);
        }
        result.courses = unique;
        return result;
    }

    private static boolean hasRow(List<KbRow> rows, int s, int e) {
        for (KbRow r : rows) {
            if (r.startSection == s && r.endSection == e) return true;
        }
        return false;
    }

    /** 提取 "08:30-10:00" 里的起始时间 "08:30" */
    private static String extractTime(String text) {
        Matcher m = Pattern.compile("(\\d{1,2}:\\d{2})\\s*[-~—]\\s*(\\d{1,2}:\\d{2})").matcher(text);
        if (m.find()) return m.group(1) + "-" + m.group(2);
        Matcher m2 = Pattern.compile("(\\d{1,2}:\\d{2})").matcher(text);
        return m2.find() ? m2.group(1) : "";
    }

    private static List<String> splitBlocks(String cell) {
        List<String> blocks = new ArrayList<>();
        Matcher m = Pattern.compile("<div[^>]*class='item-box'[^>]*>", Pattern.DOTALL).matcher(cell);
        List<Integer> starts = new ArrayList<>();
        while (m.find()) starts.add(m.start());
        for (int k = 0; k < starts.size(); k++) {
            int s = starts.get(k);
            int e = (k + 1 < starts.size()) ? starts.get(k + 1) : cell.length();
            blocks.add(cell.substring(s, e));
        }
        return blocks;
    }

    private static Course parseBlock(String b) {
        Course c = new Course();

        Matcher nm = Pattern.compile("<p>([^<]*)</p>", Pattern.DOTALL).matcher(b);
        if (nm.find()) c.name = nm.group(1).trim();
        if (c.name.isEmpty()) return null;

        int[] sec = parseSecText(b);
        c.startSection = sec[0];
        c.endSection = sec[1];

        c.room = cleanRoom(firstMatch(b, "item1\\.png'>([^<]*)</span>"));
        c.weeks = firstMatch(b, "item3\\.png'>([^<]*)</span>");
        if (c.weeks.isEmpty()) c.weeks = firstMatch(b, "第[0-9,，\\-]+周");

        String wd = firstMatch(b, "星期(.)");
        if (wd.isEmpty()) wd = firstMatch(b, "周(.)");
        c.dayOfWeek = dayOfWeek(wd);

        return c;
    }

    /** 从文本里找节次：支持 "01~02节"、"01~02小节"、"第一二节 (01,02小节)" */
    private static int[] parseSecText(String text) {
        Matcher m = Pattern.compile("(\\d{1,2})\\s*~\\s*(\\d{1,2})\\s*(?:小)?节").matcher(text);
        if (m.find()) {
            try {
                return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
            } catch (Exception ignored) { }
        }
        m = Pattern.compile("\\((\\d{1,2})\\s*[,，]\\s*(\\d{1,2})\\s*小节\\)").matcher(text);
        if (m.find()) {
            try {
                return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
            } catch (Exception ignored) { }
        }
        m = Pattern.compile("(\\d{1,2})\\s*[,，]\\s*(\\d{1,2})\\s*小节").matcher(text);
        if (m.find()) {
            try {
                return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
            } catch (Exception ignored) { }
        }
        return new int[]{0, 0};
    }

    private static int dayOfWeek(String wd) {
        String[] names = {"一", "二", "三", "四", "五", "六", "日"};
        for (int i = 0; i < names.length; i++) {
            if (wd != null && wd.contains(names[i])) return i + 1;
        }
        return 0;
    }

    private static String stripTags(String s) {
        return s == null ? "" : s.replaceAll("<[^>]+>", " ").replace("&nbsp;", " ").trim();
    }

    private static String firstMatch(String text, String regex) {
        Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(text);
        return m.find() ? m.group(1).trim() : "";
    }

    private static String cleanRoom(String room) {
        if (room == null) return "";
        return room.replace("&nbsp;", " ").trim();
    }

    // ---------- 学期信息提取 ----------

    public static String extractSjms(String mainHtml) {
        Matcher m = Pattern.compile("data-value=\"([A-Fa-f0-9]{32})\"").matcher(mainHtml);
        return m.find() ? m.group(1) : "";
    }

    public static String extractXnxq(String mainHtml) {
        Matcher m = Pattern.compile("xnxqid=\"\\+\"([0-9]{4}-[0-9]{4}-[0-9])").matcher(mainHtml);
        if (m.find()) return m.group(1);
        Matcher m2 = Pattern.compile("([0-9]{4}-[0-9]{4}-[0-9])").matcher(mainHtml);
        return m2.find() ? m2.group(1) : "";
    }

    /** 第一周开始日期（第 1 周周一） */
    public static String extractFirstWeekDate(String mainHtml) {
        Matcher m = Pattern.compile("<option value=\"([0-9]{4}-[0-9]{2}-[0-9]{2})\"[^>]*>\\s*第一周").matcher(mainHtml);
        if (m.find()) return m.group(1);
        Matcher m2 = Pattern.compile("<option value=\"([0-9]{4}-[0-9]{2}-[0-9]{2})\"").matcher(mainHtml);
        return m2.find() ? m2.group(1) : "";
    }

    /** 从主页的下拉框提取全部教学周（第1周…第N周 + 每周起始日期） */
    public static List<WeekInfo> extractWeeks(String html) {
        List<WeekInfo> out = new ArrayList<>();
        Matcher m = Pattern.compile(
                "<option value=\"([0-9]{4}-[0-9]{2}-[0-9]{2})\"[^>]*>\\s*第([0-9一二三四五六七八九十两]+)周")
                .matcher(html);
        int idx = 0;
        while (m.find()) {
            idx++;
            WeekInfo w = new WeekInfo();
            w.index = idx;
            w.date = m.group(1);
            w.label = "第" + m.group(2) + "周";
            out.add(w);
        }
        return out;
    }

    /** 今天属于第几周：返回最后一周起始日期 <= today 的周；学期未开始返回 0 */
    public static int currentWeekIndex(List<WeekInfo> weeks, String today) {
        if (weeks == null || weeks.isEmpty() || today == null || today.isEmpty()) return 0;
        int cur = 0;
        for (WeekInfo w : weeks) {
            if (w.date.compareTo(today) <= 0) cur = w.index;
        }
        return cur;
    }

    /** 判断某一教学周是否有这门课。例："第3,5,7-18周" */
    public static boolean weekIncluded(String weeksText, int week) {
        if (weeksText == null || weeksText.trim().isEmpty()) return true;
        Matcher m = Pattern.compile("第([0-9,，\\-]+)周").matcher(weeksText);
        if (!m.find()) return true;
        String spec = m.group(1);
        for (String part : spec.split("[,，]")) {
            part = part.trim();
            if (part.isEmpty()) continue;
            if (part.contains("-")) {
                String[] r = part.split("-");
                try {
                    int a = Integer.parseInt(r[0].trim());
                    int b = Integer.parseInt(r[1].trim());
                    if (week >= a && week <= b) return true;
                } catch (Exception ignored) { }
            } else {
                try {
                    if (Integer.parseInt(part) == week) return true;
                } catch (Exception ignored) { }
            }
        }
        return false;
    }
}
