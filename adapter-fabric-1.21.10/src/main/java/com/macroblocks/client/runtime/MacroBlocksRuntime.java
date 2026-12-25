package com.macroblocks.client.runtime;

import com.macroblocks.MacroBlocks;
import com.macroblocks.client.bridge.ClientMessageTracker;
import com.macroblocks.client.bridge.FabricMcBridge;
import com.macroblocks.client.camera.SmoothCameraController;
import com.macroblocks.client.input.RawInputController;
import com.macroblocks.client.input.VirtualInputState;
import com.macroblocks.client.storage.MacroConfig;
import com.macroblocks.client.storage.ScriptRepository;
import com.macroblocks.client.storage.TrustedScriptStore;
import com.macroblocks.client.ui.SecurityWarningScreen;
import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.runtime.ExecutionConfig;
import com.macroblocks.core.runtime.LifecycleConfig;
import com.macroblocks.core.runtime.ScriptScheduler;
import com.macroblocks.core.runtime.ThreadSnapshot;
import com.macroblocks.core.runtime.TickMetrics;
import com.macroblocks.core.security.SecurityScanReport;
import com.macroblocks.core.security.SecurityScanner;
import com.macroblocks.core.validation.PreflightReport;
import com.macroblocks.core.validation.PreflightValidator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.nio.file.Path;
import java.util.List;

/**
 * Client-side runtime coordinator connecting Fabric lifecycle events to the core ScriptScheduler.
 */
public final class MacroBlocksRuntime {
    private static final MacroBlocksRuntime INSTANCE = new MacroBlocksRuntime();

    private final FabricMcBridge bridge = new FabricMcBridge();
    private final Path versionedDir = bridge.getVersionedConfigDir();
    private MacroConfig config = new MacroConfig();
    private final TrustedScriptStore trustedStore = new TrustedScriptStore(versionedDir);
    private final ScriptScheduler scheduler = new ScriptScheduler(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults());
    private final ScriptRepository repository = new ScriptRepository(versionedDir);

    private String activeScriptFile;
    private String activeScriptName = "<none>";
    private TickMetrics lastTickMetrics;
    private boolean hudVisible = true;
    private ClientLevel lastLevel;
    private boolean wasDead;
    private long killSwitchBannerUntilMs;

    private MacroBlocksRuntime() {
    }

    public static MacroBlocksRuntime getInstance() {
        return INSTANCE;
    }

    public void initialize() {
        repository.ensureInitialized();
        MacroConfig loaded = MacroConfig.loadOrCreate(versionedDir);
        applyConfigInternal(loaded, false);
        MacroBlocks.LOGGER.info("MacroBlocks runtime initialized (versioned config: {})", versionedDir);
    }

    public void applyConfig(MacroConfig updated) {
        applyConfigInternal(updated, true);
    }

    private void applyConfigInternal(MacroConfig updated, boolean persist) {
        if (updated == null) {
            return;
        }
        this.config = updated;
        this.hudVisible = updated.isHudVisible();
        this.scheduler.setExecutionConfig(updated.toExecutionConfig());
        this.scheduler.setLifecycleConfig(updated.toLifecycleConfig());
        SmoothCameraController.getInstance().setScriptFirstPolicy(
                updated.getInputArbitrationPolicy() == LifecycleConfig.InputArbitrationPolicy.SCRIPT_FIRST);
        if (persist) {
            updated.save(versionedDir);
        }
    }

    public void onJoinWorld() {
        repository.ensureInitialized();
        if (activeScriptFile == null) {
            String defaultScript = repository.findDefaultScriptName();
            if (defaultScript != null) {
                try {
                    requestLoadScript(defaultScript, false);
                } catch (Exception e) {
                    MacroBlocks.LOGGER.error("Failed to auto-load default script {}", defaultScript, e);
                }
            }
        }
    }

    public void onDisconnect() {
        scheduler.onWorldLeaveOrDeath();
        VirtualInputState.getInstance().releaseAll();
        RawInputController.releaseAll();
        SmoothCameraController.getInstance().cancel();
        bridge.stopBreakingBlock();
        bridge.getExternalPathing().cancel();
        ClientMessageTracker.clear();
        lastLevel = null;
        wasDead = false;
    }

    public void onClientTick(Minecraft client) {
        if (client == null || client.level == null || client.player == null) {
            if (lastLevel != null) {
                onDisconnect();
            }
            return;
        }

        if (lastLevel != null && client.level != lastLevel) {
            scheduler.onWorldLeaveOrDeath();
            VirtualInputState.getInstance().releaseAll();
            RawInputController.releaseAll();
            SmoothCameraController.getInstance().cancel();
            bridge.getExternalPathing().cancel();
            wasDead = false;
        }
        lastLevel = client.level;

        boolean dead = client.player.isDeadOrDying();
        if (dead && !wasDead) {
            scheduler.onWorldLeaveOrDeath();
            VirtualInputState.getInstance().releaseAll();
            RawInputController.releaseAll();
            SmoothCameraController.getInstance().cancel();
            bridge.getExternalPathing().cancel();
        }
        wasDead = dead;

        SmoothCameraController.getInstance().onClientTick();
        lastTickMetrics = scheduler.tick();
        SmoothCameraController.getInstance().resetMouseMovedThisTick();
    }

    /**
     * Loads a script with security & cross-version scanning; prompts the user if confirmation is required.
     */
    public boolean requestLoadScript(String rawName, boolean showModalIfBlocked) throws Exception {
        String normalized = ScriptRepository.normalizeFileName(rawName);
        String rawJson = repository.readRawScript(normalized);
        String hash = TrustedScriptStore.sha256Hex(rawJson);
        ScriptIr ir = IrParser.parse(rawJson);
        SecurityScanReport report = scanScript(ir);

        if (report.requiresUserConfirmation()
                && config.isPromptSecurityWarnings()
                && !trustedStore.isTrusted(hash)) {
            if (showModalIfBlocked) {
                Minecraft client = Minecraft.getInstance();
                if (client != null) {
                    client.execute(() -> client.setScreen(new SecurityWarningScreen(
                            client.screen,
                            normalized,
                            ir.getScriptName(),
                            report,
                            () -> {
                                trustedStore.trust(hash);
                                activateParsedScript(normalized, ir);
                            },
                            () -> bridge.showClientLog(
                                    "Blocked untrusted script '" + normalized + "'",
                                    LogLevel.WARN
                            )
                    )));
                    return false;
                }
            }
            bridge.showClientLog(
                    "Script '" + normalized + "' requires security confirmation. Run /macroblocks load " + normalized,
                    LogLevel.WARN
            );
            return false;
        }

        activateParsedScript(normalized, ir);
        return true;
    }

    public void loadScriptByName(String rawName) throws Exception {
        String normalized = ScriptRepository.normalizeFileName(rawName);
        ScriptIr ir = repository.loadScript(normalized);
        activateParsedScript(normalized, ir);
    }

    private void activateParsedScript(String normalizedFile, ScriptIr ir) {
        scheduler.loadScript(ir);
        VirtualInputState.getInstance().releaseAll();
        RawInputController.releaseAll();
        SmoothCameraController.getInstance().cancel();
        bridge.getExternalPathing().cancel();
        this.activeScriptFile = normalizedFile;
        this.activeScriptName = ir.getScriptName();
        bridge.showClientLog("Loaded script '" + ir.getScriptName() + "' (" + normalizedFile + ")", LogLevel.INFO);
    }

    public boolean reloadActiveScript() throws Exception {
        if (activeScriptFile == null) {
            String defaultScript = repository.findDefaultScriptName();
            if (defaultScript == null) {
                return false;
            }
            return requestLoadScript(defaultScript, true);
        }
        return requestLoadScript(activeScriptFile, true);
    }

    public PreflightReport validateScript(ScriptIr script) {
        return PreflightValidator.validate(script, bridge, name -> {
            try {
                return repository.loadCustomBlock(name);
            } catch (Exception e) {
                return null;
            }
        });
    }

    public SecurityScanReport scanScript(ScriptIr script) {
        return SecurityScanner.scan(script, bridge.getMinecraftVersion());
    }

    public void onHotkeyPressed(String keyName) {
        scheduler.onHotkeyPressed(keyName);
    }

    public void onHotkeyPressed(String legacyKeyName, String pressedToken) {
        scheduler.onHotkeyPressed(legacyKeyName, pressedToken);
    }

    public void emergencyStop() {
        scheduler.emergencyStop();
        VirtualInputState.getInstance().releaseAll();
        RawInputController.releaseAll();
        SmoothCameraController.getInstance().cancel();
        bridge.stopBreakingBlock();
        bridge.getExternalPathing().cancel();
        killSwitchBannerUntilMs = System.currentTimeMillis() + 3000L;
    }

    public boolean toggleHud() {
        hudVisible = !hudVisible;
        config.setHudVisible(hudVisible);
        config.save(versionedDir);
        return hudVisible;
    }

    public boolean isHudVisible() {
        return hudVisible;
    }

    public boolean isKillSwitchBannerActive() {
        return System.currentTimeMillis() < killSwitchBannerUntilMs;
    }

    public String getActiveScriptFile() {
        return activeScriptFile;
    }

    public String getActiveScriptName() {
        return activeScriptName;
    }

    public ExecutionConfig getExecutionConfig() {
        return scheduler.getExecutionConfig();
    }

    public MacroConfig getConfig() {
        return config;
    }

    public TrustedScriptStore getTrustedStore() {
        return trustedStore;
    }

    public TickMetrics getLastTickMetrics() {
        return lastTickMetrics;
    }

    public List<ThreadSnapshot> getThreadSnapshots() {
        return scheduler.getThreadSnapshots();
    }

    public ScriptRepository getRepository() {
        return repository;
    }

    public CustomBlockDef loadCustomBlockSafe(String name) {
        try {
            return repository.loadCustomBlock(name);
        } catch (Exception e) {
            return null;
        }
    }
}
