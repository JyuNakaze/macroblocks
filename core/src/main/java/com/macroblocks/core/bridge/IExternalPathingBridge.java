package com.macroblocks.core.bridge;

/**
 * Optional zero-hard-dependency hook for external pathing mods (e.g. Baritone).
 */
public interface IExternalPathingBridge {
    IExternalPathingBridge NOOP = new IExternalPathingBridge() {
        @Override
        public boolean isAvailable() {
            return false;
        }

        @Override
        public boolean isActive() {
            return false;
        }

        @Override
        public boolean executeCommand(String command) {
            return false;
        }

        @Override
        public void cancel() {
        }
    };

    boolean isAvailable();

    boolean isActive();

    boolean executeCommand(String command);

    void cancel();
}
