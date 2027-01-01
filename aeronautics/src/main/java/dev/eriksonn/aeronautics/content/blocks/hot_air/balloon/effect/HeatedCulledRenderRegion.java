package dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.effect;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.Balloon;
import dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.graph.BalloonLayerData;
import dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.graph.BalloonLayerGraph;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.util.LevelAccelerator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.lwjgl.system.NativeResource;

import java.util.Iterator;

/**
 * 一个气球内部 hot air 体积的可见外表面。
 *
 * <p>1.21.1 在这里构建一个 {@code VertexBuffer} 并在
 * {@code ClientBalloonEffectRenderer} 里用 Veil 着色器直接绘制到自建 FBO。26.2 移除了
 * 立即模式顶点缓冲与帧缓冲绑定，所以这里保留几何构建，但把绘制改成
 * {@link SubmitNodeCollector#submitCustomGeometry}：几何作为普通提交节点进入当前帧，
 * 由 {@code FeatureRenderDispatcher} 在实体/方块实体之后绘制（层序上等价于 1.21.1 的
 * {@code AFTER_SOLID_BLOCKS}）。</p>
 */
public class HeatedCulledRenderRegion implements NativeResource {
    private final LevelAccelerator accelerator;

    @Nullable
    private Balloon balloon;
    @Nullable
    private HeatedCulledRenderRegionBuilder builder;
    @Nullable
    private Vec3 origin;
    private boolean built;

    public HeatedCulledRenderRegion(final LevelAccelerator accelerator, final Balloon balloon) {
        this.accelerator = accelerator;
        this.balloon = balloon;
    }

    /**
     * @return 该区域包围盒最小角的局部坐标（sub-level 空间），尚未构建时返回 {@code null}
     */
    @Nullable
    public Vec3 getOrigin() {
        return this.origin;
    }

    /**
     * 提交本帧的 overlay 几何。
     *
     * @param collector 当前帧的提交收集器
     * @param cutoffY   液面高度（气球局部坐标）
     * @param scroll    已经过 pixelAlign 的滚动相位
     */
    public void submit(final SubmitNodeCollector collector, final float cutoffY, final float scroll) {
        if (!this.built) {
            this.build();
        }

        if (this.builder == null || this.origin == null) {
            return;
        }

        final Matrix4f modelView = this.createModelViewMatrix();
        final HeatedCulledRenderRegionBuilder builder = this.builder;

        collector.submitCustomGeometry(new PoseStack(), HotAirOverlayRenderTypes.overlay(),
                (pose, consumer) -> builder.renderHeated(modelView, consumer, cutoffY, scroll));
    }

    /**
     * 构造把气球局部坐标变换到「相机相对」坐标的矩阵。
     *
     * <p>26.2 的 ModelViewMat 只包含相机朝向（世界几何顶点本身就是相机相对的），
     * 因此这里必须把相机平移烘进矩阵，和 {@code HotAirBurnerRenderer} 提交火焰的做法一致。</p>
     */
    private Matrix4f createModelViewMatrix() {
        final Vec3 localOrigin = this.origin;
        assert localOrigin != null;

        final Vector3d globalOrigin = new Vector3d(localOrigin.x, localOrigin.y, localOrigin.z);
        final ClientSubLevel subLevel = Sable.HELPER.getContainingClient(globalOrigin);

        Quaternionf orientation = null;
        if (subLevel != null) {
            final Pose3dc renderPose = subLevel.renderPose();
            renderPose.transformPosition(globalOrigin, globalOrigin);
            orientation = new Quaternionf(renderPose.orientation());
        }

        final Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();

        final Matrix4f modelView = new Matrix4f();
        modelView.translate(
                (float) (globalOrigin.x - camera.x),
                (float) (globalOrigin.y - camera.y),
                (float) (globalOrigin.z - camera.z)
        );
        if (orientation != null) {
            modelView.rotate(orientation);
        }

        return modelView;
    }

    private void build() {
        this.built = true;

        final Balloon balloon = this.balloon;
        // 与 1.21.1 一致：几何构建完成后不再需要气球引用。
        this.balloon = null;

        if (balloon == null) {
            return;
        }

        final BoundingBox3ic bounds = balloon.getBounds();
        final BlockPos originBlock = new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ());

        int gridSize = bounds.maxX() - bounds.minX() + 1;
        gridSize = Math.max(gridSize, bounds.maxY() - bounds.minY() + 1);
        gridSize = Math.max(gridSize, bounds.maxZ() - bounds.minZ() + 1);

        final HeatedCulledRenderRegionBuilder builder =
                new HeatedCulledRenderRegionBuilder(originBlock, this.accelerator, gridSize);

        final BalloonLayerGraph graph = balloon.getGraph();
        for (int y = graph.getMinY(); y <= graph.getMaxY(); y++) {
            for (final BalloonLayerData layer : graph.getLayersAtY(y)) {
                final Iterator<BlockPos> blocks = layer.blockIterator();
                while (blocks.hasNext()) {
                    final BlockPos blockPos = blocks.next();
                    builder.add(
                            blockPos.getX() - originBlock.getX(),
                            blockPos.getY() - originBlock.getY(),
                            blockPos.getZ() - originBlock.getZ()
                    );
                }
            }
        }

        builder.buildNoGreedy();

        this.origin = new Vec3(originBlock.getX(), originBlock.getY(), originBlock.getZ());
        this.builder = builder;
    }

    @Override
    public void free() {
        // 26.2 没有本地缓冲可释放：几何是每帧从 cube 列表重新写出的。
        this.builder = null;
        this.balloon = null;
        this.origin = null;
        this.built = true;
    }
}
