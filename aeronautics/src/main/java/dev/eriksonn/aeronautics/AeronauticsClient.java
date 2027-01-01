package dev.eriksonn.aeronautics;

import com.zurrtum.create.client.AllBlockEntityBehaviours;
import com.zurrtum.create.client.content.kinetics.base.SingleAxisRotatingVisual;
import com.zurrtum.create.client.AllModels;
import com.zurrtum.create.client.infrastructure.model.CTModel;
import com.zurrtum.create.client.foundation.block.connected.SimpleCTBehaviour;
import com.zurrtum.create.client.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.audio.KineticAudioBehaviour;
import com.zurrtum.create.client.foundation.item.ItemDescription;
import dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.effect.ClientBalloonEffectRenderer;
import dev.eriksonn.aeronautics.content.ponder.AeroPonderPlugin;
import dev.eriksonn.aeronautics.content.blocks.mounted_potato_cannon.MountedPotatoCannonVisual;
import dev.eriksonn.aeronautics.content.blocks.propeller.bearing.gyroscopic_propeller_bearing.GyroscopicPropellerBearingVisual;
import dev.eriksonn.aeronautics.content.blocks.propeller.bearing.propeller_bearing.PropellerThrustDirectionClientBehaviour;
import dev.eriksonn.aeronautics.content.blocks.propeller.bearing.propeller_bearing.PropellerBearingVisual;
import dev.eriksonn.aeronautics.content.blocks.propeller.small.andesite.AndesitePropellerVisual;
import dev.eriksonn.aeronautics.content.blocks.propeller.small.wooden.WoodenPropellerVisual;
import dev.eriksonn.aeronautics.index.AeroClickInteractions;
import dev.eriksonn.aeronautics.index.AeroBlockEntityTypes;
import dev.eriksonn.aeronautics.index.AeroBlocks;
import dev.eriksonn.aeronautics.index.AeroSpriteShift;
import dev.eriksonn.aeronautics.index.AeroPartialModels;
import dev.eriksonn.aeronautics.index.client.AeroClientRegistries;
import dev.eriksonn.aeronautics.index.client.AeroRenderTypes;
import dev.eriksonn.aeronautics.index.client.AeroSituationalMusic;
import com.zurrtum.create.client.ponder.foundation.PonderIndex;
import dev.simulated_team.simulated.compat.create.LegacyCustomKineticTooltipBehaviour;
import dev.simulated_team.simulated.compat.create.LegacyItemTooltips;
import dev.simulated_team.simulated.compat.create.LegacyScrollValueClientBehaviour;
import dev.simulated_team.simulated.compat.create.LegacyTooltipBehaviour;
import dev.simulated_team.simulated.compat.create.SableSubLevelRendererCompat;

public class AeronauticsClient {
    public static void init() {
        dev.eriksonn.aeronautics.compat.flywheel.FlywheelCompat.initWhitelist();
        AeroRenderTypes.init();
        ClientBalloonEffectRenderer.init();
        registerCTBehaviours();
        registerBlockEntityBehaviours();
        registerVisuals();
        registerSableImmediateRenderers();

        AeroBlocks.DYED_ENVELOPE_BLOCKS.forEach(block ->
                ItemDescription.useKey(block, "block.aeronautics.white_envelope"));
        AeroBlocks.ENVELOPE_ENCASED_SHAFTS.forEach(block ->
                ItemDescription.useKey(block, "block.aeronautics.white_envelope_encased_shaft"));

        LegacyItemTooltips.register(Aeronautics.getRegistrate());

        PonderIndex.addPlugin(new AeroPonderPlugin());

        AeroClientRegistries.init();
        AeroPartialModels.init();
        AeroSituationalMusic.init();
        AeroClickInteractions.init();
    }

    /**
     * Hooks Create-style connected textures (CT) onto levitite blocks.
     * Uses Create 26.2's generic mechanism: AllModels.register stores the
     * (BlockState, UnbakedRoot) -> UnbakedRoot factory in a static ALL map, and Create's
     * BlockStateModelLoaderMixin looks that map up by Block during model loading and wraps
     * the unbaked model (works for any mod's blocks). After wrapping in CTModel, the
     * force_translucent property of the underlying cube_all model is preserved as-is.
     */
    private static void registerCTBehaviours() {
        AllModels.register(AeroBlocks.LEVITITE.get(), CTModel.of(new SimpleCTBehaviour(AeroSpriteShift.LEVITITE)));
        AllModels.register(AeroBlocks.PEARLESCENT_LEVITITE.get(),
                CTModel.of(new SimpleCTBehaviour(AeroSpriteShift.PEARLESCENT_LEVITITE)));
    }

    private static void registerSableImmediateRenderers() {
        SableSubLevelRendererCompat.registerLegacyRenderers(
                Aeronautics.LOGGER,
                AeroBlockEntityTypes.HOT_AIR_BURNER.get(),
                AeroBlockEntityTypes.STEAM_VENT.get(),
                AeroBlockEntityTypes.PROPELLER_BEARING.get(),
                AeroBlockEntityTypes.GYROSCOPIC_PROPELLER_BEARING.get(),
                AeroBlockEntityTypes.SMART_PROPELLER.get(),
                AeroBlockEntityTypes.ANDESITE_PROPELLER.get(),
                AeroBlockEntityTypes.WOODEN_PROPELLER.get(),
                AeroBlockEntityTypes.MOUNTED_POTATO_CANNON.get()
        );
    }

    private static void registerBlockEntityBehaviours() {
        AllBlockEntityBehaviours.add(AeroBlockEntityTypes.STEAM_VENT.get(), LegacyTooltipBehaviour::new, LegacyScrollValueClientBehaviour::new);
        AllBlockEntityBehaviours.add(AeroBlockEntityTypes.HOT_AIR_BURNER.get(), LegacyTooltipBehaviour::new, LegacyScrollValueClientBehaviour::new);
        AllBlockEntityBehaviours.add(AeroBlockEntityTypes.PROPELLER_BEARING.get(), LegacyCustomKineticTooltipBehaviour::new,
                KineticAudioBehaviour::new, PropellerThrustDirectionClientBehaviour::new);
        AllBlockEntityBehaviours.add(AeroBlockEntityTypes.GYROSCOPIC_PROPELLER_BEARING.get(), LegacyCustomKineticTooltipBehaviour::new,
                KineticAudioBehaviour::new, PropellerThrustDirectionClientBehaviour::new);
        AllBlockEntityBehaviours.add(AeroBlockEntityTypes.ENVELOPE_ENCASED_SHAFT.get(), LegacyCustomKineticTooltipBehaviour::new,
                KineticAudioBehaviour::new);
        AllBlockEntityBehaviours.add(AeroBlockEntityTypes.ANDESITE_PROPELLER.get(), LegacyCustomKineticTooltipBehaviour::new,
                KineticAudioBehaviour::new);
        AllBlockEntityBehaviours.add(AeroBlockEntityTypes.WOODEN_PROPELLER.get(), LegacyCustomKineticTooltipBehaviour::new,
                KineticAudioBehaviour::new);
        AllBlockEntityBehaviours.add(AeroBlockEntityTypes.SMART_PROPELLER.get(), LegacyCustomKineticTooltipBehaviour::new,
                KineticAudioBehaviour::new);
        AllBlockEntityBehaviours.add(AeroBlockEntityTypes.MOUNTED_POTATO_CANNON.get(), LegacyCustomKineticTooltipBehaviour::new,
                KineticAudioBehaviour::new);
    }

    private static void registerVisuals() {
        SimpleBlockEntityVisualizer.builder(AeroBlockEntityTypes.PROPELLER_BEARING.get()).factory(PropellerBearingVisual::new).apply();
        SimpleBlockEntityVisualizer.builder(AeroBlockEntityTypes.GYROSCOPIC_PROPELLER_BEARING.get()).factory(GyroscopicPropellerBearingVisual::new).apply();
        SimpleBlockEntityVisualizer.builder(AeroBlockEntityTypes.ENVELOPE_ENCASED_SHAFT.get()).factory(SingleAxisRotatingVisual::shaft).apply();
        SimpleBlockEntityVisualizer.builder(AeroBlockEntityTypes.ANDESITE_PROPELLER.get()).factory(AndesitePropellerVisual::new).apply();
        SimpleBlockEntityVisualizer.builder(AeroBlockEntityTypes.WOODEN_PROPELLER.get()).factory(WoodenPropellerVisual::new).apply();
        SimpleBlockEntityVisualizer.builder(AeroBlockEntityTypes.MOUNTED_POTATO_CANNON.get()).factory(MountedPotatoCannonVisual::new).apply();
    }
}
