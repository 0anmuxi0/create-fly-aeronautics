package dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.effect;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.eriksonn.aeronautics.index.AeroTags;
import dev.ryanhcode.sable.render.region.SimpleCulledRenderRegionBuilder;
import dev.ryanhcode.sable.util.LevelAccelerator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;

public class HeatedCulledRenderRegionBuilder extends SimpleCulledRenderRegionBuilder {
    /**
     * 顶点沿面法线反方向内缩的距离（格）。
     *
     * <p>1.21.1 用 {@code RenderSystem.polygonOffset(-0.5, -30)} 把 overlay 从方块表面
     * 拉开以避免 z-fighting。26.2 的深度偏移改由 {@code DepthStencilState} 承担，但在
     * reversed-Z 下 offset 的符号与 GL 语义相反，容易调错方向；这里改用几何内缩，
     * 效果等价且不依赖驱动行为。</p>
     */
    private static final float INSET = 0.02F;

    private final BlockPos worldOrigin;
    private final LevelAccelerator accelerator;

    public HeatedCulledRenderRegionBuilder(final BlockPos worldOrigin, final LevelAccelerator accelerator, final int gridSize) {
        super(gridSize);
        this.worldOrigin = worldOrigin;
        this.accelerator = accelerator;
    }

    /**
     * Renders all cubes into the specified consumer.
     *
     * @param consumer The consumer to draw cubes into
     */
    public void render(@NotNull final Matrix4f matrix4f, @NotNull final VertexConsumer consumer) {
        this.render(matrix4f, consumer, 0.0F, 0.0F, false);
    }

    /**
     * 以热空气 overlay 的方式渲染所有可见面。
     *
     * <p>1.21.1 的 {@code hot_air_overlay} 顶点/片元着色器里有三个由 uniform 驱动的效果，
     * 26.2 的 {@code RenderPipeline} 没有等价的轻量 uniform 通道，因此前移到 CPU：</p>
     * <ul>
     *   <li>{@code CutoffY}：{@code alpha = clamp(Position.y - CutoffY, 0, 1)}，即液面以下的
     *       hot air 面完全透明，液面之上逐格渐显；</li>
     *   <li>{@code Scroll}：纹理沿着竖直面向上滚动，法线带 Y 分量（顶/底面）时滚动更慢；</li>
     *   <li>顶/底面 UV 额外除以 20，让熔岩贴图在小范围内被采样。</li>
     * </ul>
     *
     * @param cutoffY 液面高度（气球局部坐标）
     * @param scroll  已经过 pixelAlign 的滚动相位
     */
    public void renderHeated(@NotNull final Matrix4f matrix4f, @NotNull final VertexConsumer consumer,
                             final float cutoffY, final float scroll) {
        this.render(matrix4f, consumer, cutoffY, scroll, true);
    }

    private void render(@NotNull final Matrix4f matrix4f, @NotNull final VertexConsumer consumer,
                        final float cutoffY, final float scroll, final boolean heated) {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (final Cube cube : this.getCubes()) {
            final int x0 = cube.x();
            final int y0 = cube.y();
            final int z0 = cube.z();
            final int x1 = cube.x() + cube.sizeX();
            final int y1 = cube.y() + cube.sizeY();
            final int z1 = cube.z() + cube.sizeZ();

            if (this.shouldFaceRender(cube, Direction.NORTH)) {
                this.vertex(consumer, matrix4f, x0, y0, z0, 0.0F, 0.0F, Direction.NORTH, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x0, y1, z0, 0.0F, 1.0F, Direction.NORTH, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x1, y1, z0, 1.0F, 1.0F, Direction.NORTH, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x1, y0, z0, 1.0F, 0.0F, Direction.NORTH, cutoffY, scroll, heated);
            }

            if (this.shouldFaceRender(cube, Direction.EAST)) {
                this.vertex(consumer, matrix4f, x1, y0, z0, 0.0F, 0.0F, Direction.EAST, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x1, y1, z0, 0.0F, 1.0F, Direction.EAST, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x1, y1, z1, 1.0F, 1.0F, Direction.EAST, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x1, y0, z1, 1.0F, 0.0F, Direction.EAST, cutoffY, scroll, heated);
            }

            if (this.shouldFaceRender(cube, Direction.SOUTH)) {
                this.vertex(consumer, matrix4f, x1, y0, z1, 1.0F, 0.0F, Direction.SOUTH, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x1, y1, z1, 1.0F, 1.0F, Direction.SOUTH, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x0, y1, z1, 0.0F, 1.0F, Direction.SOUTH, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x0, y0, z1, 0.0F, 0.0F, Direction.SOUTH, cutoffY, scroll, heated);
            }

            if (this.shouldFaceRender(cube, Direction.WEST)) {
                this.vertex(consumer, matrix4f, x0, y0, z1, 1.0F, 0.0F, Direction.WEST, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x0, y1, z1, 1.0F, 1.0F, Direction.WEST, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x0, y1, z0, 0.0F, 1.0F, Direction.WEST, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x0, y0, z0, 0.0F, 0.0F, Direction.WEST, cutoffY, scroll, heated);
            }

            if (this.shouldFaceRender(cube, Direction.DOWN)) {
                if (this.accelerator.getBlockState(pos.set(cube.x(), cube.y() - 1, cube.z()).offset(this.worldOrigin)).is(AeroTags.BlockTags.AIRTIGHT)) {
                    this.vertex(consumer, matrix4f, x0, y0, z0, 0.0F, 1.0F, Direction.DOWN, cutoffY, scroll, heated);
                    this.vertex(consumer, matrix4f, x1, y0, z0, 1.0F, 1.0F, Direction.DOWN, cutoffY, scroll, heated);
                    this.vertex(consumer, matrix4f, x1, y0, z1, 1.0F, 0.0F, Direction.DOWN, cutoffY, scroll, heated);
                    this.vertex(consumer, matrix4f, x0, y0, z1, 0.0F, 0.0F, Direction.DOWN, cutoffY, scroll, heated);
                }
            }

            if (this.shouldFaceRender(cube, Direction.UP)) {
                this.vertex(consumer, matrix4f, x0, y1, z1, 0.0F, 1.0F, Direction.UP, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x1, y1, z1, 1.0F, 1.0F, Direction.UP, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x1, y1, z0, 1.0F, 0.0F, Direction.UP, cutoffY, scroll, heated);
                this.vertex(consumer, matrix4f, x0, y1, z0, 0.0F, 0.0F, Direction.UP, cutoffY, scroll, heated);
            }
        }
    }

    private void vertex(final VertexConsumer consumer, final Matrix4f matrix4f,
                        final int x, final int y, final int z,
                        final float u, final float v, final Direction normal,
                        final float cutoffY, final float scroll, final boolean heated) {
        final float nx = normal.getStepX();
        final float ny = normal.getStepY();
        final float nz = normal.getStepZ();

        // 沿面法线反方向内缩，避免与贴着同一位置的固体方块表面 z-fighting。
        final float px = x - nx * INSET;
        final float py = y - ny * INSET;
        final float pz = z - nz * INSET;

        if (!heated) {
            consumer.addVertex(matrix4f, px, py, pz).setColor(0xFFFFFFFF).setUv(u, v).setNormal(nx, ny, nz);
            return;
        }

        final float directionless = Math.abs(ny);
        final float alpha = Mth.clamp(y - cutoffY, 0.0F, 1.0F);
        final float vOffset = pixelAlign(scroll * (1.0F - directionless * 0.4F));

        final float finalU = u;
        // 1.21.1 的顶点着色器：先按方向性叠加滚动偏移，再对带 Y 分量的面把 V 除以 20。
        float finalV = v + vOffset;
        if (directionless != 0.0F) {
            finalV /= 20.0F;
        }

        // 1.21.1 每次绘制都 lineRenderSystem.setShaderColor(0.85, 0.85, 0.85, 1)，
        // 等价于把 ColorModulator 固定成 0.85 灰，这里烘进顶点色。
        consumer.addVertex(matrix4f, px, py, pz)
                .setColor(0.85F, 0.85F, 0.85F, alpha)
                .setUv(finalU, finalV)
                .setNormal(nx, ny, nz);
    }

    private static float pixelAlign(final float value) {
        return Mth.floor(value * 16.0F) / 16.0F;
    }
}
