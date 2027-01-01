package dev.simulated_team.simulated.mixin.handle;

import dev.simulated_team.simulated.content.blocks.handle.PlayerHoldingHandleRenderer;
import dev.simulated_team.simulated.mixinterface.handle.AvatarRenderStateHoldExtension;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies the dedicated two-arms-up handle pose in the submit phase. The holding flag was
 * stamped onto the AvatarRenderState during extraction (AvatarRendererMixin), so no
 * level/entity lookup is needed here - submit-phase level lookups were unreliable and
 * produced the wrong pose.
 */
@Mixin(HumanoidModel.class)
public class HumanoidModelMixin<T extends HumanoidRenderState> {

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("RETURN"))
    private void simulated$afterSetupAnim(final T renderState, final CallbackInfo callbackInfo) {
        if (!(renderState instanceof final AvatarRenderState avatarRenderState)) {
            return;
        }
        if (((AvatarRenderStateHoldExtension) avatarRenderState).simulated$isHoldingHandle()) {
            PlayerHoldingHandleRenderer.setHangingPose((HumanoidModel<?>) (Object) this);
        }
    }
}
