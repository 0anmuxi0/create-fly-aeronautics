package dev.simulated_team.simulated.mixin.auger_shaft;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zurrtum.create.content.contraptions.actors.harvester.HarvesterMovementBehaviour;
import com.zurrtum.create.content.contraptions.behaviour.MovementContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * contraption 内收割机掉落物自动收集（A-1，替代 1.21.1 第 3 个 mixin {@code SableHarvesterTickerMixin}）。
 *
 * <p>1.21.1 注入的是 Sable 的 {@code HarvesterTicker#dropItem(Level, ItemStack, BlockPos)}
 * （{@code @WrapMethod}：先 {@code depositItemStack}，未被吃掉才走原版掉落）。26.2 的 sable 完全没有这个类，
 * 因此按既定方案改为拦截 Create 26.2 自己的收割机掉落点。</p>
 *
 * <p>26.2 事实（javap -c 核实于 create-fly-26.2）：{@code HarvesterMovementBehaviour#visitNewPosition} 把
 * 「补种 + 掉落」包进私有 lambda
 * {@code lambda$visitNewPosition$0(MutableBoolean, BlockState, MovementContext, ItemStack)}，其末条指令是对
 * {@code collectOrDropItem(MovementContext, ItemStack)} 的 invokevirtual（常量池 #326，owner 即
 * HarvesterMovementBehaviour）。{@code collectOrDropItem} 内部才真正把物品塞进 contraption 的挂载库存／
 * 掉成 ItemEntity，所以在这一步之前拦截语义与 1.21.1 的 {@code dropItem} 包装一致。</p>
 *
 * <p>方块实体位置：{@link MovementContext} 的 {@code localPos} 就是该 actor（收割机方块）在 contraption 内的位置，
 * {@code world} 是它所在的 level——与 1.21.1 的 {@code selfPos} 同义。找不到 {@link dev.simulated_team.simulated.content.blocks.auger_shaft.BlockHarvester}
 * 时（例如 Create 把方块收进 contraption、没有真实方块实体），原样交回原版掉落，行为与未装本 mixin 完全一致。</p>
 */
@Mixin(HarvesterMovementBehaviour.class)
public class HarvesterMovementBehaviourMixin {

    @WrapOperation(
            method = "lambda$visitNewPosition$0",
            at = @At(value = "INVOKE",
                    target = "Lcom/zurrtum/create/content/contraptions/actors/harvester/HarvesterMovementBehaviour;collectOrDropItem(Lcom/zurrtum/create/content/contraptions/behaviour/MovementContext;Lnet/minecraft/world/item/ItemStack;)V"))
    private void simulated$depositBeforeDrop(final HarvesterMovementBehaviour instance, final MovementContext context,
                                             final ItemStack stack, final Operation<Void> original) {
        final ItemStack remainder = HarvesterDepositHelper.tryDeposit(context.world, context.localPos, stack);
        if (remainder.isEmpty()) {
            // 已被钻井轴系统全部收走：不再进入 contraption 库存／地面
            return;
        }

        original.call(instance, context, remainder);
    }
}
