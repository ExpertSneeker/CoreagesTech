package com.coreages.tech;

import me.mcdcs.dreambind.Api.DItem;
import org.bukkit.inventory.ItemStack;

/** Loaded only when the optional DreamBind plugin is enabled. */
final class ElytraBinding {
    private ElytraBinding() {}

    static boolean alreadyBound(ItemStack stack) {
        // isBind also recognizes incomplete ownership markers that getOwner cannot resolve.
        DItem binding = new DItem(stack);
        return binding.isBind() || binding.getOwner() != null;
    }
}
