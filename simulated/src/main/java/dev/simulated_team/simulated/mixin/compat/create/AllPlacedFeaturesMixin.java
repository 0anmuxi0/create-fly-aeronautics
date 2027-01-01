package dev.simulated_team.simulated.mixin.compat.create;

import com.zurrtum.create.infrastructure.worldgen.AllPlacedFeatures;
import dev.simulated_team.simulated.Simulated;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Guards Create's ore-feature worldgen injection against an unpopulated {@code LevelStem} registry.
 *
 * <p>Create's {@code WorldOpenFlowsMixin} calls {@code AllPlacedFeatures.register(registryAccess)} while
 * {@code WorldOpenFlows.createLevelFromExistingSettings} is still building the world: at that point
 * {@code RegistryAccess.lookupOrThrow(Registries.LEVEL_STEM).getValue(key)} returns {@code null}, and
 * {@code addFeature} immediately dereferences it ({@code .generator()}), so creating a world from an
 * existing/preset configuration crashes with an NPE before the game even starts.</p>
 *
 * <p>Skipping the injection when the stem is absent keeps the world creatable; the biomes simply get
 * no Create ore features for that instant. Once the world exists the LevelStem registry is complete,
 * so normal world generation is unaffected. Only the crash path is changed — no Create behaviour is
 * altered when the registry is healthy.</p>
 */
@Mixin(value = AllPlacedFeatures.class, remap = false)
public class AllPlacedFeaturesMixin {

    @Inject(method = "addFeature", at = @At("HEAD"), cancellable = true, remap = false)
    private static void simulated$skipWhenLevelStemMissing(final RegistryAccess registries,
                                                           final ResourceKey<LevelStem> key,
                                                           final int step,
                                                           final List<Holder<PlacedFeature>> features,
                                                           final CallbackInfo ci) {
        if (registries.lookupOrThrow(Registries.LEVEL_STEM).getValue(key) == null) {
            Simulated.LOGGER.debug(
                    "[worldgen] skipping Create ore feature injection: LevelStem {} is not registered yet (early world creation)",
                    key);
            ci.cancel();
        }
    }
}
