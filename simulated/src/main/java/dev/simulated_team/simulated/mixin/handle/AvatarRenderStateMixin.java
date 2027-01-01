package dev.simulated_team.simulated.mixin.handle;

import dev.simulated_team.simulated.mixinterface.handle.AvatarRenderStateHoldExtension;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
public class AvatarRenderStateMixin implements AvatarRenderStateHoldExtension {
    @Unique
    private boolean simulated$holdingHandle;

    @Override
    public boolean simulated$isHoldingHandle() {
        return this.simulated$holdingHandle;
    }

    @Override
    public void simulated$setHoldingHandle(final boolean holding) {
        this.simulated$holdingHandle = holding;
    }
}
