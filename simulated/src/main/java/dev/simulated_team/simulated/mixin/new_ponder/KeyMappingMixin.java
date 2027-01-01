package dev.simulated_team.simulated.mixin.new_ponder;

import com.zurrtum.create.client.ponder.enums.PonderKeybinds;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Inject(method = "resetMapping()V", at = @At("HEAD"))
    private static void simulated$initializePonderBeforeIterating(final CallbackInfo ci) {
        // JEI may rebuild the mappings before Create has initialized Ponder's binding.
        // The Create reset hook must not trigger its registration inside the vanilla iterator.
        PonderKeybinds.register();
    }
}
