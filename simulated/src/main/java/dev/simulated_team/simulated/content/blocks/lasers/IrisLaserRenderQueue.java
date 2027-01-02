package dev.simulated_team.simulated.content.blocks.lasers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.simulated_team.simulated.client.render.OptionalShaderPipeline;
import dev.simulated_team.simulated.content.physics_staff.OptionalShaderMods;
import dev.simulated_team.simulated.index.SimRenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the Iris laser completely separate from shader-off world rendering.
 * The exact native laser geometry is collected during the world frame, then
 * drawn after Iris has finalized and composited its shader-pack targets.
 */
public final class IrisLaserRenderQueue {
    // Outer-to-inner shells. The barely visible outer edge hides the geometric
    // boundary while the inner shell supplies a restrained bloom around the core.
    private static final float[] GLOW_SCALES = {2.2f, 1.65f, 1.25f};
    private static final float[] GLOW_STRENGTHS = {0.004f, 0.012f, 0.03f};

    private static final List<QueuedLaser> QUEUED_LASERS = new ArrayList<>();
    private static boolean collectingWorldFrame;

    private IrisLaserRenderQueue() {
    }

    public static void beginWorldFrame() {
        QUEUED_LASERS.clear();
        collectingWorldFrame = OptionalShaderMods.isShaderPackActive();
    }

    public static boolean isCollectingWorldFrame() {
        return collectingWorldFrame;
    }

    public static boolean enqueue(final Matrix4f matrix,
                                  final float beamEnd, final float offset, final float endU,
                                  final float red, final float green, final float blue,
                                  final float alpha, final float endAlpha) {
        if (!collectingWorldFrame) {
            return false;
        }

        QUEUED_LASERS.add(new QueuedLaser(new Matrix4f(matrix), beamEnd, offset, endU,
                red, green, blue, alpha, endAlpha));
        return true;
    }

    public static void finishWorldFrameCollection() {
        collectingWorldFrame = false;
    }

    public static void drawAfterShaderComposite(final SubmitNodeCollector buffer) {
        try {
            if (!OptionalShaderMods.isShaderPackActive() || QUEUED_LASERS.isEmpty()
                    || !OptionalShaderPipeline.isReady(SimRenderTypes.irisCompositeLaserGlow().pipeline())
                    || !OptionalShaderPipeline.isReady(SimRenderTypes.irisCompositeLaserAttenuation().pipeline())
                    || !OptionalShaderPipeline.isReady(SimRenderTypes.irisCompositeLaser().pipeline())) {
                return;
            }

            final PoseStack identity = new PoseStack();
            final List<QueuedLaser> lasers = List.copyOf(QUEUED_LASERS);
            buffer.submitCustomGeometry(identity, SimRenderTypes.irisCompositeLaserGlow(), (pose, glowBuilder) -> {
                for (final QueuedLaser laser : lasers) {
                    for (int layer = 0; layer < GLOW_SCALES.length; layer++) {
                        addGlowLayer(glowBuilder, laser, GLOW_SCALES[layer], GLOW_STRENGTHS[layer]);
                    }
                }
            });

            buffer.submitCustomGeometry(identity, SimRenderTypes.irisCompositeLaserAttenuation(), (pose, builder) -> {
                for (final QueuedLaser laser : lasers) {
                    AbstractLaserRenderer.addQueuedExactLaser(builder, laser.matrix,
                            laser.beamEnd, laser.offset, laser.endU,
                            laser.red, laser.green, laser.blue, laser.alpha, laser.endAlpha);
                }
            });

            buffer.submitCustomGeometry(identity, SimRenderTypes.irisCompositeLaser(), (pose, builder) -> {
                for (final QueuedLaser laser : lasers) {
                    AbstractLaserRenderer.addQueuedExactLaser(builder, laser.matrix,
                            laser.beamEnd, laser.offset, laser.endU,
                            laser.red, laser.green, laser.blue, laser.alpha, laser.endAlpha);
                }
            });
        } finally {
            QUEUED_LASERS.clear();
            collectingWorldFrame = false;
        }
    }

    private static void addGlowLayer(final VertexConsumer builder, final QueuedLaser laser,
                                     final float scale, final float strength) {
        final Matrix4f glowMatrix = new Matrix4f(laser.matrix)
                .translate(0.5f, 0.5f, 0.0f)
                .scale(scale, scale, 1.0f)
                .translate(-0.5f, -0.5f, 0.0f);
        AbstractLaserRenderer.addQueuedExactLaser(builder, glowMatrix,
                laser.beamEnd, laser.offset, laser.endU,
                laser.red, laser.green, laser.blue,
                laser.alpha * strength, laser.endAlpha * strength);
    }

    private record QueuedLaser(Matrix4f matrix,
                               float beamEnd, float offset, float endU,
                               float red, float green, float blue,
                               float alpha, float endAlpha) {
    }
}
