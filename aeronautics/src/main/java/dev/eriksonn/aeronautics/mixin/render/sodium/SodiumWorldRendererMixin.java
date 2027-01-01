// ============================================================================
// 【未编译 / 未注册 —— 死代码，请勿直接启用】
//
// 本文件被 gradle/fabric-module.gradle 的 sourceSets exclude 排除，且未列入任何
// *.mixins.json。它面向的注入点在当前 Minecraft 版本已不存在（详见下方各类注释）。
//
// 要重新启用它，必须依次完成：
//   1. 把注入点迁移到当前版本的等价 API（26.x 的 SubmitNodeCollector / RenderPipeline /
//      ShaderManager + UniformValue 体系，而非旧的 ShaderInstance / renderSectionLayer）；
//   2. 从 gradle exclude 清单中删除对应行；
//   3. 在 aeronautics.mixins.json 中注册；
//   4. 跑 runProductionClientSmoke 实机验证。
//
// 直接取消 exclude 而不做 1，会因 defaultRequire: 1 触发 InvalidInjectionException 并崩溃。
// ============================================================================
// AUDIT-B-M1: drawChunkLayer 须按分支适配；26.3 额外包含 RenderPass/OitStage，着色器状态改用 ShaderManager。
package dev.eriksonn.aeronautics.mixin.render.sodium;

import dev.eriksonn.aeronautics.content.blocks.levitite.LevititeShaderManager;
import dev.eriksonn.aeronautics.index.client.AeroRenderTypes;
import foundry.veil.api.client.render.VeilRenderBridge;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.client.render.shader.program.ShaderProgram;
import foundry.veil.api.client.render.shader.uniform.ShaderUniform;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Priority <1000 to apply before sable
 */
@Mixin(value = SodiumWorldRenderer.class, priority = 990)
public class SodiumWorldRendererMixin {

    @Inject(method = "drawChunkLayer", at = @At(value = "HEAD"))
    public void aeronautics$setupLevititeShaders(final RenderType renderType, final ChunkRenderMatrices matrices, final double x, final double y, final double z, final CallbackInfo ci) {
        if (renderType == AeroRenderTypes.levitite()) {
            final ShaderProgram shader = VeilRenderSystem.setShader(AeroRenderTypes.LEVITITE_SHADER);
            if (shader == null) return;

            ShaderUniform time = shader.getUniform("time");
            if (time != null) {
                long ticks = Minecraft.getInstance().level.getGameTime();
                final float pt = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
                ticks = ticks % 100000;

                time.setFloat(ticks + pt);
            }
            LevititeShaderManager.prepareShaderForWorld(VeilRenderBridge.toShaderInstance(shader), x, y, z);
        }
    }

    @Inject(method = "drawChunkLayer", at = @At(value = "TAIL"))
    public void aeronautics$cleanupLevititeShaders(final RenderType renderLayer, final ChunkRenderMatrices matrices, final double x, final double y, final double z, final CallbackInfo ci) {
        if (renderLayer == AeroRenderTypes.levitite()) {
            final ShaderProgram shader = VeilRenderSystem.setShader(AeroRenderTypes.LEVITITE_SHADER);
            if (shader == null) return;

            // reset back to world once rendering is done, for safety
            LevititeShaderManager.prepareShaderForWorld(VeilRenderBridge.toShaderInstance(shader), x, y, z);
        }
    }
}
