package dev.eriksonn.aeronautics.gametest.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.eriksonn.aeronautics.gametest.ClientSkullRenderGameTest;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.blockentity.state.SkullBlockRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;

@Mixin(SkullBlockRenderer.class)
public abstract class SkullRenderProbe {
    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/blockentity/state/SkullBlockRenderState;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("TAIL")
    )
    private void aeronautics$recordSubmittedSkull(final SkullBlockRenderState state, final PoseStack poses,
                                                  final SubmitNodeCollector collector, final CameraRenderState camera,
                                                  final CallbackInfo ci) {
        if (!ClientSkullRenderGameTest.observing) {
            return;
        }

        // Each observation starts with an immutable empty set.
        if (ClientSkullRenderGameTest.submittedHeads.isEmpty()) {
            ClientSkullRenderGameTest.submittedHeads = new HashSet<>();
        }
        ClientSkullRenderGameTest.submittedHeads.add(state.blockPos.immutable());
    }
}
