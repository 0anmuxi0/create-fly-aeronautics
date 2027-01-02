package dev.simulated_team.simulated.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderManager;

/** Checks an optional pipeline against the active resource stack on the render thread. */
public final class OptionalShaderPipeline {
    private OptionalShaderPipeline() {
    }

    public static boolean isReady(final RenderPipeline pipeline) {
        final ShaderManager shaders = Minecraft.getInstance().getShaderManager();
        if (shaders.getShader(pipeline.getVertexShader(), ShaderType.VERTEX) == null
                || shaders.getShader(pipeline.getFragmentShader(), ShaderType.FRAGMENT) == null) {
            return false;
        }

        // The device caches this result and clears its cache on every shader reload.
        return RenderSystem.getDevice().precompilePipeline(pipeline, shaders::getShader).isValid();
    }
}
