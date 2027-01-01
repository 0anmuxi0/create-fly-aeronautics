package dev.simulated_team.simulated.mixin.ponder;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.catnip.animation.LerpedFloat;
import com.zurrtum.create.client.ponder.foundation.PonderScene;
import com.zurrtum.create.client.ponder.foundation.render.SceneRenderer;
import dev.simulated_team.simulated.mixin_interface.ponder.PonderSceneExtension;
import dev.simulated_team.simulated.mixin_interface.ponder.PonderShadowState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Platform shadow offset and fade.
 *
 * <p>26.3 changes:
 * <ul>
 *   <li>{@code SceneRenderer.renderScene} is now
 *       {@code (Minecraft, SubmitNodeCollector, PoseStack, PonderScene, float, int, int, double, LerpedFloat)}，
 *       the injection handler must declare parameters matching that signature;</li>
 *   <li>{@code UIRenderHelper.flipForGuiRender} no longer exists; the shadow is now composed of
 *       {@code pushPose(); scale(1, -1, 1); translate(...)},
 *       with the offset injection on {@code PoseStack.scale(FFF)} (still before the Y flip);</li>
 *   <li>the {@code 0x66000000} constant moved to {@code SceneRenderer$ShadowRenderState.addBlackVertex},
 *       handled by {@link PonderShadowRenderStateMixin}; this mixin only computes and stores the fade factor.</li>
 * </ul>
 */
@Mixin(SceneRenderer.class)
public class PonderUIMixin {

    @Unique
    private static void simulated$capture(final PonderScene scene, final float partialTicks) {
        PonderShadowState.fade = ((PonderSceneExtension) scene)
                .simulated$getBasePlateAnimationTimer(partialTicks);
    }

    @Inject(method = "renderScene", at = @At("HEAD"))
    private static void simulated$shadowFade(final Minecraft minecraft, final SubmitNodeCollector collector,
                                             final PoseStack poseStack, final PonderScene scene,
                                             final float partialTicks, final int width, final int height,
                                             final double slide, final LerpedFloat finishingFlash,
                                             final CallbackInfo ci) {
        simulated$capture(scene, partialTicks);
    }

    @Inject(method = "renderScene", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V", ordinal = 0))
    private static void simulated$shadowTranslate(final Minecraft minecraft, final SubmitNodeCollector collector,
                                                  final PoseStack poseStack, final PonderScene scene,
                                                  final float partialTicks, final int width, final int height,
                                                  final double slide, final LerpedFloat finishingFlash,
                                                  final CallbackInfo ci) {
        simulated$capture(scene, partialTicks);
        final Vec3 offset = ((PonderSceneExtension) scene).simulated$getShadowOffset(partialTicks);
        poseStack.translate(offset);
    }
}
