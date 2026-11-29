package com.coreages.tech;

import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.implementation.SlimefunItems;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** The three manufactured components share the wrench's existing research. */
record WrenchParts(SlimefunItem jaws, SlimefunItem drive, SlimefunItem focus) {
    static WrenchParts register(CoreagesTech plugin, ItemGroup group) {
        var jaws = new SlimefunItem(group, new SlimefunItemStack("COREAGES_WRENCH_JAWS", Material.FLINT,
                "&6耐磨钳头", "&7黑金刚石作为咬合面，钢筋板承受夹持力。"), RecipeType.ARMOR_FORGE,
                new ItemStack[] {
                    SlimefunItems.CARBONADO, null, SlimefunItems.CARBONADO,
                    SlimefunItems.REINFORCED_PLATE, SlimefunItems.HARDENED_METAL_INGOT, SlimefunItems.REINFORCED_PLATE,
                    null, SlimefunItems.REINFORCED_ALLOY_INGOT, null
                });
        var drive = new SlimefunItem(group, new SlimefunItemStack("COREAGES_WRENCH_DRIVE", Material.IRON_NUGGET,
                "&6微调传动组件", "&7马达调节钳口，电磁铁锁住夹持位置。"), RecipeType.ENHANCED_CRAFTING_TABLE,
                new ItemStack[] {
                    SlimefunItems.STEEL_PLATE, SlimefunItems.ELECTRO_MAGNET, SlimefunItems.STEEL_PLATE,
                    SlimefunItems.DURALUMIN_INGOT, SlimefunItems.ELECTRIC_MOTOR, SlimefunItems.DURALUMIN_INGOT,
                    null, SlimefunItems.ADVANCED_CIRCUIT_BOARD, null
                });
        var focus = new SlimefunItem(group, new SlimefunItemStack("COREAGES_WRENCH_FOCUS", Material.AMETHYST_SHARD,
                "&6精准校准芯", "&7由晶体和附魔符文制成，用于完整取下易碎方块。"), RecipeType.MAGIC_WORKBENCH,
                new ItemStack[] {
                    new ItemStack(Material.GLASS), SlimefunItems.SYNTHETIC_SAPPHIRE, new ItemStack(Material.GLASS),
                    new ItemStack(Material.AMETHYST_SHARD), SlimefunItems.ENCHANTMENT_RUNE, new ItemStack(Material.AMETHYST_SHARD),
                    null, SlimefunItems.POWER_CRYSTAL, null
                });
        jaws.register(plugin);
        drive.register(plugin);
        focus.register(plugin);
        return new WrenchParts(jaws, drive, focus);
    }

    ItemStack[] assembly() {
        return new ItemStack[] {
            null, jaws.getItem(), null,
            focus.getItem(), drive.getItem(), null,
            new ItemStack(Material.LEATHER), SlimefunItems.REINFORCED_ALLOY_INGOT, new ItemStack(Material.LEATHER)
        };
    }
}
