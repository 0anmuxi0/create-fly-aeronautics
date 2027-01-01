package dev.eriksonn.aeronautics.index.client;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.eriksonn.aeronautics.Aeronautics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.renderer.BindGroupLayouts;

public final class AeroRenderTypes {
    public static final Identifier LEVITITE_SHADER = Aeronautics.path("levitite/levitite");
    private static final Identifier FIRE_PALETTE =
            Aeronautics.path("textures/effects/fire_palette.png");

    /** levitite / pearlescent_levitite 的方块贴图（直接按文件名绑定，UV 走 0..1）。 */
    private static final Identifier LEVITITE_TEXTURE = Aeronautics.path("textures/block/levitite.png");
    private static final Identifier PEARLESCENT_LEVITITE_TEXTURE =
            Aeronautics.path("textures/block/pearlescent_levitite.png");
    /** 原 levitite.tesh 用的噪声图。 */
    public static final Identifier LEVITITE_NOISE = Aeronautics.path("textures/special/noise_composed.png");

    /** 基底层透明度：叠在原生方块面上，既要透出原方块又要能看出流动。 */
    private static final float LEVITITE_BASE_ALPHA = 0.62f;
    /** 幽灵层透明度（原版是 ghostLayerFullness * 0.3，方案 A 用常量）。 */
    private static final float LEVITITE_GHOST_ALPHA = 0.17f;
    /** 幽灵层顶点位移幅度（格）。 */
    private static final float LEVITITE_GHOST_DISPLACEMENT = 0.16f;

    private static final RenderPipeline BURNER_FLAME_PIPELINE =
            burnerFlamePipeline("burner_flame");

    // Iris composites its shader-pack targets after normal block-entity
    // rendering. Drawing a custom core shader into those targets can make the
    // otherwise opaque flame inherit the pack's transparency. This copy is
    // used only after Iris has completed that composite.
    private static final RenderPipeline BURNER_FLAME_IRIS_COMPOSITE_PIPELINE =
            burnerFlamePipeline("burner_flame_iris_composite");

    private static final RenderType BURNER_FLAME = RenderType.create(
            "aeronautics_burner_flame",
            burnerFlameState(BURNER_FLAME_PIPELINE)
    );

    private static final RenderType BURNER_FLAME_IRIS_COMPOSITE = RenderType.create(
            "aeronautics_burner_flame_iris_composite",
            burnerFlameState(BURNER_FLAME_IRIS_COMPOSITE_PIPELINE)
    );

    // ---- levitite（方案 A：CPU 预细分 + 顶点位移，26.2 core 着色器）----
    // 三个管线共用 assets/aeronautics/shaders/core/levitite.{vsh,fsh}，靠 #define 区分：
    //   LEVITITE_LAYER = 0 基底层（只做颜色流动）/ 1 幽灵层（几何位移）
    //   LEVITITE_GHOST_FORWARD = 1 幽灵层色相往 -0.45 方向、0 往 +0.25 方向
    // levitite 自定义管线（分步验证版）。
    //
    // 之前两次黑屏的教训：
    //  1) #moj_import <minecraft:globals.glsl> 在 core 着色器里没有生效 → C1503 undefined "Globals"；
    //  2) 手写 layout(std140) uniform Globals 后变成 C0000 syntax error at 2(25) ——
    //     怀疑是 withShaderDefine 注入的 #define 行被放在 #version 之前（burner_flame 没有
    //     shader define，所以它一直正常）。
    // 因此这一版：不用 globals、不用任何 withShaderDefine，只验证「管线+着色器能编译」。
    private static final RenderPipeline LEVITITE_BASE_PIPELINE =
            levititePipeline("levitite_base", levititeBaseBlend());

    private static final RenderType LEVITITE_BASE = levititeState("aeronautics_levitite",
            LEVITITE_BASE_PIPELINE, LEVITITE_TEXTURE);
    private static final RenderType PEARLESCENT_LEVITITE_BASE =
            levititeState("aeronautics_pearlescent_levitite", LEVITITE_BASE_PIPELINE,
                    PEARLESCENT_LEVITITE_TEXTURE);

    // 幽灵层：正向/反向两个色相方向各一条管线（原版靠 layerIndex + 色相偏移区分）。
    private static final RenderPipeline LEVITITE_GHOST_FORWARD_PIPELINE =
            levititeGhostPipeline("levitite_ghost_forward");
    private static final RenderPipeline LEVITITE_GHOST_BACK_PIPELINE =
            levititeGhostPipeline("levitite_ghost_back");

    private static final RenderType LEVITITE_GHOST_FORWARD = levititeState(
            "aeronautics_levitite_ghost_forward", LEVITITE_GHOST_FORWARD_PIPELINE, LEVITITE_TEXTURE);
    private static final RenderType PEARLESCENT_LEVITITE_GHOST_FORWARD = levititeState(
            "aeronautics_pearlescent_levitite_ghost_forward", LEVITITE_GHOST_FORWARD_PIPELINE,
            PEARLESCENT_LEVITITE_TEXTURE);
    private static final RenderType LEVITITE_GHOST_BACK = levititeState(
            "aeronautics_levitite_ghost_back", LEVITITE_GHOST_BACK_PIPELINE, LEVITITE_TEXTURE);
    private static final RenderType PEARLESCENT_LEVITITE_GHOST_BACK = levititeState(
            "aeronautics_pearlescent_levitite_ghost_back", LEVITITE_GHOST_BACK_PIPELINE,
            PEARLESCENT_LEVITITE_TEXTURE);

    private AeroRenderTypes() {
    }

    private static RenderPipeline burnerFlamePipeline(final String name) {
        return RenderPipelines.register(RenderPipeline.builder()
                .withLocation(Aeronautics.path("pipeline/" + name))
                .withVertexShader(Aeronautics.path("core/burner_flame"))
                .withFragmentShader(Aeronautics.path("core/burner_flame"))
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withCull(false)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .build());
    }

    private static RenderSetup burnerFlameState(final RenderPipeline pipeline) {
        return RenderSetup.builder(pipeline)
                .withTexture("Sampler0", FIRE_PALETTE)
                .createRenderSetup();
    }

    private static BlendFunction levititeGhostBlend() {
        // 叠加式发光（原版幽灵层也是往场景里“加”颜色）。
        return new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE,
                BlendFactor.ONE, BlendFactor.ONE);
    }

    public static void init() {
        // Force pipeline registration before Minecraft's first shader reload.
    }

    public static RenderType burnerFlame() {
        return BURNER_FLAME;
    }

    public static RenderType irisCompositeBurnerFlame() {
        return BURNER_FLAME_IRIS_COMPOSITE;
    }

    private static BlendFunction levititeBaseBlend() {
        return BlendFunction.TRANSLUCENT;
    }

    private static RenderPipeline levititePipeline(final String name, final BlendFunction blend) {
        return RenderPipelines.register(RenderPipeline.builder()
                .withLocation(Aeronautics.path("pipeline/" + name))
                .withVertexShader(Aeronautics.path("core/levitite"))
                .withFragmentShader(Aeronautics.path("core/levitite"))
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                .withColorTargetState(new ColorTargetState(blend))
                .withCull(false)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .build());
    }

    private static RenderPipeline levititeGhostPipeline(final String name) {
        return RenderPipelines.register(RenderPipeline.builder()
                .withLocation(Aeronautics.path("pipeline/" + name))
                .withVertexShader(Aeronautics.path("core/" + name))
                .withFragmentShader(Aeronautics.path("core/" + name))
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                .withColorTargetState(new ColorTargetState(levititeGhostBlend()))
                .withCull(false)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .build());
    }

    private static RenderType levititeState(final String name, final RenderPipeline pipeline,
                                            final Identifier texture) {
        return RenderType.create(name, RenderSetup.builder(pipeline)
                .withTexture("Sampler0", texture)
                .withTexture("Sampler1", LEVITITE_NOISE)
                .useLightmap()
                .createRenderSetup());
    }

    /** levitite 基底层（原 1.21.1 的自定义区块渲染层）。 */
    public static RenderType levitite() {
        return LEVITITE_BASE;
    }

    /** levitite 幽灵层（原 1.21.1 的 levititeGhosts 层，现在正/反两个方向各画一次）。 */
    public static RenderType levititeGhosts() {
        return LEVITITE_GHOST_FORWARD;
    }

    public static RenderType levititeBase(final boolean pearlescent) {
        return pearlescent ? PEARLESCENT_LEVITITE_BASE : LEVITITE_BASE;
    }

    public static RenderType levititeGhostForward(final boolean pearlescent) {
        return pearlescent ? PEARLESCENT_LEVITITE_GHOST_FORWARD : LEVITITE_GHOST_FORWARD;
    }

    public static RenderType levititeGhostBack(final boolean pearlescent) {
        return pearlescent ? PEARLESCENT_LEVITITE_GHOST_BACK : LEVITITE_GHOST_BACK;
    }
}