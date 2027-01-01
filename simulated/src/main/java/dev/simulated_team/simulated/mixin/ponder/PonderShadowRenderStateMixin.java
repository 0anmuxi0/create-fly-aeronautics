package dev.simulated_team.simulated.mixin.ponder;

import dev.simulated_team.simulated.mixin_interface.ponder.PonderShadowState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Platform shadow fade.
 *
 * <p>26.3 moved the {@code 0x66000000} constant (pure black at 0x66 alpha) from
 * {@code SceneRenderer.renderScene} into the internal record's {@code addBlackVertex},
 * so the injection point moved with it; the fade factor is written by {@link PonderUIMixin}.
 * {@link PonderShadowState#fade}。
 */
@Mixin(targets = "com.zurrtum.create.client.ponder.foundation.render.SceneRenderer$ShadowRenderState")
public class PonderShadowRenderStateMixin {

    @ModifyConstant(method = "addBlackVertex", constant = @Constant(intValue = 0x66_000000))
    private static int simulated$shadowFade(final int constant) {
        final int alpha = (int) ((constant >>> 24) * PonderShadowState.fade);
        return (alpha << 24) | (constant & 0x00FFFFFF);
    }
}
