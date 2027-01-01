package dev.simulated_team.simulated.mixin.sable_hooks;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Guards {@code SubLevelAssemblyHelper#moveOtherStuff} against an empty block set.
 *
 * <p>Sable builds a {@code BoundedBitVolume3i} from the assembled blocks and only asserts it is
 * non-null. {@code fromBlocks} returns null when the iterable is empty, and the assert is stripped at
 * runtime, so the very next dereference blows up. When there are entities in range but no blocks, the
 * method has nothing to move anyway, so returning early is both safe and behaviour-preserving.</p>
 */
@Mixin(value = SubLevelAssemblyHelper.class, remap = false)
public class SubLevelAssemblyHelperMixin {

    @Inject(method = "moveOtherStuff", at = @At("HEAD"), cancellable = true, remap = false)
    private static void simulated$guardEmptyBlockSet(final ServerLevel level,
                                                     final SubLevelAssemblyHelper.AssemblyTransform transform,
                                                     final Iterable<BlockPos> blocks,
                                                     final BoundingBox3ic bounds,
                                                     final CallbackInfo ci) {
        if (!blocks.iterator().hasNext()) {
            ci.cancel();
        }
    }
}
