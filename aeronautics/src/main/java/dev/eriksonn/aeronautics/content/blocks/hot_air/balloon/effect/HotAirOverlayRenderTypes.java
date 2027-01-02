package dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.effect;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.eriksonn.aeronautics.Aeronautics;
import dev.simulated_team.simulated.client.render.OptionalShaderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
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

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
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
            .build();

    private static final RenderType OVERLAY = RenderType.create(
            "aeronautics_hot_air_overlay",
            RenderSetup.builder(PIPELINE)
                    .withTexture("Sampler0", SIDE_TEXTURE)
                    .withTexture("Sampler1", TOP_TEXTURE)
                    .createRenderSetup()
    );

    private HotAirOverlayRenderTypes() {
    }

    public static boolean isReady() {
        return OptionalShaderPipeline.isReady(PIPELINE);
    }

    public static RenderType overlay() {
        return OVERLAY;
    }
}
