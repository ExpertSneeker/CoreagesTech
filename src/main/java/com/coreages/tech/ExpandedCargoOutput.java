package com.coreages.tech;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import io.github.thebusybiscuit.slimefun4.libraries.dough.items.CustomItemStack;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.implementation.items.cargo.AdvancedCargoOutputNode;
import io.github.thebusybiscuit.slimefun4.utils.ChestMenuUtils;
import io.github.thebusybiscuit.slimefun4.utils.HeadTexture;
import java.util.Base64;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.IntStream;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenuPreset;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import static io.github.thebusybiscuit.slimefun4.implementation.SlimefunItems.*;

final class ExpandedCargoOutput extends AdvancedCargoOutputNode implements Listener {
    static final String ID = "COREAGES_CARGO_OUTPUT_45";
    private static final int SAMPLE_COUNT = 45;
    private static final int[] FILTER = IntStream.range(0, SAMPLE_COUNT).toArray();
    private final Set<Inventory> openMenus = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private ExpandedCargoOutput(ItemGroup group) {
        super(group, new SlimefunItemStack(ID, HeadTexture.CARGO_OUTPUT_NODE, "&6超级高级货运节点输出",
                "&7远古科技 · 物流", "",
                "&f贴在目标容器侧面，与输入节点选同一信道。",
                "&7前五排可记录 45 种样品，单个出口沿用原货运速率。",
                "&7拿起物品后左击样品位录入，空手左击清除。",
                "&7录入保留原件，样品只用于比较，拆除时清空。",
                "&7白名单放行匹配项，黑名单拦截匹配项。",
                "&7可切换物品说明匹配及信道 1–16。",
                "&7目标容器无空位时等待下次运输。"),
            RecipeType.ENHANCED_CRAFTING_TABLE, new ItemStack[] {
                REDSTONE_ALLOY, CARGO_OUTPUT_NODE_2, REDSTONE_ALLOY,
                CARGO_MOTOR, ADVANCED_CIRCUIT_BOARD, CARGO_MOTOR,
                CARGO_OUTPUT_NODE_2, REINFORCED_PLATE, CARGO_OUTPUT_NODE_2
            });
    }

    static void register(CoreagesTech plugin, TechItemGroups groups) {
        var node = new ExpandedCargoOutput(groups.logistics);
        node.register(plugin);
        var advanced = CARGO_OUTPUT_NODE_2.getItem();
        if (advanced != null && advanced.getResearch() != null) advanced.getResearch().addItems(node);
        plugin.getServer().getPluginManager().registerEvents(node, plugin);
    }

    @Override
    public int[] getFilterSlots() {
        return FILTER.clone();
    }

    @Override
    public java.util.function.Predicate<ItemStack> compileFilter(java.util.List<? extends ItemStack> samples,
                                                                 boolean matchLore) {
        var wanted = new java.util.EnumMap<Material, java.util.List<org.bukkit.inventory.meta.ItemMeta>>(Material.class);
        for (ItemStack sample : samples) {
            wanted.computeIfAbsent(sample.getType(), key -> new java.util.ArrayList<>())
                    .add(filterMeta(sample, matchLore));
        }
        return item -> {
            var alternatives = wanted.get(item.getType());
            if (alternatives == null) return false;
            var meta = filterMeta(item, matchLore);
            for (var other : alternatives) {
                if (org.bukkit.Bukkit.getItemFactory().equals(meta, other)) return true;
            }
            return false;
        };
    }

    private static org.bukkit.inventory.meta.ItemMeta filterMeta(ItemStack item, boolean matchLore) {
        if (!item.hasItemMeta()) return null;
        var meta = item.getItemMeta();
        if (!matchLore && meta.hasLore()) {
            meta = meta.clone();
            meta.lore(null);
        }
        return meta;
    }

    @Override
    protected boolean dropsFilterItems() {
        return false;
    }

    @Override
    protected void createBorder(BlockMenuPreset preset) {
        for (int slot = 45; slot < 54; slot++) {
            preset.addItem(slot, ChestMenuUtils.getBackground(), ChestMenuUtils.getEmptyClickHandler());
        }
        preset.addItem(45, new CustomItemStack(Material.PAPER, "&e过滤样品",
                "&7拿起物品，左击前五排录入。空手左击清除。",
                "&7样品不会消耗、取出或参与运输。"), ChestMenuUtils.getEmptyClickHandler());
    }

    @Override
    protected void updateBlockMenu(BlockMenu menu, Block block) {
        var data = StorageCacheUtils.getBlock(block.getLocation());
        if (data == null || !data.isDataLoaded() || data.isPendingRemove()) return;
        menu.addMenuOpeningHandler(player -> openMenus.add(menu.toInventory()));
        for (int index : FILTER) {
            String key = "cargo-sample-" + index;
            String stored = data.getData(key);
            ItemStack sample = stored == null ? null : ItemStack.deserializeBytes(Base64.getDecoder().decode(stored));
            menu.replaceExistingItem(index, sample);
            menu.addMenuClickHandler(index, (player, slot, item, action) -> {
                if (action.isShiftClicked() || action.isRightClicked() || data.isPendingRemove()) return false;
                ItemStack cursor = player.getItemOnCursor();
                if (cursor.getType().isAir()) {
                    data.removeData(key);
                    menu.replaceExistingItem(index, null);
                } else {
                    var copy = cursor.clone();
                    copy.setAmount(1);
                    data.setData(key, Base64.getEncoder().encodeToString(copy.serializeAsBytes()));
                    menu.replaceExistingItem(index, copy);
                }
                markDirty(block.getLocation());
                return false;
            });
        }
        boolean white = !"blacklist".equals(data.getData("filter-type"));
        boolean lore = !"false".equals(data.getData("filter-lore"));
        menu.replaceExistingItem(46, new CustomItemStack(Material.MAP, "&e物品说明匹配", lore ? "&a已开启" : "&7已关闭"));
        menu.addMenuClickHandler(46, (p, s, i, a) -> {
            data.setData("filter-lore", Boolean.toString(!lore));
            updateBlockMenu(menu, block);
            return false;
        });
        menu.replaceExistingItem(47, new CustomItemStack(white ? Material.WHITE_WOOL : Material.BLACK_WOOL,
                white ? "&f白名单 · 放行匹配样品" : "&8黑名单 · 拦截匹配样品"));
        menu.addMenuClickHandler(47, (p, s, i, a) -> {
            data.setData("filter-type", white ? "blacklist" : "whitelist");
            updateBlockMenu(menu, block);
            return false;
        });
        addChannelSelector(block, menu, 51, 52, 53);
        markDirty(block.getLocation());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void protectSampleClicks(InventoryClickEvent event) {
        var top = event.getView().getTopInventory();
        if (!openMenus.contains(top)) return;
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR || event.isShiftClick()
                || (event.getClickedInventory() == top && !event.getClick().isLeftClick()
                    && !event.getClick().isRightClick())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void protectSampleDrag(InventoryDragEvent event) {
        var top = event.getView().getTopInventory();
        if (openMenus.contains(top) && event.getRawSlots().stream().anyMatch(slot -> slot < top.getSize())) {
            event.setCancelled(true);
        }
    }
}
