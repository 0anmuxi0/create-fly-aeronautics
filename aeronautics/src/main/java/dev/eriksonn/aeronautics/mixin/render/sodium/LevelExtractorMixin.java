package dev.eriksonn.aeronautics.mixin.render.sodium;

import dev.ryanhcode.sable.mixinterface.sublevel_render.BlockEntityTransformsHolder;
import dev.ryanhcode.sable.mixinterface.sublevel_render.SubLevelBlockEntityRenderExtension;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelExtractor.class, priority = 900)
public abstract class LevelExtractorMixin {
    @Shadow
    @Final
    private LevelRenderer levelRenderer;

    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    // Sodium cancels the vanilla extraction at its head, skipping older Sable return hooks.
    @Inject(method = "extract", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target =
            "Lnet/minecraft/client/renderer/extract/LevelExtractor;extractVisibleBlockEntities(" +
                    "Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/state/level/LevelRenderState;)V"))
    private void aeronautics$extractSableBlockEntities(final DeltaTracker deltaTracker, final Camera camera,
                                                       final float partialTick, final CallbackInfo ci) {
        if (!((Object) this instanceof SubLevelBlockEntityRenderExtension extractor)
                || !((Object) this.levelRenderer instanceof BlockEntityTransformsHolder transformsHolder)) {
            return;
        }

        // Match states from this extraction, not any transforms left behind by the preceding frame.
        final var transforms = transformsHolder.sable$getBlockEntityTransforms();
        for (final var state : this.levelRenderState.blockEntityRenderStates) {
            if (transforms.containsKey(state)) {
                return;
            }
        }

        // Sable owns the transform and the scoped EntityCulling bypass for sublevel entities.
        extractor.sable$extractSubLevelBlockEntities(camera, partialTick, this.levelRenderState);
    }
}
