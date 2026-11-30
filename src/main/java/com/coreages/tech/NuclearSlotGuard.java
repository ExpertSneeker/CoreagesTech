package com.coreages.tech;

import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;

import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;

import java.util.*;

final class NuclearSlotGuard implements Listener {
    private static final Set<Inventory> menus = Collections.newSetFromMap(new WeakHashMap<>());

    static void track(BlockMenu menu) {
        menus.add(menu.toInventory());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void click(InventoryClickEvent e) {
        var top = e.getView().getTopInventory();
        if (!menus.contains(top) || !(e.getWhoClicked() instanceof Player p)) return;
        boolean bulk =
                e.getAction() == InventoryAction.COLLECT_TO_CURSOR
                        || e.isShiftClick() && e.getClickedInventory() != top;
        if ((bulk || e.getRawSlot() == SeriesMachine.INPUT) && !BankMachine.hazmat(p))
            e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent e) {
        if (menus.contains(e.getView().getTopInventory())
                && e.getRawSlots().contains(SeriesMachine.INPUT)
                && e.getWhoClicked() instanceof Player p
                && !BankMachine.hazmat(p)) e.setCancelled(true);
    }
}
