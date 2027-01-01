package dev.simulated_team.simulated.index;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.zurrtum.create.client.AllSpecialTextures;
import com.zurrtum.create.client.foundation.render.CreateRenderTypes;
import dev.simulated_team.simulated.Simulated;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.resources.Identifier;

public final class SimRenderTypes {

    /**
     * Forces this class's static initializers to run.
     *
     * <p>{@link net.minecraft.client.renderer.RenderPipelines#register} only inserts into a
     * map, and {@code ShaderManager} reads that map exactly once — during the first resource
     * reload. A pipeline registered afterwards is never handed to the compiler, so
     * {@code PipelineCache} has no entry for it and every draw using it is dropped silently.
     * Call this from the client entrypoint, before that reload happens.
     */
    public static void init() {
    }

    // Split translucent laser composition into two commutative operations.
    // This keeps intersecting colors stable when camera-based quad order flips.
    private static final BlendFunction LASER_ATTENUATION_BLEND = new BlendFunction(
            BlendFactor.ZERO, BlendFactor.ONE_MINUS_SRC_ALPHA,
            BlendFactor.ZERO, BlendFactor.ONE);
    private static final BlendFunction LASER_EMISSION_BLEND = new BlendFunction(
            BlendFactor.SRC_ALPHA, BlendFactor.ONE,
            BlendFactor.ZERO, BlendFactor.ONE);

    // Native 1.21 core-shader port of the original Veil laser. The vertex format,
    // blend, cull, depth-write and primitive mode intentionally match upstream.
    private static final RenderPipeline LASER_PIPELINE = nativeLaserPipeline("laser", true);

    // Fabric draws this variant after translucent terrain. It still depth-tests
    // against the world, but must not put the near-camera wall into the depth
    // buffer before particles and clouds are rendered.
    private static final RenderPipeline LASER_LATE_ATTENUATION_PIPELINE =
            mixedLaserPipeline("laser_late_attenuation", LASER_ATTENUATION_BLEND);
    private static final RenderPipeline LASER_LATE_PIPELINE =
            mixedLaserPipeline("laser_late", LASER_EMISSION_BLEND);

    // A distinct copy of the proven late native pipeline for Iris. It is drawn
    // only after Iris finalizes its world composite, so Iris never substitutes a
    // shader-pack program for the laser core shader.
    private static final RenderPipeline LASER_IRIS_COMPOSITE_ATTENUATION_PIPELINE =
            mixedLaserPipeline("laser_iris_composite_attenuation", LASER_ATTENUATION_BLEND);
    private static final RenderPipeline LASER_IRIS_COMPOSITE_PIPELINE =
            mixedLaserPipeline("laser_iris_composite", LASER_EMISSION_BLEND);

    // A deliberately faint additive pass around the post-composite Iris beam.
    // Keeping it separate prevents the glow blend from changing the proven core.
    private static final RenderPipeline LASER_IRIS_GLOW_PIPELINE =
            irisLaserGlowPipeline("laser_iris_glow");

    private static final RenderPipeline BLOCK_TRANSLUCENT_PIPELINE = terrainPipeline(
            "block_translucent", DefaultVertexFormat.BLOCK, true);

    // 26.3: core/rendertype_text_see_through no longer exists; see-through text is now core/text
    // plus the IS_SEE_THROUGH shader define (the vanilla RenderPipelines.TEXT_SEE_THROUGH is just
    // TEXT_SNIPPET + that define). The pipeline declares no SAMPLER2, so not reading the lightmap
    // under IS_SEE_THROUGH is safe; UV2 in the vertex format is just an unconsumed extra attribute matched by name.
    private static final RenderPipeline LOCK_PIPELINE = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Simulated.path("pipeline/lock"))
            .withVertexShader("core/text")
            .withFragmentShader("core/text")
            .withShaderDefine("IS_SEE_THROUGH")
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            // 26.3: DepthTestFunction.NO_DEPTH_TEST -> CompareOp.ALWAYS_PASS, with depth write off
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

    // Reuse the vanilla shader-compatible lightning pipeline, but draw to the main target.
    // RenderType.lightning() writes to the weather target, which has already been composited
    // by the time shader-pack-safe staff overlays are drawn.
    private static final RenderType STAFF_OVERLAY = create(
            "simulated_staff_overlay", RenderPipelines.LIGHTNING);

    // 26.2 executeTranslucent order: texts -> translucentCustomGeometry (the selection box draws here) ->
    // translucentBlocksAndItems (crystals/translucent blocks draw here). Both LIGHTNING and ENTITY_TRANSLUCENT_CULL
    // inherit DepthStencilState.DEFAULT (writeDepth=true): the selection faces/edges draw first and write depth,
    // depth-rejecting every overlapping crystal pixel - the root cause of crystals turning transparent where the box overlaps.
    // Fix: clone both pipelines with depth write disabled (depth test kept) so the box no longer pollutes the depth buffer.
    // (ENTITY_SNIPPET/MATRICES_FOG_SNIPPET are private, so the clones are built from scratch using the raw
    //  LIGHTNING = GLOBALS+MATRICES_PROJECTION+FOG + core/rendertype_lightning +
    //  javap-recovered parameters: BlendFunction.LIGHTNING + POSITION_COLOR + QUADS + DEFAULT (depth write off);
    //  ENTITY_TRANSLUCENT_CULL = ENTITY_SNIPPET (core/entity, DEFAULT depth, cull) +
    //  ALPHA_CUTOUT 0.1 + SAMPLER1 + TRANSLUCENT (depth write off).)
    private static final RenderPipeline STAFF_SELECTION_EDGE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder()
                    .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                    .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.FOG)
                    .withLocation(Simulated.path("pipeline/staff_selection_edge"))
                    .withVertexShader("core/rendertype_lightning")
                    .withFragmentShader("core/rendertype_lightning")
                    .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .build());
    private static final RenderPipeline STAFF_SELECTION_FACE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder()
                    .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                    .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.FOG)
                    .withBindGroupLayout(BindGroupLayouts.LIGHTING)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER2)
                    .withLocation(Simulated.path("pipeline/staff_selection_face"))
                    .withVertexShader("core/entity")
                    .withFragmentShader("core/entity")
                    .withShaderDefine("ALPHA_CUTOUT", 0.1f)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(true)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .build());

    private static final RenderType STAFF_SELECTION_EDGE = create(
            "simulated_staff_selection_edge", STAFF_SELECTION_EDGE_PIPELINE);
    private static final RenderType STAFF_SELECTION_FACE = RenderType.create(
            "simulated_staff_selection_face", RenderSetup.builder(STAFF_SELECTION_FACE_PIPELINE)
                    .withTexture("Sampler0", AllSpecialTextures.CHECKERED.getLocation())
                    .useLightmap().useOverlay().createRenderSetup());
    private static final RenderType LASER = createSorted(
            "simulated_laser", LASER_PIPELINE);
    private static final RenderType LASER_LATE_ATTENUATION = create(
            "simulated_laser_late_attenuation", LASER_LATE_ATTENUATION_PIPELINE);
    private static final RenderType LASER_LATE = create(
            "simulated_laser_late", LASER_LATE_PIPELINE);
    private static final RenderType LASER_IRIS_COMPOSITE_ATTENUATION = create(
            "simulated_laser_iris_composite_attenuation", LASER_IRIS_COMPOSITE_ATTENUATION_PIPELINE);
    private static final RenderType LASER_IRIS_COMPOSITE = create(
            "simulated_laser_iris_composite", LASER_IRIS_COMPOSITE_PIPELINE);
    private static final RenderType LASER_IRIS_GLOW = create(
            "simulated_laser_iris_glow", LASER_IRIS_GLOW_PIPELINE);
    private static final RenderType LENS = net.minecraft.client.renderer.rendertype.RenderTypes.cutoutMovingBlock();

    private static final RenderType LOCK = RenderType.create(
            "simulated_lock", RenderSetup.builder(LOCK_PIPELINE)
                    .withTexture("Sampler0", Simulated.path("textures/gui/lock.png"))
                    .useLightmap().createRenderSetup());

    // Iris cannot classify mod-defined terrain pipelines. A vanilla entity
    // pipeline keeps the standalone rope texture visible in shader passes.
    private static final RenderType ROPE = net.minecraft.client.renderer.rendertype.RenderTypes.entityCutout(
            Simulated.path("textures/block/rope_particle.png"), false);

    private static final RenderType BLOCK_TRANSLUCENT = RenderType.create(
            "simulated_block_translucent", RenderSetup.builder(BLOCK_TRANSLUCENT_PIPELINE)
                    .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS)
                    // Translucent terrain quads must be back-to-front before upload.
                    .useLightmap().sortOnUpload().createRenderSetup());

    /**
     * Shader-pack-safe layer for textured placement previews.
     *
     * <p>The moving-block shader discards vertex alpha in some packs, while the
     * entity translucent shader can treat a world-space ghost as a refractive
     * entity. The translucent particle pipeline accepts the attributes emitted
     * by baked block models, preserves vertex color/alpha, and can still sample
     * the block atlas.</p>
     */
    private static final RenderType GHOST_BLOCK = RenderType.create(
            "simulated_ghost_block", RenderSetup.builder(RenderPipelines.TRANSLUCENT_PARTICLE)
                    .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS)
                    .useLightmap().createRenderSetup());

    private SimRenderTypes() {
    }

    private static RenderPipeline nativeLaserPipeline(final String name, final boolean depthWrite) {
        return RenderPipelines.register(RenderPipeline.builder()
                .withLocation(Simulated.path("pipeline/" + name))
                .withVertexShader(Simulated.path("core/laser"))
                .withFragmentShader(Simulated.path("core/laser"))
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withCull(false)
                // 26.2 uses reversed-Z (depth buffer far=0, near=1, clear depth=0; vanilla pipelines use
                // GREATER_THAN_OR_EQUAL throughout). The 1.21 LESS_THAN here inverts the depth test:
                // the beam is discarded when unoccluded (background depth ~= 0) and passes when
                // occluded by a block (the wall ahead writes a larger depth) - i.e. rendered only when hidden.
                // Matching DepthStencilState.DEFAULT's GREATER_THAN_OR_EQUAL restores the 1.21.1 behavior.
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, depthWrite))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .build());
    }

    private static RenderPipeline irisLaserGlowPipeline(final String name) {
        return RenderPipelines.register(RenderPipeline.builder()
                .withLocation(Simulated.path("pipeline/" + name))
                .withVertexShader(Simulated.path("core/laser"))
                .withFragmentShader(Simulated.path("core/laser"))
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                .withCull(false)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .build());
    }

    private static RenderPipeline mixedLaserPipeline(final String name, final BlendFunction blend) {
        return RenderPipelines.register(RenderPipeline.builder()
                .withLocation(Simulated.path("pipeline/" + name))
                .withVertexShader(Simulated.path("core/laser"))
                .withFragmentShader(Simulated.path("core/laser"))
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withColorTargetState(new ColorTargetState(blend))
                .withCull(false)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .build());
    }

    private static RenderPipeline terrainPipeline(final String name, final VertexFormat format,
                                                  final boolean translucent) {
        final RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(Simulated.path("pipeline/" + name))
                .withVertexShader("core/block")
                .withFragmentShader("core/block")
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withBindGroupLayout(BindGroupLayouts.LIGHTING)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
                .withShaderDefine("ALPHA_CUTOUT", 0.1f)
                .withVertexBinding(0, format)
                .withPrimitiveTopology(PrimitiveTopology.QUADS);
        if (translucent) {
            builder.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
        }
        return RenderPipelines.register(builder.build());
    }

    private static RenderType create(final String name, final RenderPipeline pipeline) {
        return RenderType.create(name, RenderSetup.builder(pipeline).createRenderSetup());
    }

    private static RenderType createSorted(final String name, final RenderPipeline pipeline) {
        // The original Veil render type sorts its translucent quads on upload.
        return RenderType.create(name, RenderSetup.builder(pipeline).sortOnUpload().createRenderSetup());
    }

    public static RenderType staffOverlay() {
        return STAFF_OVERLAY;
    }

    public static RenderType staffSelectionEdge() {
        return STAFF_SELECTION_EDGE;
    }

    public static RenderType staffSelectionFace() {
        return STAFF_SELECTION_FACE;
    }

    public static RenderType laser() {
        return LASER;
    }

    public static RenderType lateLaser() {
        return LASER_LATE;
    }

    public static RenderType lateLaserAttenuation() {
        return LASER_LATE_ATTENUATION;
    }

    public static RenderType irisCompositeLaser() {
        return LASER_IRIS_COMPOSITE;
    }

    public static RenderType irisCompositeLaserAttenuation() {
        return LASER_IRIS_COMPOSITE_ATTENUATION;
    }

    public static RenderType irisCompositeLaserGlow() {
        return LASER_IRIS_GLOW;
    }

    public static RenderType lens() {
        return LENS;
    }

    public static RenderType lock() {
        return LOCK;
    }

    public static RenderType rope() {
        return ROPE;
    }

    public static RenderType blockTranslucent() {
        return BLOCK_TRANSLUCENT;
    }

    public static RenderType ghostBlock() {
        return GHOST_BLOCK;
    }

    public static RenderType itemGlowingSolid(boolean shadersActive) {
        return shadersActive ? Sheets.cutoutBlockItemSheet() : CreateRenderTypes.itemGlowingSolid();
    }

    public static RenderType itemGlowingTranslucent(boolean shadersActive) {
        return shadersActive ? Sheets.translucentBlockItemSheet() : CreateRenderTypes.itemGlowingTranslucent();
    }

    public static RenderType spring(final Identifier texture) {
        // Use a vanilla pipeline so Iris can map the render type into shader packs.
        // The old Veil spring shader is not available in the 1.21.10 Fabric port.
        //
        // SpringRenderer emits a second, inward-facing copy of the mesh at exactly the
        // same positions, only with reversed winding. The two passes are therefore only
        // distinguishable by back-face culling: front-facing from outside comes from pass
        // one, front-facing from inside comes from pass two. 26.3 splits this into two
        // pipelines and RenderTypes.entityCutout() is the *unculled* one (it calls
        // withCull(false)), so both copies land in the same depth buffer and z-fight.
        // entityCutoutCull() has the identical RenderSetup but keeps the default culling.
        return net.minecraft.client.renderer.rendertype.RenderTypes.entityCutoutCull(texture);
    }
}
