package com.coreages.tech;

import static com.coreages.tech.CapacitorSeries.*;

import com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunBlockData;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;

import io.github.thebusybiscuit.slimefun4.api.items.*;
import io.github.thebusybiscuit.slimefun4.core.networks.energy.*;

import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ClickAction;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;

import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

final class FocusMachine extends SeriesMachine {
    private static final String[][] INPUTS = {
        {"@WITHER_SKELETON_SKULL", "MAGIC_LUMP_3"},
        {
            "NECROTIC_SKULL",
            "ENDER_LUMP_3",
            "ANCIENT_RUNE_AIR",
            "ANCIENT_RUNE_EARTH",
            "ANCIENT_RUNE_FIRE",
            "ANCIENT_RUNE_WATER"
        }
    };
    private static final String[] OUTPUTS = {"NECROTIC_SKULL", "ESSENCE_OF_AFTERLIFE"};
    private static final int[] COST = {96, 144}, TARGET = {360, 1800};

    FocusMachine(ItemGroup g, SlimefunItemStack s, ItemStack[] r) {
        super(g, s, r, Model.FOCUS);
    }

    public int getCapacity() {
        return 2880;
    }

    public EnergyNetComponentType getEnergyComponentType() {
        return EnergyNetComponentType.CONSUMER;
    }

    @Override
    void validateState(SlimefunBlockData d) {
        super.validateState(d);
        bounded(d, "job", 2);
        bounded(d, "selection", 1);
        bounded(d, "hold", 1);
        bounded(d, "partial", 19);
        int job = (int) num(d, "job");
        bounded(d, "progress", job == 0 ? 0 : TARGET[job - 1]);
    }

    boolean raw(int s) {
        return (s >= INPUT && s < INPUT + 6) || s == OUTPUT;
    }

    int[] inputSlots(ItemStack stack) {
        for (var recipe : INPUTS)
            for (int i = 0; i < recipe.length; i++)
                if (same(stack, item(recipe[i]))) return new int[] {INPUT + i};
        return new int[0];
    }

    boolean canRemove(SlimefunBlockData d) {
        return num(d, "job") == 0;
    }

    private static Location adjacent(Location l, BlockFace face) {
        var other = l.clone().add(face.getModX(), 0, face.getModZ());
        return other.getWorld().isChunkLoaded(other.getBlockX() >> 4, other.getBlockZ() >> 4)
                ? other
                : null;
    }

    private static SlimefunBlockData peer(SlimefunBlockData d) {
        String face = d.getData("pairFace");
        if (face == null || face.isEmpty()) return null;
        var l = adjacent(d.getLocation(), BlockFace.valueOf(face));
        return l == null ? null : StorageCacheUtils.getBlock(l);
    }

    static void unpair(SlimefunBlockData d) {
        String token = d.getData("pairToken");
        if (token == null || token.isEmpty()) return;
        var other = peer(d);
        if (other != null && other.isDataLoaded() && token.equals(other.getData("pairToken")))
            other.setData("pairToken", "");
        d.setData("pairToken", "");
    }

    private static boolean hasPair(SlimefunBlockData d) {
        String token = d.getData("pairToken");
        if (token == null || token.isEmpty()) return false;
        var l = adjacent(d.getLocation(), BlockFace.valueOf(d.getData("pairFace")));
        if (l == null) return true;
        var p = StorageCacheUtils.getBlock(l);
        if (p != null && !p.isDataLoaded()) return true;
        if (p != null && token.equals(p.getData("pairToken"))) return true;
        d.setData("pairToken", "");
        return false;
    }

    private static BankMachine bank(SlimefunBlockData d) {
        if (d == null || !d.isDataLoaded() || d.isPendingRemove()) return null;
        var obj = SlimefunItem.getById(d.getSfId());
        return obj instanceof BankMachine b && (b.model == Model.BOX_2 || b.model == Model.BOX_3)
                ? b
                : null;
    }

    private void pair(SlimefunBlockData d, Player p) {
        if (hasPair(d)) {
            unpair(d);
            return;
        }
        Block b = d.getLocation().getBlock();
        if (!(b.getBlockData() instanceof Directional directional)) return;
        BlockFace face = directional.getFacing();
        var l = adjacent(d.getLocation(), face);
        var other = l == null ? null : StorageCacheUtils.getBlock(l);
        var bank = bank(other);
        var network = EnergyNet.getNetworkFromLocation(d.getLocation());
        if (bank == null
                || !bank.ready(other)
                || !bank.allowed(l.getBlock(), p)
                || bank.units(other) == 0
                || hasPair(other)
                || network == null
                || !network.connectsTo(l)) {
            p.sendMessage("§e配对面需贴住同网、已装电容、可操作且未配对的Ⅱ或Ⅲ级机箱。");
            return;
        }
        String token = UUID.randomUUID().toString();
        other.setData("pairFace", face.getOppositeFace().name());
        other.setData("pairToken", token);
        d.setData("pairFace", face.name());
        d.setData("pairToken", token);
    }

    int rate(SlimefunBlockData d) {
        var other = peer(d);
        var box = bank(other);
        String token = d.getData("pairToken");
        if (box == null
                || !box.ready(other)
                || token == null
                || token.isEmpty()
                || !token.equals(other.getData("pairToken"))) return 0;
        var net = EnergyNet.getNetworkFromLocation(d.getLocation());
        if (net == null || !net.connectsTo(other.getLocation())) return 0;
        int n = box.units(other);
        long total = box.nominal(other);
        if (n == 0) return 0;
        if (n >= 64 && total >= 524288) return 10;
        return n >= 16 && total >= 131072 ? 6 : 3;
    }

    void render(SlimefunBlockData d, BlockMenu m) {
        show(
                m,
                0,
                Material.AMETHYST_SHARD,
                "已完成 " + num(d, "progress") + " 工作点",
                "§7储电 " + num(d, "energy-charge") + " J");
        show(m, 9, Material.WITHER_SKELETON_SKULL, "选择坏死颅骨", "§7头颅 ×1，魔法结晶Ⅲ ×4");
        show(m, 10, Material.GUNPOWDER, "选择来世精华", "§7坏死颅骨、末影结晶Ⅲ×4、气地火水符文各一");
        show(m, 36, Material.IRON_CHAIN, hasPair(d) ? "解除配对" : "配对正面机箱");
        show(m, 37, Material.LEVER, num(d, "hold") == 1 ? "继续接单" : "停止接新批");
        show(m, 38, Material.BARRIER, "取消未完工批次，退还材料");
        show(
                m,
                40,
                Material.BOOK,
                "目标 · " + (num(d, "selection") == 0 ? "坏死颅骨" : "来世精华"),
                "§7原料按说明从左到右放入下排，右侧取成品");
    }

    void control(SlimefunBlockData d, BlockMenu m, Player p, int s, ClickAction click) {
        if (s == 9 || s == 10) set(d, "selection", s - 9);
        if (s == 36) pair(d, p);
        if (s == 37) set(d, "hold", 1 - num(d, "hold"));
        int job = (int) num(d, "job") - 1;
        if (s != 38 || job < 0 || num(d, "progress") >= TARGET[job]) return;
        List<ItemStack> refund = new ArrayList<>();
        for (int i = 0; i < INPUTS[job].length; i++)
            refund.add(item(INPUTS[job][i]).asQuantity(i == 1 ? 4 : 1));
        if (!InventoryBatch.fits(p, refund)) {
            p.sendMessage("§e请为本批退料腾出背包空间。");
            return;
        }
        if (!confirm(p, d, "cancel" + job, "取消本批，已用电不退。")) return;
        for (var stack : refund) give(p, stack, stack.getAmount());
        set(d, "job", 0);
        set(d, "progress", 0);
        set(d, "partial", 0);
        set(d, "hold", 1);
    }

    void run(Block b, SlimefunBlockData d, BlockMenu m, int ticks) {
        int job = (int) num(d, "job") - 1;
        if (job >= 0 && num(d, "progress") == TARGET[job]) {
            deliver(d, m, job);
            return;
        }
        int speed = rate(d);
        if (speed == 0) return;
        if (job < 0) {
            job = (int) num(d, "selection");
            if (num(d, "hold") == 1 || !canOutput(m, item(OUTPUTS[job]))) return;
            for (int i = 0; i < INPUTS[job].length; i++) {
                var stack = m.getItemInSlot(INPUT + i);
                if (!same(stack, item(INPUTS[job][i])) || stack.getAmount() < (i == 1 ? 4 : 1))
                    return;
            }
            for (int i = 0; i < INPUTS[job].length; i++) take(m, INPUT + i, i == 1 ? 4 : 1);
            set(d, "job", job + 1);
        }
        long work = speed * (long) ticks + num(d, "partial");
        long balance = num(d, "energy-charge"), progress = num(d, "progress");
        long done = Math.min(Math.min(TARGET[job] - progress, work / 20), balance / COST[job]);
        set(d, "partial", work % 20);
        set(d, "energy-charge", balance - done * COST[job]);
        set(d, "progress", progress + done);
        if (progress + done == TARGET[job]) deliver(d, m, job);
    }

    private void deliver(SlimefunBlockData d, BlockMenu menu, int job) {
        var result = item(OUTPUTS[job]);
        if (!canOutput(menu, result)) return;
        output(menu, result);
        set(d, "job", 0);
        set(d, "progress", 0);
        set(d, "partial", 0);
    }
}
