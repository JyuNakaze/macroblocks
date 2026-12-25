package com.macroblocks.core;

import com.macroblocks.core.display.DisplayHtmlParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class DisplayHtmlParserTest {

    @Test
    void plainTextDefaultsToWhiteAndUnitScale() {
        List<DisplayHtmlParser.ParsedLine> lines = DisplayHtmlParser.parse("hello world");
        assertEquals(1, lines.size());
        assertEquals(1.0f, lines.get(0).getScale(), 1e-4f);
        assertFalse(lines.get(0).isHorizontalRule());
        assertEquals(1, lines.get(0).getSpans().size());
        DisplayHtmlParser.Span span = lines.get(0).getSpans().get(0);
        assertEquals("hello world", span.text);
        assertEquals(0xFFFFFFFF, span.color);
        assertFalse(span.bold);
        assertFalse(span.italic);
        assertFalse(span.underline);
        assertFalse(span.strikethrough);
    }

    @Test
    void brAndNewlinesCreateMultipleLines() {
        List<DisplayHtmlParser.ParsedLine> lines = DisplayHtmlParser.parse("a<br>b<br/>c\nd");
        assertEquals(4, lines.size());
        assertEquals("a", lines.get(0).getPlainText());
        assertEquals("b", lines.get(1).getPlainText());
        assertEquals("c", lines.get(2).getPlainText());
        assertEquals("d", lines.get(3).getPlainText());
    }

    @Test
    void inlineFormattingAndNestingWork() {
        List<DisplayHtmlParser.ParsedLine> lines = DisplayHtmlParser.parse("<b>bold <i>bi</i></b> <u>u</u> <s>s</s>");
        assertEquals(1, lines.size());
        List<DisplayHtmlParser.Span> spans = lines.get(0).getSpans();
        assertEquals("bold ", spans.get(0).text);
        assertTrue(spans.get(0).bold);
        assertFalse(spans.get(0).italic);
        assertEquals("bi", spans.get(1).text);
        assertTrue(spans.get(1).bold);
        assertTrue(spans.get(1).italic);
        assertEquals("u", spans.get(3).text);
        assertTrue(spans.get(3).underline);
        assertEquals("s", spans.get(5).text);
        assertTrue(spans.get(5).strikethrough);
    }

    @Test
    void headingsSetScaleAndBold() {
        List<DisplayHtmlParser.ParsedLine> lines = DisplayHtmlParser.parse("<h1>T1</h1><h2>T2</h2><h3>T3</h3>body");
        assertEquals(4, lines.size());
        assertEquals("T1", lines.get(0).getPlainText());
        assertEquals(1.6f, lines.get(0).getScale(), 1e-4f);
        assertTrue(lines.get(0).getSpans().get(0).bold);

        assertEquals("T2", lines.get(1).getPlainText());
        assertEquals(1.35f, lines.get(1).getScale(), 1e-4f);
        assertTrue(lines.get(1).getSpans().get(0).bold);

        assertEquals("T3", lines.get(2).getPlainText());
        assertEquals(1.15f, lines.get(2).getScale(), 1e-4f);
        assertTrue(lines.get(2).getSpans().get(0).bold);

        assertEquals("body", lines.get(3).getPlainText());
        assertEquals(1.0f, lines.get(3).getScale(), 1e-4f);
        assertFalse(lines.get(3).getSpans().get(0).bold);
    }

    @Test
    void colorsAndSpanStylesParseCorrectly() {
        List<DisplayHtmlParser.ParsedLine> lines = DisplayHtmlParser.parse(
                "<font color=\"#FF5555\">R</font>"
                        + "<font color=\"gold\">G</font>"
                        + "<span style=\"color:#00FF00; font-weight:bold; font-style:italic; text-decoration:underline line-through\">S</span>"
                        + "<color=cyan>C</color>"
        );
        assertEquals(1, lines.size());
        List<DisplayHtmlParser.Span> spans = lines.get(0).getSpans();
        assertEquals(4, spans.size());
        assertEquals(0xFFFF5555, spans.get(0).color);
        assertEquals(0xFFFFAA00, spans.get(1).color);
        assertEquals(0xFF00FF00, spans.get(2).color);
        assertTrue(spans.get(2).bold);
        assertTrue(spans.get(2).italic);
        assertTrue(spans.get(2).underline);
        assertTrue(spans.get(2).strikethrough);
        assertEquals(0xFF55FFFF, spans.get(3).color);
    }

    @Test
    void listsAndHorizontalRuleWork() {
        List<DisplayHtmlParser.ParsedLine> lines = DisplayHtmlParser.parse(
                "<ul><li>A</li><li>B</li></ul><hr><ol><li>One</li><li>Two</li></ol>"
        );
        assertEquals(5, lines.size());
        assertEquals("• A", lines.get(0).getPlainText());
        assertEquals("• B", lines.get(1).getPlainText());
        assertTrue(lines.get(2).isHorizontalRule());
        assertEquals("1. One", lines.get(3).getPlainText());
        assertEquals("2. Two", lines.get(4).getPlainText());
    }

    @Test
    void entitiesUnescapeAndUnknownAngleBracketsArePreservedVerbatim() {
        List<DisplayHtmlParser.ParsedLine> lines = DisplayHtmlParser.parse(
                "HP < 10 & <PlayerName> &lt;b&gt;tag&lt;/b&gt; &amp; ok"
        );
        assertEquals(1, lines.size());
        assertEquals("HP < 10 & <PlayerName> <b>tag</b> & ok", lines.get(0).getPlainText());
    }
}
