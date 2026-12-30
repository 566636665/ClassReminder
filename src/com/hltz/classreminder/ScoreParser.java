package com.hltz.classreminder;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 成绩表格解析。
 * 强智成绩页 /hlzy_jsxsd/kscj/cjcx_list 返回 HTML 表格：
 *   <table id="dataList"><thead><tr><th>课程名称</th>...</tr></thead>
 *   <tbody><tr><td>...</td>...</tr></tbody></table>
 * 这里按表头列名做映射，不写死列顺序。
 */
public class ScoreParser {

    public static List<Score> parse(String html) {
        List<Score> out = new ArrayList<>();
        if (html == null || html.isEmpty()) return out;

        // 找到数据表（优先 id=dataList 的 table）
        String table = findTable(html);
        if (table == null) return out;

        // 表头
        List<String> headers = new ArrayList<>();
        Matcher th = Pattern.compile("<th[^>]*>(.*?)</th>", Pattern.DOTALL).matcher(table);
        while (th.find()) {
            headers.add(strip(th.group(1)));
        }
        if (headers.isEmpty()) {
            // 有些页面表头是 td
            Matcher th2 = Pattern.compile("<tr[^>]*class=\"[^\"]*title[^\"]*\"[^>]*>(.*?)</tr>", Pattern.DOTALL).matcher(table);
            if (th2.find()) {
                Matcher td = Pattern.compile("<td[^>]*>(.*?)</td>", Pattern.DOTALL).matcher(th2.group(1));
                while (td.find()) headers.add(strip(td.group(1)));
            }
        }

        // 数据行
        Matcher tr = Pattern.compile("<tr[^>]*>(.*?)</tr>", Pattern.DOTALL).matcher(table);
        while (tr.find()) {
            String row = tr.group(1);
            if (row.contains("<th")) continue;

            List<String> cells = new ArrayList<>();
            Matcher td = Pattern.compile("<td[^>]*>(.*?)</td>", Pattern.DOTALL).matcher(row);
            while (td.find()) cells.add(strip(td.group(1)));
            if (cells.size() < 3) continue;

            Score s = new Score();
            for (int i = 0; i < cells.size(); i++) {
                String h = i < headers.size() ? headers.get(i) : "";
                String v = cells.get(i);
                if (v.isEmpty()) continue;
                if (h.contains("课程名称") || h.contains("课程") || h.equals("科目")) s.name = v;
                else if (h.contains("性质")) s.nature = v;
                else if (h.contains("学分")) s.credit = v;
                else if (h.contains("成绩") && !h.contains("标识")) s.score = v;
                else if (h.contains("考试") || h.contains("考核")) s.examType = v;
                else if (h.contains("学期") || h.contains("开课")) s.term = v;
                else if (h.contains("绩点") || h.contains("GPA")) s.gpa = v;
            }

            // 表头没匹配上时按常见顺序兜底：0序号 1课程 2性质 3学分 4成绩
            if (s.name.isEmpty()) {
                if (cells.size() >= 2) s.name = cells.get(1);
                if (s.name.isEmpty()) continue;
                if (s.nature.isEmpty() && cells.size() > 2) s.nature = cells.get(2);
                if (s.credit.isEmpty() && cells.size() > 3) s.credit = cells.get(3);
                if (s.score.isEmpty() && cells.size() > 4) s.score = cells.get(4);
            }
            if (s.name.isEmpty()) continue;
            out.add(s);
        }
        return out;
    }

    private static String findTable(String html) {
        Matcher m = Pattern.compile("<table[^>]*id=\"dataList\"[^>]*>(.*?)</table>", Pattern.DOTALL).matcher(html);
        if (m.find()) return m.group(1);
        Matcher m2 = Pattern.compile("<table[^>]*>(.*?)</table>", Pattern.DOTALL).matcher(html);
        while (m2.find()) {
            String t = m2.group(1);
            if (t.contains("学分") && (t.contains("成绩") || t.contains("课程"))) return t;
        }
        return null;
    }

    private static String strip(String s) {
        if (s == null) return "";
        return s.replaceAll("<[^>]+>", " ").replace("&nbsp;", " ").replace("&amp;", "&").trim();
    }
}
