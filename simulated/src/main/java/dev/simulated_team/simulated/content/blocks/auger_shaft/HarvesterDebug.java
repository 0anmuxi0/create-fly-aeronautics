package dev.simulated_team.simulated.content.blocks.auger_shaft;

import dev.simulated_team.simulated.Simulated;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A-1 掉落物收集链路的定位日志（仅日志，不参与逻辑）。
 *
 * <p>用户实测「静态钻头/锯不收集」时，需要一次性分清三种情况，否则只能靠猜：</p>
 * <ol>
 *     <li>Create 破坏方块后<b>没有</b>走到我们注入的 {@code lambda$onBlockBroken$0}（注入点问题）；</li>
 *     <li>走到了，但 {@code BlockHarvester} 的 distributor 是 null（钻井轴没有把钻头登记进分发组，属于关联问题）；</li>
 *     <li>distributor 存在，但 {@code distributeItem} 没吃掉物品（接收器未激活/满/朝向不对）。</li>
 * </ol>
 *
 * <p>日志统一以 {@code [harvester]} 开头、INFO 级别输出（用户默认日志级别可见），并做了限流：
 * 同一个坐标前 {@value #VERBOSE_LIMIT} 次逐条打印，之后每 {@value #SAMPLE_INTERVAL} 次打印一条，
 * 不会刷爆日志。定位完成后可以整体删除本类与调用点。</p>
 */
public final class HarvesterDebug {

    private static final int VERBOSE_LIMIT = 5;
    private static final int SAMPLE_INTERVAL = 25;

    private static final Map<BlockPos, Integer> INJECTIONS = new ConcurrentHashMap<>();
    private static final Map<BlockPos, Integer> DEPOSITS = new ConcurrentHashMap<>();
    private static final Map<BlockPos, Integer> ASSOCIATIONS = new ConcurrentHashMap<>();

    private HarvesterDebug() {
    }

    /**
     * Create 的 {@code lambda$onBlockBroken$0} 注入点被调用（说明静态钻头/锯的掉落已经进入我们的接管点）。
     */
    public static void reportInjection(final BlockEntity blockEntity, final ItemStack stack) {
        final int count = count(INJECTIONS, blockEntity.getBlockPos());
        if (!shouldLog(count)) {
            return;
        }

        Simulated.LOGGER.info(
                "[harvester] injected drop hook: be={} pos={} stack={}x{} (#{})",
                blockEntity.getClass().getSimpleName(),
                blockEntity.getBlockPos(),
                stack.getItem(),
                stack.getCount(),
                count);
    }

    /**
     * {@link BlockHarvester#depositItemStack} 的每次调用结果。
     *
     * @param hasDistributor 是否存在 {@code AugerDistributor}（false 即「钻井轴从未登记该收割机」）
     * @param receiverCount  分发组内接收器数量（-1 表示没有分发组）
     */
    public static void reportDeposit(final BlockHarvester harvester, final BlockPos fromPos, final ItemStack stack,
                                     final ItemStack remainder, final boolean hasDistributor, final int receiverCount,
                                     final String route) {
        final int count = count(DEPOSITS, fromPos);
        if (!shouldLog(count)) {
            return;
        }

        Simulated.LOGGER.info(
                "[harvester] deposit be={} pos={} route={} distributor={} receivers={} in={}x{} remainder={}x{} (#{})",
                harvester.getClass().getSimpleName(),
                fromPos,
                route,
                hasDistributor,
                receiverCount,
                stack.getItem(),
                stack.getCount(),
                remainder.getItem(),
                remainder.getCount(),
                count);
    }

    /**
     * 钻井轴 {@code refreshActors} 的关联结果：上游方向是否找到了 {@link BlockHarvester}。
     */
    public static void reportAssociation(final BlockPos augerPos, final BlockPos upstreamPos,
                                         final boolean foundHarvester, final int harvesterCount, final int receiverCount) {
        final int count = count(ASSOCIATIONS, augerPos);
        if (!shouldLog(count)) {
            return;
        }

        Simulated.LOGGER.info(
                "[harvester] auger association: auger={} upstream={} harvesterFound={} harvesters={} receivers={} (#{})",
                augerPos,
                upstreamPos,
                foundHarvester,
                harvesterCount,
                receiverCount,
                count);
    }

    /**
     * 兜底扫描没找到可用钻井轴时，把 {@code fromPos} 六个邻格的内容打出来。
     *
     * <p>用来区分「摆法不满足（钻头不在钻井轴上游 / 钻井轴没转）」与「枚举没覆盖到」，
     * 否则只能靠猜。</p>
     */
    public static void reportNoAuger(final BlockPos fromPos, final String neighbours) {
        final int count = count(ASSOCIATIONS, fromPos);
        if (!shouldLog(count)) {
            return;
        }

        Simulated.LOGGER.info("[harvester] no upstream auger at {} neighbours: {}", fromPos, neighbours);
    }

    private static boolean shouldLog(final int count) {
        return count <= VERBOSE_LIMIT || count % SAMPLE_INTERVAL == 0;
    }

    private static int count(final Map<BlockPos, Integer> map, final BlockPos pos) {
        return map.merge(pos, 1, Integer::sum);
    }
}