package dev.simulated_team.simulated.content.end_sea;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.simulated_team.simulated.Simulated;
import dev.simulated_team.simulated.client.render.OptionalShaderPipeline;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.blockentity.AbstractEndPortalRenderer;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3dc;

/**
 * 末地海（End Sea）水面渲染 —— 26.2 / Fabric 重建版（v2：带回阴影遮罩）。
 *
 * <p>1.21.1 的实现（{@code EndSeaRenderer}, 136 行）是一个 Veil 着色器程序：48 层四边形
 * 采样 {@code textures/entity/end_portal.png}，逐层着色、UV 随时间与相机位置平移，
 * 并用 {@code end_sea_shadows} 的深度/强度做遮罩 —— 只有结构投影到水面的位置才看得见。
 * 26.2 没有 Veil，这里把它重建成原版 {@link RenderPipeline} + core 着色器
 * （{@code assets/simulated/shaders/core/end_sea.*}），作为提交节点在
 * {@link LevelRenderEvents#COLLECT_SUBMITS} 阶段提交。</p>
 *
 * <p><b>v2 相对 v1 的改动</b>（v1 被实测为“整个区块渲染范围全可见 + 过蓝过亮”）：</p>
 * <ul>
 *   <li>恢复阴影遮罩：{@link EndSeaShadowRenderer} 每帧在同一收集阶段先画阴影图，
 *       水面着色器采样深度（结构表面高度）与强度（alpha），没有结构的地方直接 discard；</li>
 *   <li>去掉 v1 里对 {@link #LAYER_COLORS} 的归一化（那会把颜色放大约 4–8 倍，是“过蓝过亮”
 *       的主因），改用 1.21.1 原始色表；</li>
 *   <li>去掉 {@code LAYER_ALPHA} 这种全局亮度旋钮：alpha 完全由阴影强度驱动；</li>
 *   <li>去掉 v1 自造的相机高度淡出：1.21.1 的水面没有这个淡出，而且它会和水面的阴影强度叠乘。</li>
 * </ul>
 *
 * <p><b>提交时机</b>：26.2 的 {@code LevelRenderer.render} 先 {@code submitFeatures(...)}
 * 收集提交节点，再 {@code FeatureRenderDispatcher.prepareFrame} 打包、最后在帧图里执行。
 * 因此几何必须在收集阶段（{@code COLLECT_SUBMITS}，即 {@code submitFeatures} 的 RETURN）
 * 写进 {@code SubmitNodeCollector}。阴影图也在同一个回调里、水面提交之前画好。</p>
 */
public final class EndSeaRenderer {
    /** 1.21.1: 48 层。 */
    private static final int LAYER_COUNT = 48;
    /** 1.21.1: 16 组基色，第 i 层用 {@code LAYER_COLORS[i % 16]}。 */
    private static final Vec3[] LAYER_COLORS = {
            new Vec3(0.022087, 0.098399, 0.110818),
            new Vec3(0.011892, 0.095924, 0.089485),
            new Vec3(0.027636, 0.101689, 0.100326),
            new Vec3(0.046564, 0.109883, 0.114838),
            new Vec3(0.064901, 0.117696, 0.097189),
            new Vec3(0.063761, 0.086895, 0.123646),
            new Vec3(0.084817, 0.111994, 0.16638),
            new Vec3(0.097489, 0.15412, 0.091064),
            new Vec3(0.106152, 0.131144, 0.195191),
            new Vec3(0.097721, 0.110188, 0.187229),
            new Vec3(0.133516, 0.138278, 0.148582),
            new Vec3(0.070006, 0.243332, 0.235792),
            new Vec3(0.196766, 0.142899, 0.214696),
            new Vec3(0.047281, 0.315338, 0.32197),
            new Vec3(0.204675, 0.39001, 0.302066),
            new Vec3(0.080955, 0.314821, 0.661491)
    };

    /** 每层向下的间距（1.21.1: {@code -i / 2.0f}）。 */
    private static final float LAYER_SPACING = 0.5f;
    /** 水面平面半宽：pose 缩放 128，四边形是 ±1，因此世界半宽 128。 */
    private static final float PLANE_HALF_SIZE = 128.0f;
    /** 一个平面覆盖的 UV 平铺数（1.21.1: 10.24）。 */
    private static final float UV_TILES = 10.24f;
    /** 1.21.1: {@code renderTime / 2000.0}。 */
    private static final double UV_SCROLL_TICKS = 2000.0;

    /**
     * 水面管线：叠加混合（1.21.1 的 {@code blendFuncSeparate(SRC_ALPHA, ONE, ONE, ONE)}）、
     * 反向 Z 的 {@code GREATER_THAN_OR_EQUAL} 深度测试、不写深度、不剔除。
     *
     * <p>三个采样器：Sampler0 = end_portal 贴图，Sampler1 = 阴影深度，
     * Sampler2 = 阴影强度。</p>
     */
    private static final RenderPipeline END_SEA_PIPELINE = RenderPipeline.builder()
            .withLocation(Simulated.path("pipeline/end_sea"))
            .withVertexShader(Simulated.path("core/end_sea"))
            .withFragmentShader(Simulated.path("core/end_sea"))
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
            .withColorTargetState(new ColorTargetState(new BlendFunction(
                    BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE)))
            .withCull(false)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    /**
     * 26.2：end portal 贴图移到了 {@code textures/entity/end_portal/end_portal.png}（256×256）。
     *
     * <p>采样器两点都是照着 1.21.1 对齐的：</p>
     * <ul>
     *   <li><b>REPEAT</b>：UV 用到 0..10.24 的平铺范围，默认的 clamp-to-edge 会把整块平面
     *       拉成边缘一个像素；</li>
     *   <li><b>NEAREST</b>：1.21.1 的 Veil 着色器描述符写的是
     *       {@code "filter": {"blur": false}}，也就是最近邻采样。26.2 的
     *       {@code getRepeat(FilterMode)} 明确不带 mipmap（{@code useMipmaps = false}），
     *       所以这里只有 min/mag 过滤可选 —— 用 LINEAR 会让每个纹素被插值糊掉，
     *       这是上一版“贴图很模糊”的直接原因。</li>
     * </ul>
     *
     * <p>阴影贴图由 {@link EndSeaShadowRenderer} 注册的贴图 id 提供（CLAMP_TO_EDGE + NEAREST）。</p>
     */
    private static final RenderType END_SEA = RenderType.create(
            "simulated_end_sea",
            RenderSetup.builder(END_SEA_PIPELINE)
                    .withTexture("Sampler0", AbstractEndPortalRenderer.END_PORTAL_LOCATION,
                            () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST))
                    .withTexture("Sampler1", EndSeaShadowRenderer.SHADOW_DEPTH_TEXTURE)
                    .withTexture("Sampler2", EndSeaShadowRenderer.SHADOW_STRENGTH_TEXTURE)
                    .createRenderSetup());

    private static boolean listenerRegistered;
    private static boolean disabled;

    private EndSeaRenderer() {
    }

    /**
     * 客户端 tick 钩子（{@code SimulatedCommonClientEvents#postClientTick} 调用）。
     *
     * <p>同时承担“注册渲染事件”的职责：{@link LevelRenderEvents#COLLECT_SUBMITS} 的注册
     * 只做一次，晚注册是安全的（Fabric 的 {@code ArrayBackedEvent#register} 会重建 invoker）。</p>
     */
    public static void tick() {
        ensureListener();
    }

    private static void ensureListener() {
        if (listenerRegistered) {
            return;
        }
        listenerRegistered = true;
        LevelRenderEvents.COLLECT_SUBMITS.register(EndSeaRenderer::collect);
    }

    /**
     * 1.21.1 的入口（{@code LevelRenderer.renderLevel} 里在 {@code renderDebug} 前调用）。
     * 26.2 里几何改由 {@link #collect(LevelRenderContext)} 在收集阶段提交，
     * 该入口保留给仍在 {@code LevelRenderer.render} 的 RETURN 上调用它的 mixin。
     */
    public static void render(final Camera camera, final GameRenderer gameRenderer) {
        ensureListener();
    }

    /** 连续失败多少次后才彻底停用。 */
    private static final int FAILURE_LIMIT = 5;
    /** 失败后的冷却帧数：跳过若干帧再重试，避免每帧刷屏。 */
    private static final int RETRY_COOLDOWN_FRAMES = 100;

    private static int consecutiveFailures;
    private static int cooldownFrames;

    private static void collect(final LevelRenderContext context) {
        if (disabled) {
            EndSeaShadowRenderer.clearVoidAnchors();
            return;
        }
        if (cooldownFrames > 0) {
            cooldownFrames--;
            EndSeaShadowRenderer.clearVoidAnchors();
            return;
        }
        try {
            submitLayers(context);
            consecutiveFailures = 0;
        } catch (final RuntimeException e) {
            // 单次异常只跳过若干帧后重试；连续失败才停用，避免一次抖动就让整会话失去水面效果。
            consecutiveFailures++;
            cooldownFrames = RETRY_COOLDOWN_FRAMES;
            if (consecutiveFailures >= FAILURE_LIMIT) {
                disabled = true;
                Simulated.LOGGER.error("End sea rendering failed {} times in a row; disabling it for this session",
                        consecutiveFailures, e);
            } else {
                Simulated.LOGGER.warn("End sea rendering failed (attempt {} of {}); retrying after {} frames",
                        consecutiveFailures, FAILURE_LIMIT, RETRY_COOLDOWN_FRAMES, e);
            }
        } finally {
            // 第二版在这里消费锚点绘制裂缝贴片（1.21.1 的 renderVoidAnchors）；
            // 目前不绘制，只清空，避免每帧累积。
            EndSeaShadowRenderer.clearVoidAnchors();
        }
    }

    private static void submitLayers(final LevelRenderContext context) {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }

        final EndSeaPhysics physics = EndSeaPhysicsData.of(level);
        if (physics == null || !OptionalShaderPipeline.isReady(END_SEA_PIPELINE)) {
            return;
        }

        final Camera camera = minecraft.gameRenderer.mainCamera();
        final Vec3 cameraPos = camera.position();

        // 同一收集阶段里先把本帧的阴影图画好（内部会更新阴影相机/水面网格原点）。
        // 没有阴影图就没有遮罩，水面整层都不会显示 —— 这不是 bug，是 1.21.1 的语义。
        EndSeaShadowRenderer.renderShadowMap(level, camera, physics);
        if (!EndSeaShadowRenderer.isReady()) {
            return;
        }

        final Vector3dc origin = EndSeaShadowRenderer.getLastRenderOrigin();

        // 1.21.1: renderTime = (float) player.tickCount + partialTick。
        // 这里必须用玩家的 tickCount，不能用自增计数器：自增计数器在换维度/重生后不会重置，
        // 相位会和玩家的 tickCount 越差越远，表现为水面纹理整体偏了一个固定距离。
        final LocalPlayer player = minecraft.player;
        final float renderTime = (player == null ? 0.0f : (float) player.tickCount)
                + minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);

        // 1.21.1 的 pose 栈：translate(原点-相机) -> scale(128,1,128) -> translate(0, startY-相机Y, 0)。
        // 26.2 的提交节点里 ModelViewMat 由框架给出（只含相机旋转），所以把变换烘焙进顶点。
        final Matrix4f matrix = new Matrix4f()
                .translate((float) (origin.x() - cameraPos.x), 0.0f, (float) (origin.z() - cameraPos.z))
                .scale(PLANE_HALF_SIZE, 1.0f, PLANE_HALF_SIZE)
                .translate(0.0f, (float) (physics.startY() - cameraPos.y), 0.0f);

        final float uvScroll = (float) Mth.frac(renderTime / UV_SCROLL_TICKS)
                + (float) (origin.z() / PLANE_HALF_SIZE * (double) UV_TILES / 2.0);
        final float uvOriginX = (float) (origin.x() / PLANE_HALF_SIZE * (double) UV_TILES / 2.0);

        context.submitNodeCollector().submitCustomGeometry(new PoseStack(), END_SEA, (pose, builder) -> {
            for (int layer = 0; layer < LAYER_COUNT; layer++) {
                final Vec3 color = LAYER_COLORS[layer % LAYER_COLORS.length];
                final float y = -layer * LAYER_SPACING;
                // 1.21.1: parallelUVShift = (color.x + color.y) + 原点相关的常数
                final float u = uvOriginX + (float) (color.x + color.y);

                // 层相对 StartY 的高度（0、0.5、…、23.5），编码进颜色 alpha 传给片元着色器。
                final float layerOffset = -y;

                addVertex(builder, matrix, -1.0f, y, -1.0f, u, uvScroll, color, layerOffset);
                addVertex(builder, matrix, 1.0f, y, -1.0f, u + UV_TILES, uvScroll, color, layerOffset);
                addVertex(builder, matrix, 1.0f, y, 1.0f, u + UV_TILES, uvScroll + UV_TILES, color, layerOffset);
                addVertex(builder, matrix, -1.0f, y, 1.0f, u, uvScroll + UV_TILES, color, layerOffset);
            }
        });
    }

    /** {@link #LAYER_OFFSET_SCALE}：layerOffset（0..23.5）压到 0..1 的 8 位 alpha 里。 */
    private static final float LAYER_OFFSET_SCALE = 32.0f;

    private static void addVertex(final VertexConsumer builder, final Matrix4f matrix,
                                  final float x, final float y, final float z,
                                  final float u, final float v, final Vec3 color, final float layerOffset) {
        // 颜色 alpha 通道借用为 layerOffset（1.21.1 这里恒为 1.0，因为它把 layerOffset
        // 放在 uniform/局部变量里；提交节点没有自定义 uniform，只能走顶点属性）。
        // 精度 = 32 / 255 ≈ 0.125 格，对 10 格幂 3 衰减而言可以忽略。
        builder.addVertex(matrix, x, y, z)
                .setColor((float) color.x, (float) color.y, (float) color.z, layerOffset / LAYER_OFFSET_SCALE)
                .setUv(u, v);
    }
}
