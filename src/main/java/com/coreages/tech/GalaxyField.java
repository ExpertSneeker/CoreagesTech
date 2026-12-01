package com.coreages.tech;

import io.github.addoncommunity.galactifun.Galactifun;
import io.github.addoncommunity.galactifun.api.items.spacesuit.AdditionalSpaceProtection;
import io.github.addoncommunity.galactifun.api.items.spacesuit.SpaceSuitStat;
import io.github.thebusybiscuit.slimefun4.api.items.*;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.core.attributes.*;
import io.github.thebusybiscuit.slimefun4.core.handlers.ItemUseHandler;

import org.bukkit.*;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.tag.DamageTypeTags;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

final class GalaxyField extends SlimefunItem
        implements Rechargeable, Listener, AdditionalSpaceProtection {
    static final String ID = "COREAGES_GALAXY_FIELD";
    static final String[] MODULES = {
        "HEAT_RESISTANCE_UPGRADE", "COLD_RESISTANCE_UPGRADE", "RADIATION_RESISTANCE_UPGRADE"
    };
    private static final String[] LABELS = {"耐热", "抗寒", "抗辐射"};
    private static final int[] CAPS = {10, 6, 3};
    private final NamespacedKey modules;
    private final Set<UUID> protectedPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Integer> usedTicks = new HashMap<>();
    private final Map<UUID, Boolean> lowCharge = new HashMap<>();

    GalaxyField(CoreagesTech plugin, ItemGroup group, RecipeType recipe, ItemStack[] inputs) {
        super(group, stack(), recipe, inputs);
        enchantable = false;
        disenchantable = false;
        modules = new NamespacedKey(plugin, "field_modules");
        addItemHandler(
                (ItemUseHandler)
                        e -> {
                            Player p = e.getPlayer();
                            e.cancel();
                            if (!canUse(p, false)) return;
                            int slot =
                                    e.getHand() == EquipmentSlot.OFF_HAND
                                            ? 40
                                            : p.getInventory().getHeldItemSlot();
                            if (isItem(p.getInventory().getItem(slot)))
                                p.openInventory(new ModuleMenu(p, slot).inv);
                        });
        register(plugin);
        if (isDisabled()) return;
        var services = Bukkit.getServicesManager();
        services.register(AdditionalSpaceProtection.class, this, plugin, ServicePriority.Normal);
        services.register(
                AdditionalRadiationProtection.class,
                protectedPlayers::contains,
                plugin,
                ServicePriority.Normal);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    private static SlimefunItemStack stack() {
        var stack =
                new SlimefunItemStack(
                        ID,
                        Material.HEART_OF_THE_SEA,
                        "&d&l银河防护力场",
                        "&7主背包、快捷栏或副手携带即可供氧并抵挡粘液辐射",
                        "&7右键安装或取回宇航服模块：耐热 10、抗寒 6、抗辐射 3",
                        "&7与所穿宇航服逐项取较高抗性，优先使用力场供氧",
                        "&7容量 1,000,000 J；需要防护时耗电 20 J/s，普通地表待机",
                        "&7没有电力时防护失效；不能抵挡蜜蜂，不能隔着容器使用",
                        "&7银河力场装配仪合成 · 初始无模块，请先充电");
        stack.editMeta(
                m -> {
                    m.setMaxStackSize(1);
                    m.setDamageResistant(DamageTypeTags.IS_FIRE);
                });
        return stack;
    }

    public float getMaxItemCharge(ItemStack item) {
        return 1_000_000;
    }

    private int[] levels(ItemStack item) {
        int[] value =
                item.getItemMeta()
                        .getPersistentDataContainer()
                        .get(modules, PersistentDataType.INTEGER_ARRAY);
        if (value == null || value.length != 3) return new int[3];
        for (int i = 0; i < 3; i++) value[i] = Math.clamp(value[i], 0, CAPS[i]);
        return value;
    }

    private int find(Player p, boolean charged) {
        if (isDisabledIn(p.getWorld())) return -1;
        for (int n = 0; n <= 36; n++) {
            int slot = n == 36 ? 40 : n;
            ItemStack it = p.getInventory().getItem(slot);
            if (it != null
                    && it.getType() == Material.HEART_OF_THE_SEA
                    && isItem(it)
                    && (!charged || getItemCharge(it) >= 1)) return slot;
        }
        return -1;
    }

    public boolean suppliesOxygen(Player p) {
        return find(p, true) >= 0;
    }

    public int resistance(Player p, SpaceSuitStat stat) {
        int slot = find(p, true);
        if (slot < 0) return 0;
        int[] v = levels(p.getInventory().getItem(slot));
        if (stat.equals(SpaceSuitStat.HEAT_RESISTANCE)) return v[0];
        if (stat.equals(SpaceSuitStat.COLD_RESISTANCE)) return v[1];
        return stat.equals(SpaceSuitStat.RADIATION_RESISTANCE) ? v[2] : 0;
    }

    private boolean exposed(Player p) {
        var world = Galactifun.worldManager().getWorld(p.getWorld());
        if (world != null && world.atmosphere().requiresPersonalProtection(p)) return true;
        for (ItemStack it : p.getInventory()) {
            if (it == null || !it.hasItemMeta()) continue;
            var sf = SlimefunItem.getByItem(it);
            if (sf instanceof Radioactive && !sf.isDisabledIn(p.getWorld())) return true;
        }
        return false;
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            int slot = find(p, true);
            if (slot < 0 || p.isDead()) {
                protectedPlayers.remove(id);
                continue;
            }
            protectedPlayers.add(id);
            if (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE)
                continue;
            if (!exposed(p)) continue;
            if (usedTicks.merge(id, 1, Integer::sum) < 20) continue;
            usedTicks.put(id, 0);
            ItemStack it = p.getInventory().getItem(slot);
            float left = Math.max(0, getItemCharge(it) - 20);
            setItemCharge(it, left);
            p.getInventory().setItem(slot, it);
            if (left == 0) {
                protectedPlayers.remove(id);
                p.sendActionBar(net.kyori.adventure.text.Component.text("银河防护力场电量耗尽"));
            } else if (left < 100_000 && !Boolean.TRUE.equals(lowCharge.get(id))) {
                p.sendActionBar(net.kyori.adventure.text.Component.text("银河防护力场电量低于 10%"));
            }
            lowCharge.put(id, left < 100_000);
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        protectedPlayers.remove(id);
        lowCharge.remove(id);
        usedTicks.remove(id);
    }

    @EventHandler(ignoreCancelled = true)
    public void ground(EntityDamageEvent e) {
        if (e.getEntity() instanceof Item entity
                && isItem(entity.getItemStack())
                && (e.getCause() == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION
                        || e.getCause() == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION))
            e.setCancelled(true);
    }

    private boolean protectedIngredient(ItemStack stack) {
        var item = SlimefunItem.getByItem(stack);
        return item != null
                && Arrays.stream(FieldRecipes.values()).anyMatch(r -> r.id.equals(item.getId()));
    }

    private boolean used(Inventory inv, int n) {
        for (int i = 0; i < n; i++) if (protectedIngredient(inv.getItem(i))) return true;
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void anvil(PrepareAnvilEvent e) {
        if (used(e.getInventory(), 2)) e.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void grind(PrepareGrindstoneEvent e) {
        if (used(e.getInventory(), 2)) e.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void craft(PrepareItemCraftEvent e) {
        for (var item : e.getInventory().getMatrix())
            if (protectedIngredient(item)) {
                e.getInventory().setResult(null);
                return;
            }
    }

    final class ModuleMenu implements InventoryHolder {
        final int slot;
        final Inventory inv;

        ModuleMenu(Player p, int slot) {
            this.slot = slot;
            inv = Bukkit.createInventory(this, 9, "银河力场 · 模块");
            refresh(p);
        }

        public Inventory getInventory() {
            return inv;
        }

        void refresh(Player p) {
            int[] counts = levels(p.getInventory().getItem(slot));
            for (int i = 0; i < 3; i++) {
                ItemStack icon = SlimefunItem.getById(MODULES[i]).getItem().clone();
                int n = i;
                icon.editMeta(
                        m -> {
                            m.setDisplayName("§b" + LABELS[n] + " " + counts[n] + " / " + CAPS[n]);
                            m.setLore(List.of("§7左键从背包安装一个", "§7右键取回一个"));
                        });
                inv.setItem(2 + i * 2, icon);
            }
        }
    }

    @EventHandler
    public void drag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof ModuleMenu) e.setCancelled(true);
    }

    @EventHandler
    public void click(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof ModuleMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || !canUse(p, false)) return;
        int raw = e.getRawSlot();
        if (raw != 2 && raw != 4 && raw != 6) return;
        int i = (raw - 2) / 2;
        ItemStack field = p.getInventory().getItem(menu.slot);
        if (!isItem(field)) {
            p.closeInventory();
            return;
        }
        int[] count = levels(field);
        var module = SlimefunItem.getById(MODULES[i]);
        if (e.getClick() == ClickType.LEFT && count[i] < CAPS[i]) {
            int source = -1;
            for (int n = 0; n < 36; n++)
                if (module.isItem(p.getInventory().getItem(n))) {
                    source = n;
                    break;
                }
            if (source < 0) {
                p.sendMessage("§e背包里没有对应模块。");
                return;
            }
            var held = p.getInventory().getItem(source);
            p.getInventory()
                    .setItem(
                            source,
                            held.getAmount() == 1 ? null : held.asQuantity(held.getAmount() - 1));
            count[i]++;
        } else if (e.getClick() == ClickType.RIGHT && count[i] > 0) {
            ItemStack returned = module.getItem().asOne();
            if (!InventoryBatch.fits(p, List.of(returned))) {
                p.sendMessage("§e请先腾出背包空间。");
                return;
            }
            p.getInventory().addItem(returned);
            count[i]--;
        } else return;
        field.editMeta(
                m ->
                        m.getPersistentDataContainer()
                                .set(modules, PersistentDataType.INTEGER_ARRAY, count));
        p.getInventory().setItem(menu.slot, field);
        p.saveData();
        menu.refresh(p);
    }
}
