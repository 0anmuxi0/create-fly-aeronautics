package dev.simulated_team.simulated.mixin.spring_item_bounce;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.simulated_team.simulated.data.advancements.SimAdvancements;
import dev.simulated_team.simulated.index.SimDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMixin {

    @WrapOperation(method = "restituteMovementAfterCollisions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void simulated$bounceItem(final Entity entity, final Vec3 velocity, final Operation<Void> original) {
        if (entity.onGround() && entity instanceof final ItemEntity item) {
            final Float bounce = item.getItem().get(SimDataComponents.BOUNCINESS);
            final double incomingY = entity.getDeltaMovement().y;
            if (bounce != null && bounce > 0 && incomingY < 0) {
                // Preserve the collision response on the horizontal axes.
                original.call(entity, new Vec3(velocity.x, -incomingY * bounce, velocity.z));
                return;
            }
        }

        original.call(entity, velocity);
    }

    @Inject(method = "checkFallDamage", at = @At(value = "HEAD"))
    private void simulated$awardAdvancementBeforeFallReset(final double movementY, final boolean onGround, final BlockState blockState, final BlockPos blockPos, final CallbackInfo ci) {
        if (onGround && (Object) this instanceof final ItemEntity item && item.fallDistance >= 128 && item.getOwner() instanceof final Player player) {
            final Float bounce = item.getItem().get(SimDataComponents.BOUNCINESS);
            if (bounce != null && bounce > 0) {
                SimAdvancements.MUST_COME_UP.awardTo(player);
            }
        }
    }
}
