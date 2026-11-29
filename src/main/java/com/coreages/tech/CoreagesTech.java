package com.coreages.tech;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import io.github.thebusybiscuit.slimefun4.api.SlimefunAddon;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.api.researches.Research;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Skull;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class CoreagesTech extends JavaPlugin implements SlimefunAddon, Listener {
    private static final String EXPERT_SNEEKER_SKIN =
            "827c58ef9f9ce46745c55cdd6cfc3134107075bfc9fab3b1188a1c5711273f8";

    private final Map<UUID, Long> lastUse = new HashMap<>();
    static final String OLD_LORE = "§7左键粘液机器、货运、电容、网络节点：立即拆下（与徒手挖掉相同）";
    private SlimefunItem wrench;
    private WrenchMining mining;
    private long cooldownNanos;
    private boolean requireSneak;
    private boolean onlyHeads;
    private Set<String> blacklist;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        var config = getConfig().getConfigurationSection("wrench");
        var id = config.getString("id", "COREAGES_WRENCH");
        var material = Material.matchMaterial(config.getString("material", "BLAZE_ROD"));
        if (material == null || !Set.of(Material.BLAZE_ROD, Material.STICK,
                Material.BRICK, Material.PRISMARINE_SHARD).contains(material)) {
            throw new IllegalArgumentException("wrench.material 需使用 README 列出的无右键用途材料");
        }
        long cooldownMs = config.getLong("cooldown-ms");
        if (cooldownMs < 1 || !id.matches("[A-Z][A-Z0-9_]*") || SlimefunItem.getById(id) != null) {
            throw new IllegalArgumentException("请检查 wrench.id 是否有效且唯一，cooldown-ms 须大于零");
        }
        cooldownNanos = TimeUnit.MILLISECONDS.toNanos(cooldownMs);
        requireSneak = config.getBoolean("require-sneak");
        onlyHeads = config.getBoolean("only-heads");
        blacklist = Set.copyOf(config.getStringList("blacklist"));

        var group = new ItemGroup(new NamespacedKey(this, "tech"), new SlimefunItemStack(
                "COREAGES_TECH_ICON", EXPERT_SNEEKER_SKIN, "&6远古科技"));
        List<String> lore = config.getStringList("lore");
        if (lore.equals(List.of(OLD_LORE.replace('§', '&')))) {
            lore = getConfig().getDefaults().getStringList("wrench.lore");
            config.set("lore", lore);
            saveConfig();
        }
        var stack = new SlimefunItemStack(id, material, config.getString("name"), lore.toArray(String[]::new));
        var meta = stack.getItemMeta();
        meta.setMaxStackSize(1);
        meta.addEnchant(Enchantment.SILK_TOUCH, 1, true);
        stack.setItemMeta(meta);
        var parts = WrenchParts.register(this, group);
        wrench = new WrenchItem(group, stack, parts.assembly());
        wrench.register(this);
        if (wrench.isDisabled()) {
            getLogger().info("远古扳手已由 Slimefun Items.yml 禁用");
            return;
        }
        var research = new Research(new NamespacedKey(this, "wrench"), 26032901, "远古扳手", 10);
        research.addItems(wrench, parts.jaws(), parts.drive(), parts.focus());
        research.register();
        mining = new WrenchMining(this, wrench);
        getServer().getPluginManager().registerEvents(mining, this);
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.getOnlinePlayers().forEach(mining::refreshInventory);
        getLogger().info("远古科技已启用，已注册 " + id);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(BlockDamageEvent event) {
        Player player = event.getPlayer();
        if (SlimefunItem.getByItem(event.getItemInHand()) != wrench) return;
        Block block = event.getBlock();
        boolean useSilk = false;
        boolean accelerate = false;
        if ((!requireSneak || player.isSneaking()) && !Slimefun.getIntegrations().isCustomBlock(block)) {
            var data = StorageCacheUtils.getDataContainer(block.getLocation());
            boolean vanilla = data == null && WrenchMining.isVanillaTarget(block);
            boolean target = vanilla || (data != null && !blacklist.contains(data.getSfId())
                    && (!onlyHeads || block.getState(false) instanceof Skull));
            if (target && wrench.canUse(player, true)) {
                useSilk = vanilla;
                long now = System.nanoTime();
                Long previous = lastUse.get(player.getUniqueId());
                if (previous == null || now - previous >= cooldownNanos) {
                    lastUse.put(player.getUniqueId(), now);
                    accelerate = true;
                }
            }
        }
        mining.begin(player, block, useSilk, accelerate);
        if (accelerate) event.setInstaBreak(true);
    }

    @Override
    public void onDisable() {
        if (mining != null) mining.close();
    }

    @EventHandler(ignoreCancelled = true)
    public void onFuelBurn(FurnaceBurnEvent event) {
        if (SlimefunItem.getByItem(event.getFuel()) == wrench) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastUse.remove(event.getPlayer().getUniqueId());
    }

    @Override
    public JavaPlugin getJavaPlugin() {
        return this;
    }

    @Override
    public String getBugTrackerURL() {
        return null;
    }

    private static final class WrenchItem extends SlimefunItem {
        WrenchItem(ItemGroup group, SlimefunItemStack stack, ItemStack[] recipe) {
            super(group, stack, RecipeType.ENHANCED_CRAFTING_TABLE, recipe);
            enchantable = false;
            disenchantable = false;
        }
    }
}
