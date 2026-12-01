package com.coreages.tech;

import com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunBlockData;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;

import io.github.addoncommunity.galactifun.base.items.AssemblyTable;
import io.github.thebusybiscuit.slimefun4.api.items.*;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.core.attributes.*;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockBreakHandler;
import io.github.thebusybiscuit.slimefun4.core.networks.energy.EnergyNetComponentType;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.items.blocks.UnplaceableBlock;
import io.github.thebusybiscuit.slimefun4.libraries.dough.protection.Interaction;

import me.mrCookieSlime.Slimefun.Objects.handlers.BlockTicker;
import me.mrCookieSlime.Slimefun.api.inventory.*;
import me.mrCookieSlime.Slimefun.api.item_transport.ItemTransportFlow;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

final class FieldAssembler extends SlimefunItem implements EnergyNetComponent, NotHopperable {
    static final int[] INPUT =
            java.util.stream.IntStream.range(0, 54).filter(n -> n % 9 < 6).toArray();
    static final int STATUS = 8, OUT = 51;
    private final NamespacedKey job, progress;

    private FieldAssembler(
            CoreagesTech plugin, ItemGroup group, SlimefunItemStack stack, ItemStack[] recipe) {
        super(group, stack, AssemblyTable.TYPE, recipe);
        job = new NamespacedKey(plugin, "assembly_job");
        progress = new NamespacedKey(plugin, "assembly_progress");
    }

    static void registerItems(CoreagesTech plugin, TechItemGroups groups) {
        var machineStack =
                new SlimefunItemStack(
                        "COREAGES_GALAXY_FIELD_ASSEMBLER",
                        Material.LODESTONE,
                        "&d银河力场装配仪",
                        "&7将材料放入左侧 6×6 格，右击右侧产物查看完整用量",
                        "&7左击产物开始，开工消耗原料；右下方领取成品",
                        "&7组件 500 万 J / 3 小时；力场 5,000 万 J / 12 小时",
                        "&7断电与区块卸载暂停进度，运行中请勿拆机");
        var craft = new ItemStack[36];
        String[] pattern = {
            "STARGATE_RING",
            "SPACE_GRADE_PLATE",
            "STARGATE_RING",
            "SPACE_GRADE_PLATE",
            "STARGATE_CONTROLLER",
            "SPACE_GRADE_PLATE",
            "STARGATE_RING",
            "SPACE_GRADE_PLATE",
            "STARGATE_RING"
        };
        for (int i = 0; i < 9; i++)
            craft[(i / 3 + 1) * 6 + (i % 3 + 1)] = CapacitorSeries.item(pattern[i]);
        var machine = new FieldAssembler(plugin, groups.machines, machineStack, craft);
        machine.install();
        machine.register(plugin);
        var type = new RecipeType(new NamespacedKey(plugin, "galaxy_field_assembly"), machineStack);
        for (var r : FieldRecipes.values()) {
            if (r == FieldRecipes.FIELD) {
                new GalaxyField(plugin, groups.equipment, type, r.guide());
                continue;
            }
            var stack =
                    new SlimefunItemStack(
                            r.id,
                            r.icon,
                            "&d" + r.name,
                            "&7在银河力场装配仪制作，供银河防护力场最后装配使用",
                            "&7每件耗电 500 万 J，累计运行 3 小时",
                            "&7原料开工时消耗；右击机器右侧产物查看全部材料");
            new UnplaceableBlock(groups.materials, stack, type, r.guide()).register(plugin);
        }
    }

    public int getCapacity() {
        return 1_000_000;
    }

    public EnergyNetComponentType getEnergyComponentType() {
        return EnergyNetComponentType.CONSUMER;
    }

    private static ItemStack icon(Material m, String name) {
        var it = new ItemStack(m);
        it.editMeta(meta -> meta.setDisplayName("§d" + name));
        return it;
    }

    private boolean permitted(Block b, Player p) {
        return canUse(p, false)
                && (p.hasPermission("slimefun.inventory.bypass")
                        || Slimefun.getProtectionManager()
                                .hasPermission(p, b.getLocation(), Interaction.INTERACT_BLOCK));
    }

    private void install() {
        new BlockMenuPreset(getId(), getItemName()) {
            public void init() {
                setSize(54);
                for (int i = 0; i < 54; i++)
                    if (i % 9 >= 6 && i != STATUS && i != OUT)
                        addItem(
                                i,
                                icon(Material.GRAY_STAINED_GLASS_PANE, " "),
                                (p, s, it, a) -> false);
                for (var r : FieldRecipes.values())
                    addItem(
                            7 + r.ordinal() * 9,
                            icon(r.icon, r.name + " · 左键制作／右键用料"),
                            (p, s, it, a) -> false);
                addMenuClickHandler(STATUS, (p, s, it, a) -> false);
            }

            public boolean canOpen(Block b, Player p) {
                return permitted(b, p);
            }

            public int[] getSlotsAccessedByItemTransport(ItemTransportFlow f) {
                return new int[0];
            }

            public void newInstance(BlockMenu menu, Block b) {
                // Preset slots are replaced by Slimefun on load. Keep the job and finished product
                // in persisted slots.
                if (!SeriesMachine.present(menu.getItemInSlot(STATUS)))
                    menu.replaceExistingItem(STATUS, icon(Material.CLOCK, "待机"));
                if (!SeriesMachine.present(menu.getItemInSlot(OUT)))
                    menu.replaceExistingItem(OUT, icon(Material.GRAY_STAINED_GLASS_PANE, "领取成品"));
                for (var r : FieldRecipes.values())
                    menu.addMenuClickHandler(
                            7 + r.ordinal() * 9,
                            (p, s, it, a) -> {
                                if (!permitted(b, p)) return false;
                                if (a.isRightClicked()) {
                                    p.sendMessage("§d" + r.name + " · 完整材料");
                                    r.needs.forEach(
                                            (id, n) -> {
                                                var x = CapacitorSeries.item(id);
                                                p.sendMessage(
                                                        x.effectiveName()
                                                                .append(
                                                                        net.kyori.adventure.text
                                                                                .Component.text(
                                                                                " ×"
                                                                                        + n
                                                                                        + (id
                                                                                                        .startsWith(
                                                                                                                "SPACE_SUIT_")
                                                                                                ? "（装满模块）"
                                                                                                : ""))));
                                            });
                                } else start(menu, r, p);
                                return false;
                            });
                menu.addMenuClickHandler(
                        OUT,
                        (p, s, it, a) -> {
                            ItemStack out = menu.getItemInSlot(OUT);
                            if (permitted(b, p)
                                    && out != null
                                    && SlimefunItem.getByItem(out) != null
                                    && InventoryBatch.fits(p, List.of(out))) {
                                p.getInventory().addItem(out.clone());
                                menu.replaceExistingItem(
                                        OUT, icon(Material.GRAY_STAINED_GLASS_PANE, "领取成品"));
                                p.saveData();
                            }
                            return false;
                        });
            }
        };
        addItemHandler(
                new BlockTicker() {
                    public boolean isSynchronized() {
                        return true;
                    }

                    public void tick(Block b, SlimefunItem item, SlimefunBlockData data) {
                        if (data.isDataLoaded()
                                && !data.isPendingRemove()
                                && data.getBlockMenu() != null)
                            advance(
                                    b.getLocation(),
                                    data.getBlockMenu(),
                                    Slimefun.getTickerTask().getTickRate());
                    }
                },
                new BlockBreakHandler(false, false) {
                    public void onPlayerBreak(
                            BlockBreakEvent e, ItemStack tool, List<ItemStack> drops) {
                        var menu = StorageCacheUtils.getMenu(e.getBlock().getLocation());
                        if (menu == null
                                || running(menu) != null
                                || SlimefunItem.getByItem(menu.getItemInSlot(OUT)) != null
                                || Arrays.stream(INPUT)
                                        .anyMatch(
                                                n ->
                                                        SeriesMachine.present(
                                                                menu.getItemInSlot(n)))) {
                            e.setCancelled(true);
                            e.getPlayer().sendMessage("§e请完成当前任务并取空机器。");
                        }
                    }
                });
    }

    private FieldRecipes running(BlockMenu m) {
        var state = m.getItemInSlot(STATUS);
        if (state == null || !state.hasItemMeta()) return null;
        var value =
                state.getItemMeta()
                        .getPersistentDataContainer()
                        .get(job, PersistentDataType.STRING);
        return value == null ? null : FieldRecipes.valueOf(value);
    }

    private void start(BlockMenu m, FieldRecipes r, Player p) {
        if (running(m) != null || SlimefunItem.getByItem(m.getItemInSlot(OUT)) != null) {
            p.sendMessage("§e装配仪正在运行或有成品待领取。");
            return;
        }
        var product = SlimefunItem.getById(r.id);
        if (product == null || product.isDisabledIn(p.getWorld()) || !product.canUse(p, true))
            return;
        var items = Arrays.stream(INPUT).mapToObj(m::getItemInSlot).toArray(ItemStack[]::new);
        var take = r.take(items);
        if (take == null) {
            p.sendMessage("§e材料未齐，请右键查看完整材料。");
            return;
        }
        for (int i = 0; i < take.length; i++)
            if (take[i] > 0) {
                int left = items[i].getAmount() - take[i];
                m.replaceExistingItem(INPUT[i], left == 0 ? null : items[i].asQuantity(left));
            }
        mark(m, r, 0);
        p.sendMessage("§a已开始装配" + r.name + "。");
    }

    private void mark(BlockMenu m, FieldRecipes r, int ticks) {
        var item =
                icon(
                        Material.CLOCK,
                        r.name + " · " + (ticks / 20) + " / " + (r.totalTicks() / 20) + " 秒");
        item.editMeta(
                meta -> {
                    var d = meta.getPersistentDataContainer();
                    d.set(job, PersistentDataType.STRING, r.name());
                    d.set(progress, PersistentDataType.INTEGER, ticks);
                });
        m.replaceExistingItem(STATUS, item);
    }

    void advance(Location loc, BlockMenu m, int step) {
        var r = running(m);
        if (r == null) return;
        var data = m.getItemInSlot(STATUS).getItemMeta().getPersistentDataContainer();
        int old = data.getOrDefault(progress, PersistentDataType.INTEGER, -1);
        if (old < 0 || old >= r.totalTicks() || step <= 0) return;
        int next = Math.min(r.totalTicks(), old + step);
        int need = (int) (r.energyAt(next) - r.energyAt(old));
        if (getCharge(loc) < need) return;
        if (next == r.totalTicks() && SlimefunItem.getByItem(m.getItemInSlot(OUT)) != null) return;
        removeCharge(loc, need);
        if (next < r.totalTicks()) mark(m, r, next);
        else {
            m.replaceExistingItem(OUT, SlimefunItem.getById(r.id).getItem().asOne());
            m.replaceExistingItem(STATUS, icon(Material.CLOCK, "待机"));
        }
    }
}
