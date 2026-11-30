package com.coreages.tech;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Simulate the same storage-only inventory transaction before consuming real items. */
final class InventoryBatch {
    static boolean fits(Player p, List<ItemStack> outputs) {
        return fitsAfter(p, List.of(), outputs);
    }

    static boolean fitsAfter(Player p, List<ItemStack> inputs, List<ItemStack> outputs) {
        var slots = p.getInventory().getStorageContents().clone();
        for (int i = 0; i < slots.length; i++) if (slots[i] != null) slots[i] = slots[i].clone();
        for (var in : inputs) {
            int left = in.getAmount();
            for (int i = 0; i < slots.length && left > 0; i++)
                if (SeriesMachine.same(slots[i], in)) {
                    int n = Math.min(left, slots[i].getAmount());
                    left -= n;
                    slots[i].setAmount(slots[i].getAmount() - n);
                }
            if (left != 0) return false;
        }
        for (var out : outputs) {
            int left = out.getAmount();
            for (var s : slots)
                if (SeriesMachine.same(s, out)) {
                    int n = Math.min(left, s.getMaxStackSize() - s.getAmount());
                    s.setAmount(s.getAmount() + n);
                    left -= n;
                }
            for (int i = 0; i < slots.length && left > 0; i++)
                if (!SeriesMachine.present(slots[i])) {
                    int n = Math.min(left, out.getMaxStackSize());
                    slots[i] = out.asQuantity(n);
                    left -= n;
                }
            if (left != 0) return false;
        }
        return true;
    }
}
