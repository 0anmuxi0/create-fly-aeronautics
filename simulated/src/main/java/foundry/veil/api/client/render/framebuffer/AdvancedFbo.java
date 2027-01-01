package foundry.veil.api.client.render.framebuffer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.buffers.GpuFence;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderPassDescriptor;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * An off-screen render target.
 *
 * <p>Veil 1.21.1 exposed this as a raw GL framebuffer object you {@code bind()}ed and
 * {@code clear()}ed. 26.3 has no notion of a "currently bound framebuffer" at all:
 * work is recorded into a {@link RenderPass} that names its attachments up front.
 * The old {@code bind/clear/unbind} triple therefore collapses into {@link #begin(boolean)}
 * plus {@link Pass#draw()}, which prepares the submitted models and executes them
 * straight into this target.
 */
public final class AdvancedFbo {
    private static final Vector4f CLEAR_COLOR = new Vector4f(0f, 0f, 0f, 0f);

    private final String label;
    private final RenderTarget target;
    private final boolean depthBuffered;

    private AdvancedFbo(final String label, final int width, final int height, final boolean depthBuffered) {
        this.label = label;
        this.depthBuffered = depthBuffered;
        // 26.2: TextureTarget(label, w, h, useDepth, colorFormat) - color fixed to RGBA8, depth toggled by depthBuffered
        this.target = new TextureTarget(label, width, height, depthBuffered, GpuFormat.RGBA8_UNORM);
    }

    public static Builder withSize(final int width, final int height) {
        return new Builder(width, height);
    }

    /**
     * Starts a render pass against this target. Geometry is recorded by submitting into
     * {@link Pass#collector()}; {@link Pass#draw()} performs the GPU work.
     */
    public Pass begin(final boolean clear) {
        return new Pass(this, clear);
    }

    public int width() {
        return this.target.width;
    }

    public int height() {
        return this.target.height;
    }

    public String label() {
        return this.label;
    }

    public RenderTarget target() {
        return this.target;
    }

    public boolean hasDepth() {
        // 26.2: RenderTarget has no hasDepth(); the equivalent field is useDepth
        return this.depthBuffered && this.target.useDepth;
    }

    public GpuTextureView colorView() {
        return this.target.getColorTextureView();
    }

    public GpuTextureView depthView() {
        return this.hasDepth() ? this.target.getDepthTextureView() : null;
    }

    public Attachment getColorTextureAttachment(final int index) {
        if (index != 0) {
            throw new IndexOutOfBoundsException("AdvancedFbo only exposes a single colour attachment: " + index);
        }
        return new Attachment(this.target.getColorTextureView());
    }

    public Attachment getDepthTextureAttachment() {
        if (!this.hasDepth()) {
            throw new IllegalStateException(this.label + " has no depth attachment");
        }
        return new Attachment(this.target.getDepthTextureView());
    }

    /** Frees the GPU allocations. The instance must not be used afterwards. */
    public void free() {
        this.target.destroyBuffers();
    }

    /**
     * Reads a rectangular region of the colour attachment back to the CPU.
     *
     * <p>26.3 removed immediate {@code glReadPixels}; a texture-to-buffer copy plus a
     * fence is the supported readback path (the same one {@code Screenshot} uses, only
     * awaited here because the caller needs the pixels right now).
     *
     * @return {@code true} when the copy completed and {@code out} was filled
     */
    public boolean readPixels(final int x, final int y, final int width, final int height, final int[] out) {
        RenderSystem.assertOnRenderThread();

        final int byteCount = width * height * 4;
        if (out.length < width * height || byteCount <= 0) {
            return false;
        }

        final GpuDevice device = RenderSystem.getDevice();
        final CommandEncoder encoder = device.createCommandEncoder();
        final GpuBuffer buffer = device.createBuffer(
                () -> this.label + "-readback", GpuBuffer.USAGE_MAP_READ, byteCount);

        try {
            encoder.copyTextureToBuffer(this.target.getColorTexture(), buffer, 0L, () -> {
            }, x, y, width, height, 0);
            final GpuFence fence = encoder.createFence();
            final boolean finished = fence.awaitCompletion(java.util.concurrent.TimeUnit.SECONDS.toNanos(5));
            fence.close();

            if (!finished) {
                return false;
            }

            try (GpuBufferSlice.MappedView view = buffer.map(true, false)) {
                final ByteBuffer data = view.data();
                final int pixels = width * height;
                for (int i = 0; i < pixels; i++) {
                    out[i] = data.getInt(i * 4);
                }
                return true;
            }
        } finally {
            buffer.close();
        }
    }

    /** The colour/depth attachment of an {@link AdvancedFbo}. */
    public record Attachment(GpuTextureView view) {
        public GpuTextureView getTextureView() {
            return this.view;
        }
    }

    public static final class Builder {
        private final int width;
        private final int height;
        private boolean color;
        private boolean depth;

        private Builder(final int width, final int height) {
            this.width = width;
            this.height = height;
        }

        public Builder addColorTextureBuffer() {
            this.color = true;
            return this;
        }

        public Builder setDepthTextureBuffer() {
            this.depth = true;
            return this;
        }

        public AdvancedFbo build(final boolean resize) {
            if (!this.color) {
                throw new IllegalStateException("AdvancedFbo requires a colour attachment");
            }
            return new AdvancedFbo("veil-fbo-" + this.width + "x" + this.height, this.width, this.height, this.depth);
        }
    }

    /**
     * A single off-screen render pass. Submit models through {@link #collector()}, then
     * call {@link #draw()} (or simply {@link #close()}, which draws if you have not).
     */
    public static final class Pass implements AutoCloseable {
        private final AdvancedFbo owner;
        private final boolean clear;
        private final SubmitNodeStorage storage = new SubmitNodeStorage();

        private boolean drawn;

        private Pass(final AdvancedFbo owner, final boolean clear) {
            this.owner = owner;
            this.clear = clear;
        }

        /** The collector that models submitted during this pass are recorded into. */
        public SubmitNodeStorage collector() {
            return this.storage;
        }

        /** Prepares everything recorded so far and renders it into the target. */
        public void draw() {
            if (this.drawn) {
                return;
            }
            this.drawn = true;

            final FeatureRenderDispatcher dispatcher = Minecraft.getInstance().gameRenderer.featureRenderDispatcher();

            RenderPassDescriptor descriptor = RenderPassDescriptor.create(() -> this.owner.label)
                    .withColorAttachment(this.owner.colorView(),
                            this.clear ? Optional.of(CLEAR_COLOR) : Optional.empty());
            if (this.owner.hasDepth()) {
                descriptor = descriptor.withDepthAttachment(this.owner.depthView(),
                        this.clear ? OptionalDouble.of(1.0) : OptionalDouble.empty());
            }

            // 26.2 的 CommandEncoder#createRenderPass 强制要求 renderArea（否则抛
            // IllegalArgumentException: RenderPassDescriptor.renderArea must be provided）。
            // Vanilla 的做法是用目标 attachment 的完整尺寸构造 RenderArea。
            descriptor = descriptor.withRenderArea(new com.mojang.blaze3d.systems.RenderPass.RenderArea(
                    0, 0, this.owner.width(), this.owner.height()));

            final CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            // 修复：这里**不能**先调一次 prepareFrame()。26.2 的
            // FeatureRenderDispatcher#renderAllFeatures(SubmitNodeStorage) 内部自己就是
            // 「prepareFrame → executeSolid/Translucent/… → close」，前面再多做一次
            // prepareFrame 会让 PreparedFrame 被重复占用（"PreparedFrame already in use"），
            // 这也是之前 SimpleSubLevelGroupRenderer / DiagramScreen 那条离屏路径抛异常的原因。
            try (RenderPass pass = encoder.createRenderPass(descriptor)) {
                RenderSystem.bindDefaultUniforms(pass);
                dispatcher.renderAllFeatures(this.storage);
            }
        }

        @Override
        public void close() {
            this.draw();
        }
    }
}
