package com.coreages.tech;

import com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunBlockData;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import io.github.thebusybiscuit.slimefun4.libraries.dough.items.CustomItemStack;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.implementation.items.cargo.AdvancedCargoOutputNode;
import io.github.thebusybiscuit.slimefun4.utils.ChestMenuUtils;
import io.github.thebusybiscuit.slimefun4.utils.HeadTexture;
import java.util.Base64;
import java.util.stream.IntStream;
import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ChestMenu.AdvancedMenuClickHandler;
import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ClickAction;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenuPreset;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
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

    private ExpandedCargoOutput(ItemGroup group) {
        super(group, new SlimefunItemStack(ID, HeadTexture.CARGO_OUTPUT_NODE, "&6超级高级货运节点输出",
                "&7远古科技 · 物流", "",
                "&f贴在目标容器侧面，与输入节点选同一信道。",
                "&7前五排可记录 45 种样品，单个出口沿用原货运速率。",
                "&7Shift 点击背包物品可录入首个空位。",
                "&7拿起物品后左击指定样品位录入，空手左击清除。",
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
                "&7Shift 点击背包物品录入首个空位。",
                "&7拿起物品后左击指定位置录入，空手左击清除。",
                "&7样品不会消耗、取出或参与运输。"), ChestMenuUtils.getEmptyClickHandler());
    }

    @Override
    protected void updateBlockMenu(BlockMenu menu, Block block) {
        var data = StorageCacheUtils.getBlock(block.getLocation());
        if (data == null || !data.isDataLoaded() || data.isPendingRemove()) return;
        var clicks = sampleClicks(menu, data);
        menu.addPlayerInventoryClickHandler(clicks);
        for (int index : FILTER) {
            String key = "cargo-sample-" + index;
            String stored = data.getData(key);
            ItemStack sample = stored == null ? null : ItemStack.deserializeBytes(Base64.getDecoder().decode(stored));
            menu.replaceExistingItem(index, sample);
            menu.addMenuClickHandler(index, clicks);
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

    private AdvancedMenuClickHandler sampleClicks(BlockMenu menu, SlimefunBlockData data) {
        return new AdvancedMenuClickHandler() {
            @Override
            public boolean onClick(InventoryClickEvent event, Player player, int slot, ItemStack cursor, ClickAction action) {
                if (event.isCancelled() || !data.isDataLoaded() || data.isPendingRemove() || menu.locked()) return false;
                if (event.getRawSlot() < menu.getSize()) {
                    if (event.getClick() == ClickType.LEFT) {
                        storeSample(menu, data, slot, cursor);
                    }
                    return false;
                }
                if (event.isShiftClick()) {
                    ItemStack source = event.getCurrentItem();
                    if (source != null && !source.getType().isAir()) {
                        recordFirstAvailable(menu, data, source, player);
                    }
                    return false;
                }
                return event.getAction() != InventoryAction.COLLECT_TO_CURSOR;
            }

            @Override
            public boolean onClick(Player player, int slot, ItemStack item, ClickAction action) {
                return false;
            }
        };
    }

    private void recordFirstAvailable(BlockMenu menu, SlimefunBlockData data, ItemStack source, Player player) {
        int empty = -1;
        for (int slot : FILTER) {
            ItemStack sample = menu.getItemInSlot(slot);
            if (sample == null || sample.getType().isAir()) {
                if (empty == -1) empty = slot;
            } else if (sample.isSimilar(source)) {
                return;
            }
        }
        if (empty >= 0) {
            storeSample(menu, data, empty, source);
        } else {
            player.sendMessage("§e45 个样品位已满。");
        }
    }

    private void storeSample(BlockMenu menu, SlimefunBlockData data, int slot, ItemStack source) {
        String key = "cargo-sample-" + slot;
        if (source == null || source.getType().isAir()) {
            data.removeData(key);
            menu.replaceExistingItem(slot, null);
        } else {
            ItemStack sample = source.clone();
            sample.setAmount(1);
            data.setData(key, Base64.getEncoder().encodeToString(sample.serializeAsBytes()));
            menu.replaceExistingItem(slot, sample);
        }
        markDirty(menu.getLocation());
    }

    private static boolean isSampleMenu(Inventory top) {
        return top.getHolder(false) instanceof BlockMenu menu && ID.equals(menu.getPreset().getID());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectSampleClicks(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (isSampleMenu(top) && ((event.getRawSlot() >= 0 && event.getRawSlot() < top.getSize())
                || event.isShiftClick() || event.getAction() == InventoryAction.COLLECT_TO_CURSOR)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectSampleDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (isSampleMenu(top) && event.getRawSlots().stream().anyMatch(slot -> slot < top.getSize())) {
            event.setCancelled(true);
        }
    }
}
