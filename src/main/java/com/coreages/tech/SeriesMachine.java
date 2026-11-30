package com.coreages.tech;

import com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunBlockData;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;

import io.github.thebusybiscuit.slimefun4.api.items.*;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.core.attributes.*;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockBreakHandler;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.libraries.dough.protection.Interaction;

import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ClickAction;
import me.mrCookieSlime.Slimefun.Objects.handlers.BlockTicker;
import me.mrCookieSlime.Slimefun.api.inventory.*;
import me.mrCookieSlime.Slimefun.api.item_transport.ItemTransportFlow;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;

import java.util.*;

abstract class SeriesMachine extends SlimefunItem implements EnergyNetComponent, NotHopperable {
    static final int INPUT = 27, OUTPUT = 35;
    final CapacitorSeries.Model model;
    private final Set<SlimefunBlockData> invalidRecords =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private final Map<Player, String> confirmations = new WeakHashMap<>();

    SeriesMachine(
            ItemGroup group,
            SlimefunItemStack stack,
            ItemStack[] recipe,
            CapacitorSeries.Model model) {
        super(
                group,
                stack,
                model == CapacitorSeries.Model.FOCUS
                        ? RecipeType.ANCIENT_ALTAR
                        : RecipeType.ENHANCED_CRAFTING_TABLE,
                recipe);
        this.model = model;
    }

    final void install() {
        new BlockMenuPreset(getId(), getItemName()) {
            public void init() {
                setSize(45);
                for (int slot = 0; slot < 45; slot++) {
                    if (!raw(slot)) addItem(slot, icon(Material.GRAY_STAINED_GLASS_PANE, " "));
                }
            }

            public boolean canOpen(Block b, Player p) {
                return allowed(b, p);
            }

            public int[] getSlotsAccessedByItemTransport(ItemTransportFlow flow) {
                return flow == ItemTransportFlow.WITHDRAW && raw(OUTPUT)
                        ? new int[] {OUTPUT}
                        : new int[0];
            }

            @Override
            public int[] getSlotsAccessedByItemTransport(
                    DirtyChestMenu menu, ItemTransportFlow flow, ItemStack stack) {
                if (flow == ItemTransportFlow.WITHDRAW)
                    return getSlotsAccessedByItemTransport(flow);
                return inputSlots(stack);
            }

            @Override
            public void newInstance(BlockMenu menu, Block block) {
                if (model == CapacitorSeries.Model.FUSION) NuclearSlotGuard.track(menu);
                for (int i = 0; i < 45; i++) {
                    int slot = i;
                    if (raw(slot) && !guarded(slot)) continue;
                    menu.addMenuClickHandler(
                            slot,
                            (player, ignored, stack, click) -> {
                                var d = StorageCacheUtils.getBlock(block.getLocation());
                                if (!ready(d)
                                        || !allowed(block, player)
                                        || d.getBlockMenu() != menu) return false;
                                synchronized (d) {
                                    if (guarded(slot)) return guardedClick(player);
                                    control(d, menu, player, slot, click);
                                    render(d, menu);
                                }
                                return false;
                            });
                }
                var d = StorageCacheUtils.getBlock(block.getLocation());
                if (ready(d))
                    synchronized (d) {
                        render(d, menu);
                    }
            }
        };
        addItemHandler(
                new BlockTicker() {
                    public boolean isSynchronized() {
                        return true;
                    }

                    @Override
                    public void tick(Block b, SlimefunItem item, SlimefunBlockData d) {
                        if (!ready(d) || d.getBlockMenu() == null) return;
                        synchronized (d) {
                            run(b, d, d.getBlockMenu(), Slimefun.getTickerTask().getTickRate());
                            if (!d.getBlockMenu().toInventory().getViewers().isEmpty())
                                render(d, d.getBlockMenu());
                        }
                    }
                },
                new BlockBreakHandler(false, false) {
                    public void onPlayerBreak(
                            BlockBreakEvent e, ItemStack tool, List<ItemStack> drops) {
                        var d = StorageCacheUtils.getBlock(e.getBlock().getLocation());
                        if (d == null
                                || !d.isDataLoaded()
                                || !getId().equals(d.getSfId())
                                || !usableState(d)
                                || d.getBlockMenu() == null) {
                            e.setCancelled(true);
                            return;
                        }
                        synchronized (d) {
                            boolean busy = !canRemove(d);
                            for (int i = 0; i < 45; i++)
                                if (raw(i) && present(d.getBlockMenu().getItemInSlot(i)))
                                    busy = true;
                            if (busy) {
                                e.setCancelled(true);
                                e.getPlayer().sendMessage("§e请先停机，放完电、处理剩余批次并取空所有物品。");
                            } else unlink(d);
                        }
                    }
                });
    }

    boolean allowed(Block b, Player p) {
        return canUse(p, false)
                && (p.hasPermission("slimefun.inventory.bypass")
                        || Slimefun.getProtectionManager()
                                .hasPermission(p, b.getLocation(), Interaction.INTERACT_BLOCK));
    }

    boolean ready(SlimefunBlockData d) {
        return d != null
                && d.isDataLoaded()
                && !d.isPendingRemove()
                && getId().equals(d.getSfId())
                && usableState(d);
    }

    private boolean usableState(SlimefunBlockData data) {
        synchronized (data) {
            if (invalidRecords.contains(data)) return false;
            try {
                validateState(data);
                return true;
            } catch (IllegalArgumentException | ArithmeticException err) {
                invalidRecords.add(data);
                Bukkit.getLogger()
                        .warning(
                                "[CoreagesTech] 机箱记录异常，已保留原数据并暂停 "
                                        + data.getLocation()
                                        + " "
                                        + err.getMessage());
                return false;
            }
        }
    }

    void validateState(SlimefunBlockData d) {
        bounded(d, "energy-charge", Integer.MAX_VALUE);
        String token = d.getData("pairToken");
        if (token != null && !token.isEmpty()) {
            String face = d.getData("pairFace");
            if (face == null || !Set.of("NORTH", "SOUTH", "WEST", "EAST").contains(face)) {
                throw new IllegalArgumentException("配对方向缺失或无效");
            }
        }
    }

    static void bounded(SlimefunBlockData d, String key, long max) {
        long n = num(d, key);
        if (n < 0 || n > max) throw new IllegalArgumentException(key + "=" + n);
    }

    static long num(SlimefunBlockData d, String k) {
        String s = d.getData(k);
        return s == null ? 0 : Long.parseLong(s);
    }

    static void set(SlimefunBlockData d, String k, long v) {
        if (v != num(d, k)) d.setData(k, Long.toString(v));
    }

    static boolean present(ItemStack i) {
        return i != null && !i.getType().isAir() && i.getAmount() > 0;
    }

    static boolean same(ItemStack a, ItemStack b) {
        return present(a) && a.isSimilar(b);
    }

    static ItemStack icon(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        i.editMeta(
                meta -> {
                    meta.setDisplayName("§e" + name);
                    meta.setLore(Arrays.asList(lore));
                });
        return i;
    }

    static void show(BlockMenu m, int slot, Material material, String label, String... lore) {
        var next = icon(material, label, lore);
        if (!next.equals(m.getItemInSlot(slot))) m.replaceExistingItem(slot, next);
    }

    static boolean canOutput(BlockMenu menu, ItemStack result) {
        var old = menu.getItemInSlot(OUTPUT);
        return !present(old)
                || same(old, result)
                        && old.getAmount() + result.getAmount() <= old.getMaxStackSize();
    }

    static void output(BlockMenu menu, ItemStack result) {
        var old = menu.getItemInSlot(OUTPUT);
        var next = result.clone();
        if (present(old)) next.setAmount(result.getAmount() + old.getAmount());
        menu.replaceExistingItem(OUTPUT, next);
    }

    static void take(BlockMenu m, int slot, int n) {
        var old = m.getItemInSlot(slot).clone();
        old.setAmount(old.getAmount() - n);
        m.replaceExistingItem(slot, old.getAmount() == 0 ? null : old);
    }

    boolean confirm(Player p, SlimefunBlockData d, String key, String message) {
        String token = d.getLocation().toString() + key;
        if (token.equals(confirmations.remove(p))) return true;
        confirmations.put(p, token);
        p.sendMessage("§e" + message + " 再点一次确认。");
        return false;
    }

    static int inventoryCount(Player p, ItemStack wanted) {
        int result = 0;
        for (var stack : p.getInventory().getStorageContents())
            if (same(stack, wanted)) result += stack.getAmount();
        return result;
    }

    static int room(Player p, ItemStack wanted) {
        int n = 0;
        for (var stack : p.getInventory().getStorageContents()) {
            if (!present(stack)) n += wanted.getMaxStackSize();
            else if (same(stack, wanted)) n += wanted.getMaxStackSize() - stack.getAmount();
        }
        return n;
    }

    static void remove(Player p, ItemStack wanted, int count) {
        for (int i = 0; i < p.getInventory().getStorageContents().length && count > 0; i++) {
            var s = p.getInventory().getItem(i);
            if (!same(s, wanted)) continue;
            int take = Math.min(count, s.getAmount());
            var left = s.clone();
            left.setAmount(s.getAmount() - take);
            p.getInventory().setItem(i, left.getAmount() == 0 ? null : left);
            count -= take;
        }
    }

    static void give(Player p, ItemStack wanted, int count) {
        var copy = wanted.clone();
        copy.setAmount(count);
        if (!p.getInventory().addItem(copy).isEmpty())
            throw new IllegalStateException("背包预留空间发生变化");
    }

    static void unlink(SlimefunBlockData d) {
        FocusMachine.unpair(d);
    }

    boolean guarded(int slot) {
        return false;
    }

    boolean guardedClick(Player p) {
        return false;
    }

    abstract boolean raw(int slot);

    abstract int[] inputSlots(ItemStack i);

    abstract boolean canRemove(SlimefunBlockData d);

    abstract void render(SlimefunBlockData d, BlockMenu m);

    abstract void control(SlimefunBlockData d, BlockMenu m, Player p, int slot, ClickAction a);

    abstract void run(Block b, SlimefunBlockData d, BlockMenu menu, int ticks);
}
