package dev.simulated_team.simulated.mixin.support;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SandBlock;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubLevelAssemblyHelper.class, remap = false)
public abstract class AssemblySupportMixin {
    // Sable has copied the entire plot, but is still clearing the source one block at a time.
    // Drop only stale support checks, not fluid ticks or subsequent updates on the plot.
    @Inject(method = "movePendingTicks(Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V",
            at = @At("HEAD"))
    private static void simulated$discardStaleSupportCheck(final LevelChunk chunk, final Level source, final Level target,
                                                           final BlockPos from, final BlockPos to, final CallbackInfo ci) {
        final Block block = chunk.getBlockState(from).getBlock();
        if (!(block instanceof SandBlock) && block != Blocks.SUGAR_CANE) {
            return;
        }
        if (!(chunk.getBlockTicks() instanceof LevelChunkTicks<Block> ticks) || !ticks.hasScheduledTick(from, block)
                || Sable.HELPER.getContaining(target, to) == null || !target.getBlockState(to).is(block)) {
            return;
        }

        if (block instanceof SandBlock) {
            if (!FallingBlock.isFree(target.getBlockState(to.below()))) {
                return;
            }
            // Loose sand still falls unless it carries a rooted, hydrated cane into the plot.
            if (FallingBlock.isFree(source.getBlockState(from.below()))
                    && !(target.getBlockState(to.above()).is(Blocks.SUGAR_CANE)
                    && Blocks.SUGAR_CANE.defaultBlockState().canSurvive(source, from.above()))) {
                return;
            }
        } else if (!target.getBlockState(to.below()).is(BlockTags.SUPPORTS_SUGAR_CANE)
                || !simulated$hasWaterBeside(source, from.below())) {
            return;
        }

        ticks.removeIf(tick -> tick.type() == block && tick.pos().equals(from));
    }

    // The original soil may already have been cleared, so check hydration independently.
    @Unique
    private static boolean simulated$hasWaterBeside(final Level level, final BlockPos soil) {
        for (final Direction direction : Direction.Plane.HORIZONTAL) {
            final BlockPos adjacent = soil.relative(direction);
            if (level.getFluidState(adjacent).is(FluidTags.SUPPORTS_SUGAR_CANE_ADJACENTLY)
                    || level.getBlockState(adjacent).is(BlockTags.SUPPORTS_SUGAR_CANE_ADJACENTLY)) {
                return true;
            }
        }
        return false;
    }
}
