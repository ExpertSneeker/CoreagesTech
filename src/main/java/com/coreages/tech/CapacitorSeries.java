package com.coreages.tech;

import io.github.thebusybiscuit.slimefun4.api.items.*;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.api.researches.Research;
import io.github.thebusybiscuit.slimefun4.core.attributes.EnergyNetComponent;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class CapacitorSeries {
    static final String PREFIX = "COREAGES_";
    static final String[] TIERS = {
        "SMALL_CAPACITOR",
        "MEDIUM_CAPACITOR",
        "BIG_CAPACITOR",
        "LARGE_CAPACITOR",
        "CARBONADO_EDGED_CAPACITOR",
        "ENERGIZED_CAPACITOR"
    };
    static final String[] MODULES = {"COAL_MODULE", "AIR_MODULE", "WATER_MODULE"};

    enum Model {
        BOX_1,
        BOX_2,
        BOX_3,
        AGGREGATE,
        FUSION,
        FOCUS
    }

    private final CoreagesTech plugin;
    private final TechItemGroups groups;
    private final YamlConfiguration labels;
    private final Map<String, SlimefunItem> items = new LinkedHashMap<>();

    private CapacitorSeries(CoreagesTech plugin, TechItemGroups groups) {
        this.plugin = plugin;
        this.groups = groups;
        labels =
                YamlConfiguration.loadConfiguration(
                        new InputStreamReader(
                                Objects.requireNonNull(plugin.getResource("capacitors.yml")),
                                StandardCharsets.UTF_8));
    }

    static void register(CoreagesTech plugin, TechItemGroups groups) {
        new CapacitorSeries(plugin, groups).register();
        plugin.getServer().getPluginManager().registerEvents(new NuclearSlotGuard(), plugin);
    }

    static ItemStack item(String id) {
        if (id.startsWith("@")) return new ItemStack(Material.valueOf(id.substring(1)));
        return Objects.requireNonNull(SlimefunItem.getById(id), id).getItem().clone();
    }

    static long rating(int tier) {
        var cap = SlimefunItem.getById(TIERS[tier]);
        return cap instanceof EnergyNetComponent component && !cap.isDisabled()
                ? component.getCapacityLong()
                : 0;
    }

    private SlimefunItemStack stack(String key, Material material) {
        var lore = labels.getStringList(key + ".lore");
        if (key.startsWith("PACK_")) {
            var capacity =
                    String.format(
                            Locale.US, "%,d", 16 * rating(Integer.parseInt(key.substring(5))));
            lore.replaceAll(line -> line.replace("{capacity}", capacity));
        }
        return new SlimefunItemStack(
                PREFIX + key,
                material,
                "&6" + labels.getString(key + ".name"),
                lore.stream().map(s -> s.isEmpty() ? "" : "&7" + s).toArray(String[]::new));
    }

    private ItemStack[] recipe(String spec) {
        return Arrays.stream(spec.split(" "))
                .map(id -> items.containsKey(id) ? items.get(id).getItem().clone() : item(id))
                .toArray(ItemStack[]::new);
    }

    private void add(String key, Material icon, String spec, boolean component) {
        var value =
                new SlimefunItem(
                        component ? groups.energy : groups.materials,
                        stack(key, icon),
                        RecipeType.ENHANCED_CRAFTING_TABLE,
                        recipe(spec));
        register(key, value);
    }

    private void register(String key, SlimefunItem value) {
        value.register(plugin);
        items.put(key, value);
    }

    private void machine(Model model, Material icon, String spec) {
        var stack = stack(model.name(), icon);
        var recipe = recipe(spec);
        SeriesMachine machine =
                model == Model.FOCUS
                        ? new FocusMachine(groups.energy, stack, recipe)
                        : new BankMachine(groups.energy, stack, recipe, model);
        machine.install();
        register(model.name(), machine);
    }

    private void study(Model model, int levels, String... extras) {
        var key = model.name();
        var research =
                new Research(
                        new NamespacedKey(plugin, key.toLowerCase(Locale.ROOT)),
                        26033010 + model.ordinal(),
                        labels.getString(key + ".name"),
                        levels);
        research.addItems(items.get(key));
        for (String extra : extras) research.addItems(items.get(extra));
        research.register();
    }

    private void register() {
        add(
                "CRYO_UNIT",
                Material.PRISMARINE_CRYSTALS,
                "WITHER_PROOF_OBSIDIAN NETHER_ICE_COOLANT_CELL WITHER_PROOF_OBSIDIAN"
                    + " NETHER_ICE_COOLANT_CELL COOLING_UNIT NETHER_ICE_COOLANT_CELL"
                    + " WITHER_PROOF_OBSIDIAN NETHER_ICE_COOLANT_CELL WITHER_PROOF_OBSIDIAN",
                false);
        add(
                "EXPANSION",
                Material.NETHERITE_SCRAP,
                "REINFORCED_PLATE ENERGY_CONNECTOR REINFORCED_PLATE ADVANCED_CIRCUIT_BOARD"
                    + " LARGE_CAPACITOR ADVANCED_CIRCUIT_BOARD REDSTONE_ALLOY ENERGY_CONNECTOR"
                    + " REDSTONE_ALLOY",
                false);
        add(
                "COAL_MODULE",
                Material.FIRE_CHARGE,
                "HEATING_COIL COAL_GENERATOR_2 HEATING_COIL REINFORCED_PLATE"
                    + " CARBONADO_EDGED_FURNACE REINFORCED_PLATE COPPER_WIRE COAL_GENERATOR_2"
                    + " COPPER_WIRE",
                true);
        add(
                "AIR_MODULE",
                Material.BREEZE_ROD,
                "HEATING_COIL SOLAR_GENERATOR_4 HEATING_COIL REINFORCED_PLATE ENERGY_REGULATOR"
                    + " REINFORCED_PLATE HEATING_COIL GOLD_24K_BLOCK HEATING_COIL",
                true);
        add(
                "WATER_MODULE",
                Material.HEART_OF_THE_SEA,
                "HARDENED_GLASS ELECTRO_MAGNET HARDENED_GLASS REINFORCED_PLATE HEATING_COIL"
                    + " REINFORCED_PLATE HARDENED_GLASS FLUID_PUMP HARDENED_GLASS",
                true);
        machine(
                Model.BOX_1,
                Material.PURPUR_PILLAR,
                "STEEL_PLATE ENERGY_CONNECTOR STEEL_PLATE BIG_CAPACITOR ENERGY_REGULATOR"
                    + " BIG_CAPACITOR REDSTONE_ALLOY ENERGY_CONNECTOR REDSTONE_ALLOY");
        machine(
                Model.BOX_2,
                Material.PURPUR_PILLAR,
                "REINFORCED_PLATE COOLING_UNIT REINFORCED_PLATE LARGE_CAPACITOR BOX_1"
                    + " LARGE_CAPACITOR REDSTONE_ALLOY ADVANCED_CIRCUIT_BOARD REDSTONE_ALLOY");
        machine(
                Model.BOX_3,
                Material.PURPUR_BLOCK,
                "POWER_CRYSTAL HEATING_COIL POWER_CRYSTAL ADVANCED_CIRCUIT_BOARD BOX_2"
                    + " ADVANCED_CIRCUIT_BOARD POWER_CRYSTAL HEATING_COIL POWER_CRYSTAL");
        machine(
                Model.AGGREGATE,
                Material.PURPLE_GLAZED_TERRACOTTA,
                "CARBONADO STEEL_PLATE CARBONADO BLISTERING_INGOT_3 BOX_2 BLISTERING_INGOT_3"
                    + " CARBONADO STEEL_PLATE CARBONADO");
        machine(
                Model.FUSION,
                Material.RED_GLAZED_TERRACOTTA,
                "CRYO_UNIT NETHERSTAR_REACTOR CRYO_UNIT BLISTERING_INGOT_3 BOX_2 BLISTERING_INGOT_3"
                    + " REINFORCED_PLATE NUCLEAR_REACTOR REINFORCED_PLATE");
        machine(
                Model.FOCUS,
                Material.YELLOW_GLAZED_TERRACOTTA,
                "@TOTEM_OF_UNDYING MAGIC_EYE_OF_ENDER @TOTEM_OF_UNDYING ENDER_MAGICIAN_TALISMAN"
                    + " POWER_CRYSTAL ENDER_WIZARD_TALISMAN @TOTEM_OF_UNDYING"
                    + " ADVANCED_CIRCUIT_BOARD @TOTEM_OF_UNDYING");
        var sealing =
                new RecipeType(new NamespacedKey(plugin, "seal"), items.get("AGGREGATE").getItem());
        for (int i = 0; i < TIERS.length; i++) {
            var input = new ItemStack[9];
            input[3] = item(TIERS[i]);
            input[3].setAmount(16);
            input[5] = item("STEEL_PLATE");
            String key = "PACK_" + i;
            register(
                    key,
                    new SlimefunItem(
                            groups.materials, stack(key, Material.ECHO_SHARD), sealing, input));
        }
        study(Model.BOX_1, 12);
        study(Model.BOX_2, 20);
        study(Model.BOX_3, 30, MODULES);
        study(
                Model.AGGREGATE,
                30,
                "EXPANSION",
                "PACK_0",
                "PACK_1",
                "PACK_2",
                "PACK_3",
                "PACK_4",
                "PACK_5");
        study(Model.FUSION, 30, "CRYO_UNIT");
        study(Model.FOCUS, 30);
        plugin.getLogger().info("电容箱系列已注册 " + items.size() + " 件");
    }
}
