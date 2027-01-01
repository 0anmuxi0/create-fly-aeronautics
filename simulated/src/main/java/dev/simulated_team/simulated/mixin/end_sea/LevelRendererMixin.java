package dev.simulated_team.simulated.mixin.end_sea;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import dev.simulated_team.simulated.content.end_sea.EndSeaRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {

    /**
     * 26.2 render signature (verified via javap): (GraphicsResourceAllocator, DeltaTracker, boolean,
     * CameraRenderState, Matrix4fc, GpuBufferSlice, Vector4f, boolean)。
     * DeltaTracker moved into CameraRenderState only in 26.3.
     */
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;",
            shift = At.Shift.BEFORE))
    public void render(final GraphicsResourceAllocator resourceAllocator, final net.minecraft.client.DeltaTracker deltaTracker,
                       final boolean renderOutline, final CameraRenderState cameraState, final org.joml.Matrix4fc projectionMatrix,
                       final GpuBufferSlice terrainFog, final Vector4f fogColor, final boolean shouldRenderSky, final CallbackInfo ci) {
        final Minecraft minecraft = Minecraft.getInstance();
        EndSeaRenderer.render(minecraft.gameRenderer.mainCamera(), minecraft.gameRenderer);
    }

}