package com.macroblocks.client.storage;

import com.macroblocks.MacroBlocks;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tracks SHA-256 hashes of external/sensitive scripts explicitly trusted by the user.
 */
public final class TrustedScriptStore {
    private static final String FILE_NAME = "trusted_hashes.txt";

    private final Path storeFile;
    private final Set<String> trustedHashes = new HashSet<>();

    public TrustedScriptStore(Path versionedConfigDir) {
        this.storeFile = versionedConfigDir.resolve(FILE_NAME);
        load();
    }

    public static String sha256Hex(String content) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >>> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public boolean isTrusted(String sha256) {
        return sha256 != null && trustedHashes.contains(sha256);
    }

    public void trust(String sha256) {
        if (sha256 == null || sha256.isEmpty()) {
            return;
        }
        if (trustedHashes.add(sha256)) {
            save();
        }
    }

    public void clearAll() {
        trustedHashes.clear();
        save();
    }

    public int size() {
        return trustedHashes.size();
    }

    private void load() {
        trustedHashes.clear();
        if (!Files.isRegularFile(storeFile)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(storeFile, StandardCharsets.UTF_8);
            for (String line : lines) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                    trustedHashes.add(trimmed);
                }
            }
        } catch (IOException e) {
            MacroBlocks.LOGGER.warn("Failed to read trusted script hashes", e);
        }
    }

    private void save() {
        try {
            Files.createDirectories(storeFile.getParent());
            Files.write(storeFile, trustedHashes, StandardCharsets.UTF_8);
        } catch (IOException e) {
            MacroBlocks.LOGGER.error("Failed to save trusted script hashes", e);
        }
    }
}
