package dev.simulated_team.simulated.mixin.drain;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zurrtum.create.content.fluids.drain.ItemDrainBlock;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ItemDrainBlock.class, remap = false)
public abstract class ItemDrainBlockMixin {
    @ModifyExpressionValue(
            method = "onEntityMovement",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;blockPosition()Lnet/minecraft/core/BlockPos;")
    )
    private BlockPos simulated$localDrainPosition(final BlockPos original, final Level level, final Entity entity) {
        // Create dispatches to the supporting block, but looks up its input at the item itself.
        // Project the precise item position before flooring so items above the drain stay above it.
        final SubLevel subLevel = Sable.HELPER.getContaining(level, entity.getOnPosLegacy());
        if (subLevel == null || Sable.HELPER.getContaining(level, original) == subLevel) {
            return original;
        }
        return BlockPos.containing(subLevel.logicalPose().transformPositionInverse(entity.position()));
    }
}
