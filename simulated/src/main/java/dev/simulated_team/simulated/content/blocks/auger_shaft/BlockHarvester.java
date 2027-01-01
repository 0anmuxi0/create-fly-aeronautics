package dev.simulated_team.simulated.content.blocks.auger_shaft;

import dev.simulated_team.simulated.content.blocks.auger_shaft.auger_groups.AugerDistributor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public interface BlockHarvester {

    AugerDistributor simulated$getAssociatedDistributor();

    void simulated$setDistributor(AugerDistributor distributor);


    /**
     * @param fromPos Position where the item stack is coming from
     * @param stack   Item stack to be deposited
     * @return ItemStack after modification if applicable
     */
    default ItemStack depositItemStack(final BlockPos fromPos, final ItemStack stack) {
        if (stack.isEmpty())
            return stack;

        final AugerDistributor group = this.simulated$getAssociatedDistributor();
        if (group != null) {
            final ItemStack remainder = group.distributeItem(stack, fromPos);
            HarvesterDebug.reportDeposit(this, fromPos, stack, remainder, true, group.receivers().size(),
                    "distributor");
            return remainder;
        }

        // ── 26.2 静态路径兜底 ────────────────────────────────────────────────
        // 1.21.1 里 distributor 完全由「钻井轴自己 lazyTick 时的洪泛关联」写入：
        // AugerShaftBlockEntity#refreshActors 只在 getSpeed()!=0 的 lazyTick 里执行，
        // 且只把「轴向正上游那一格」当作起点。静态钻头/锯一旦因为时序（例如先放钻头后
        // 上电、或关联被 clear 之后没赶上下一轮 lazyTick）没被登记，掉落时 distributor
        // 就是 null，物品会像原版一样散落。
        //
        // 这里做一次只读的补偿：若本收割机旁边正好有一台「流动方向背对本方块」且正在转动
        // 的钻井轴，就直接投给它（等价于只有一个接收器的分发组）。不改动 AugerDistributor
        // 的组网架构，也不影响已经正常登记的 contraption 路径。
        if (this instanceof final BlockEntity blockEntity) {
            final BlockPos augerPos = simulated$findAdjacentUpstreamAuger(blockEntity, fromPos);
            if (augerPos != null) {
                final AugerShaftBlockEntity auger =
                        (AugerShaftBlockEntity) blockEntity.getLevel().getBlockEntity(augerPos);
                final ItemStack remainder = auger.onRecieveItem(stack, fromPos);
                HarvesterDebug.reportDeposit(this, fromPos, stack, remainder, false, 1, "direct-auger");
                return remainder;
            }
        }

        HarvesterDebug.reportDeposit(this, fromPos, stack, stack, false, -1, "none");
        return stack;
    }

    /**
     * 在 {@code fromPos} 的六个邻格里找一台「上游正好是本收割机」的钻井轴。
     *
     * <p>判定条件与 {@code AugerShaftBlockEntity#refreshActors} 完全一致：
     * {@code augerPos.relative(flowDirection.getOpposite()) == fromPos}。</p>
     */
    private static BlockPos simulated$findAdjacentUpstreamAuger(final BlockEntity self, final BlockPos fromPos) {
        final Level level = self.getLevel();
        if (level == null || level.isClientSide())
            return null;

        final StringBuilder neighbours = new StringBuilder();
        for (final Direction direction : Direction.values()) {
            final BlockPos augerPos = fromPos.relative(direction);
            final BlockEntity neighbour = level.getBlockEntity(augerPos);
            if (neighbours.length() > 0) {
                neighbours.append(", ");
            }
            if (neighbour instanceof final AugerShaftBlockEntity augerProbe) {
                neighbours.append(direction).append("=Auger(flow=").append(augerProbe.flowDirection)
                        .append(", active=").append(augerProbe.isActive())
                        .append(", speed=").append(augerProbe.getSpeed()).append(')');
            } else {
                neighbours.append(direction).append('=').append(neighbour == null ? "-" : neighbour.getClass().getSimpleName());
            }

            if (!(neighbour instanceof final AugerShaftBlockEntity auger))
                continue;

            final Direction flow = auger.flowDirection;
            if (flow == null)
                continue;

            if (!augerPos.relative(flow.getOpposite()).equals(fromPos))
                continue;

            if (!auger.isActive())
                continue;

            return augerPos;
        }

        HarvesterDebug.reportNoAuger(fromPos, neighbours.toString());
        return null;
    }
}