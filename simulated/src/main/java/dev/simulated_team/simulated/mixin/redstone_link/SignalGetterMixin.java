package dev.simulated_team.simulated.mixin.redstone_link;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.simulated_team.simulated.multiloader.CommonRedstoneBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Restores the {@code shouldCheckWeakPower} extension point for {@link CommonRedstoneBlock} blocks.
 *
 * <p>26.2 vanilla decides whether a position contributes indirect ("weak") power inside
 * {@code SignalGetter#getSignal(BlockPos, Direction)}:
 * {@code state.isRedstoneConductor(...) ? max(ownSignal, getDirectSignalTo(pos)) : ownSignal}.
 * NeoForge 1.21.1 patched exactly that call site to a block-overridable hook (defaulting to
 * {@code isRedstoneConductor}); this mixin reproduces the same contract on Fabric.</p>
 *
 * <p>Only blocks implementing {@link CommonRedstoneBlock} are affected — every other block keeps
 * vanilla's {@code isRedstoneConductor} answer verbatim.</p>
 */
@Mixin(SignalGetter.class)
public interface SignalGetterMixin {

    @WrapOperation(
            method = "getSignal",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"
            )
    )
    private boolean simulated$commonCheckWeakPower(final BlockState state, final BlockGetter level,
                                                   final BlockPos queriedPos,
                                                   final Operation<Boolean> original,
                                                   @Local(argsOnly = true, index = 2) final Direction direction) {
        if (state.getBlock() instanceof final CommonRedstoneBlock redstoneBlock) {
            return redstoneBlock.commonCheckWeakPower(state, (SignalGetter) this, queriedPos, direction);
        }

        return original.call(state, level, queriedPos);
    }
}
