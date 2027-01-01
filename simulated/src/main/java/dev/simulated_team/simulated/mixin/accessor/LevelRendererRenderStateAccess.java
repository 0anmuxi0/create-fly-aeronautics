package dev.simulated_team.simulated.mixin.accessor;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes {@link LevelRenderer}'s private {@code levelRenderState} so world-space overlays can
 * read the same extract-phase camera snapshot ({@code cameraRenderState.pos}) that vanilla's
 * submitBlockOutline uses as its camera-relative baseline. Using the live Camera position instead
 * makes overlays float opposite to player motion (jump = overlay sinks), because the Camera object
 * can be updated after the extract-phase snapshot within the same frame.
 */
@Mixin(LevelRenderer.class)
public interface LevelRendererRenderStateAccess {
    @Accessor("levelRenderState")
    LevelRenderState simulated$getLevelRenderState();
}
