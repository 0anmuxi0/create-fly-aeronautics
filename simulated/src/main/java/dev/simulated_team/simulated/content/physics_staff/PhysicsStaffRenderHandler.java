package dev.simulated_team.simulated.content.physics_staff;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.catnip.outliner.Outliner;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.LevelPoseProviderExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.simulated_team.simulated.SimulatedClient;
import dev.simulated_team.simulated.index.SimRenderTypes;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3dc;

import java.util.List;
import java.util.UUID;

public class PhysicsStaffRenderHandler {

    @Nullable
    private static BlockPos hoverBlockPos = null;
    @Nullable
    private static ClientSubLevel hoverSubLevel = null;

    /**
     * Renders the selection / hovering box for the staff
     */
    public static void renderSelectionBox(final SubmitNodeCollector bufferSource, final PoseStack ps, final Camera camera) {
        if (OptionalShaderMods.isShaderPackActive()) {
            return;
        }
        renderSelectionBoxContents(bufferSource, ps, resolveVanillaCameraPos(camera));
    }

    private static Vec3 resolveVanillaCameraPos(final Camera liveCamera) {
        final LevelRenderer levelRenderer = Minecraft.getInstance().levelRenderer;
        if (levelRenderer != null) {
            final LevelRenderState levelRenderState =
                    ((dev.simulated_team.simulated.mixin.accessor.LevelRendererRenderStateAccess) levelRenderer).simulated$getLevelRenderState();
            if (levelRenderState != null && levelRenderState.cameraRenderState != null && levelRenderState.cameraRenderState.pos != null) {
                return levelRenderState.cameraRenderState.pos;
            }
        }
        return liveCamera != null ? liveCamera.position() : Vec3.ZERO;
    }

    /**
     * Iris composites the shader-pack frame after the normal world callbacks. Render the staff's
     * world-space overlay after that composite so it is not overwritten by the final shader pass.
     */
    public static boolean renderAfterShaderComposite(final SubmitNodeCollector bufferSource,
                                                     final PoseStack ps, final Camera camera) {
        if (!OptionalShaderMods.isShaderPackActive()) {
            return false;
        }
        renderSelectionBoxContents(bufferSource, ps, resolveVanillaCameraPos(camera));
        return true;
    }

    private static void renderSelectionBoxContents(final SubmitNodeCollector bufferSource, final PoseStack ps,
                                                    final Vec3 cameraPos) {
        final Minecraft minecraft = Minecraft.getInstance();
        final LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return;
        }

        ps.pushPose();
        SimulatedClient.PHYSICS_STAFF_CLIENT_HANDLER.onRender(ps, bufferSource);
        ps.popPose();

        if (minecraft.gui.hud.isHidden()) {
            return;
        }

        if (!PhysicsStaffItem.isHolding(player)) {
            return;
        }

        final Level level = player.level();
        renderAllLocks(bufferSource, ps, level, cameraPos);

        updateHoverPos(minecraft, player);

        if (hoverBlockPos != null && hoverSubLevel != null) {
            // Use Create's Outliner (same as official 1.21.1) instead of hand-built geometry.
            // Sable's BlockClusterOutlineMixin handles sub-level projection via SubLevelOutlinePose,
            // so the box sticks to the moving structure without any manual camera/pose math.
            Outliner.getInstance().showCluster("physicsStaffSelection", List.of(hoverBlockPos))
                    .colored(0xBFBFBF)
                    .disableLineNormals()
                    .lineWidth(1.0f / 32.0f)
                    .withFaceTexture(com.zurrtum.create.client.AllSpecialTextures.CHECKERED);
        }
    }

    private static void updateHoverPos(final Minecraft minecraft, final LocalPlayer player) {
        final ClientLevel level = minecraft.level;
        final float partialTicks = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);

        hoverBlockPos = null;
        hoverSubLevel = null;

        final PhysicsStaffClientHandler.ClientDragSession dragSession = SimulatedClient.PHYSICS_STAFF_CLIENT_HANDLER.getDragSession();

        if (dragSession != null) {
            final Vector3dc localAnchor = dragSession.dragLocalAnchor();
            hoverBlockPos = BlockPos.containing(localAnchor.x(), localAnchor.y(), localAnchor.z());
            if (dragSession.dragSubLevel() instanceof final ClientSubLevel clientSubLevel) {
                hoverSubLevel = clientSubLevel;
            }
            return;
        }

        final LevelPoseProviderExtension extension = (LevelPoseProviderExtension) level;
        extension.sable$pushPoseSupplier(x -> ((ClientSubLevel) x).renderPose(partialTicks));
        final HitResult hit;
        try {
            hit = player.pick(PhysicsStaffItem.RANGE, partialTicks, false);
        } finally {
            extension.sable$popPoseSupplier();
        }

        if (!(hit instanceof final BlockHitResult blockHitResult) || blockHitResult.getType() == HitResult.Type.MISS) {
            return;
        }

        final SubLevel subLevel = Sable.HELPER.getContaining(level, blockHitResult.getBlockPos());
        if (!(subLevel instanceof final ClientSubLevel clientSubLevel)) {
            return;
        }

        hoverBlockPos = blockHitResult.getBlockPos();
        hoverSubLevel = clientSubLevel;
    }

    /**
     * Renders all the locks our client is aware about
     */
    private static void renderAllLocks(final SubmitNodeCollector bufferSource, final PoseStack ps, final Level level, final Vec3 cameraPos) {
        final Minecraft client = Minecraft.getInstance();
        final List<UUID> locks = SimulatedClient.PHYSICS_STAFF_CLIENT_HANDLER.getLocks(level);
        final SubLevelContainer container = SubLevelContainer.getContainer(level);

        for (final UUID lock : locks) {
            final SubLevel subLevel = container.getSubLevel(lock);
            if (!(subLevel instanceof final ClientSubLevel clientSubLevel)) continue;

            ps.pushPose();
            final Vector3dc renderPos = clientSubLevel.renderPose().position();
            ps.translate(renderPos.x() - cameraPos.x(), renderPos.y() - cameraPos.y(), renderPos.z() - cameraPos.z());
            ps.mulPose(client.gameRenderer.mainCamera().rotation());

            bufferSource.submitCustomGeometry(ps, SimRenderTypes.lock(), (pose, buffer) -> {
                final int color = 0xffffffff;
                buffer.addVertex(pose, 0.0f - 0.5f, 0.0f - 0.5f, 0.0f).setColor(color).setUv(0.0f, 1.0f).setLight(LightCoordsUtil.FULL_BRIGHT);
                buffer.addVertex(pose, 0.0f - 0.5f, 1.0f - 0.5f, 0.0f).setColor(color).setUv(0.0f, 0.0f).setLight(LightCoordsUtil.FULL_BRIGHT);
                buffer.addVertex(pose, 1.0f - 0.5f, 1.0f - 0.5f, 0.0f).setColor(color).setUv(1.0f, 0.0f).setLight(LightCoordsUtil.FULL_BRIGHT);
                buffer.addVertex(pose, 1.0f - 0.5f, 0.0f - 0.5f, 0.0f).setColor(color).setUv(1.0f, 1.0f).setLight(LightCoordsUtil.FULL_BRIGHT);
            });

            ps.popPose();
        }
    }
}
