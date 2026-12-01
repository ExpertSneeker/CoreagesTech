package com.coreages.tech;

import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.tag.DamageTypeTags;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class NuclearElytra extends SlimefunItem implements Listener {
    private final Map<UUID, Firework> rockets = new HashMap<>();
    private final Map<UUID, Boolean> jump = new HashMap<>();
    private final Set<String> disabledWorlds;
    private final boolean sound;

    NuclearElytra(CoreagesTech plugin, ItemGroup group) {
        super(group, stack(), RecipeType.NULL, new ItemStack[9]);
        setHidden(true);
        enchantable = false;
        disenchantable = false;
        register(plugin);
        disabledWorlds = Set.copyOf(plugin.getConfig().getStringList("elytra.disabled-worlds"));
        sound = plugin.getConfig().getBoolean("elytra.launch-sound", true);
        if (isDisabled() || !plugin.getConfig().getBoolean("elytra.enabled", true)) return;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private static SlimefunItemStack stack() {
        var stack =
                new SlimefunItemStack(
                        "COREAGES_NUCLEAR_ELYTRA",
                        Material.ELYTRA,
                        "&c&l核动力鞘翅",
                        "&7远古级 · 装备箱限定",
                        "&f起飞展开后先松开空格，再按住持续推进",
                        "&f速度等同烟花火箭，松开即停，无需燃料",
                        "&7无法破坏，不怕火与岩浆",
                        "&7不可合成，可在道具回收兑换远古碎片");
        stack.editMeta(
                meta -> {
                    meta.setUnbreakable(true);
                    meta.setDamageResistant(DamageTypeTags.IS_FIRE);
                    meta.addEnchant(Enchantment.PROTECTION, 4, true);
                    meta.addEnchant(Enchantment.FEATHER_FALLING, 4, true);
                });
        return stack;
    }

    private boolean equipped(Player p) {
        return p.isGliding()
                && !p.isDead()
                && !p.isInWater()
                && !disabledWorlds.contains(p.getWorld().getName())
                && !isDisabledIn(p.getWorld())
                && isItem(p.getInventory().getChestplate());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void glide(EntityToggleGlideEvent e) {
        if (e.getEntity() instanceof Player p) {
            stop(p);
            if (e.isGliding()) jump.put(p.getUniqueId(), p.getCurrentInput().isJump());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void input(PlayerInputEvent e) {
        Player p = e.getPlayer();
        if (!equipped(p)) {
            stop(p);
            return;
        }
        boolean pressed = e.getInput().isJump();
        Boolean previous = jump.put(p.getUniqueId(), pressed);
        if (!pressed) removeRocket(p.getUniqueId());
        else if (Boolean.FALSE.equals(previous) && !rockets.containsKey(p.getUniqueId())) {
            Firework firework = p.fireworkBoost(new ItemStack(Material.FIREWORK_ROCKET));
            if (firework != null) {
                firework.setSilent(!sound);
                firework.setPersistent(false);
                firework.setMaxLife(1200);
                rockets.put(p.getUniqueId(), firework);
            }
        }
    }

    private void tick() {
        // Some glide starts or equipment swaps do not emit a new input packet.
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            if (equipped(player)) jump.putIfAbsent(id, player.getCurrentInput().isJump());
            else if (jump.containsKey(id)) stop(player);
        }
        for (UUID id : Set.copyOf(rockets.keySet())) {
            Player p = Bukkit.getPlayer(id);
            Firework rocket = rockets.get(id);
            if (p == null || !equipped(p) || !p.getCurrentInput().isJump() || !rocket.isValid()) {
                removeRocket(id);
                jump.remove(id);
            } else if (rocket.getLife() >= 800) {
                rocket.setLife(1);
            }
        }
    }

    private void removeRocket(UUID id) {
        Firework rocket = rockets.remove(id);
        if (rocket != null) rocket.remove();
    }

    private void stop(Player p) {
        jump.remove(p.getUniqueId());
        removeRocket(p.getUniqueId());
    }

    void close() {
        rockets.values().forEach(Firework::remove);
        rockets.clear();
        jump.clear();
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        stop(e.getPlayer());
    }

    @EventHandler
    public void die(PlayerDeathEvent e) {
        stop(e.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent e) {
        stop(e.getPlayer());
    }

    private boolean recipeLookup(String buffer) {
        String command =
                buffer.split(" ", 2)[0].replaceFirst("^/", "").toLowerCase(java.util.Locale.ROOT);
        return Set.of(
                        "sfc",
                        "sfcalc",
                        "sfcalc:sfc",
                        "sfcalc:sfcalc",
                        "sfr",
                        "slimefunrecipe",
                        "slimefunrecipe:sfr",
                        "slimefunrecipe:slimefunrecipe")
                .contains(command);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void recipeCompletion(org.bukkit.event.server.TabCompleteEvent e) {
        if (recipeLookup(e.getBuffer()))
            e.setCompletions(
                    e.getCompletions().stream()
                            .filter(id -> !getId().equalsIgnoreCase(id))
                            .toList());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void recipeLookup(org.bukkit.event.player.PlayerCommandPreprocessEvent e) {
        if (recipeLookup(e.getMessage())
                && java.util.Arrays.stream(e.getMessage().split(" +"))
                        .anyMatch(getId()::equalsIgnoreCase)) {
            e.setCancelled(true);
            e.getPlayer().sendMessage("§7没有可查询的配方。");
        }
    }

    private boolean containsInput(Inventory inv, int inputs) {
        for (int slot = 0; slot < inputs; slot++) if (isItem(inv.getItem(slot))) return true;
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void anvil(PrepareAnvilEvent e) {
        if (containsInput(e.getInventory(), 2)) e.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void grind(PrepareGrindstoneEvent e) {
        if (containsInput(e.getInventory(), 2)) e.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void smith(PrepareSmithingEvent e) {
        if (containsInput(e.getInventory(), 3)) e.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void craft(PrepareItemCraftEvent e) {
        for (ItemStack stack : e.getInventory().getMatrix())
            if (isItem(stack)) {
                e.getInventory().setResult(null);
                return;
            }
    }
}
