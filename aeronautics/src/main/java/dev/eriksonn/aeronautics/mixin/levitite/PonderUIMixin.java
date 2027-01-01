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
    // renderScene(GuiGraphicsExtractor, int, int, float, float) in the current Create.
    @Inject(method = "renderScene", at = @At("HEAD"))
    protected void renderScene(GuiGraphicsExtractor graphics, int id, int index,
                               float partialTicks, float uiTicks, CallbackInfo ci) {
        LevititeShaderManager.disableShader();
    }

    /** 与上面的 HEAD 注入配对，保证 levitite 状态不会残留 */
    @Inject(method = "renderScene", at = @At("RETURN"))
    protected void renderSceneEnd(GuiGraphicsExtractor graphics, int id, int index,
                                  float partialTicks, float uiTicks, CallbackInfo ci) {
        LevititeShaderManager.enableShader();
    }
}
