package dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.effect;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.eriksonn.aeronautics.Aeronautics;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * 26.2 版的热空气 overlay 渲染类型。
 *
 * <p>1.21.1 通过 Veil 的 {@code hot_air_overlay} 着色器程序 + 自建 FBO 绘制，再用
 * {@code soft_light} 后处理把结果混到屏幕上。26.2 没有 Veil，也没有帧缓冲绑定概念，
 * 所以这里把 overlay 直接作为半透明世界几何提交：几何、贴图与逐顶点调制保持一致，
 * 混合方式由 soft-light 退化为常规 alpha 混合（第一版范围，见审计任务 A-5）。</p>
 *
 * <p>原始着色器的两个 uniform 已前移到 CPU 侧：
 * {@code CutoffY}（液面裁剪）折算成顶点 alpha，
 * {@code Scroll}（纹理滚动）折算成顶点 UV 偏移，见
 * {@link HeatedCulledRenderRegionBuilder#renderHeated}。</p>
 */
public final class HotAirOverlayRenderTypes {
    /** 侧面热空气贴图，对应 1.21.1 的 {@code textures/special/heat_overlay.png}。 */
    public static final Identifier SIDE_TEXTURE = Aeronautics.path("textures/special/heat_overlay.png");
    /** 顶/底面熔岩贴图，对应 1.21.1 的 {@code textures/special/lava_still.png}。 */
    public static final Identifier TOP_TEXTURE = Aeronautics.path("textures/special/lava_still.png");

    private static final RenderPipeline PIPELINE = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Aeronautics.path("pipeline/hot_air_overlay"))
            .withVertexShader(Aeronautics.path("core/hot_air_overlay"))
            .withFragmentShader(Aeronautics.path("core/hot_air_overlay"))
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            // 1.21.1 用 glCullFace(GL_FRONT) 只画背面（相机在气球内部时看到的是
            // 热气区域表面的背面）。26.2 的 RenderPipeline 无法指定剔除面方向，
            // 因此关闭剔除、双面绘制，深度测试仍然按面位置正确遮挡。
            .withCull(false)
            // 1.21.1 用 polygonOffset(-0.5, -30) 把 overlay 从方块表面拉开；这里
            // 改为几何内缩（见 HeatedCulledRenderRegionBuilder.INSET），
            // 不依赖 reversed-Z 下 offset 的符号语义。
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

    private static final RenderType OVERLAY = RenderType.create(
            "aeronautics_hot_air_overlay",
            RenderSetup.builder(PIPELINE)
                    .withTexture("Sampler0", SIDE_TEXTURE)
                    .withTexture("Sampler1", TOP_TEXTURE)
                    .createRenderSetup()
    );

    private HotAirOverlayRenderTypes() {
    }

    /**
     * 触发本类的静态初始化。
     *
     * <p>{@link RenderPipelines#register} 只是往映射表里塞一条记录，而
     * {@code ShaderManager} 只在第一次资源重载时读取这张表；在这之后注册的
     * pipeline 永远不会进入编译，用到它的绘制会被静默丢弃。所以客户端入口
     * 必须尽早调用这个方法。</p>
     */
    public static void init() {
    }

    public static RenderType overlay() {
        return OVERLAY;
    }
}
