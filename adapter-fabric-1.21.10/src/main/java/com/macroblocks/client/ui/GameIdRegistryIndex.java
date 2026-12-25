package com.macroblocks.client.ui;

import com.macroblocks.uicore.editor.GameIdCategory;
import com.macroblocks.uicore.editor.GameIdSuggestion;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cached client-side registry index mapping Minecraft items, blocks, effects, and entities
 * to their current localized display names for Chinese/English autocomplete.
 */
public final class GameIdRegistryIndex {
    private static final class Entry {
        final String id;
        final String idLower;
        final String pathLower;
        final String displayName;
        final String displayNameLower;
        final String categoryTag;
        final GameIdSuggestion suggestion;

        Entry(String id, String displayName, String categoryTag) {
            this.id = id;
            this.idLower = id.toLowerCase(Locale.ROOT);
            int colon = this.idLower.indexOf(':');
            this.pathLower = colon >= 0 ? this.idLower.substring(colon + 1) : this.idLower;
            this.displayName = displayName == null || displayName.isEmpty() ? id : displayName;
            this.displayNameLower = this.displayName.toLowerCase(Locale.ROOT);
            this.categoryTag = categoryTag == null ? "" : categoryTag;
            this.suggestion = new GameIdSuggestion(this.id, this.displayName, this.categoryTag);
        }
    }

    private static final class RankedEntry {
        final Entry entry;
        final int tier;

        RankedEntry(Entry entry, int tier) {
            this.entry = entry;
            this.tier = tier;
        }
    }

    private static String cachedLanguage = null;
    private static List<Entry> items = Collections.emptyList();
    private static List<Entry> blocks = Collections.emptyList();
    private static List<Entry> effects = Collections.emptyList();
    private static List<Entry> entities = Collections.emptyList();
    private static List<Entry> all = Collections.emptyList();

    private GameIdRegistryIndex() {
    }

    public static synchronized List<GameIdSuggestion> suggest(GameIdCategory category, String rawQuery, int limit) {
        if (category == null || category == GameIdCategory.NONE || limit <= 0) {
            return Collections.emptyList();
        }
        ensureIndexUpToDate();
        List<Entry> source = switch (category) {
            case ITEM -> items;
            case BLOCK -> blocks;
            case EFFECT -> effects;
            case ENTITY -> entities;
            case ALL -> all;
            default -> Collections.emptyList();
        };
        if (source.isEmpty()) {
            return Collections.emptyList();
        }

        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            int n = Math.min(limit, source.size());
            List<GameIdSuggestion> out = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                out.add(source.get(i).suggestion);
            }
            return out;
        }

        String[] tokens = query.split("\\s+");
        List<RankedEntry> matches = new ArrayList<>();
        for (Entry e : source) {
            int tier = scoreMatch(e, query, tokens);
            if (tier >= 0) {
                matches.add(new RankedEntry(e, tier));
            }
        }
        if (matches.isEmpty()) {
            return Collections.emptyList();
        }
        matches.sort(Comparator
                .comparingInt((RankedEntry r) -> r.tier)
                .thenComparingInt(r -> r.entry.displayName.length())
                .thenComparing(r -> r.entry.id));

        int n = Math.min(limit, matches.size());
        List<GameIdSuggestion> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(matches.get(i).entry.suggestion);
        }
        return out;
    }

    private static int scoreMatch(Entry e, String query, String[] tokens) {
        if (e.displayNameLower.equals(query) || e.idLower.equals(query) || e.pathLower.equals(query)) {
            return 0;
        }
        if (e.displayNameLower.startsWith(query) || e.pathLower.startsWith(query)) {
            return 1;
        }
        if (e.displayNameLower.contains(query)) {
            return 2;
        }
        if (e.pathLower.contains(query) || e.idLower.contains(query)) {
            return 3;
        }
        if (tokens.length > 1) {
            for (String tok : tokens) {
                if (tok.isEmpty()) {
                    continue;
                }
                if (!e.displayNameLower.contains(tok) && !e.pathLower.contains(tok)) {
                    return -1;
                }
            }
            return 4;
        }
        return -1;
    }

    private static void ensureIndexUpToDate() {
        String lang = "";
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.getLanguageManager() != null) {
            String selected = client.getLanguageManager().getSelected();
            if (selected != null) {
                lang = selected;
            }
        }
        if (lang.equals(cachedLanguage)) {
            return;
        }
        cachedLanguage = lang;

        List<Entry> itemList = new ArrayList<>();
        for (Map.Entry<ResourceKey<Item>, Item> e : BuiltInRegistries.ITEM.entrySet()) {
            itemList.add(new Entry(e.getKey().location().toString(), e.getValue().getName().getString(), "物品"));
        }
        List<Entry> blockList = new ArrayList<>();
        for (Map.Entry<ResourceKey<Block>, Block> e : BuiltInRegistries.BLOCK.entrySet()) {
            blockList.add(new Entry(e.getKey().location().toString(), e.getValue().getName().getString(), "方块"));
        }
        List<Entry> effectList = new ArrayList<>();
        for (Map.Entry<ResourceKey<MobEffect>, MobEffect> e : BuiltInRegistries.MOB_EFFECT.entrySet()) {
            effectList.add(new Entry(e.getKey().location().toString(), e.getValue().getDisplayName().getString(), "效果"));
        }
        List<Entry> entityList = new ArrayList<>();
        for (Map.Entry<ResourceKey<EntityType<?>>, EntityType<?>> e : BuiltInRegistries.ENTITY_TYPE.entrySet()) {
            entityList.add(new Entry(e.getKey().location().toString(), e.getValue().getDescription().getString(), "实体"));
        }

        Comparator<Entry> baseOrder = Comparator
                .comparing((Entry e) -> e.displayName)
                .thenComparing(e -> e.id);
        itemList.sort(baseOrder);
        blockList.sort(baseOrder);
        effectList.sort(baseOrder);
        entityList.sort(baseOrder);

        List<Entry> combined = new ArrayList<>(itemList.size() + blockList.size() + effectList.size() + entityList.size());
        combined.addAll(itemList);
        combined.addAll(blockList);
        combined.addAll(effectList);
        combined.addAll(entityList);

        items = itemList;
        blocks = blockList;
        effects = effectList;
        entities = entityList;
        all = combined;
    }
}
