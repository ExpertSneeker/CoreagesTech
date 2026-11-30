package com.coreages.tech;

import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.items.groups.NestedItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.groups.SubItemGroup;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

final class TechItemGroups {
    private static final String EXPERT_SNEEKER_SKIN =
            "827c58ef9f9ce46745c55cdd6cfc3134107075bfc9fab3b1188a1c5711273f8";

    final SubItemGroup tools;
    final SubItemGroup materials;
    final SubItemGroup weapons;
    final SubItemGroup equipment;
    final SubItemGroup machines;
    final SubItemGroup energy;
    final SubItemGroup containers;
    final SubItemGroup logistics;

    TechItemGroups(CoreagesTech plugin) {
        var root = new NestedItemGroup(new NamespacedKey(plugin, "tech"),
                new SlimefunItemStack("COREAGES_TECH_ICON", EXPERT_SNEEKER_SKIN, "&6远古科技"));
        tools = category(plugin, root, "tools", "工具", Material.IRON_PICKAXE);
        materials = category(plugin, root, "materials", "材料", Material.COPPER_INGOT);
        weapons = category(plugin, root, "weapons", "武器", Material.IRON_SWORD);
        equipment = category(plugin, root, "equipment", "装备", Material.IRON_CHESTPLATE);
        machines = category(plugin, root, "machines", "机器", Material.BLAST_FURNACE);
        energy = category(plugin, root, "energy", "能源", Material.LIGHTNING_ROD);
        containers = category(plugin, root, "containers", "容器", Material.CHEST);
        logistics = category(plugin, root, "logistics", "物流", Material.HOPPER);
    }

    private static SubItemGroup category(CoreagesTech plugin, NestedItemGroup root, String key,
                                         String name, Material icon) {
        var stack = new ItemStack(icon);
        stack.editMeta(meta -> meta.displayName(Component.text(name, NamedTextColor.GOLD)));
        return new SubItemGroup(new NamespacedKey(plugin, key), root, stack);
    }
}
