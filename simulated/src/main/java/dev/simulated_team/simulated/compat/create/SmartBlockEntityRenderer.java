package dev.simulated_team.simulated.compat.create;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class SmartBlockEntityRenderer<T extends net.minecraft.world.level.block.entity.BlockEntity>
        implements BlockEntityRenderer<T, SmartBlockEntityRenderer.RenderState<T>> {
    private final com.zurrtum.create.client.foundation.blockEntity.renderer.SmartBlockEntityRenderer<com.zurrtum.create.foundation.blockEntity.SmartBlockEntity,
            com.zurrtum.create.client.foundation.blockEntity.renderer.SmartBlockEntityRenderer.SmartRenderState> createRenderer;
    private boolean renderingInSubLevel;

    public SmartBlockEntityRenderer(final BlockEntityRendererProvider.Context context) {
        createRenderer = new com.zurrtum.create.client.foundation.blockEntity.renderer.SmartBlockEntityRenderer<>(context);
    }

    @Override
    public RenderState<T> createRenderState() {
        return new RenderState<>();
    }

    @Override
    public void extractRenderState(final T blockEntity, final RenderState<T> state, final float partialTicks, final Vec3 cameraPos,
                                   @Nullable final ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderState.extractBase(blockEntity, state, crumblingOverlay);
        // Sable's sub-level BER extraction (LevelExtractorMixin) passes a physical world-space cameraPos,
        // while state.blockPos is still a plot coordinate (~ +-20M). Create's SmartBlockEntityRenderer
        // uses cameraPos.distanceToSqr(centerOf(blockPos)) for link/filter render-distance checks;
        // （LinkRenderer.getLinkRenderState / FilteringRenderer.getFilterRenderState），
        // a physical camera vs a plot block coordinate reaches ~40M, beyond filterItemRenderDistance,
        // so the frequency-slot/filter item RenderState becomes null - the slot frame (Outliner path) still draws,
        // but the item icon does not. Transform the camera back into plot space before handing off to Create's extraction.
        Vec3 effectiveCamera = cameraPos;
        final dev.ryanhcode.sable.sublevel.SubLevel subLevel =
                dev.ryanhcode.sable.Sable.HELPER.getContaining(blockEntity);
        if (subLevel instanceof final dev.ryanhcode.sable.sublevel.ClientSubLevel clientSubLevel) {
            effectiveCamera = clientSubLevel.renderPose(partialTicks)
                    .transformPositionInverse(cameraPos);
        }
        if (blockEntity instanceof final com.zurrtum.create.foundation.blockEntity.SmartBlockEntity smartBlockEntity) {
            createRenderer.extractRenderState(smartBlockEntity, state.createState, partialTicks, effectiveCamera, crumblingOverlay);
        }
        state.blockEntity = blockEntity;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(final RenderState<T> state, final PoseStack poseStack, final SubmitNodeCollector queue, final CameraRenderState cameraState) {
        if (state.blockEntity instanceof com.zurrtum.create.foundation.blockEntity.SmartBlockEntity) {
            createRenderer.submit(state.createState, poseStack, queue, cameraState);
        }
        if (state.blockEntity == null || state.blockEntity.isRemoved() || shouldSkipLegacyRender(state.blockEntity)) {
            return;
        }

        renderSafe(state.blockEntity, state.partialTicks, poseStack, queue, state.lightCoords, OverlayTexture.NO_OVERLAY);
    }

    protected boolean shouldSkipLegacyRender(final T blockEntity) {
        return false;
    }

    protected void renderSafe(final T blockEntity, final float partialTicks, final PoseStack poseStack,
                              final SubmitNodeCollector bufferSource, final int light, final int overlay) {
    }

    /**
     * Runs only when an individual block-entity type has opted into Sable's
     * immediate moving-sublevel renderer.
     */
    public final void renderExplicitlyInSubLevel(final T blockEntity, final float partialTicks, final PoseStack poseStack,
                                                 final SubmitNodeCollector bufferSource, final int light, final int overlay) {
        final boolean previous = renderingInSubLevel;
        renderingInSubLevel = true;
        try {
            renderSafe(blockEntity, partialTicks, poseStack, bufferSource, light, overlay);
        } finally {
            renderingInSubLevel = previous;
        }
    }

    protected final boolean isRenderingInSubLevel() {
        return renderingInSubLevel;
    }

    public boolean shouldRenderOffScreen(final T blockEntity) {
        return shouldRenderOffScreen();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    public static class RenderState<T extends net.minecraft.world.level.block.entity.BlockEntity> extends BlockEntityRenderState {
        private final com.zurrtum.create.client.foundation.blockEntity.renderer.SmartBlockEntityRenderer.SmartRenderState createState =
                new com.zurrtum.create.client.foundation.blockEntity.renderer.SmartBlockEntityRenderer.SmartRenderState();
        private T blockEntity;
        private float partialTicks;
    }
}
