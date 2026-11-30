package com.coreages.tech;

import static com.coreages.tech.CapacitorSeries.*;
import static com.coreages.tech.CapacitorSeries.Model.*;

import com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunBlockData;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;

import io.github.thebusybiscuit.slimefun4.api.items.*;
import io.github.thebusybiscuit.slimefun4.core.attributes.ManagedCapacitor;
import io.github.thebusybiscuit.slimefun4.core.networks.energy.EnergyNetComponentType;

import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ClickAction;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

final class BankMachine extends SeriesMachine implements ManagedCapacitor {
    private static final String CHARGE = "energy-charge";

    BankMachine(ItemGroup g, SlimefunItemStack s, ItemStack[] r, Model model) {
        super(g, s, r, model);
    }

    public EnergyNetComponentType getEnergyComponentType() {
        return EnergyNetComponentType.CAPACITOR;
    }

    public int getCapacity() {
        return Integer.MAX_VALUE;
    }

    public long getCapacityLong(Location l) {
        var d = StorageCacheUtils.getBlock(l);
        if (!ready(d)) return 0;
        synchronized (d) {
            return capacity(d);
        }
    }

    @Override
    void validateState(SlimefunBlockData d) {
        super.validateState(d);
        for (String flag :
                List.of(
                        "expand",
                        "boost",
                        "drain",
                        "feedOff",
                        "escrow",
                        "fuelRequest",
                        "usedExtra")) bounded(d, flag, 1);
        bounded(d, "module", 3);
        bounded(d, "credit", 3456);
        bounded(d, "fuelTicks", 12000);
        bounded(d, "fraction", 19);
        for (int i = 0; i < TIERS.length; i++) bounded(d, "count" + i, limit(d));
        if (units(d) > limit(d)) throw new IllegalArgumentException("装载量超过机型上限");
    }

    int units(SlimefunBlockData d) {
        int n = 0;
        for (int i = 0; i < TIERS.length; i++) n += Math.toIntExact(num(d, "count" + i));
        return n;
    }

    long nominal(SlimefunBlockData d) {
        long n = 0;
        for (int i = 0; i < TIERS.length; i++) n += num(d, "count" + i) * rating(i);
        return model == AGGREGATE ? n * 16 : n;
    }

    private int limit(SlimefunBlockData d) {
        return switch (model) {
            case BOX_1 -> 16;
            case AGGREGATE -> num(d, "expand") == 1 ? 16 : 8;
            default -> 64;
        };
    }

    private long capacity(SlimefunBlockData d) {
        return scaled(d, nominal(d));
    }

    private long scaled(SlimefunBlockData d, long n) {
        return switch (model) {
            case BOX_1 -> n * 80 / 100;
            case BOX_2 -> n * 90 / 100;
            case BOX_3 -> 16384 + n * 120 / 100;
            case AGGREGATE -> n * 85 / 100;
            case FUSION -> num(d, "boost") == 1 && num(d, "fuelTicks") > 0 ? n * 150 / 100 : n;
            default -> throw new IllegalStateException();
        };
    }

    public long withdraw(SlimefunBlockData d, long request) {
        synchronized (d) {
            if (!ready(d)) return 0;
            long balance = num(d, CHARGE), amount = Math.min(request, balance);
            set(d, CHARGE, balance - amount);
            return amount;
        }
    }

    public long deposit(SlimefunBlockData d, long offer) {
        synchronized (d) {
            if (!ready(d) || num(d, "drain") != 0 || offer <= 0) return 0;
            long balance = num(d, CHARGE), max = capacity(d);
            if (model == FUSION
                    && num(d, "boost") == 1
                    && num(d, "fuelTicks") == 0
                    && nominal(d) > 0
                    && offer > Math.max(0, max - balance)
                    && balance < nominal(d) * 150 / 100) {
                if (num(d, "escrow") == 1) {
                    set(d, "escrow", 0);
                    set(d, "fuelTicks", 12000);
                    max = capacity(d);
                } else set(d, "fuelRequest", 1);
            }
            long amount = Math.min(offer, Math.max(0, max - balance));
            set(d, CHARGE, balance + amount);
            if (model == FUSION && amount > 0 && balance + amount > nominal(d))
                set(d, "usedExtra", 1);
            return amount;
        }
    }

    public void setCharge(Location l, long target) {
        var d = StorageCacheUtils.getBlock(l);
        if (!ready(d)) return;
        synchronized (d) {
            long current = num(d, CHARGE);
            if (target > current) deposit(d, target - current);
            else withdraw(d, current - Math.max(0, target));
        }
    }

    public void addCharge(Location l, long n) {
        var d = StorageCacheUtils.getBlock(l);
        if (ready(d) && n > 0) deposit(d, n);
    }

    public void removeCharge(Location l, long n) {
        var d = StorageCacheUtils.getBlock(l);
        if (ready(d) && n > 0) withdraw(d, n);
    }

    boolean raw(int s) {
        return (model == FUSION && (s == INPUT || s == INPUT + 1))
                || (model == BOX_3 && (s == INPUT || s == OUTPUT));
    }

    boolean guarded(int slot) {
        return model == FUSION && slot == INPUT;
    }

    boolean guardedClick(Player p) {
        return hazmat(p);
    }

    static boolean hazmat(Player p) {
        String[] ids = {"RUBBER_BOOTS", "HAZMAT_LEGGINGS", "HAZMAT_CHESTPLATE", "SCUBA_HELMET"};
        var armor = p.getInventory().getArmorContents();
        for (int i = 0; i < 4; i++) {
            var sf = SlimefunItem.getByItem(armor[i]);
            if (sf == null || !sf.getId().equals(ids[i])) {
                p.sendMessage("§e操作核料槽需要全套防化服。");
                return false;
            }
        }
        return true;
    }

    int[] inputSlots(ItemStack i) {
        if (model == FUSION && same(i, item("TINY_URANIUM"))) return new int[] {INPUT};
        if (model == FUSION && same(i, item("NETHER_ICE_COOLANT_CELL")))
            return new int[] {INPUT + 1};
        if (model == BOX_3 && (coal(i) > 0 || same(i, new ItemStack(Material.WATER_BUCKET))))
            return new int[] {INPUT};
        return new int[0];
    }

    boolean canRemove(SlimefunBlockData d) {
        return num(d, CHARGE) == 0
                && units(d) == 0
                && num(d, "expand") == 0
                && num(d, "module") == 0
                && num(d, "fuelTicks") == 0
                && num(d, "escrow") == 0
                && num(d, "credit") == 0;
    }

    void render(SlimefunBlockData d, BlockMenu m) {
        show(
                m,
                0,
                Material.REDSTONE,
                "储电 " + num(d, CHARGE) + " / " + capacity(d) + " J",
                "§7装载 " + units(d) + " / " + limit(d));
        for (int i = 0; i < 6; i++) {
            String label =
                    org.bukkit.ChatColor.stripColor(item(TIERS[i]).getItemMeta().getDisplayName());
            show(
                    m,
                    9 + i,
                    Material.AMETHYST_SHARD,
                    label + " ×" + num(d, "count" + i),
                    "§7左键从背包装入，右键取回",
                    "§7Shift 批量操作");
            if (model == AGGREGATE)
                show(m, 18 + i, Material.ECHO_SHARD, "封组 · " + label, "§716 个同档电容和 1 钢板，永久封组");
        }
        show(m, 36, Material.LEVER, num(d, "drain") == 1 ? "只放电 · 已开启" : "只放电 · 已关闭");
        if (model == AGGREGATE)
            show(m, 37, Material.NETHERITE_SCRAP, num(d, "expand") == 0 ? "安装扩展板" : "取回扩展板");
        if (model == FUSION) {
            show(
                    m,
                    37,
                    Material.BLAZE_POWDER,
                    "超容 " + (num(d, "boost") == 1 ? "开启" : "关闭"),
                    "§7燃料剩余 " + num(d, "fuelTicks") / 20 + " 秒",
                    "§7左输入为铀，右输入为下界冰冷却剂");
            show(m, 38, Material.CLOCK, "结束燃料批次", "§7已启用的剩余时间将放弃，未启用的一批可退回背包");
        }
        if (model == BOX_3) {
            for (int i = 0; i < 3; i++)
                show(
                        m,
                        18 + i,
                        Material.COMPARATOR,
                        org.bukkit.ChatColor.stripColor(
                                item(PREFIX + MODULES[i]).getItemMeta().getDisplayName()),
                        "§7点击安装或取回此组件");
            show(
                    m,
                    37,
                    Material.LEVER,
                    num(d, "feedOff") == 1 ? "恢复进料" : "停止进料",
                    "§7剩余额度 " + num(d, "credit") + " J");
            show(m, 38, Material.REDSTONE_TORCH, "当前发电 " + num(d, "power") + " J/s");
        }
        if (model == BOX_2 || model == BOX_3) show(m, 40, Material.IRON_CHAIN, "解除聚能配对");
    }

    void control(SlimefunBlockData d, BlockMenu m, Player p, int s, ClickAction a) {
        if (s >= 9 && s < 15) {
            changeCount(d, p, s - 9, a);
            return;
        }
        if (s == 36) {
            set(d, "drain", 1 - num(d, "drain"));
            return;
        }
        if (s == 40) {
            unlink(d);
            return;
        }
        if (model == AGGREGATE && s >= 18 && s < 24) seal(d, p, s - 18);
        if (model == AGGREGATE && s == 37) {
            var plate = item(PREFIX + "EXPANSION");
            if (num(d, "expand") == 0 && inventoryCount(p, plate) > 0) {
                remove(p, plate, 1);
                set(d, "expand", 1);
            } else if (num(d, "expand") == 1 && units(d) <= 8 && room(p, plate) > 0) {
                set(d, "expand", 0);
                give(p, plate, 1);
            } else p.sendMessage("§e需要扩展板或背包空间。取板前最多保留 8 组。");
        }
        if (model == BOX_3 && s >= 18 && s < 21) module(d, p, s - 18);
        if (model == BOX_3 && s == 37) set(d, "feedOff", 1 - num(d, "feedOff"));
        if (model == FUSION && s == 37) set(d, "boost", 1 - num(d, "boost"));
        if (model == FUSION && s == 38 && confirm(p, d, "purge", "放弃剩余运行时间，未启动的燃料退回。")) {
            if (num(d, "escrow") == 1) {
                var fuel = item("TINY_URANIUM");
                var ice = item("NETHER_ICE_COOLANT_CELL");
                if (!guardedClick(p) || !InventoryBatch.fits(p, List.of(fuel, ice))) return;
                give(p, fuel, 1);
                give(p, ice, 1);
                set(d, "escrow", 0);
            }
            set(d, "fuelTicks", 0);
            set(d, "boost", 0);
            set(d, "fuelRequest", 0);
        }
    }

    private void changeCount(SlimefunBlockData d, Player p, int tier, ClickAction a) {
        var stack = item(model == AGGREGATE ? PREFIX + "PACK_" + tier : TIERS[tier]);
        if (rating(tier) == 0 && !a.isRightClicked()) return;
        String key = "count" + tier;
        int old = Math.toIntExact(num(d, key)), wanted = a.isShiftClicked() ? 64 : 1;
        if (!a.isRightClicked()) {
            int n = Math.min(wanted, Math.min(limit(d) - units(d), inventoryCount(p, stack)));
            if (n > 0) {
                remove(p, stack, n);
                set(d, key, old + n);
            } else p.sendMessage("§e已满，或背包里没有相符的标准物品。");
        } else {
            int n = Math.min(wanted, Math.min(old, room(p, stack)));
            if (n == 0) return;
            long max = scaled(d, nominal(d) - n * rating(tier) * (model == AGGREGATE ? 16 : 1));
            if (num(d, CHARGE) > max) {
                p.sendMessage("§e请先放出 " + (num(d, CHARGE) - max) + " J。");
                return;
            }
            set(d, key, old - n);
            give(p, stack, n);
        }
    }

    private void seal(SlimefunBlockData d, Player p, int tier) {
        var cap = item(TIERS[tier]);
        var plate = item("STEEL_PLATE");
        var pack = item(PREFIX + "PACK_" + tier);
        if (!SlimefunItem.getById(PREFIX + "PACK_" + tier).canUse(p, true)
                || inventoryCount(p, cap) < 16
                || inventoryCount(p, plate) < 1
                || !InventoryBatch.fitsAfter(p, List.of(cap.asQuantity(16), plate), List.of(pack)))
            return;
        if (!confirm(p, d, "seal" + tier, "消耗 16 个同档电容和 1 块钢板。密封后只能整组取回。")) return;
        remove(p, cap, 16);
        remove(p, plate, 1);
        give(p, pack, 1);
    }

    private void module(SlimefunBlockData d, Player p, int index) {
        var part = item(PREFIX + MODULES[index]);
        long installed = num(d, "module");
        if (installed == 0
                && inventoryCount(p, part) > 0
                && SlimefunItem.getByItem(part).canUse(p, true)) {
            remove(p, part, 1);
            set(d, "module", index + 1);
            set(d, "feedOff", 0);
        } else if (installed == index + 1 && room(p, part) > 0) {
            if (num(d, "credit") > 0
                    && !confirm(p, d, "eject", "换件将放弃剩余 " + num(d, "credit") + " J 发电额度。")) return;
            set(d, "credit", 0);
            set(d, "module", 0);
            give(p, part, 1);
        } else p.sendMessage("§e请核对组件、已占用的组件位和背包空间。");
    }

    private static int coal(ItemStack fuel) {
        if (!present(fuel) || !fuel.isSimilar(new ItemStack(fuel.getType()))) return 0;
        return switch (fuel.getType()) {
            case COAL, CHARCOAL -> 384;
            case COAL_BLOCK -> 3456;
            default -> 0;
        };
    }

    void run(Block b, SlimefunBlockData d, BlockMenu menu, int ticks) {
        if (model == FUSION) {
            boolean holdingExtra = num(d, CHARGE) > nominal(d);
            if (holdingExtra
                    && num(d, "boost") == 1
                    && num(d, "fuelTicks") == 0
                    && same(menu.getItemInSlot(INPUT), item("TINY_URANIUM"))
                    && same(menu.getItemInSlot(INPUT + 1), item("NETHER_ICE_COOLANT_CELL"))) {
                take(menu, INPUT, 1);
                take(menu, INPUT + 1, 1);
                set(d, "fuelTicks", 12000);
            }
            if (num(d, "fuelRequest") != 0) {
                if (num(d, "boost") == 1
                        && num(d, "escrow") == 0
                        && same(menu.getItemInSlot(INPUT), item("TINY_URANIUM"))
                        && same(menu.getItemInSlot(INPUT + 1), item("NETHER_ICE_COOLANT_CELL"))) {
                    take(menu, INPUT, 1);
                    take(menu, INPUT + 1, 1);
                    set(d, "escrow", 1);
                }
                set(d, "fuelRequest", 0);
            }
            if (num(d, "boost") == 1 && (num(d, CHARGE) > nominal(d) || num(d, "usedExtra") == 1))
                set(d, "fuelTicks", Math.max(0, num(d, "fuelTicks") - ticks));
            set(d, "usedExtra", 0);
        }
        if (model != BOX_3) return;
        int module = (int) num(d, "module");
        long space = capacity(d) - num(d, CHARGE);
        if (module == 0 || space <= 0 || num(d, "drain") == 1) {
            set(d, "power", 0);
            return;
        }
        int power;
        if (module == 2) {
            long total = nominal(d);
            World w = b.getWorld();
            power = total >= 524288 ? 256 : total >= 131072 ? 128 : 64;
            if (total == 0
                    || w.getEnvironment() != World.Environment.NORMAL
                    || b.getRelative(0, 1, 0).getLightFromSky() != 15) power = 0;
            if (w.hasStorm() || w.isThundering() || (w.getTime() >= 12300 && w.getTime() <= 23850))
                power /= 2;
        } else {
            power = module == 1 ? 96 : 64;
            if (num(d, "credit") == 0 && num(d, "feedOff") == 0) {
                var fuel = menu.getItemInSlot(INPUT);
                int credit = module == 1 ? coal(fuel) : 0;
                if (module == 3
                        && same(fuel, new ItemStack(Material.WATER_BUCKET))
                        && canOutput(menu, new ItemStack(Material.BUCKET))) {
                    credit = 256;
                    output(menu, new ItemStack(Material.BUCKET));
                }
                if (credit > 0) {
                    take(menu, INPUT, 1);
                    set(d, "credit", credit);
                }
            }
            if (num(d, "credit") == 0) power = 0;
        }
        long numerator = power * (long) ticks + num(d, "fraction");
        long produce = Math.min(space, numerator / 20);
        if (module != 2) produce = Math.min(produce, num(d, "credit"));
        set(d, "fraction", numerator % 20);
        set(d, "power", ticks > 0 ? produce * 20 / ticks : 0);
        set(d, CHARGE, num(d, CHARGE) + produce);
        if (module != 2) set(d, "credit", num(d, "credit") - produce);
    }
}
