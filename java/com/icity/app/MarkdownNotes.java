package com.icity.app;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 更新公告 Markdown 解析（纯 Java，无 Android 依赖，便于 JVM 测试）。
 * 只解析更新公告常用的语法，输出块列表交给 UpdateActivity 渲染：
 * - 标题 # / ## / ###
 * - 引用 >
 * - 无序列表 - / * / +（按缩进记录层级）
 * - 有序列表 1. / 2.
 * - 代码块 ``` ... ```
 * - 分隔线 --- / *** / ___
 * - 普通段落（连续行合并）
 * 行内 **加粗** / `代码` / [文字](链接) / *斜体* 由渲染层处理。
 */
public final class MarkdownNotes {

    public enum Type { H1, H2, H3, QUOTE, BULLET, NUMBERED, PARAGRAPH, CODE, RULE }

    public static final class Block {
        public final Type type;
        public final String text;
        public final int level; // 标题层级 1..3；列表缩进层级 0..2；其他 0

        Block(Type type, String text, int level) {
            this.type = type;
            this.text = text == null ? "" : text;
            this.level = level;
        }
    }

    private static final Pattern NUMBERED = Pattern.compile("^(\\d+)[.)]\\s+(.*)$");

    private MarkdownNotes() {
    }

    public static List<Block> parse(String markdown) {
        List<Block> out = new ArrayList<>();
        if (markdown == null || markdown.trim().isEmpty()) return out;
        String[] lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean inCode = false;
        StringBuilder code = new StringBuilder();
        StringBuilder para = new StringBuilder();
        for (String raw : lines) {
            String trimmed = raw.trim();
            if (trimmed.startsWith("```")) {
                flushPara(out, para);
                if (inCode) {
                    add(out, Type.CODE, code.toString().trim(), 0);
                    code.setLength(0);
                    inCode = false;
                } else {
                    inCode = true;
                }
                continue;
            }
            if (inCode) {
                if (code.length() > 0) code.append('\n');
                code.append(raw);
                continue;
            }
            if (trimmed.isEmpty()) {
                flushPara(out, para);
                continue;
            }
            int heading = headingLevel(trimmed);
            if (heading > 0) {
                flushPara(out, para);
                String text = trimmed.substring(heading).trim();
                if (!text.isEmpty()) {
                    Type t = heading == 1 ? Type.H1 : (heading == 2 ? Type.H2 : Type.H3);
                    add(out, t, text, heading);
                }
                continue;
            }
            if (trimmed.equals("---") || trimmed.equals("***") || trimmed.equals("___")) {
                flushPara(out, para);
                add(out, Type.RULE, "", 0);
                continue;
            }
            if (trimmed.startsWith(">")) {
                flushPara(out, para);
                String text = trimmed.substring(1).trim();
                if (!text.isEmpty()) {
                    if (!out.isEmpty() && out.get(out.size() - 1).type == Type.QUOTE) {
                        Block last = out.remove(out.size() - 1);
                        add(out, Type.QUOTE, last.text + " " + text, 0);
                    } else {
                        add(out, Type.QUOTE, text, 0);
                    }
                }
                continue;
            }
            int indent = indentOf(raw);
            if (isBullet(trimmed)) {
                flushPara(out, para);
                add(out, Type.BULLET, trimmed.substring(2).trim(), Math.min(2, indent / 2));
                continue;
            }
            Matcher m = NUMBERED.matcher(trimmed);
            if (m.matches()) {
                flushPara(out, para);
                add(out, Type.NUMBERED, trimmed, Math.min(2, indent / 2));
                continue;
            }
            if (para.length() > 0) para.append(' ');
            para.append(trimmed);
        }
        if (inCode && code.length() > 0) add(out, Type.CODE, code.toString().trim(), 0);
        flushPara(out, para);
        return out;
    }

    private static int headingLevel(String trimmed) {
        int n = 0;
        while (n < trimmed.length() && n < 3 && trimmed.charAt(n) == '#') n++;
        if (n == 0) return 0;
        if (n < trimmed.length() && trimmed.charAt(n) != ' ') return 0;
        return n;
    }

    private static boolean isBullet(String trimmed) {
        return trimmed.length() > 2
                && (trimmed.charAt(0) == '-' || trimmed.charAt(0) == '*' || trimmed.charAt(0) == '+')
                && trimmed.charAt(1) == ' ';
    }

    private static int indentOf(String raw) {
        int n = 0;
        while (n < raw.length() && (raw.charAt(n) == ' ' || raw.charAt(n) == '\t')) {
            n += raw.charAt(n) == '\t' ? 2 : 1;
        }
        return n;
    }

    private static void flushPara(List<Block> out, StringBuilder para) {
        if (para.length() == 0) return;
        add(out, Type.PARAGRAPH, para.toString().trim(), 0);
        para.setLength(0);
    }

    private static void add(List<Block> out, Type type, String text, int level) {
        out.add(new Block(type, text, level));
    }
}
