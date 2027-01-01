package dev.eriksonn.aeronautics.compat.jei;

import com.zurrtum.create.client.compat.jei.JeiClientPlugin;
import com.zurrtum.create.client.compat.jei.display.MysteriousItemConversionDisplay;
import dev.eriksonn.aeronautics.Aeronautics;
import dev.eriksonn.aeronautics.index.AeroBlocks;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

import java.util.List;
import java.util.Optional;

/**
 * JEI plugin for the aeronautics module (client only).
 *
 * <p>The 1.21.1 build registered three mystery conversions from {@code AeroJEI}; the class was lost
 * during the 26.2 port. They now land on two pages:</p>
 *
 * <ul>
 *   <li>the two levitite conversions go into Create's own {@code create:mystery_conversion} page,
 *       next to Create's blaze burner / haunted bell entries — their input is a single item, which
 *       is exactly what Create's display record supports;</li>
 *   <li>the tag-driven disc conversion goes into aeronautics' own category (see
 *       {@link AeroMysteryConversions}), because a tag cannot be expressed by Create's
 *       single-item display.</li>
 * </ul>
 *
 * <p>Registered through the {@code jei_mod_plugin} entrypoint in {@code fabric.mod.json} plus the
 * {@link JeiPlugin} marker, matching how the simulated module is wired in this repository. JEI's
 * Fabric loader only reads the entrypoint; the annotation is kept for consistency.</p>
 */
@JeiPlugin
public final class AeronauticsJEI implements IModPlugin {
	private static final Identifier ID = Aeronautics.path("jei_plugin");

	@Override
	public Identifier getPluginUid() {
		return ID;
	}

	@Override
	public void registerCategories(final IRecipeCategoryRegistration registration) {
		registration.addRecipeCategories(new AeroMysteryConversionCategory());
	}

	@Override
	public void registerRecipes(final IRecipeRegistration registration) {
		registration.addRecipes(AeroMysteryConversionCategory.TYPE, AeroMysteryConversions.getAll());
		registerLevititeConversions(registration);
	}

	/**
	 * Adds the bucket -> levitite conversions to Create's mysterious conversion page.
	 *
	 * <p>Only the input/output items are handed over; Create's own category keeps drawing the page,
	 * so the entries look exactly like Create's blaze burner / haunted bell ones.</p>
	 */
	private static void registerLevititeConversions(final IRecipeRegistration registration) {
		final Optional<Item> blendBucket = AeroMysteryConversions.levititeBlendBucket();
		if (blendBucket.isEmpty()) {
			return;
		}

		final Item bucket = blendBucket.get();
		registration.addRecipes(JeiClientPlugin.MYSTERY_CONVERSION, List.of(
				new MysteriousItemConversionDisplay(
						Aeronautics.path("conversion_levitite"),
						bucket,
						AeroBlocks.LEVITITE.asItem()),
				new MysteriousItemConversionDisplay(
						Aeronautics.path("conversion_pearlescent_levitite"),
						bucket,
						AeroBlocks.PEARLESCENT_LEVITITE.asItem())));
	}
}
