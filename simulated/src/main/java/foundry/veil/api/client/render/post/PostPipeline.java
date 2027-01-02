package foundry.veil.api.client.render.post;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderPassDescriptor;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.simulated_team.simulated.client.render.OptionalShaderPipeline;
import foundry.veil.api.client.render.framebuffer.AdvancedFbo;
import foundry.veil.api.client.render.shader.program.ShaderProgram;
import foundry.veil.api.client.render.shader.uniform.ShaderUniform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * A registered post-processing effect, executed as a single full-screen draw.
 *
 * <p>Veil ran these through an OpenGL "pinwheel" chain with a bound source and
 * destination framebuffer. 26.3 has no bound framebuffer concept, so the pass is
 * recorded directly: allocate a {@link RenderPass} over the output attachment, bind
 * the parsed std140 uniform blocks and the input textures, then draw one triangle
 * (the vertex shader expands it over the viewport, exactly like vanilla's post passes).
 */
public final class PostPipeline {
    private static final Logger LOGGER = LoggerFactory.getLogger("SimulatedPost");
    private static final Vector4f CLEAR_COLOR = new Vector4f(0f, 0f, 0f, 0f);
    private static final String UNIFORM_USAGE_LABEL = "post-uniform-";

    private final PostPipelineSpec spec;
    private final RenderPipeline pipeline;

    private final Map<String, GpuBuffer> uniformBuffers = new HashMap<>();
    private ShaderProgram program;
    private String vertexSource;
    private String fragmentSource;

    public PostPipeline(final PostPipelineSpec spec) {
        this.spec = spec;

        final BindGroupLayout.Builder layout = BindGroupLayout.builder();
        for (final String block : spec.uniformBlocks()) {
            layout.withUniform(block, UniformType.UNIFORM_BUFFER);
        }
        // 26.2: image samplers go through withSampler(String) (UniformType.COMBINED_IMAGE_SAMPLER is the 26.3 form)
        layout.withSampler(spec.colorSampler());
        if (spec.depthSampler() != null) {
            layout.withSampler(spec.depthSampler());
        }
        for (final String sampler : spec.textures().keySet()) {
            layout.withSampler(sampler);
        }

        final Identifier shader = Identifier.fromNamespaceAndPath(
                spec.location().getNamespace(), "post/" + spec.location().getPath());

        this.pipeline = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath(
                        spec.location().getNamespace(), "pipeline/post/" + spec.location().getPath()))
                .withVertexShader(shader)
                .withFragmentShader(shader)
                .withBindGroupLayout(layout.build())
                .withColorTargetState(new com.mojang.blaze3d.pipeline.ColorTargetState(spec.blend()))
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                .withCull(false)
                .withPrimitiveTopology(com.mojang.blaze3d.PrimitiveTopology.TRIANGLES)
                .build();
    }

    public Identifier location() {
        return this.spec.location();
    }

    public PostPipelineSpec spec() {
        return this.spec;
    }

    public boolean isReady() {
        return OptionalShaderPipeline.isReady(this.pipeline);
    }

    /**
     * @return the staged uniform, or {@code null} when neither shader stage declares it
     */
    public ShaderUniform getUniform(final String name) {
        final ShaderProgram program = this.program();
        return program == null ? null : program.getUniform(name);
    }

    /**
     * @return the staged uniform, failing loudly when the shader does not declare it
     */
    public ShaderUniform getUniformSafe(final String name) {
        final ShaderUniform uniform = this.getUniform(name);
        if (uniform == null) {
            throw new IllegalStateException(
                    "Post effect " + this.spec.location() + " declares no uniform named " + name);
        }
        return uniform;
    }

    /** Records and executes the full-screen pass for the framebuffers bound in {@code context}. */
    public void run(final Context context, final boolean clear) {
        if (!this.isReady()) {
            return;
        }
        final AdvancedFbo input = context.getFramebuffer(this.spec.inputFramebuffer());
        final AdvancedFbo output = context.getFramebuffer(this.spec.outputFramebuffer());
        if (input == null || output == null) {
            throw new IllegalStateException("Post effect " + this.spec.location()
                    + " is missing a framebuffer binding (input=" + this.spec.inputFramebuffer()
                    + ", output=" + this.spec.outputFramebuffer() + ")");
        }

        // 26.2: no getCompiledPipelineNullable (pipelines compile lazily on the driver); call setPipeline(RenderPipeline) directly
        final CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        this.uploadUniformBlocks(encoder, output);

        // 26.2: RenderPassDescriptor.create(Supplier) + chained with*Attachment (no Builder)
        RenderPassDescriptor descriptor = RenderPassDescriptor.create(() -> "post/" + this.spec.location())
                .withColorAttachment(output.colorView(), clear ? Optional.of(CLEAR_COLOR) : Optional.empty())
                .withRenderArea(new RenderPass.RenderArea(0, 0, output.width(), output.height()));
        if (output.hasDepth()) {
            descriptor = descriptor.withDepthAttachment(output.depthView(),
                    clear ? OptionalDouble.of(1.0) : OptionalDouble.empty());
        }

        final GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        try (RenderPass pass = encoder.createRenderPass(descriptor)) {
            pass.setPipeline(this.pipeline);

            for (final Map.Entry<String, GpuBuffer> entry : this.uniformBuffers.entrySet()) {
                pass.setUniform(entry.getKey(), entry.getValue());
            }

            // 26.2: texture sampling goes through bindTexture(String, GpuTextureView, GpuSampler)
            pass.bindTexture(this.spec.colorSampler(), input.colorView(), nearest);
            if (this.spec.depthSampler() != null && input.hasDepth()) {
                pass.bindTexture(this.spec.depthSampler(), input.depthView(), nearest);
            }

            for (final Map.Entry<String, Identifier> entry : this.spec.textures().entrySet()) {
                final AbstractTexture texture = this.texture(entry.getValue());
                pass.bindTexture(entry.getKey(), texture.getTextureView(), texture.getSampler());
            }

            // The vertex shader expands three vertices across the whole viewport, so
            // there is no vertex buffer to bind.
            pass.draw(3, 1, 0, 0);
        }
    }

    private void uploadUniformBlocks(final CommandEncoder encoder, final AdvancedFbo output) {
        final ShaderProgram program = this.program();
        if (program == null) {
            return;
        }

        final ShaderUniform outSize = program.getUniform("OutSize");
        if (outSize != null) {
            outSize.setVector(output.width(), output.height());
        }

        final Map<String, ByteBuffer> blocks = program.packUniformBlocks();
        for (final Map.Entry<String, ByteBuffer> entry : blocks.entrySet()) {
            final ByteBuffer bytes = entry.getValue();

            // std140 blocks are 16-byte aligned, and the packed size can grow between frames
            // (a uniform only becomes visible once the shader is parsed). Writing a block into a
            // buffer that is smaller than the block underruns the GL named buffer and crashes the
            // driver (EXCEPTION_ACCESS_VIOLATION inside nglNamedBufferSubData), so the buffer is
            // re-created whenever the required size grows.
            final int needed = Math.max((bytes.capacity() + 15) & ~15, 16);
            final GpuBuffer buffer = this.uniformBuffers.compute(entry.getKey(), (name, existing) -> {
                if (existing != null && !existing.isClosed() && existing.size() >= needed) {
                    return existing;
                }
                if (existing != null) {
                    existing.close();
                }
                return RenderSystem.getDevice().createBuffer(
                        () -> UNIFORM_USAGE_LABEL + this.spec.location() + "/" + name,
                        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                        needed);
            });
            if (buffer.size() < bytes.remaining()) {
                LOGGER.warn("Post effect {} uniform block {} needs {} bytes but its buffer only has {}; skipping this upload",
                        this.spec.location(), entry.getKey(), bytes.remaining(), buffer.size());
                continue;
            }
            encoder.writeToBuffer(buffer.slice(), bytes);
        }
    }

    private ShaderProgram program() {
        final ShaderManager shaders = Minecraft.getInstance().getShaderManager();
        final String vertex = shaders.getShader(this.pipeline.getVertexShader(), ShaderType.VERTEX);
        final String fragment = shaders.getShader(this.pipeline.getFragmentShader(), ShaderType.FRAGMENT);
        if (vertex != this.vertexSource || fragment != this.fragmentSource) {
            // A reload can add, replace or remove the shader and its uniform layout.
            this.program = vertex == null || fragment == null ? null
                    : ShaderProgram.compile(this.pipeline.getVertexShader(), vertex, fragment);
            this.vertexSource = vertex;
            this.fragmentSource = fragment;
            this.uniformBuffers.values().forEach(GpuBuffer::close);
            this.uniformBuffers.clear();
        }
        return this.program;
    }

    private AbstractTexture texture(final Identifier location) {
        final TextureManager textures = Minecraft.getInstance().getTextureManager();
        final AbstractTexture existing = textures.getTexture(location);
        if (existing != null) {
            return existing;
        }

        final SimpleTexture texture = new SimpleTexture(location);
        textures.registerAndLoad(location, texture);
        return texture;
    }

    /** Framebuffer bindings for a single {@link #run(Context, boolean)} invocation. */
    public static final class Context {
        private final Map<Identifier, AdvancedFbo> framebuffers = new HashMap<>();

        public void setFramebuffer(final Identifier id, final AdvancedFbo fbo) {
            this.framebuffers.put(id, fbo);
        }

        public AdvancedFbo getFramebuffer(final Identifier id) {
            return this.framebuffers.get(id);
        }

        public void clearBindings() {
            this.framebuffers.clear();
        }
    }
}
