package dev.simulated_team.simulated.mixin.auger_shaft;

import com.zurrtum.create.content.contraptions.behaviour.MovementContext;
import com.zurrtum.create.content.kinetics.saw.SawMovementBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * contraption 内锯木掉落物自动收集（A-1，补充 26.2 中「装在 contraption 里的锯」这条掉落路径）。
 *
 * <p>26.2 事实（javap -c 核实于 create-fly-26.2）：{@code SawMovementBehaviour#onBlockBroken} 通过
 * {@code TreeCutter} 回调进入
 * {@code public void dropItemFromCutTree(MovementContext, BlockPos, ItemStack)}，该方法先把掉落塞进 contraption
 * 的挂载库存、剩余部分再 {@code addFreshEntity}。因此在这里 HEAD + cancellable 拦截，语义与
 * {@link SawTileEntityMixin}（方块版锯木）一致：全部被钻井轴吃掉时取消原版掉落。</p>
 */
@Mixin(SawMovementBehaviour.class)
public class SawMovementBehaviourMixin {

    @Inject(method = "dropItemFromCutTree", at = @At("HEAD"), cancellable = true)
    private void simulated$checkDeposit(final MovementContext context, final BlockPos pos, final ItemStack stack,
                                        final CallbackInfo ci) {
        final ItemStack remainder = HarvesterDepositHelper.tryDeposit(context.world, context.localPos, stack);
        if (remainder.isEmpty()) {
            ci.cancel();
        }
    }
}
