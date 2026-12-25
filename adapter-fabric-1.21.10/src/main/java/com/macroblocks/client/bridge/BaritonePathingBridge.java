package com.macroblocks.client.bridge;

import com.macroblocks.core.bridge.IExternalPathingBridge;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;

/**
 * Optional zero-hard-dependency reflection hook for Baritone integration.
 */
public final class BaritonePathingBridge implements IExternalPathingBridge {
    private static final BaritonePathingBridge INSTANCE = new BaritonePathingBridge();
    private Boolean cachedAvailable;

    private BaritonePathingBridge() {
    }

    public static BaritonePathingBridge getInstance() {
        return INSTANCE;
    }

    @Override
    public boolean isAvailable() {
        if (cachedAvailable == null) {
            boolean detected = false;
            try {
                FabricLoader loader = FabricLoader.getInstance();
                detected = loader.isModLoaded("baritone")
                        || loader.isModLoaded("baritone-meteor")
                        || loader.isModLoaded("baritone-api");
            } catch (Throwable ignored) {
            }
            if (!detected) {
                try {
                    Class.forName("baritone.api.BaritoneAPI");
                    detected = true;
                } catch (Throwable ignored) {
                    detected = false;
                }
            }
            cachedAvailable = Boolean.valueOf(detected);
        }
        return cachedAvailable.booleanValue();
    }

    @Override
    public boolean isActive() {
        if (!isAvailable()) {
            return false;
        }
        try {
            Object baritone = getPrimaryBaritone();
            if (baritone == null) {
                return false;
            }
            Object proc = baritone.getClass().getMethod("getPathingBehavior").invoke(baritone);
            if (proc == null) {
                return false;
            }
            if (Boolean.TRUE.equals(proc.getClass().getMethod("isPathing").invoke(proc))) {
                return true;
            }
            try {
                if (Boolean.TRUE.equals(proc.getClass().getMethod("hasPath").invoke(proc))) {
                    return true;
                }
            } catch (NoSuchMethodException ignored) {
            }
            try {
                Object goal = proc.getClass().getMethod("getGoal").invoke(proc);
                if (goal != null) {
                    return true;
                }
            } catch (NoSuchMethodException ignored) {
            }
            try {
                Object elytraProc = baritone.getClass().getMethod("getElytraProcess").invoke(baritone);
                if (elytraProc != null && Boolean.TRUE.equals(elytraProc.getClass().getMethod("isActive").invoke(elytraProc))) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public boolean executeCommand(String command) {
        if (!isAvailable() || command == null || command.trim().isEmpty()) {
            return false;
        }
        try {
            Object baritone = getPrimaryBaritone();
            if (baritone == null) {
                return false;
            }
            Object manager = baritone.getClass().getMethod("getCommandManager").invoke(baritone);
            if (manager == null) {
                return false;
            }
            Method exec = manager.getClass().getMethod("execute", String.class);
            Object res = exec.invoke(manager, command.trim());
            return Boolean.TRUE.equals(res);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public void cancel() {
        if (!isAvailable()) {
            return;
        }
        try {
            Object baritone = getPrimaryBaritone();
            if (baritone == null) {
                return;
            }
            Object proc = baritone.getClass().getMethod("getPathingBehavior").invoke(baritone);
            if (proc != null) {
                proc.getClass().getMethod("cancelEverything").invoke(proc);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object getPrimaryBaritone() throws Exception {
        Class<?> apiClass = Class.forName("baritone.api.BaritoneAPI");
        Object provider = apiClass.getMethod("getProvider").invoke(null);
        if (provider == null) {
            return null;
        }
        return provider.getClass().getMethod("getPrimaryBaritone").invoke(provider);
    }
}
