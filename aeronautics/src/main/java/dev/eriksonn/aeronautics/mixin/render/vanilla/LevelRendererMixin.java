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
// AUDIT-B-M1: renderSectionLayer/ShaderInstance 已删除；使用 ShaderManager/UniformValue，并在 prepareFrame 或 renderAllFeatures 前提交。
package dev.eriksonn.aeronautics.mixin.render.vanilla;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.mojang.blaze3d.shaders.Uniform;
import dev.eriksonn.aeronautics.content.blocks.levitite.LevititeShaderManager;
import dev.eriksonn.aeronautics.index.client.AeroRenderTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;

@Mixin(value = LevelRenderer.class, priority = 990)
public class LevelRendererMixin {

    @Shadow
    @Nullable
    private ClientLevel level;

    @Inject(method = "renderSectionLayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShaderInstance;apply()V", shift = At.Shift.AFTER))
    public void aeronautics$setupLevititeShaders(RenderType renderType, double x, double y, double z, Matrix4f frustrumMatrix, Matrix4f projectionMatrix, CallbackInfo ci, @Local ShaderInstance shaderinstance, @Local LocalBooleanRef flag1) {
        if (renderType == AeroRenderTypes.levititeGhosts()) {
            flag1.set(false); // skip rendering
        } else if (renderType == AeroRenderTypes.levitite()) {

            Uniform time = shaderinstance.getUniform("time");
            if (time != null) {
                long ticks = this.level.getGameTime();
                final float pt = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
                ticks = ticks % 100000;
                time.set(ticks + pt);
            }

            LevititeShaderManager.prepareShaderForWorld(shaderinstance, x, y, z);
        }
    }

    @Inject(method = "renderSectionLayer", at = @At(value = "TAIL"))
    public void aeronautics$cleanupLevititeShaders(RenderType renderType, double x, double y, double z, Matrix4f frustrumMatrix, Matrix4f projectionMatrix, CallbackInfo ci, @Local ShaderInstance shaderinstance) {
        if (renderType == AeroRenderTypes.levitite()) {
            // reset back to world once rendering is done, for safety
            LevititeShaderManager.prepareShaderForWorld(shaderinstance, x, y, z);
        }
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
