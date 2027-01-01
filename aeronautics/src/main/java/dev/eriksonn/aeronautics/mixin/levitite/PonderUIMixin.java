package dev.eriksonn.aeronautics.mixin.levitite;

import dev.eriksonn.aeronautics.content.blocks.levitite.LevititeShaderManager;
import com.zurrtum.create.client.ponder.foundation.ui.PonderUI;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PonderUI.class)
public class PonderUIMixin {
    // 26.3: renderScene(GuiGraphicsExtractor, int, int, float, float) - the Window parameter is gone
    @Inject(method = "renderScene", at = @At("HEAD"))
    protected void renderScene(GuiGraphicsExtractor graphics, int id, int index, float partialTicks,
                               float uiTicks, CallbackInfo ci) {
        LevititeShaderManager.disableShader();
    }

    // Ponder 场景画完立刻恢复，否则打开一次 Ponder 后本会话内 levitite 渲染永久消失
    @Inject(method = "renderScene", at = @At("RETURN"))
    protected void renderSceneEnd(GuiGraphicsExtractor graphics, int id, int index, float partialTicks,
                                  float uiTicks, CallbackInfo ci) {
        LevititeShaderManager.enableShader();
    }
}
