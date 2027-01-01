package dev.simulated_team.simulated.mixin.handle;

import dev.simulated_team.simulated.content.blocks.handle.PlayerHoldingHandleRenderer;
import dev.simulated_team.simulated.mixinterface.handle.AvatarRenderStateHoldExtension;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.2 extraction-based fix for the dedicated two-arms-up handle pose. The holding flag
 * is stamped onto the render state during extraction (entity directly at hand), and
 * HumanoidModelMixin reads it back during setupAnim in the submit phase.
 *
 * <p>AvatarRenderer.extractRenderState(Avatar, AvatarRenderState, float) is the
 * erasure of the generic extractRenderState(AvatarlikeEntity, ...) overload.</p>
 */
@Mixin(AvatarRenderer.class)
public class AvatarRendererMixin {

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void simulated$stampHandlePose(final Avatar entity, final AvatarRenderState state, final float partialTicks, final CallbackInfo ci) {
        final boolean holding = entity instanceof final Player player
                && PlayerHoldingHandleRenderer.isHolding(player.getUUID());
        ((AvatarRenderStateHoldExtension) state).simulated$setHoldingHandle(holding);
    }
}
