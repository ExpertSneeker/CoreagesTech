package com.coreages.tech;

import io.github.addoncommunity.galactifun.api.items.spacesuit.*;
import io.github.thebusybiscuit.slimefun4.api.items.*;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/** Ingredients can span stacks, including the four stacks of stardust. */
enum FieldRecipes {
    STELLAR(
            "COREAGES_STELLAR_RESONANCE_CORE",
            "星域谐振核心",
            Material.NETHER_STAR,
            "MOON_ROCK:64 MARS_ROCK:64 DRY_ICE:64 METHANE_ICE:64 VENTSTONE:64 SULFUR_BLOCK:64"
                + " LASERITE:32 FALLEN_SATELLITE_RELIC:4 BROKEN_SOLAR_PANEL_RELIC:4 STARGATE_RING:4"
                + " ION_ENGINE:1 FUSION_PELLET:64"),
    PHASE(
            "COREAGES_DIMENSIONAL_PHASE_MATRIX",
            "维度相位矩阵",
            Material.END_CRYSTAL,
            "NTW_INTERDIMENSIONAL_PRESENCE:4 NTW_PRISTINE_AI_CORE:8 NTW_RADIOACTIVE_OPTIC_STAR:16"
                + " DYNATECH_TESSERACT:4 DYNATECH_VEX_GEM:32 DYNATECH_GHOSTLY_ESSENCE:64"
                + " DYNATECH_STAR_DUST:256"),
    CELL(
            "COREAGES_PERPETUAL_FUSION_CELL",
            "永续聚变电池",
            Material.LIGHTNING_ROD,
            "ENERGIZED_CAPACITOR:8 DYNATECH_WIRELESS_ENERGY_BANK:4 BOOSTED_URANIUM:64 NEPTUNIUM:64"
                + " PLUTONIUM:64 ENRICHED_NETHER_ICE:64 CARBONADO_PORTABLE_CHARGER:1"),
    LIFE(
            "COREAGES_LIFE_SUPPORT_ARRAY",
            "生命维持阵列",
            Material.CONDUIT,
            "LIFE_SUPPORT_MODULE:8 DIAMOND_ANVIL_CELL:4 SPACE_GRADE_PLATE:64 ULTRA_DUTY_SHEET:64"
                + " ATMOSPHERIC_GAS_HELIUM:64 ATMOSPHERIC_GAS_ARGON:64"),
    HEART(
            "COREAGES_ANCIENT_HEART_CRYSTAL",
            "远古之心结晶",
            Material.AMETHYST_SHARD,
            "@NETHER_STAR:16 @HEAVY_CORE:4 @ECHO_SHARD:64 @NETHERITE_BLOCK:16 @DRAGON_BREATH:64"
                + " ESSENCE_OF_AFTERLIFE:16 CARBONADO:64 REINFORCED_PLATE:64"),
    FIELD(
            GalaxyField.ID,
            "银河防护力场",
            Material.HEART_OF_THE_SEA,
            "SPACE_SUIT_HELMET:1 SPACE_SUIT_CHEST:1 SPACE_SUIT_PANTS:1 SPACE_SUIT_BOOTS:1"
                + " COREAGES_STELLAR_RESONANCE_CORE:1 COREAGES_DIMENSIONAL_PHASE_MATRIX:1"
                + " COREAGES_PERPETUAL_FUSION_CELL:1 COREAGES_LIFE_SUPPORT_ARRAY:1"
                + " COREAGES_ANCIENT_HEART_CRYSTAL:1");
    final String id, name;
    final Material icon;
    final Map<String, Integer> needs = new LinkedHashMap<>();

    FieldRecipes(String id, String name, Material icon, String ingredients) {
        this.id = id;
        this.name = name;
        this.icon = icon;
        for (String ingredient : ingredients.split(" ")) {
            var parts = ingredient.split(":");
            needs.put(parts[0], Integer.parseInt(parts[1]));
        }
    }

    int totalTicks() {
        return this == FIELD ? 864000 : 216000;
    }

    long joules() {
        return this == FIELD ? 50_000_000L : 5_000_000L;
    }

    long energyAt(int elapsed) {
        return joules() * elapsed / totalTicks();
    }

    private boolean qualifies(ItemStack stack, String key) {
        if (!key.startsWith("SPACE_SUIT_")) return true;
        if (!(SlimefunItem.getById(key) instanceof SpaceSuit suit)) return false;
        Map<SpaceSuitStat, Integer> tally = new HashMap<>();
        SpaceSuitUpgrade.getUpgrades(stack.getItemMeta(), tally);
        return tally.values().stream().mapToInt(Integer::intValue).sum() == suit.maxUpgrades();
    }

    int[] take(ItemStack[] items) {
        Map<String, Integer> remaining = new HashMap<>(needs);
        int[] take = new int[items.length];
        for (int i = 0; i < items.length; i++) {
            ItemStack stack = items[i];
            if (stack == null || stack.isEmpty()) continue;
            SlimefunItem sf = SlimefunItem.getByItem(stack);
            String key = sf == null ? "@" + stack.getType().name() : sf.getId();
            int left = remaining.getOrDefault(key, 0);
            if (left <= 0 || !qualifies(stack, key)) continue;
            take[i] = Math.min(left, stack.getAmount());
            remaining.put(key, left - take[i]);
        }
        return remaining.values().stream().anyMatch(n -> n > 0) ? null : take;
    }

    ItemStack[] guide() {
        return Arrays.copyOf(
                needs.entrySet().stream()
                        .limit(9)
                        .map(
                                e ->
                                        CapacitorSeries.item(e.getKey())
                                                .asQuantity(Math.min(e.getValue(), 64)))
                        .toArray(ItemStack[]::new),
                9);
    }
}
