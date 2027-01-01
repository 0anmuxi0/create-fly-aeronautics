package dev.eriksonn.aeronautics.fabric.mixin.burner_flame;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.eriksonn.aeronautics.content.blocks.hot_air.hot_air_burner.IrisBurnerFlameRenderQueue;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    @Final
    private FeatureRenderDispatcher featureRenderDispatcher;

    @Inject(method = "render", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/LevelRenderer;submitFeatures(" +
                    "Lnet/minecraft/client/renderer/state/level/LevelRenderState;" +
                    "Lnet/minecraft/client/renderer/SubmitNodeCollector;Z)V"))
    private void aeronautics$beginBurnerFlameCollection(final CallbackInfo ci) {
        IrisBurnerFlameRenderQueue.beginWorldFrame();
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(" +
                            "Lnet/minecraft/client/renderer/SubmitNodeStorage;)" +
                            "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"
            )
    )
    private void aeronautics$endBurnerFlameCollection(final CallbackInfo ci) {
        IrisBurnerFlameRenderQueue.finishWorldFrameCollection();
    }

    // Iris finalizes before the world model-view stack is popped. The vanilla feature frame
    // is also closed by this point, so its dispatcher can prepare an independent submission.
    @Inject(method = "render", at = @At("RETURN"))
    private void aeronautics$renderBurnerFlamesAfterComposite(final GraphicsResourceAllocator allocator,
                                                             final DeltaTracker deltaTracker,
                                                             final boolean renderBlockOutline,
                                                             final CameraRenderState cameraState,
                                                             final Matrix4fc modelViewMatrix,
                                                             final GpuBufferSlice fogBuffer,
                                                             final Vector4f fogColor,
                                                             final boolean renderSky,
                                                             final CallbackInfo ci) {
        IrisBurnerFlameRenderQueue.drawAfterShaderComposite(this.featureRenderDispatcher, fogBuffer);
    }
}
