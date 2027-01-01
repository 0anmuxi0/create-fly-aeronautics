package dev.simulated_team.simulated.fabric.mixin.flashback;

import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.network.client.ClientSableInterpolationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ClientSubLevelContainer.class, remap = false)
public interface ClientSubLevelContainerAccessor {
    @Mutable
    @Accessor("interpolation")
    void simulated$resetInterpolation(ClientSableInterpolationState state);
}
