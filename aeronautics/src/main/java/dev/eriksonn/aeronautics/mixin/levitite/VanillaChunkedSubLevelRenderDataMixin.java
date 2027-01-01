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
// AUDIT-B-M1: renderChunkedSubLevel 已删除；当前入口为 LevititeRenderer + LevelRenderEvents.COLLECT_SUBMITS。
package dev.eriksonn.aeronautics.mixin.levitite;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.eriksonn.aeronautics.content.blocks.levitite.LevititeShaderManager;
import dev.eriksonn.aeronautics.index.client.AeroRenderTypes;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.render.vanilla.VanillaChunkedSubLevelRenderData;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(VanillaChunkedSubLevelRenderData.class)
public class VanillaChunkedSubLevelRenderDataMixin {

    @Final
    @Shadow
    private ClientSubLevel subLevel;

    @WrapMethod(method = "renderChunkedSubLevel")
    public void renderChunkedSubLevel(final RenderType layer,
                                      final ShaderInstance shader,
                                      final Matrix4f modelView,
                                      final double camX,
                                      final double camY,
                                      final double camZ,
                                      final Operation<Void> original) {
        if (layer == AeroRenderTypes.levitite()) {
            final LevititeShaderManager manager = LevititeShaderManager.getInstance(this.subLevel);
            manager.prepareShaderForSublevel(this.subLevel, shader, camX, camY, camZ);
            original.call(layer, shader, modelView, camX, camY, camZ);

        } else if (layer == AeroRenderTypes.levititeGhosts()) {
            final LevititeShaderManager manager = LevititeShaderManager.getInstance(this.subLevel);
            if (manager.needsLayers()) {
                manager.prepareShaderForSublevel(this.subLevel, shader, camX, camY, camZ);
                shader.safeGetUniform("layerIndex").set(1);
                RenderSystem.disableDepthTest();
                original.call(layer, shader, modelView, camX, camY, camZ);
                shader.safeGetUniform("layerIndex").set(-1);
                original.call(layer, shader, modelView, camX, camY, camZ);
                shader.safeGetUniform("layerIndex").set(0);
                RenderSystem.enableDepthTest();
            }
        } else
            original.call(layer, shader, modelView, camX, camY, camZ);
    }
}

/*
 * Porting caveat (26.2 migration): this file is currently NOT registered in any
 * mixins.json (excluded from compilation via gradle/fabric-module.gradle sourceSets
 * exclude) and references MC 26.2-removed APIs (ShaderInstance /
 * CompassItemPropertyFunction etc.). Before re-enabling it, migrate to the new
 * ShaderManager/UniformValue/CompassAngle system.
 * Kept as-is: pre-existing 26.3-baseline code, kept as reference for a future 26.2
 * equivalent implementation.
 */
