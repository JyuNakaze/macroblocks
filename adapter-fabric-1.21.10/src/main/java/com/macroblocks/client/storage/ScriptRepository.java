package com.macroblocks.client.storage;

import com.macroblocks.MacroBlocks;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.CustomBlockPackager;
import com.macroblocks.core.ir.IrParser;
import com.macroblocks.core.ir.IrSerializer;
import com.macroblocks.core.ir.ScriptIr;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

/**
 * Loads and manages version-isolated JSON scripts under config/macroblocks/<mc_version>/scripts/.
 */
public final class ScriptRepository {
    public static final String DEFAULT_SCRIPT_FILE = "auto_walk_and_eat.json";

    private static final String DEFAULT_EXAMPLE_SCRIPT = """
            {
              "schemaVersion": 1,
              "mcVersion": "1.21.10",
              "scriptName": "auto_walk_and_eat",
              "variables": [
                { "name": "hunger_threshold", "type": "NUMBER", "initialValue": 14.0 }
              ],
              "customBlocks": [],
              "threads": [
                {
                  "id": "thread_walk",
                  "name": "Toggle Walk",
                  "onStart": {
                    "triggerType": "HOTKEY",
                    "hotkey": "key.keyboard.g",
                    "reentryPolicy": "TOGGLE",
                    "priority": 5
                  },
                  "body": [
                    {
                      "id": "blk_1",
                      "op": "WHILE",
                      "autoYield": true,
                      "condition": { "op": "CONST_BOOL", "value": true },
                      "do": [
                        { "id": "blk_2", "op": "KEY_HOLD", "key": "FORWARD", "ticks": 1 }
                      ]
                    }
                  ]
                },
                {
                  "id": "thread_eat",
                  "name": "Auto Eat Guard",
                  "onStart": {
                    "triggerType": "ON_SCRIPT_LOAD",
                    "reentryPolicy": "IGNORE",
                    "priority": 10
                  },
                  "body": [
                    {
                      "id": "blk_10",
                      "op": "WHILE",
                      "autoYield": true,
                      "condition": { "op": "CONST_BOOL", "value": true },
                      "do": [
                        {
                          "id": "blk_11",
                          "op": "WAIT_UNTIL",
                          "condition": {
                            "op": "LT",
                            "left": { "op": "GET_PLAYER_HUNGER" },
                            "right": { "op": "GET_VAR", "name": "hunger_threshold" }
                          }
                        },
                        {
                          "id": "blk_12",
                          "op": "SELECT_ITEM",
                          "itemId": "minecraft:cooked_beef"
                        },
                        { "id": "blk_13", "op": "KEY_HOLD", "key": "USE", "ticks": 36 }
                      ]
                    }
                  ]
                }
              ]
            }
            """;

    private final Path scriptsDir;
    private final Path customBlocksDir;

    public ScriptRepository(Path versionedConfigDir) {
        this.scriptsDir = versionedConfigDir.resolve("scripts");
        this.customBlocksDir = versionedConfigDir.resolve("custom_blocks");
    }

    public void ensureInitialized() {
        try {
            Files.createDirectories(scriptsDir);
            Files.createDirectories(customBlocksDir);
            if (listScriptNames().isEmpty()) {
                Path sample = scriptsDir.resolve(DEFAULT_SCRIPT_FILE);
                if (!Files.exists(sample)) {
                    Files.writeString(sample, DEFAULT_EXAMPLE_SCRIPT, StandardCharsets.UTF_8);
                    MacroBlocks.LOGGER.info("Seeded default M1 script at {}", sample);
                }
            }
        } catch (IOException e) {
            MacroBlocks.LOGGER.error("Failed to initialize MacroBlocks script directories", e);
        }
    }

    public Path getScriptsDir() {
        return scriptsDir;
    }

    public Path getCustomBlocksDir() {
        return customBlocksDir;
    }

    public List<String> listScriptNames() {
        if (!Files.isDirectory(scriptsDir)) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<>();
        try (Stream<Path> stream = Files.list(scriptsDir)) {
            stream.filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".json"))
                    .sorted()
                    .forEach(names::add);
        } catch (IOException e) {
            MacroBlocks.LOGGER.error("Failed to list scripts in {}", scriptsDir, e);
        }
        return Collections.unmodifiableList(names);
    }

    public String findDefaultScriptName() {
        List<String> names = listScriptNames();
        if (names.contains(DEFAULT_SCRIPT_FILE)) {
            return DEFAULT_SCRIPT_FILE;
        }
        return names.isEmpty() ? null : names.get(0);
    }

    public ScriptIr loadScript(String rawName) throws IOException {
        return IrParser.parse(readRawScript(rawName));
    }

    public String readRawScript(String rawName) throws IOException {
        String fileName = normalizeFileName(rawName);
        Path target = scriptsDir.resolve(fileName).normalize();
        if (!target.startsWith(scriptsDir.normalize())) {
            throw new IOException("Invalid script path: " + rawName);
        }
        if (!Files.isRegularFile(target)) {
            throw new IOException("Script file not found: " + target);
        }
        return Files.readString(target, StandardCharsets.UTF_8);
    }

    public void saveScript(String rawName, ScriptIr script) throws IOException {
        Files.createDirectories(scriptsDir);
        String fileName = normalizeFileName(rawName);
        Path target = scriptsDir.resolve(fileName).normalize();
        if (!target.startsWith(scriptsDir.normalize())) {
            throw new IOException("Invalid script path: " + rawName);
        }
        String json = IrSerializer.serialize(script);
        Files.writeString(target, json, StandardCharsets.UTF_8);
        MacroBlocks.LOGGER.info("Saved script {} to {}", script.getScriptName(), target);
    }

    public void exportScript(String rawName, ScriptIr inlinedScript) throws IOException {
        saveScript(rawName, inlinedScript);
    }

    public String importExternalScript(Path externalFile) throws IOException {
        if (externalFile == null || !Files.isRegularFile(externalFile)) {
            throw new IOException("External script file does not exist: " + externalFile);
        }
        String raw = Files.readString(externalFile, StandardCharsets.UTF_8);
        ScriptIr parsed = IrParser.parse(raw);
        String targetName = normalizeFileName(externalFile.getFileName().toString());
        Files.createDirectories(scriptsDir);
        Path dest = scriptsDir.resolve(targetName).normalize();
        if (!dest.startsWith(scriptsDir.normalize())) {
            throw new IOException("Invalid imported filename: " + targetName);
        }
        Files.writeString(dest, raw, StandardCharsets.UTF_8);
        MacroBlocks.LOGGER.info("Imported external script {} ({}) to {}", parsed.getScriptName(), externalFile, dest);
        return targetName;
    }

    public List<String> listCustomBlockNames() {
        if (!Files.isDirectory(customBlocksDir)) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<>();
        try (Stream<Path> stream = Files.list(customBlocksDir)) {
            stream.filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".json"))
                    .map(name -> name.substring(0, name.length() - 5))
                    .sorted()
                    .forEach(names::add);
        } catch (IOException e) {
            MacroBlocks.LOGGER.error("Failed to list custom blocks in {}", customBlocksDir, e);
        }
        return Collections.unmodifiableList(names);
    }

    public CustomBlockDef loadCustomBlock(String name) throws IOException {
        String fileName = normalizeFileName(name);
        Path target = customBlocksDir.resolve(fileName).normalize();
        if (!target.startsWith(customBlocksDir.normalize()) || !Files.isRegularFile(target)) {
            return null;
        }
        String raw = Files.readString(target, StandardCharsets.UTF_8);
        return CustomBlockPackager.parseCustomBlock(raw);
    }

    public void saveCustomBlock(CustomBlockDef def) throws IOException {
        Files.createDirectories(customBlocksDir);
        String fileName = normalizeFileName(def.getName());
        Path target = customBlocksDir.resolve(fileName).normalize();
        if (!target.startsWith(customBlocksDir.normalize())) {
            throw new IOException("Invalid custom block name: " + def.getName());
        }
        String json = CustomBlockPackager.serializeCustomBlock(def);
        Files.writeString(target, json, StandardCharsets.UTF_8);
    }

    public static String normalizeFileName(String rawName) {
        if (rawName == null) {
            throw new IllegalArgumentException("Script name cannot be null");
        }
        String trimmed = rawName.trim();
        if (trimmed.isEmpty() || trimmed.contains("/") || trimmed.contains("\\") || trimmed.contains("..")) {
            throw new IllegalArgumentException("Invalid script filename: " + rawName);
        }
        return trimmed.endsWith(".json") ? trimmed : trimmed + ".json";
    }
}
