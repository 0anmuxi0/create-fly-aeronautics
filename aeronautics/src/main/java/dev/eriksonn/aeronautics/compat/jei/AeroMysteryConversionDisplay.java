package dev.eriksonn.aeronautics.compat.jei;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * A single "mystery conversion" entry (input -> output) as shown by recipe viewers.
 *
 * <p>The input is an {@link Ingredient} rather than a plain {@code Item} so that an entry can
 * describe a whole tag — the Cloud Skipper conversion is "any disc in {@code #c:music_discs}",
 * not one representative disc. The same record backs every recipe-viewer integration so the
 * three conversions only ever exist in one place.</p>
 */
public record AeroMysteryConversionDisplay(Identifier id, Ingredient input, ItemStack output) {
}
