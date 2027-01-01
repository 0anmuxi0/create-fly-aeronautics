package dev.simulated_team.simulated.mixin.redstone_link;

import dev.simulated_team.simulated.multiloader.CommonRedstoneBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Restores the {@code canConnectRedstone} extension point for {@link CommonRedstoneBlock} blocks.
 *
 * <p>26.2 vanilla has no {@code BlockState#canConnectRedstone}/{@code IBlockExtension}; redstone dust
 * decides whether to point at a neighbour solely through
 * {@code RedStoneWireBlock#getConnectingSide}. A block that wants dust to point at it therefore has to
 * extend that decision. When vanilla already connects (UP/SIDE) nothing changes; when vanilla would
 * return {@link RedstoneSide#NONE} we give the neighbour a chance to opt in.</p>
 *
 * <p>The {@code direction} handed to {@link CommonRedstoneBlock#commonConnectRedstone} is the direction
 * from the block towards the dust ({@code direction.getOpposite()} of the dust-to-block direction), which
 * matches how the 12 implementing blocks compare it against their own facing/axis (see
 * {@code OpticalSensorBlock}, whose connect and signal expressions are structurally identical).</p>
 */
@Mixin(RedStoneWireBlock.class)
public abstract class RedStoneWireBlockMixin {

    @Inject(
            method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
            at = @At("RETURN"),
            cancellable = true
    )
    private void simulated$commonConnectRedstone(final BlockGetter level, final BlockPos pos, final Direction direction,
                                                 final boolean aboveOrBelow,
                                                 final CallbackInfoReturnable<RedstoneSide> cir) {
        if (cir.getReturnValue() != RedstoneSide.NONE) {
            return;
        }

        final BlockPos neighbourPos = pos.relative(direction);
        final BlockState neighbour = level.getBlockState(neighbourPos);

        if (neighbour.getBlock() instanceof final CommonRedstoneBlock redstoneBlock
                && redstoneBlock.commonConnectRedstone(neighbour, level, neighbourPos, direction.getOpposite())) {
            cir.setReturnValue(RedstoneSide.SIDE);
        }
    }
}
