package com.macroblocks.core.display;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure Java 8 lightweight HTML subset parser for the {@code display} debug HUD.
 * Safely preserves non-HTML angle brackets (e.g. {@code HP < 10}, {@code <PlayerName>}).
 */
public final class DisplayHtmlParser {
    public static final int DEFAULT_COLOR = 0xFFFFFFFF;

    private static final Set<String> KNOWN_TAGS = new HashSet<String>(Arrays.asList(
            "br", "hr",
            "h1", "h2", "h3", "h4", "h5", "h6",
            "p", "div", "ul", "ol", "li",
            "b", "strong", "i", "em", "u", "ins", "s", "del", "strike",
            "mark", "code", "small", "big",
            "font", "span", "color"
    ));

    private static final Map<String, Integer> NAMED_COLORS = new HashMap<String, Integer>();

    static {
        NAMED_COLORS.put("white", Integer.valueOf(0xFFFFFFFF));
        NAMED_COLORS.put("black", Integer.valueOf(0xFF000000));
        NAMED_COLORS.put("red", Integer.valueOf(0xFFFF5555));
        NAMED_COLORS.put("green", Integer.valueOf(0xFF55FF55));
        NAMED_COLORS.put("lime", Integer.valueOf(0xFF55FF55));
        NAMED_COLORS.put("blue", Integer.valueOf(0xFF5555FF));
        NAMED_COLORS.put("yellow", Integer.valueOf(0xFFFFFF55));
        NAMED_COLORS.put("cyan", Integer.valueOf(0xFF55FFFF));
        NAMED_COLORS.put("aqua", Integer.valueOf(0xFF55FFFF));
        NAMED_COLORS.put("magenta", Integer.valueOf(0xFFFF55FF));
        NAMED_COLORS.put("purple", Integer.valueOf(0xFFAA55FF));
        NAMED_COLORS.put("orange", Integer.valueOf(0xFFFFAA00));
        NAMED_COLORS.put("gold", Integer.valueOf(0xFFFFAA00));
        NAMED_COLORS.put("pink", Integer.valueOf(0xFFFF88CC));
        NAMED_COLORS.put("gray", Integer.valueOf(0xFFAAAAAA));
        NAMED_COLORS.put("grey", Integer.valueOf(0xFFAAAAAA));
        NAMED_COLORS.put("lightgray", Integer.valueOf(0xFFD3D3D3));
        NAMED_COLORS.put("lightgrey", Integer.valueOf(0xFFD3D3D3));
        NAMED_COLORS.put("silver", Integer.valueOf(0xFFC0C0C0));
        NAMED_COLORS.put("darkgray", Integer.valueOf(0xFF555555));
        NAMED_COLORS.put("darkgrey", Integer.valueOf(0xFF555555));
        NAMED_COLORS.put("darkred", Integer.valueOf(0xFFAA0000));
        NAMED_COLORS.put("darkgreen", Integer.valueOf(0xFF00AA00));
        NAMED_COLORS.put("darkblue", Integer.valueOf(0xFF0000AA));
    }

    public static final class Span {
        public final String text;
        public final int color;
        public final boolean bold;
        public final boolean italic;
        public final boolean underline;
        public final boolean strikethrough;

        public Span(
                String text,
                int color,
                boolean bold,
                boolean italic,
                boolean underline,
                boolean strikethrough
        ) {
            this.text = text == null ? "" : text;
            this.color = color;
            this.bold = bold;
            this.italic = italic;
            this.underline = underline;
            this.strikethrough = strikethrough;
        }
    }

    public static final class ParsedLine {
        private final List<Span> spans;
        private final float scale;
        private final boolean horizontalRule;

        public ParsedLine(List<Span> spans, float scale, boolean horizontalRule) {
            this.spans = Collections.unmodifiableList(new ArrayList<Span>(spans));
            this.scale = scale;
            this.horizontalRule = horizontalRule;
        }

        public List<Span> getSpans() {
            return spans;
        }

        public float getScale() {
            return scale;
        }

        public boolean isHorizontalRule() {
            return horizontalRule;
        }

        public String getPlainText() {
            StringBuilder sb = new StringBuilder();
            for (Span s : spans) {
                sb.append(s.text);
            }
            return sb.toString();
        }
    }

    private static final class StyleFrame {
        final String tagName;
        int color;
        boolean bold;
        boolean italic;
        boolean underline;
        boolean strikethrough;
        float scale;

        StyleFrame(String tagName, int color, boolean bold, boolean italic,
                   boolean underline, boolean strikethrough, float scale) {
            this.tagName = tagName;
            this.color = color;
            this.bold = bold;
            this.italic = italic;
            this.underline = underline;
            this.strikethrough = strikethrough;
            this.scale = scale;
        }

        StyleFrame copyWithTag(String nextTag) {
            return new StyleFrame(nextTag, color, bold, italic, underline, strikethrough, scale);
        }
    }

    private static final class ListFrame {
        final boolean ordered;
        int index;

        ListFrame(boolean ordered) {
            this.ordered = ordered;
            this.index = 0;
        }
    }

    private DisplayHtmlParser() {
    }

    public static List<ParsedLine> parse(String raw) {
        return parse(raw, DEFAULT_COLOR);
    }

    public static List<ParsedLine> parse(String raw, int defaultColor) {
        if (raw == null) {
            return Collections.emptyList();
        }
        List<ParsedLine> lines = new ArrayList<ParsedLine>();
        List<Span> currentSpans = new ArrayList<Span>();
        float[] currentScale = new float[]{1.0f};
        StringBuilder textBuf = new StringBuilder();

        List<StyleFrame> styleStack = new ArrayList<StyleFrame>();
        styleStack.add(new StyleFrame("", defaultColor, false, false, false, false, 1.0f));
        List<ListFrame> listStack = new ArrayList<ListFrame>();

        int len = raw.length();
        int i = 0;
        while (i < len) {
            char ch = raw.charAt(i);
            if (ch == '\r') {
                flushText(textBuf, currentSpans, currentScale, styleStack.get(styleStack.size() - 1));
                flushLine(lines, currentSpans, currentScale);
                if (i + 1 < len && raw.charAt(i + 1) == '\n') {
                    i++;
                }
                i++;
                continue;
            }
            if (ch == '\n') {
                flushText(textBuf, currentSpans, currentScale, styleStack.get(styleStack.size() - 1));
                flushLine(lines, currentSpans, currentScale);
                i++;
                continue;
            }
            if (ch == '<') {
                int closeIdx = raw.indexOf('>', i + 1);
                if (closeIdx > i + 1) {
                    String inner = raw.substring(i + 1, closeIdx);
                    ParsedTag tag = tryParseTag(inner);
                    if (tag != null) {
                        flushText(textBuf, currentSpans, currentScale, styleStack.get(styleStack.size() - 1));
                        handleTag(tag, lines, currentSpans, currentScale, styleStack, listStack);
                        i = closeIdx + 1;
                        continue;
                    }
                }
            }
            textBuf.append(ch);
            i++;
        }

        flushText(textBuf, currentSpans, currentScale, styleStack.get(styleStack.size() - 1));
        if (!currentSpans.isEmpty() || lines.isEmpty()) {
            lines.add(new ParsedLine(currentSpans, currentScale[0], false));
        }
        return lines;
    }

    private static final class ParsedTag {
        final String name;
        final boolean closing;
        final boolean selfClosing;
        final String rawAttrs;
        final String shorthandValue;

        ParsedTag(String name, boolean closing, boolean selfClosing, String rawAttrs, String shorthandValue) {
            this.name = name;
            this.closing = closing;
            this.selfClosing = selfClosing;
            this.rawAttrs = rawAttrs;
            this.shorthandValue = shorthandValue;
        }
    }

    private static ParsedTag tryParseTag(String inner) {
        String s = inner.trim();
        if (s.isEmpty()) {
            return null;
        }
        boolean closing = false;
        if (s.charAt(0) == '/') {
            closing = true;
            s = s.substring(1).trim();
            if (s.isEmpty()) {
                return null;
            }
        }
        boolean selfClosing = false;
        if (!closing && s.charAt(s.length() - 1) == '/') {
            selfClosing = true;
            s = s.substring(0, s.length() - 1).trim();
            if (s.isEmpty()) {
                return null;
            }
        }

        // Read ASCII tag name (stops at whitespace, '=', or end)
        int nameEnd = 0;
        while (nameEnd < s.length()) {
            char c = s.charAt(nameEnd);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                nameEnd++;
            } else {
                break;
            }
        }
        if (nameEnd == 0) {
            return null;
        }
        String tagName = s.substring(0, nameEnd).toLowerCase(Locale.ROOT);
        if (!KNOWN_TAGS.contains(tagName)) {
            return null;
        }

        String rest = s.substring(nameEnd).trim();
        if (closing) {
            if (!rest.isEmpty()) {
                return null;
            }
            return new ParsedTag(tagName, true, false, "", null);
        }
        if (rest.isEmpty()) {
            return new ParsedTag(tagName, false, selfClosing, "", null);
        }
        if (rest.charAt(0) == '=') {
            if (!"color".equals(tagName)) {
                return null;
            }
            String val = stripQuotes(rest.substring(1).trim());
            return new ParsedTag(tagName, false, selfClosing, "", val);
        }
        // Only treat as tag if separator right after name was whitespace
        char sep = s.charAt(nameEnd);
        if (!Character.isWhitespace(sep)) {
            return null;
        }
        return new ParsedTag(tagName, false, selfClosing, rest, null);
    }

    private static void handleTag(
            ParsedTag tag,
            List<ParsedLine> lines,
            List<Span> currentSpans,
            float[] currentScale,
            List<StyleFrame> styleStack,
            List<ListFrame> listStack
    ) {
        String name = tag.name;
        if ("br".equals(name)) {
            flushLine(lines, currentSpans, currentScale);
            return;
        }
        if ("hr".equals(name)) {
            if (!currentSpans.isEmpty()) {
                flushLine(lines, currentSpans, currentScale);
            }
            lines.add(new ParsedLine(Collections.<Span>emptyList(), 1.0f, true));
            return;
        }

        if (tag.closing) {
            if ("ul".equals(name) || "ol".equals(name)) {
                if (!listStack.isEmpty()) {
                    listStack.remove(listStack.size() - 1);
                }
                if (!currentSpans.isEmpty()) {
                    flushLine(lines, currentSpans, currentScale);
                }
                return;
            }
            if (isBlockBreakTag(name)) {
                if (!currentSpans.isEmpty()) {
                    flushLine(lines, currentSpans, currentScale);
                }
            }
            popMatchingStyle(styleStack, name);
            return;
        }

        // Opening tags
        if ("ul".equals(name)) {
            if (!currentSpans.isEmpty()) {
                flushLine(lines, currentSpans, currentScale);
            }
            listStack.add(new ListFrame(false));
            return;
        }
        if ("ol".equals(name)) {
            if (!currentSpans.isEmpty()) {
                flushLine(lines, currentSpans, currentScale);
            }
            listStack.add(new ListFrame(true));
            return;
        }
        if ("li".equals(name)) {
            if (!currentSpans.isEmpty()) {
                flushLine(lines, currentSpans, currentScale);
            }
            String prefix = "• ";
            if (!listStack.isEmpty()) {
                ListFrame lf = listStack.get(listStack.size() - 1);
                lf.index++;
                if (lf.ordered) {
                    prefix = lf.index + ". ";
                }
            }
            StyleFrame top = styleStack.get(styleStack.size() - 1);
            appendSpan(currentSpans, currentScale, prefix, top);
            return;
        }

        if (isBlockBreakTag(name) && !currentSpans.isEmpty()) {
            flushLine(lines, currentSpans, currentScale);
        }

        StyleFrame next = styleStack.get(styleStack.size() - 1).copyWithTag(name);
        if ("h1".equals(name)) {
            next.scale = 1.6f;
            next.bold = true;
        } else if ("h2".equals(name)) {
            next.scale = 1.35f;
            next.bold = true;
        } else if ("h3".equals(name)) {
            next.scale = 1.15f;
            next.bold = true;
        } else if ("h4".equals(name) || "h5".equals(name) || "h6".equals(name)) {
            next.scale = 1.0f;
            next.bold = true;
        } else if ("b".equals(name) || "strong".equals(name)) {
            next.bold = true;
        } else if ("i".equals(name) || "em".equals(name)) {
            next.italic = true;
        } else if ("u".equals(name) || "ins".equals(name)) {
            next.underline = true;
        } else if ("s".equals(name) || "del".equals(name) || "strike".equals(name)) {
            next.strikethrough = true;
        } else if ("mark".equals(name)) {
            next.color = 0xFFFACC15;
        } else if ("code".equals(name)) {
            next.color = 0xFF7DD3FC;
        } else if ("small".equals(name)) {
            next.scale = 0.85f;
        } else if ("big".equals(name)) {
            next.scale = 1.25f;
        } else if ("color".equals(name)) {
            Integer parsed = parseColor(tag.shorthandValue);
            if (parsed != null) {
                next.color = parsed.intValue();
            }
        } else if ("font".equals(name)) {
            Map<String, String> attrs = parseAttributes(tag.rawAttrs);
            Integer parsedColor = parseColor(attrs.get("color"));
            if (parsedColor != null) {
                next.color = parsedColor.intValue();
            }
            Float parsedSize = parseFontSizeAttr(attrs.get("size"));
            if (parsedSize != null) {
                next.scale = parsedSize.floatValue();
            }
        } else if ("span".equals(name)) {
            Map<String, String> attrs = parseAttributes(tag.rawAttrs);
            applyInlineStyle(next, attrs.get("style"));
        }

        if (!tag.selfClosing) {
            styleStack.add(next);
        }
    }

    private static boolean isBlockBreakTag(String name) {
        return "h1".equals(name) || "h2".equals(name) || "h3".equals(name)
                || "h4".equals(name) || "h5".equals(name) || "h6".equals(name)
                || "p".equals(name) || "div".equals(name);
    }

    private static void popMatchingStyle(List<StyleFrame> styleStack, String tagName) {
        for (int i = styleStack.size() - 1; i >= 1; i--) {
            if (tagName.equals(styleStack.get(i).tagName)) {
                styleStack.remove(i);
                return;
            }
        }
    }

    private static void flushText(
            StringBuilder textBuf,
            List<Span> currentSpans,
            float[] currentScale,
            StyleFrame style
    ) {
        if (textBuf.length() == 0) {
            return;
        }
        String decoded = unescapeEntities(textBuf.toString());
        textBuf.setLength(0);
        appendSpan(currentSpans, currentScale, decoded, style);
    }

    private static void appendSpan(
            List<Span> currentSpans,
            float[] currentScale,
            String text,
            StyleFrame style
    ) {
        if (text == null || text.isEmpty()) {
            return;
        }
        currentSpans.add(new Span(
                text,
                style.color,
                style.bold,
                style.italic,
                style.underline,
                style.strikethrough
        ));
        if (style.scale > currentScale[0]) {
            currentScale[0] = style.scale;
        }
    }

    private static void flushLine(
            List<ParsedLine> lines,
            List<Span> currentSpans,
            float[] currentScale
    ) {
        lines.add(new ParsedLine(currentSpans, currentScale[0], false));
        currentSpans.clear();
        currentScale[0] = 1.0f;
    }

    private static Map<String, String> parseAttributes(String rawAttrs) {
        Map<String, String> attrs = new HashMap<String, String>();
        if (rawAttrs == null || rawAttrs.isEmpty()) {
            return attrs;
        }
        int len = rawAttrs.length();
        int i = 0;
        while (i < len) {
            while (i < len && Character.isWhitespace(rawAttrs.charAt(i))) {
                i++;
            }
            int keyStart = i;
            while (i < len) {
                char c = rawAttrs.charAt(i);
                if (c == '=' || Character.isWhitespace(c)) {
                    break;
                }
                i++;
            }
            if (i == keyStart) {
                i++;
                continue;
            }
            String key = rawAttrs.substring(keyStart, i).toLowerCase(Locale.ROOT);
            while (i < len && Character.isWhitespace(rawAttrs.charAt(i))) {
                i++;
            }
            if (i >= len || rawAttrs.charAt(i) != '=') {
                attrs.put(key, "");
                continue;
            }
            i++; // skip '='
            while (i < len && Character.isWhitespace(rawAttrs.charAt(i))) {
                i++;
            }
            if (i >= len) {
                attrs.put(key, "");
                break;
            }
            char quote = rawAttrs.charAt(i);
            String value;
            if (quote == '"' || quote == '\'') {
                i++;
                int valStart = i;
                while (i < len && rawAttrs.charAt(i) != quote) {
                    i++;
                }
                value = rawAttrs.substring(valStart, i);
                if (i < len) {
                    i++;
                }
            } else {
                int valStart = i;
                while (i < len && !Character.isWhitespace(rawAttrs.charAt(i))) {
                    i++;
                }
                value = rawAttrs.substring(valStart, i);
            }
            attrs.put(key, value.trim());
        }
        return attrs;
    }

    private static void applyInlineStyle(StyleFrame frame, String styleText) {
        if (styleText == null || styleText.isEmpty()) {
            return;
        }
        String[] decls = styleText.split(";");
        for (String decl : decls) {
            int colon = decl.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String prop = decl.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String val = decl.substring(colon + 1).trim().toLowerCase(Locale.ROOT);
            if ("color".equals(prop)) {
                Integer c = parseColor(val);
                if (c != null) {
                    frame.color = c.intValue();
                }
            } else if ("font-weight".equals(prop)) {
                if ("bold".equals(val) || "bolder".equals(val) || "700".equals(val)
                        || "800".equals(val) || "900".equals(val)) {
                    frame.bold = true;
                } else if ("normal".equals(val) || "400".equals(val)) {
                    frame.bold = false;
                }
            } else if ("font-style".equals(prop)) {
                if ("italic".equals(val) || "oblique".equals(val)) {
                    frame.italic = true;
                } else if ("normal".equals(val)) {
                    frame.italic = false;
                }
            } else if ("text-decoration".equals(prop) || "text-decoration-line".equals(prop)) {
                if (val.contains("underline")) {
                    frame.underline = true;
                }
                if (val.contains("line-through")) {
                    frame.strikethrough = true;
                }
                if ("none".equals(val)) {
                    frame.underline = false;
                    frame.strikethrough = false;
                }
            } else if ("font-size".equals(prop)) {
                Float sz = parseCssFontSize(val);
                if (sz != null) {
                    frame.scale = sz.floatValue();
                }
            }
        }
    }

    private static Float parseFontSizeAttr(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if ("1".equals(s)) return Float.valueOf(0.75f);
        if ("2".equals(s)) return Float.valueOf(0.85f);
        if ("3".equals(s)) return Float.valueOf(1.0f);
        if ("4".equals(s)) return Float.valueOf(1.15f);
        if ("5".equals(s)) return Float.valueOf(1.35f);
        if ("6".equals(s)) return Float.valueOf(1.6f);
        if ("7".equals(s)) return Float.valueOf(1.85f);
        return parseCssFontSize(s);
    }

    private static Float parseCssFontSize(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String s = raw.trim().toLowerCase(Locale.ROOT);
        try {
            float val;
            if (s.endsWith("px")) {
                float px = Float.parseFloat(s.substring(0, s.length() - 2).trim());
                val = px / 9.0f;
            } else if (s.endsWith("em")) {
                val = Float.parseFloat(s.substring(0, s.length() - 2).trim());
            } else if (s.endsWith("%")) {
                val = Float.parseFloat(s.substring(0, s.length() - 1).trim()) / 100.0f;
            } else {
                val = Float.parseFloat(s);
            }
            if (val < 0.5f) val = 0.5f;
            if (val > 4.0f) val = 4.0f;
            return Float.valueOf(val);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static Integer parseColor(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String s = stripQuotes(raw.trim()).toLowerCase(Locale.ROOT);
        if (s.isEmpty()) {
            return null;
        }
        Integer named = NAMED_COLORS.get(s);
        if (named != null) {
            return named;
        }
        if (s.charAt(0) == '#') {
            String hex = s.substring(1);
            try {
                if (hex.length() == 3) {
                    int r = Integer.parseInt(hex.substring(0, 1), 16) * 17;
                    int g = Integer.parseInt(hex.substring(1, 2), 16) * 17;
                    int b = Integer.parseInt(hex.substring(2, 3), 16) * 17;
                    return Integer.valueOf(0xFF000000 | (r << 16) | (g << 8) | b);
                }
                if (hex.length() == 6) {
                    int rgb = Integer.parseInt(hex, 16);
                    return Integer.valueOf(0xFF000000 | rgb);
                }
                if (hex.length() == 8) {
                    long argb = Long.parseLong(hex, 16);
                    return Integer.valueOf((int) argb);
                }
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String stripQuotes(String s) {
        if (s.length() >= 2) {
            char first = s.charAt(0);
            char last = s.charAt(s.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return s.substring(1, s.length() - 1);
            }
        }
        return s;
    }

    private static String unescapeEntities(String text) {
        if (text.indexOf('&') < 0) {
            return text;
        }
        return text
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&");
    }
}
