package dev.simulated_team.simulated.fabric.mixin.laser;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.simulated_team.simulated.content.blocks.lasers.IrisLaserRenderQueue;
import dev.simulated_team.simulated.content.blocks.lasers.LateLaserRenderQueue;
import dev.simulated_team.simulated.content.physics_staff.PhysicsStaffRenderHandler;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Matrix4fStack;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    @Final
    private FeatureRenderDispatcher featureRenderDispatcher;

    @Unique
    private Matrix4f simulated$worldModelView;

    @Unique
    private GpuBufferSlice simulated$worldProjection;

    @Unique
    private ProjectionType simulated$worldProjectionType;

    // Fabric START_MAIN is inside the frame graph, after the block entities have already submitted.
    @Inject(method = "submitFeatures", at = @At("HEAD"))
    private void simulated$beginLaserCollection(final CallbackInfo ci) {
        LateLaserRenderQueue.beginWorldFrame();
        IrisLaserRenderQueue.beginWorldFrame();
        this.simulated$worldModelView = RenderSystem.getModelViewMatrixCopy();
        this.simulated$worldProjection = RenderSystem.getProjectionMatrixBuffer();
        this.simulated$worldProjectionType = RenderSystem.getProjectionType();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(" +
                    "Lnet/minecraft/client/renderer/SubmitNodeStorage;)" +
                    "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"))
    private void simulated$finishLaserCollection(final CallbackInfo ci) {
        LateLaserRenderQueue.finishWorldFrameCollection();
        IrisLaserRenderQueue.finishWorldFrameCollection();
    }

    // Iris has composited the world and vanilla has closed its PreparedFrame by this point.
    // Use a separate collector so the overlay cannot leak into the next vanilla frame.
    @Inject(method = "render", at = @At("TAIL"))
    private void simulated$drawLateGeometry(final GraphicsResourceAllocator allocator,
                                            final DeltaTracker deltaTracker,
                                            final boolean renderBlockOutline,
                                            final CameraRenderState cameraState,
                                            final Matrix4fc viewRotation,
                                            final GpuBufferSlice terrainFog,
                                            final Vector4f fogColor,
                                            final boolean renderSky,
                                            final CallbackInfo ci) {
        final Matrix4f worldModelView = this.simulated$worldModelView;
        final GpuBufferSlice worldProjection = this.simulated$worldProjection;
        final ProjectionType worldProjectionType = this.simulated$worldProjectionType;
        this.simulated$worldModelView = null;
        this.simulated$worldProjection = null;
        this.simulated$worldProjectionType = null;
        if (worldModelView == null || worldProjection == null || worldProjectionType == null) {
            return;
        }

        final SubmitNodeStorage submits = new SubmitNodeStorage();
        LateLaserRenderQueue.drawAfterClouds(submits);
        IrisLaserRenderQueue.drawAfterShaderComposite(submits);
        PhysicsStaffRenderHandler.renderAfterShaderComposite(
                submits, new PoseStack(), Minecraft.getInstance().gameRenderer.mainCamera());
        if (submits.getSubmitsPerOrder().isEmpty()) {
            return;
        }

        final Matrix4fStack modelView = RenderSystem.getModelViewStack();
        final GpuBufferSlice previousProjection = RenderSystem.getProjectionMatrixBuffer();
        final ProjectionType previousProjectionType = RenderSystem.getProjectionType();
        final GpuBufferSlice previousFog = RenderSystem.getShaderFog();
        modelView.pushMatrix();
        try {
            modelView.set(worldModelView);
            RenderSystem.setProjectionMatrix(worldProjection, worldProjectionType);
            RenderSystem.setShaderFog(terrainFog);
            this.featureRenderDispatcher.renderAllFeatures(submits);
        } finally {
            modelView.popMatrix();
            RenderSystem.setProjectionMatrix(previousProjection, previousProjectionType);
            RenderSystem.setShaderFog(previousFog);
        }
    }
}
