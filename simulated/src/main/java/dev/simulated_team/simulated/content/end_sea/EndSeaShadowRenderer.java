package dev.simulated_team.simulated.content.end_sea;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.simulated_team.simulated.Simulated;
import dev.simulated_team.simulated.content.blocks.void_anchor.VoidAnchorBlockEntity;
import dev.simulated_team.simulated.util.SimpleSubLevelGroupRenderer;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.client.render.framebuffer.AdvancedFbo;
import foundry.veil.api.client.render.post.PostPipeline;
import foundry.veil.api.client.render.post.PostPipelineSpec;
import foundry.veil.api.client.render.post.PostProcessingManager;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.Position;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.Vector4f;

/**
 * 末地海阴影图渲染器（26.2 重建版）。
 *
 * <p>1.21.1 的做法：在 {@code VeilRenderLevelStageEvent.Stage.AFTER_LEVEL} 里把阴影体积内的
 * 子世界渲染进 1024×1024 的 {@code AdvancedFbo}（颜色 = 强度、深度 = 结构表面），然后跑 5 次
 * {@code spread_end_sea} 做软阴影。水面着色器采样这两张图决定「哪一层、哪个位置可见」。</p>
 *
 * <p>26.2 没有 Veil，这里用同一套 {@link AdvancedFbo} 兼容层 + 原版
 * {@link SimpleSubLevelGroupRenderer}（它会把子世界的<b>真实方块模型</b>提交进 FBO）。</p>
 */
public final class EndSeaShadowRenderer {
    /** 阴影体积半径；1.21.1 的 ortho 投影是 ±128。 */
    public static final float SHADOW_VOLUME_RADIUS = 128.0f;
    /** 阴影图分辨率（1.21.1 也是 1024）。 */
    private static final int SHADOW_MAP_SIZE = 1024;
    /** 1.21.1: 5 次 ping-pong。 */
    private static final int SPREAD_ITERATIONS = 5;

    /** 水面着色器里 ShadowDepthSampler 的贴图 id。 */
    public static final Identifier SHADOW_DEPTH_TEXTURE = Simulated.path("end_sea_shadow_depth");
    /** 水面着色器里 ShadowStrengthSampler 的贴图 id。 */
    public static final Identifier SHADOW_STRENGTH_TEXTURE = Simulated.path("end_sea_shadow_strength");

    private static final Identifier SHADOW_FRAMEBUFFER = Simulated.path("end_sea_shadows");
    private static final Identifier SWAP_FRAMEBUFFER = Simulated.path("end_sea_shadow_swap");
    private static final Identifier SPREAD_PIPELINE = Simulated.path("spread_end_sea");
    /**
     * 临时开关：自造 Veil 层的 PostPipeline 在 26.2 上会触发驱动级崩溃
     * （{@code nglNamedBufferSubData} 越界），修好之前不跑 spread。
     */
    private static final boolean SPREAD_DISABLED = true;

    private static final Vector4f CLEAR_COLOR = new Vector4f(0f, 0f, 0f, 0f);
    private static final Matrix4f PROJECTION_MAT = new Matrix4f();
    private static final ProjectionMatrixBuffer PROJECTION_BUFFER =
            new ProjectionMatrixBuffer("Simulated end sea shadows");
    /** 1.21.1: {@code new Quaternionf().rotateX(-PI / 2)} —— 从水下朝 +Y 看。 */
    private static final Quaternionf ORIENTATION = new Quaternionf().rotateX(-1.5707964f);

    private static final Vector3d SHADOW_CAMERA_POSITION = new Vector3d();
    private static final List<Vector3d> VOID_ANCHORS = new ArrayList<>();

    private static AdvancedFbo shadowsFramebuffer;
    private static AdvancedFbo swapFramebuffer;
    private static FboTexture depthTexture;
    private static FboTexture strengthTexture;
    private static boolean renderingShadowMap;
    private static boolean spreadRegistered;
    private static boolean failureLogged;
    private static boolean loggedFirstShadowMap;
    private static boolean loggedEmptyVolume;

    private EndSeaShadowRenderer() {
    }

    public static boolean isEnabled() {
        return true;
    }

    public static boolean renderingShadowMap() {
        return renderingShadowMap;
    }

    public static boolean isReady() {
        return shadowsFramebuffer != null;
    }

    /** 水面网格原点（= 阴影相机位置），x/z 吸附到整数，y = startY - 128。 */
    public static Vector3dc getLastRenderOrigin() {
        return SHADOW_CAMERA_POSITION;
    }

    /** 每帧更新阴影相机/水面网格原点。 */
    public static void updateShadowCamera(final Vec3 cameraPosition, final double startY) {
        SHADOW_CAMERA_POSITION.set(
                Math.floor(cameraPosition.x),
                startY - SHADOW_VOLUME_RADIUS,
                Math.floor(cameraPosition.z));
    }

    /** 1.21.1 的 ortho 投影（±128，近 0.5，远 128）。 */
    public static Matrix4f shadowProjection() {
        return PROJECTION_MAT.identity().ortho(
                -SHADOW_VOLUME_RADIUS, SHADOW_VOLUME_RADIUS,
                -SHADOW_VOLUME_RADIUS, SHADOW_VOLUME_RADIUS,
                0.5f, SHADOW_VOLUME_RADIUS);
    }

    /**
     * 记录一个虚空锚点（裂缝贴片用）。1.21.1 用
     * {@code Sable.HELPER.projectOutOfSubLevel} 把子世界里的坐标投影回主世界。
     */
    public static void addVoidAnchor(final VoidAnchorBlockEntity voidAnchor) {
        final var level = voidAnchor.getLevel();
        if (level == null) {
            return;
        }

        final Vector3d world = Sable.HELPER.projectOutOfSubLevel(
                level, JOMLConversion.atCenterOf(voidAnchor.getBlockPos()), new Vector3d());

        for (final Vector3d existing : VOID_ANCHORS) {
            if (existing.distanceSquared(world) < 1.0E-4) {
                return;
            }
        }

        VOID_ANCHORS.add(world);
    }

    /** 每帧消费完后清空，避免无限增长。 */
    public static void clearVoidAnchors() {
        VOID_ANCHORS.clear();
    }

    /**
     * 渲染本帧的阴影图，并跑 5 次 spread。
     *
     * <p>必须在 {@code COLLECT_SUBMITS} 里、提交水面之前调用：那时没有活动的 RenderPass，
     * 且水面在同一个收集阶段随后提交，采样到的就是本帧的图。</p>
     */
    public static void renderShadowMap(final ClientLevel level, final Camera camera, final EndSeaPhysics physics) {
        if (!isEnabled() || ensureFramebuffers() == null) {
            return;
        }

        updateShadowCamera(camera.position(), physics.startY());

        renderingShadowMap = true;
        try {
            submitShadowGeometry(level);
            runSpread();
        } catch (final RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                Simulated.LOGGER.error("Failed to render the end sea shadow map; end sea stays hidden", e);
            }
        } finally {
            renderingShadowMap = false;
        }
    }

    /**
     * 把阴影体积内的子世界画进阴影图 —— 渲染的是<b>真实方块模型</b>。
     *
     * <p>早期版本用每个子世界的包围盒长方体代替，结果是水面遮罩是矩形、并且整体比原版低几格
     * （盒子底面比真实船底更低）。这里改回 1.21.1 的做法：直接调用
     * {@link SimpleSubLevelGroupRenderer#renderGroup}，它会把 plot 里每个非空气方块解析成模型
     * 并提交进 {@link AdvancedFbo}，深度图里就是真实的船体表面。</p>
     */
    private static void submitShadowGeometry(final ClientLevel level) {
        final AdvancedFbo target = ensureFramebuffers();
        if (target == null) {
            return;
        }

        final Vector3d origin = SHADOW_CAMERA_POSITION;
        final BoundingBox3dc volume = new BoundingBox3d(
                origin.x - SHADOW_VOLUME_RADIUS, origin.y + 0.5, origin.z - SHADOW_VOLUME_RADIUS,
                origin.x + SHADOW_VOLUME_RADIUS, origin.y + SHADOW_VOLUME_RADIUS, origin.z + SHADOW_VOLUME_RADIUS);

        final ObjectArrayList<ClientSubLevel> subLevels = new ObjectArrayList<>();
        for (final SubLevel subLevel : Sable.HELPER.getAllIntersecting(level, volume)) {
            subLevels.add((ClientSubLevel) subLevel);
        }

        if (subLevels.isEmpty()) {
            // 没有结构就没有遮罩：清空阴影图后水面会整层 discard。
            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                    target.target().getColorTexture(), CLEAR_COLOR,
                    target.target().getDepthTexture(), 1.0);
            if (!loggedEmptyVolume) {
                loggedEmptyVolume = true;
                Simulated.LOGGER.info(
                        "End sea shadow volume at ({}, {}, {}) r={} contains no sub-levels; the sea stays invisible "
                                + "until a structure is in range (startY-based volume, faithful to 1.21.1)",
                        origin.x, origin.y, origin.z, SHADOW_VOLUME_RADIUS);
            }
            return;
        }

        if (!loggedFirstShadowMap) {
            loggedFirstShadowMap = true;
            Simulated.LOGGER.info("End sea shadow map active: {} sub-level(s) inside the shadow volume", subLevels.size());
        }

        // 1.21.1 的调用（逐项对齐）：
        //   SimpleSubLevelGroupRenderer.renderGroup(level, subLevels, fbo, new Matrix4f(),
        //       PROJECTION_MAT, SHADOW_CAMERA_POSITION, orientation, 8.0f, false);
        SimpleSubLevelGroupRenderer.renderGroup(level, subLevels, target,
                new Matrix4f(), shadowProjection(), origin, ORIENTATION, 8.0f, false);
    }

    /**
     * 5 次 ping-pong 模糊（1.21.1 就是 5 次，每次 2 个 blit）：
     * 第 1 次 shadows→swap，第 2 次 swap→shadows … 偶数次之后结果仍在 shadows 里。
     */
    private static void runSpread() {
        // 26.2 自造 Veil 层的 PostPipeline 在 uniform buffer 上传阶段会让显卡驱动崩溃
        // （hs_err_pid*.log：EXCEPTION_ACCESS_VIOLATION in nglNamedBufferSubData）。在把它修好之前
        // 跳过 5 次 ping-pong spread：水面仍然只在结构投影处出现，只是边缘是硬的、强度没有衰减，
        // 但不会再崩客户端。修好 PostPipeline 后把 SPREAD_DISABLED 改回 false 即可恢复软阴影。
        if (SPREAD_DISABLED) {
            return;
        }

        final AdvancedFbo source = ensureFramebuffers();
        final AdvancedFbo swap = swapFramebuffer;
        if (source == null || swap == null) {
            return;
        }

        final PostProcessingManager post = VeilRenderSystem.renderer().getPostProcessingManager();
        final PostPipeline pipeline = post.getPipeline(SPREAD_PIPELINE);
        if (pipeline == null) {
            return;
        }

        final PostPipeline.Context context = post.getPostPipelineContext();
        for (int i = 0; i < SPREAD_ITERATIONS; i++) {
            context.setFramebuffer(SHADOW_FRAMEBUFFER, source);
            context.setFramebuffer(SWAP_FRAMEBUFFER, swap);
            post.runPipeline(pipeline, false);

            context.setFramebuffer(SHADOW_FRAMEBUFFER, swap);
            context.setFramebuffer(SWAP_FRAMEBUFFER, source);
            post.runPipeline(pipeline, false);
        }
    }

    private static @Nullable AdvancedFbo ensureFramebuffers() {
        if (shadowsFramebuffer != null && swapFramebuffer != null) {
            return shadowsFramebuffer;
        }

        try {
            if (!spreadRegistered) {
                spreadRegistered = true;
                registerSpreadPipeline();
            }

            shadowsFramebuffer = AdvancedFbo.withSize(SHADOW_MAP_SIZE, SHADOW_MAP_SIZE)
                    .addColorTextureBuffer()
                    .setDepthTextureBuffer()
                    .build(true);
            swapFramebuffer = AdvancedFbo.withSize(SHADOW_MAP_SIZE, SHADOW_MAP_SIZE)
                    .addColorTextureBuffer()
                    .setDepthTextureBuffer()
                    .build(true);

            final TextureManager textures = Minecraft.getInstance().getTextureManager();
            // 两个都用 NEAREST：阴影图是“有没有结构”的硬信息（spread 暂时禁用 → 本来就是硬边），
            // 线性插值只会在边缘糊出半格渐变，和 1.21.1 的观感不符。
            // 阴影遮罩必须用线性过滤：NEAREST 时相机/结构每移动一个纹素，depth 与 strength 就整体
            // 跳变一次，48 层 alpha 同时跳变 → 观感上整片水面闪烁（用户实测反馈）。
            // 颜色纹理（Sampler0）仍然是 NEAREST，所以贴图本身不会变糊。
            depthTexture = new FboTexture(shadowsFramebuffer.depthView(), FilterMode.LINEAR);
            strengthTexture = new FboTexture(shadowsFramebuffer.colorView(), FilterMode.LINEAR);
            textures.register(SHADOW_DEPTH_TEXTURE, depthTexture);
            textures.register(SHADOW_STRENGTH_TEXTURE, strengthTexture);
            return shadowsFramebuffer;
        } catch (final RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                Simulated.LOGGER.error("Failed to allocate the end sea shadow framebuffers; end sea is disabled", e);
            }
            shadowsFramebuffer = null;
            swapFramebuffer = null;
            depthTexture = null;
            strengthTexture = null;
            return null;
        }
    }

    /**
     * 注册 {@code simulated:spread_end_sea} 后处理。
     *
     * <p>注册时机可以很晚：26.2 的 {@code RenderPass.setPipeline} 会通过
     * {@code GpuDevice.getOrCompilePipeline} 惰性编译（ShaderManager 的预编译只是预热），
     * 所以不需要赶在第一次资源重载之前。</p>
     */
    private static void registerSpreadPipeline() {
        VeilRenderSystem.renderer().getPostProcessingManager().register(new PostPipelineSpec(
                SPREAD_PIPELINE,
                SHADOW_FRAMEBUFFER,
                SWAP_FRAMEBUFFER,
                "DiffuseSampler0",
                // 26.2 的 post pass 关掉了深度写入，1.21.1 spread 里“模糊深度”的那部分无法实现，
                // 所以深度采样留空，只模糊强度（alpha）。
                null,
                List.of("SpreadConfig"),
                Map.of(),
                new BlendFunction(BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE, BlendFactor.ZERO)));
    }

    /**
     * 把离屏目标的 attachment 包成一个 {@link AbstractTexture}，好让
     * {@code RenderSetup.withTexture(...)} 能按贴图 id 取样（26.2 的 RenderSetup 只接受
     * 贴图 id，没有“直接绑 GpuTextureView”的口子）。
     *
     * <p>{@code close()} 是空实现：真实资源归 {@link AdvancedFbo} 所有。</p>
     */
    private static final class FboTexture extends AbstractTexture {
        private final GpuSampler clampSampler;

        private FboTexture(final GpuTextureView view, final FilterMode filterMode) {
            this.textureView = view;
            // 深度纹理用 NEAREST：部分驱动对 DEPTH 纹理的线性过滤没有保证。
            this.clampSampler = RenderSystem.getSamplerCache().getClampToEdge(filterMode);
        }

        @Override
        public GpuSampler getSampler() {
            return this.clampSampler;
        }

        @Override
        public void close() {
            // 资源由 AdvancedFbo 持有，这里不能释放。
        }
    }
}
