package com.macroblocks.client.hud;

import com.macroblocks.client.input.VirtualInputState;
import com.macroblocks.client.runtime.MacroBlocksRuntime;
import com.macroblocks.client.ui.MacroEditorScreen;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.runtime.ThreadSnapshot;
import com.macroblocks.core.runtime.ThreadState;
import com.macroblocks.core.runtime.TickMetrics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Minimal M1 debug HUD overlay showing script status, ms/tick, gas budget, active threads, and Kill Switch alert.
 */
public final class MacroDebugHud {
    private static final int BG_COLOR = 0x9910141A;
    private static final int BORDER_COLOR = 0xFF334155;
    private static final int COLOR_TEXT = 0xFFE2E8F0;
    private static final int COLOR_DIM = 0xFF94A3B8;
    private static final int COLOR_GREEN = 0xFF4ADE80;
    private static final int COLOR_YELLOW = 0xFFFACC15;
    private static final int COLOR_RED = 0xFFF87171;
    private static final int COLOR_CYAN = 0xFF38BDF8;

    private record HudLine(String text, int color) {
    }

    private MacroDebugHud() {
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
        List<HudLine> lines = buildLines(runtime);

        int maxWidth = 140;
        for (HudLine line : lines) {
            maxWidth = Math.max(maxWidth, font.width(line.text));
        }

        int padX = 6;
        int padY = 5;
        int lineHeight = font.lineHeight + 2;
        int x = 8;
        int y = 8;
        int width = maxWidth + padX * 2;
        int height = lines.size() * lineHeight + padY * 2 - 2;

        graphics.fill(x, y, x + width, y + height, BG_COLOR);
        graphics.submitOutline(x, y, width, height, BORDER_COLOR);

        int drawY = y + padY;
        for (HudLine line : lines) {
            graphics.drawString(font, line.text, x + padX, drawY, line.color, true);
            drawY += lineHeight;
        }
    }

    private static List<HudLine> buildLines(MacroBlocksRuntime runtime) {
        List<HudLine> lines = new ArrayList<>();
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
        lines.add(new HudLine(header, headerColor));

        if (runtime.isKillSwitchBannerActive()) {
            lines.add(new HudLine("[F8] KILL SWITCH - ALL THREADS STOPPED", COLOR_RED));
        }

        Set<LogicalKey> activeKeys = VirtualInputState.getInstance().getActiveVirtualKeys();
        if (!activeKeys.isEmpty()) {
            String keyList = activeKeys.stream().map(Enum::name).collect(Collectors.joining(", "));
            lines.add(new HudLine("Keys: " + keyList, COLOR_CYAN));
        }

        List<ThreadSnapshot> snapshots = runtime.getThreadSnapshots();
        if (snapshots.isEmpty()) {
            lines.add(new HudLine("Idle (F8 Kill | F9 HUD | /macroblocks)", COLOR_DIM));
        } else {
            for (ThreadSnapshot snap : snapshots) {
                lines.add(formatThreadLine(snap));
            }
        }
        return lines;
    }

    private static HudLine formatThreadLine(ThreadSnapshot snap) {
        String blockPart = snap.getCurrentBlockId() != null && !snap.getCurrentBlockId().isEmpty()
                ? " blk:" + snap.getCurrentBlockId()
                : "";
        if (snap.getState() == ThreadState.WAITING_ITEM) {
            return new HudLine(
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
            return new HudLine(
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
        return new HudLine(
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
