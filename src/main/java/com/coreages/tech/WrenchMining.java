package com.coreages.tech;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.type.WallSkull;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/** Changes only the wrench's own enchantment while Paper processes a normal player dig. */
final class WrenchMining implements Listener {
    private final CoreagesTech plugin;
    private final SlimefunItem wrench;
    private final Map<UUID, Dig> digs = new HashMap<>();
    private final List<String> lore;
    private static final Set<Material> TARGETS = EnumSet.of(
            Material.GLASS, Material.GLASS_PANE, Material.TINTED_GLASS, Material.GLOWSTONE,
            Material.SEA_LANTERN, Material.REDSTONE_LAMP, Material.OCHRE_FROGLIGHT,
            Material.VERDANT_FROGLIGHT, Material.PEARLESCENT_FROGLIGHT, Material.BEACON);
    static {
        for (DyeColor color : DyeColor.values()) {
            TARGETS.add(Material.valueOf(color.name() + "_STAINED_GLASS"));
            TARGETS.add(Material.valueOf(color.name() + "_STAINED_GLASS_PANE"));
        }
    }

    private record Dig(Block block, ItemStack hand, boolean silk, BukkitTask timeout) {}

    WrenchMining(CoreagesTech plugin, SlimefunItem wrench) {
        this.plugin = plugin;
        this.wrench = wrench;
        this.lore = wrench.getItem().getItemMeta().getLore();
    }

    // Call after excluding registered Slimefun blocks. A cache miss alone does not prove a
    // recently loaded tile is vanilla. Do not force a synchronous database load on left click.
    static boolean isVanillaTarget(Block block) {
        if (!TARGETS.contains(block.getType()) && !Tag.SKULLS.isTagged(block.getType())
                && !(block.getBlockData() instanceof WallSkull)) return false;
        var chunk = Slimefun.getDatabaseManager().getBlockDataController().getChunkDataFromCache(block.getChunk());
        if (chunk == null || !chunk.isDataLoaded() || StorageCacheUtils.hasUniversalBlock(block.getLocation())) {
            return false;
        }
        return !(block.getState(false) instanceof TileState tile) || tile.getPersistentDataContainer().isEmpty();
    }

    private boolean isWrench(ItemStack stack) {
        return stack != null && SlimefunItem.getByItem(stack) == wrench;
    }

    private boolean refresh(ItemStack stack) {
        if (!isWrench(stack)) return false;
        var meta = stack.getItemMeta();
        boolean changed = meta.getEnchantLevel(Enchantment.SILK_TOUCH) != 1;
        if (changed) meta.addEnchant(Enchantment.SILK_TOUCH, 1, true);
        if (List.of(CoreagesTech.OLD_LORE).equals(meta.getLore())) {
            meta.setLore(lore);
            changed = true;
        }
        if (changed) stack.setItemMeta(meta);
        return changed;
    }

    private void refreshSlot(Player player, int slot) {
        var inventory = player.getInventory();
        var item = inventory.getItem(slot);
        if (refresh(item)) {
            // Publish the upgraded slot to the client as well. Never restore an earlier snapshot.
            inventory.setItem(slot, item);
        }
    }

    void refreshInventory(Player player) {
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) refreshSlot(player, slot);
    }

    void begin(Player player, Block block, boolean silk, boolean instant) {
        finish(player);
        refreshSlot(player, player.getInventory().getHeldItemSlot());
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!isWrench(hand)) return;
        if (!silk) hand.removeEnchantment(Enchantment.SILK_TOUCH);
        // An interrupted dig might never send FINISH or ABORT. Expire using its normal break time.
        long ticks = instant ? 1L : Math.clamp((long) Math.ceil(1.0 / block.getBreakSpeed(player)), 1L, 2400L) + 3;
        arm(player, block, hand, silk, ticks);
    }

    private void arm(Player player, Block block, ItemStack hand, boolean silk, long ticks) {
        var id = player.getUniqueId();
        var previous = digs.get(id);
        if (previous != null) previous.timeout.cancel();
        var timeout = Bukkit.getScheduler().runTaskLater(plugin, () -> finish(player), ticks);
        digs.put(id, new Dig(block, hand, silk, timeout));
    }

    private void finish(Player player) {
        var dig = digs.remove(player.getUniqueId());
        if (dig != null) {
            dig.timeout.cancel();
            // The native stack may have moved. Never put a saved stack back into a player slot.
            if (!dig.silk) refresh(dig.hand);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!isWrench(hand)) { finish(player); return; }
        Block block = event.getBlock();
        var dig = digs.get(player.getUniqueId());
        boolean allowed = dig != null && dig.block.equals(block) && dig.silk
                && isVanillaTarget(block) && StorageCacheUtils.getDataContainer(block.getLocation()) == null
                && !Slimefun.getIntegrations().isCustomBlock(block) && wrench.canUse(player, false);
        finish(player);
        refresh(hand);
        if (!allowed) hand.removeEnchantment(Enchantment.SILK_TOUCH);
        arm(player, block, hand, allowed, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDrops(BlockDropItemEvent event) {
        var dig = digs.get(event.getPlayer().getUniqueId());
        if (dig != null && dig.block.equals(event.getBlock())) finish(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamageDecision(BlockDamageEvent event) {
        if (event.isCancelled()) finish(event.getPlayer());
    }

    @EventHandler
    public void onAbort(BlockDamageAbortEvent event) {
        var dig = digs.get(event.getPlayer().getUniqueId());
        if (dig != null && dig.block.equals(event.getBlock())) finish(event.getPlayer());
    }

    @EventHandler
    public void onSlotChange(PlayerInventorySlotChangeEvent event) {
        if (!isWrench(event.getNewItemStack())) return;
        var player = event.getPlayer();
        var inventory = player.getInventory();
        int slot = event.getSlot();
        if (slot < 0 || slot >= inventory.getSize()) return;
        // Paper also reports changes made to the currently used tool. Keep its dig state intact.
        if (slot == inventory.getHeldItemSlot() && digs.containsKey(player.getUniqueId())) return;
        refreshSlot(player, slot);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGrindstone(PrepareGrindstoneEvent event) {
        var inventory = event.getInventory();
        if (isWrench(inventory.getUpperItem()) || isWrench(inventory.getLowerItem())) {
            event.setResult(null);
        }
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) { refreshInventory(event.getPlayer()); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { finish(event.getPlayer()); }
    @EventHandler public void onHeld(PlayerItemHeldEvent event) {
        finish(event.getPlayer());
        refreshSlot(event.getPlayer(), event.getNewSlot());
    }
    @EventHandler public void onSwap(PlayerSwapHandItemsEvent event) {
        finish(event.getPlayer());
        refresh(event.getMainHandItem());
        refresh(event.getOffHandItem());
    }
    @EventHandler public void onOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player) finish(player);
    }
    @EventHandler public void onDrop(PlayerDropItemEvent event) {
        finish(event.getPlayer());
        refresh(event.getItemDrop().getItemStack());
    }
    @EventHandler public void onDeath(PlayerDeathEvent event) {
        finish(event.getEntity());
        event.getDrops().forEach(this::refresh);
    }

    void close() {
        Bukkit.getOnlinePlayers().forEach(this::finish);
    }
}
