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
// AUDIT-B-M1: 新签名为 fromTerrainRenderType(ChunkSectionLayerGroup)；需先注册/映射自定义 layer group，不能沿用 RenderType.tripwire。
package dev.eriksonn.aeronautics.mixin.render.iris;

import dev.eriksonn.aeronautics.index.client.AeroRenderTypes;
import net.irisshaders.iris.pipeline.WorldRenderingPhase;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldRenderingPhase.class)
public class WorldRenderingPhaseMixin {

    @Inject(method = "fromTerrainRenderType", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderType;tripwire()Lnet/minecraft/client/renderer/rendertype/RenderType;"), cancellable = true)
    private static void aeronautics$injectMaterialMapping(final RenderType layer, final CallbackInfoReturnable<WorldRenderingPhase> cir) {
        if (layer == AeroRenderTypes.levitite()) {
            cir.setReturnValue(WorldRenderingPhase.NONE);
        } else if (layer == AeroRenderTypes.levititeGhosts()) {
            cir.setReturnValue(WorldRenderingPhase.NONE);
        }
    }

}
