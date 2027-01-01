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
//   3. 在 simulated.mixins.json 中注册；
//   4. 跑 runProductionClientSmoke 实机验证。
//
// 直接取消 exclude 而不做 1，会因 defaultRequire: 1 触发 InvalidInjectionException 并崩溃。
// ============================================================================
// AUDIT-B-M1: 目标方法 setupDynamicEffects 已删除；使用 ShaderManager/UniformValue 和当前 EndSeaRenderer 提交管线。
package dev.simulated_team.simulated.mixin.end_sea;

import com.mojang.blaze3d.shaders.Uniform;
import dev.ryanhcode.sable.sublevel.render.dispatcher.VanillaSubLevelRenderDispatcher;
import dev.simulated_team.simulated.content.end_sea.EndSeaPhysics;
import dev.simulated_team.simulated.content.end_sea.EndSeaPhysicsData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VanillaSubLevelRenderDispatcher.class)
public class VanillaSubLevelRenderDispatcherMixin {

    @Inject(method = "setupDynamicEffects", at = @At("TAIL"))
    private static void setupDynamicEffects(final ShaderInstance shader, final boolean onSubLevel, final boolean upload, final CallbackInfo ci) {
        final Uniform cameraY = shader.getUniform("EndSeaCameraY");

        if (cameraY != null) {
            final Minecraft minecraft = Minecraft.getInstance();
            final EndSeaPhysics physics = EndSeaPhysicsData.of(minecraft.level);

            if (onSubLevel && physics != null) {
                final float y = (float) (minecraft.gameRenderer.mainCamera().position().y - physics.startY());

                cameraY.set(y);
                if (upload) {
                    cameraY.upload();
                }
            } else {
                cameraY.set(0f);
                if (upload) {
                    cameraY.upload();
                }
            }
        }
    }

}

/*
 * [Not registered - dead code kept as a 26.3-baseline reference]
 * This file is not registered in any mixins.json (excluded from compilation via gradle/fabric-module.gradle
 * sourceSets exclude) and references APIs removed in MC 26.2 (ShaderInstance / CompassItemPropertyFunction etc.);
 * re-enabling it requires migrating to the ShaderManager/UniformValue/CompassAngle system first.
 * Kept as 26.3-baseline code for reference when writing the 26.2-equivalent implementation.
 */
