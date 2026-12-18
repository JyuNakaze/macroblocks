package com.macroblocks.client.ui;

import com.macroblocks.core.security.SecurityFinding;
import com.macroblocks.core.security.SecurityScanReport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Security confirmation modal shown before running external/cross-version scripts or sensitive blocks.
 */
public final class SecurityWarningScreen extends Screen {
    private final String fileName;
    private final String scriptName;
    private final SecurityScanReport report;
    private final Runnable onTrustAndRun;
    private final Runnable onCancel;
    private final Screen returnScreen;

    public SecurityWarningScreen(
            Screen returnScreen,
            String fileName,
            String scriptName,
            SecurityScanReport report,
            Runnable onTrustAndRun,
            Runnable onCancel
    ) {
        super(Component.literal("MacroBlocks Security Warning"));
        this.returnScreen = returnScreen;
        this.fileName = fileName;
        this.scriptName = scriptName;
        this.report = report;
        this.onTrustAndRun = onTrustAndRun;
        this.onCancel = onCancel;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int btnY = Math.min(this.height - 36, this.height / 2 + 95);

        addRenderableWidget(Button.builder(Component.literal("Cancel (Block)"), btn -> {
            if (onCancel != null) {
                onCancel.run();
            }
            Minecraft.getInstance().setScreen(returnScreen);
        }).bounds(centerX - 135, btnY, 125, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Trust & Run"), btn -> {
            if (onTrustAndRun != null) {
                onTrustAndRun.run();
            }
            Minecraft.getInstance().setScreen(returnScreen);
        }).bounds(centerX + 10, btnY, 125, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int panelW = Math.min(460, this.width - 40);
        int panelH = 240;
        int left = (this.width - panelW) / 2;
        int top = Math.max(20, (this.height - panelH) / 2);

        graphics.fill(0, 0, this.width, this.height, 0xAA000000);
        graphics.fill(left, top, left + panelW, top + panelH, 0xFF111827);
        graphics.submitOutline(left, top, panelW, panelH, 0xFFEF4444);

        int y = top + 12;
        graphics.drawString(this.font, "SECURITY WARNING: Confirm Before Running Script", left + 14, y, 0xFFF87171, true);
        y += 14;
        graphics.drawString(this.font, "Script: " + scriptName + " (" + fileName + ")", left + 14, y, 0xFFE2E8F0, false);
        y += 14;

        if (report.hasVersionMismatch()) {
            String verMsg = "Version mismatch: script target " + report.getSourceMcVersion()
                    + " != current MC " + report.getTargetMcVersion();
            graphics.drawString(this.font, verMsg, left + 14, y, 0xFFFACC15, true);
            y += 14;
        }

        List<SecurityFinding> findings = report.getFindings();
        if (!findings.isEmpty()) {
            graphics.drawString(this.font, "Detected sensitive actions (" + findings.size() + "):", left + 14, y, 0xFFFCA5A5, false);
            y += 12;
            int maxShown = Math.min(8, findings.size());
            for (int i = 0; i < maxShown; i++) {
                SecurityFinding f = findings.get(i);
                int color = switch (f.getSeverity()) {
                    case CRITICAL -> 0xFFEF4444;
                    case HIGH -> 0xFFFB923C;
                    case MEDIUM -> 0xFFFACC15;
                };
                String line = "[" + f.getSeverity().name() + "] " + f.getKind().name()
                        + " @ " + f.getLocation() + " - " + f.getDetail();
                if (this.font.width(line) > panelW - 28) {
                    line = line.substring(0, Math.max(10, Math.min(line.length(), 64))) + "...";
                }
                graphics.drawString(this.font, line, left + 18, y, color, false);
                y += 11;
            }
            if (findings.size() > maxShown) {
                graphics.drawString(this.font, "... and " + (findings.size() - maxShown) + " more", left + 18, y, 0xFF94A3B8, false);
            }
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
