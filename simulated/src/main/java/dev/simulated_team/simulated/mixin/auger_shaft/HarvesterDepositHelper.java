package dev.simulated_team.simulated.mixin.auger_shaft;

import dev.simulated_team.simulated.content.blocks.auger_shaft.BlockHarvester;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 钻井轴掉落物接管用的共享工具（A-1）。放在 mixin 包里但不是 mixin 类，不会被 {@code simulated.mixins.json} 加载。
 *
 * <p>1.21.1 的 {@code SableHarvesterTickerMixin} 靠 {@code level.getBlockEntity(selfPos)} 拿到收割机方块实体；
 * 26.2 没有 Sable 的 HarvesterTicker，所以同样的查询逻辑抽到这里，供 Create 自己的（contraption 内）掉落路径复用。</p>
 */
public final class HarvesterDepositHelper {

    private HarvesterDepositHelper() {
    }

    /**
     * 尝试把掉落物交给 {@code pos} 处的 {@link BlockHarvester}（通常是钻井轴的接收方）。
     *
     * @param world 掉落物所在地的 level
     * @param pos   收割机／钻井自身所在位置
     * @param stack 待处理堆叠
     * @return 未被接收的剩余堆叠；没有可用的 BlockHarvester 时原样返回 {@code stack}
     */
    public static ItemStack tryDeposit(final Level world, final BlockPos pos, final ItemStack stack) {
        if (world == null || pos == null || stack.isEmpty()) {
            return stack;
        }

        final BlockEntity blockEntity = world.getBlockEntity(pos);
        if (blockEntity instanceof final BlockHarvester harvester) {
            return harvester.depositItemStack(pos, stack);
        }

        return stack;
    }
}
