package com.macroblocks.client.hud;

import com.macroblocks.client.MacroBlocksClient;
import com.macroblocks.client.input.VirtualInputState;
import com.macroblocks.client.runtime.MacroBlocksRuntime;
import com.macroblocks.client.ui.MacroEditorScreen;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.display.DisplayHtmlParser;
import com.macroblocks.core.runtime.ThreadSnapshot;
import com.macroblocks.core.runtime.ThreadState;
import com.macroblocks.core.runtime.TickMetrics;
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Minimal M1 debug HUD overlay showing script status, ms/tick, gas budget, active threads, custom displays, and Kill Switch alert.
 */
public final class MacroDebugHud {
    private static final float HUD_SCALE = 0.5f;
    private static final long DISPLAY_TTL_MS = 5000L;
    private static final int BG_COLOR = 0x9910141A;
    private static final int BORDER_COLOR = 0xFF334155;
    private static final int COLOR_WHITE = 0xFFFFFFFF;
    private static final int COLOR_TEXT = 0xFFE2E8F0;
    private static final int COLOR_DIM = 0xFF94A3B8;
    private static final int COLOR_GREEN = 0xFF4ADE80;
    private static final int COLOR_YELLOW = 0xFFFACC15;
    private static final int COLOR_RED = 0xFFF87171;
    private static final int COLOR_CYAN = 0xFF38BDF8;

    private static final Map<String, DisplayEntry> DISPLAY_ENTRIES = new LinkedHashMap<>();

    private record DisplayEntry(List<DisplayHtmlParser.ParsedLine> lines, long updatedAtMs) {
    }

    private record HudRow(Component component, float scale, boolean horizontalRule) {
        static HudRow plain(String text, int color) {
            return new HudRow(
                    Component.literal(text == null ? "" : text).withStyle(Style.EMPTY.withColor(color & 0x00FFFFFF)),
                    1.0f,
                    false
            );
        }
    }

    private MacroDebugHud() {
    }

    public static synchronized void setDisplayValue(String key, MacroValue value) {
        if (key == null || key.isEmpty()) {
            return;
        }
        List<DisplayHtmlParser.ParsedLine> parsed = new ArrayList<>();
        if (value == null) {
            parsed.addAll(DisplayHtmlParser.parse("", COLOR_WHITE));
        } else if (value.getType() == ValueType.LIST) {
            List<MacroValue> items = value.asList().snapshot();
            String single = value.asString();
            if (items.size() <= 4 && single.length() <= 60) {
                parsed.addAll(DisplayHtmlParser.parse(single, COLOR_WHITE));
            } else {
                parsed.addAll(DisplayHtmlParser.parse("List (" + items.size() + " 项):", COLOR_WHITE));
                int show = Math.min(10, items.size());
                for (int i = 0; i < show; i++) {
                    parsed.addAll(DisplayHtmlParser.parse("  [" + i + "] " + items.get(i).asString(), COLOR_WHITE));
                }
                if (items.size() > 10) {
                    parsed.addAll(DisplayHtmlParser.parse("  ... (+" + (items.size() - 10) + ")", COLOR_WHITE));
                }
            }
        } else {
            parsed.addAll(DisplayHtmlParser.parse(value.asString(), COLOR_WHITE));
        }
        DISPLAY_ENTRIES.put(key, new DisplayEntry(parsed, System.currentTimeMillis()));
    }

    public static synchronized void clearDisplayValues() {
        DISPLAY_ENTRIES.clear();
    }

    public static synchronized List<List<String>> snapshotDisplayEntries() {
        long now = System.currentTimeMillis();
        pruneExpired(now);
        List<List<String>> out = new ArrayList<>(DISPLAY_ENTRIES.size());
        for (DisplayEntry entry : DISPLAY_ENTRIES.values()) {
            List<String> texts = new ArrayList<>(entry.lines().size());
            for (DisplayHtmlParser.ParsedLine line : entry.lines()) {
                texts.add(line.isHorizontalRule() ? "---" : line.getPlainText());
            }
            out.add(texts);
        }
        return out;
    }

    private static synchronized List<DisplayHtmlParser.ParsedLine> snapshotActiveDisplayLines(long nowMs) {
        pruneExpired(nowMs);
        List<DisplayHtmlParser.ParsedLine> out = new ArrayList<>();
        for (DisplayEntry entry : DISPLAY_ENTRIES.values()) {
            out.addAll(entry.lines());
        }
        return out;
    }

    private static void pruneExpired(long nowMs) {
        DISPLAY_ENTRIES.entrySet().removeIf(e -> nowMs - e.getValue().updatedAtMs() >= DISPLAY_TTL_MS);
    }

    private static Component toComponent(DisplayHtmlParser.ParsedLine line) {
        MutableComponent root = Component.empty();
        for (DisplayHtmlParser.Span span : line.getSpans()) {
            Style style = Style.EMPTY
                    .withColor(span.color & 0x00FFFFFF)
                    .withBold(span.bold)
                    .withItalic(span.italic)
                    .withUnderlined(span.underline)
                    .withStrikethrough(span.strikethrough);
            root.append(Component.literal(span.text).withStyle(style));
        }
        return root;
    }

    public static void render(GuiGraphics graphics, DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        MacroBlocksRuntime runtime = MacroBlocksRuntime.getInstance();
        if (client == null
                || client.player == null
                || client.options.hideGui
                || client.screen instanceof MacroEditorScreen
                || !runtime.isHudVisible()) {
            return;
        }

        Font font = client.font;
        List<HudRow> rows = buildRows(runtime);

        int padX = 6;
        int padY = 5;
        int maxWidth = 140;
        int totalRowsHeight = 0;
        for (HudRow row : rows) {
            if (row.horizontalRule()) {
                totalRowsHeight += 5;
            } else {
                int w = (int) Math.ceil(font.width(row.component()) * row.scale());
                maxWidth = Math.max(maxWidth, w);
                int rowH = Math.max(font.lineHeight + 2, (int) Math.ceil(font.lineHeight * row.scale()) + 2);
                totalRowsHeight += rowH;
            }
        }

        int x = 12;
        int y = 12;
        int width = maxWidth + padX * 2;
        int height = totalRowsHeight + padY * 2 - 2;

        graphics.pose().pushMatrix();
        graphics.pose().scale(HUD_SCALE, HUD_SCALE);

        graphics.fill(x, y, x + width, y + height, BG_COLOR);
        graphics.fill(x, y, x + width, y + 1, BORDER_COLOR);
        graphics.fill(x, y + height - 1, x + width, y + height, BORDER_COLOR);
        graphics.fill(x, y, x + 1, y + height, BORDER_COLOR);
        graphics.fill(x + width - 1, y, x + width, y + height, BORDER_COLOR);

        int drawY = y + padY;
        for (HudRow row : rows) {
            if (row.horizontalRule()) {
                graphics.fill(x + padX, drawY + 2, x + width - padX, drawY + 3, BORDER_COLOR);
                drawY += 5;
                continue;
            }
            if (Math.abs(row.scale() - 1.0f) < 0.001f) {
                graphics.drawString(font, row.component(), x + padX, drawY, COLOR_WHITE, true);
            } else {
                graphics.pose().pushMatrix();
                graphics.pose().translate(x + padX, drawY);
                graphics.pose().scale(row.scale(), row.scale());
                graphics.drawString(font, row.component(), 0, 0, COLOR_WHITE, true);
                graphics.pose().popMatrix();
            }
            int rowH = Math.max(font.lineHeight + 2, (int) Math.ceil(font.lineHeight * row.scale()) + 2);
            drawY += rowH;
        }

        graphics.pose().popMatrix();
    }

    private static List<HudRow> buildRows(MacroBlocksRuntime runtime) {
        List<HudRow> rows = new ArrayList<>();
        TickMetrics metrics = runtime.getLastTickMetrics();

        String msText = metrics == null ? "0.00" : String.format(Locale.ROOT, "%.2f", metrics.getDurationMillis());
        int gasUsed = metrics == null ? 0 : metrics.getGasUsed();
        int gasLimit = runtime.getExecutionConfig().getGasBudgetPerTick();

        int headerColor = COLOR_GREEN;
        if (metrics != null) {
            if (metrics.isHitTimeLimit() || metrics.isHitGasLimit()) {
                headerColor = COLOR_RED;
            } else if (metrics.getDurationMillis() >= 1.0) {
                headerColor = COLOR_YELLOW;
            }
        }

        String header = String.format(
                Locale.ROOT,
                "MacroBlocks [%s] %sms/t | gas %d/%d",
                runtime.getActiveScriptName(),
                msText,
                gasUsed,
                gasLimit
        );
        rows.add(HudRow.plain(header, headerColor));

        String killKeyLabel = formatKeyLabel(MacroBlocksClient.getKillSwitchKey());
        String hudKeyLabel = formatKeyLabel(MacroBlocksClient.getToggleHudKey());

        if (runtime.isKillSwitchBannerActive()) {
            rows.add(HudRow.plain("[" + killKeyLabel + "] KILL SWITCH - ALL THREADS STOPPED", COLOR_RED));
        }

        Set<LogicalKey> activeKeys = VirtualInputState.getInstance().getActiveVirtualKeys();
        if (!activeKeys.isEmpty()) {
            String keyList = activeKeys.stream().map(Enum::name).collect(Collectors.joining(", "));
            rows.add(HudRow.plain("Keys: " + keyList, COLOR_CYAN));
        }

        List<ThreadSnapshot> snapshots = runtime.getThreadSnapshots();
        if (snapshots.isEmpty()) {
            rows.add(HudRow.plain("Idle (" + killKeyLabel + " Kill | " + hudKeyLabel + " HUD | /macroblocks)", COLOR_DIM));
        } else {
            for (ThreadSnapshot snap : snapshots) {
                rows.add(formatThreadRow(snap));
            }
        }

        List<DisplayHtmlParser.ParsedLine> displayLines = snapshotActiveDisplayLines(System.currentTimeMillis());
        if (!displayLines.isEmpty()) {
            rows.add(HudRow.plain("--- Display ---", COLOR_DIM));
            for (DisplayHtmlParser.ParsedLine line : displayLines) {
                if (line.isHorizontalRule()) {
                    rows.add(new HudRow(Component.empty(), 1.0f, true));
                } else {
                    rows.add(new HudRow(toComponent(line), line.getScale(), false));
                }
            }
        }
        return rows;
    }

    private static String formatKeyLabel(KeyMapping mapping) {
        if (mapping == null || mapping.isUnbound()) {
            return "未绑定";
        }
        return mapping.getTranslatedKeyMessage().getString();
    }

    private static HudRow formatThreadRow(ThreadSnapshot snap) {
        String blockPart = snap.getCurrentBlockId() != null && !snap.getCurrentBlockId().isEmpty()
                ? " blk:" + snap.getCurrentBlockId()
                : "";
        if (snap.getState() == ThreadState.WAITING_ITEM) {
            return HudRow.plain(
                    String.format(
                            Locale.ROOT,
                            "[P%d] %s | WAITING_ITEM (%s)%s",
                            snap.getPriority(),
                            snap.getThreadName(),
                            snap.getWaitingItemId(),
                            blockPart
                    ),
                    COLOR_YELLOW
            );
        }
        if (snap.getState() == ThreadState.ERROR) {
            return HudRow.plain(
                    String.format(
                            Locale.ROOT,
                            "[P%d] %s | ERROR: %s",
                            snap.getPriority(),
                            snap.getThreadName(),
                            snap.getErrorMessage()
                    ),
                    COLOR_RED
            );
        }
        return HudRow.plain(
                String.format(
                        Locale.ROOT,
                        "[P%d] %s | %s%s",
                        snap.getPriority(),
                        snap.getThreadName(),
                        snap.getState().name(),
                        blockPart
                ),
                COLOR_TEXT
        );
    }
}
