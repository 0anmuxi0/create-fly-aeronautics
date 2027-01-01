// [未编译/未注册] 旧 API 参考实现，请勿直接取消 exclude 或注册。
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
