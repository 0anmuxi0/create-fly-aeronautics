package dev.simulated_team.simulated.fabric.mixin.physics_staff;

import com.llamalad7.mixinextras.sugar.Local;
import dev.simulated_team.simulated.client.render.FirstPersonItemFocus;
import dev.simulated_team.simulated.content.physics_staff.PhysicsStaffItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    /**
     * In 26.3 {@code LevelRenderer.render} no longer takes matrix parameters (they moved into {@code CameraRenderState}),
     * so the local {@code projectionMatrix} is read inside {@code GameRenderer.renderLevel} at the moment the level render
     * actually starts - that local holds the world projection matrix after view bobbing and portal/nausea effects,
     * as uploaded to {@code ProjectionMatrixBuffer}, matching what older versions passed to {@code renderLevel}.
     */
    @Inject(method = "renderLevel", at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;render("
                    + "Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;"
                    + "Lnet/minecraft/client/DeltaTracker;"
                    + "Z"
                    + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;"
                    + "Lorg/joml/Matrix4fc;"
                    + "Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"
                    + "Lorg/joml/Vector4f;Z)V"
    ))
    private void simulated$captureWorldProjection(final CallbackInfo ci,
                                                  @Local(name = "projectionMatrix") final Matrix4f projection) {
        FirstPersonItemFocus.captureWorldProjection(projection);
    }

    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void simulated$replaceVanillaOutlineForPhysicsStaff(
            final CallbackInfoReturnable<Boolean> cir) {
        if (this.minecraft.player != null && PhysicsStaffItem.isHolding(this.minecraft.player)) {
            cir.setReturnValue(false);
        }
    }

}
