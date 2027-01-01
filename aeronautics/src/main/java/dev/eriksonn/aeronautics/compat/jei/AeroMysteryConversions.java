package dev.eriksonn.aeronautics.compat.jei;

import dev.eriksonn.aeronautics.Aeronautics;
import dev.eriksonn.aeronautics.fabric.FabricAeroFluids;
import dev.eriksonn.aeronautics.index.AeroItems;
import dev.eriksonn.aeronautics.index.AeroTags;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.List;
import java.util.Optional;

/**
 * Data for the aeronautics "mystery conversions" that the 1.21.1 {@code AeroJEI} used to register.
 *
 * <p>The three conversions are split across two recipe-viewer pages, because Create's mysterious
 * conversion page can only express a single-item input while the disc conversion needs a tag:</p>
 *
 * <ul>
 *   <li>the two levitite conversions (blend bucket -> levitite / pearlescent levitite) are
 *       registered into Create's own {@code create:mystery_conversion} page from
 *       {@link AeronauticsJEI#registerRecipes};</li>
 *   <li>the tag-driven disc conversion (any {@code #c:music_discs} disc, cloud skipper excluded ->
 *       cloud skipper) stays in aeronautics' own category, see {@link #getAll()}.</li>
 * </ul>
 */
public final class AeroMysteryConversions {
	private AeroMysteryConversions() {
	}

	/**
	 * The levitite blend bucket item, i.e. {@code aeronautics:levitite_blend_bucket}.
	 *
	 * <p>1.21.1 read it off {@code AeroFluidsNeoForge.LEVITITE_BLEND.getBucket()}. Registrate's
	 * {@code FluidBuilder.create()} defaults to {@code defaultBucket()} and registers
	 * {@code <fluid>_bucket} on build, so the Fabric fluid entry exposes the same bucket even though
	 * {@code FabricAeroFluids} never calls {@code .bucket()} explicitly.</p>
	 */
	public static Optional<Item> levititeBlendBucket() {
		final Optional<Item> bucket = FabricAeroFluids.LEVITITE_BLEND.getBucket();
		if (bucket.isEmpty()) {
			Aeronautics.LOGGER.warn("[jei] levitite_blend has no bucket item; "
					+ "the two levitite mystery conversions will not be listed in recipe viewers");
		}
		return bucket;
	}

	/**
	 * The conversions shown on aeronautics' own recipe-viewer page. Only the tag-driven one lives
	 * here; see the class comment for why.
	 */
	public static List<AeroMysteryConversionDisplay> getAll() {
		final Optional<HolderSet.Named<Item>> convertsToCloudSkipper = convertsToCloudSkipper();
		if (convertsToCloudSkipper.isEmpty()) {
			Aeronautics.LOGGER.warn("[jei] tag #aeronautics:converts_to_cloud_skipper is not bound; "
					+ "the cloud skipper mystery conversion will not be listed in recipe viewers");
			return List.of();
		}

		return List.of(new AeroMysteryConversionDisplay(
				Aeronautics.path("conversion_music_disc_cloud_skipper"),
				Ingredient.of(convertsToCloudSkipper.get()),
				AeroItems.MUSIC_DISC_CLOUD_SKIPPER.asStack()));
	}

	/**
	 * JEI loads recipes after registries have been frozen and the server has synchronized its tags.
	 * Read the bound tag from the item registry instead of requesting a bootstrap write lookup.
	 */
	private static Optional<HolderSet.Named<Item>> convertsToCloudSkipper() {
		return BuiltInRegistries.ITEM.get(AeroTags.ItemTags.CONVERTS_TO_CLOUD_SKIPPER);
	}
}
