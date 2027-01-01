package dev.simulated_team.simulated.mixin.auger_shaft;

import com.zurrtum.create.content.contraptions.actors.harvester.HarvesterBlockEntity;
import dev.simulated_team.simulated.content.blocks.auger_shaft.BlockHarvester;
import dev.simulated_team.simulated.content.blocks.auger_shaft.auger_groups.AugerDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 收割机方块实体接入钻井轴系统（A-1，对应 1.21.1 第 2 个 mixin）。
 *
 * <p>1.21.1 参照：{@code dev.simulated_team.simulated.neoforge.mixin.harvesters.SableHarvesterMixin}。
 * 只负责实现 {@link BlockHarvester} 并持有 {@link AugerDistributor} 引用，让
 * {@code AugerDistributor#gatherAndAssociateHarvesters} 的洪泛收集能把它登记进 harvesters 列表；
 * 真正的掉落拦截在 {@link HarvesterMovementBehaviourMixin} 里。</p>
 */
@Mixin(HarvesterBlockEntity.class)
public class SableHarvesterMixin implements BlockHarvester {

    @Unique
    private AugerDistributor simulated$distributor;

    @Override
    public AugerDistributor simulated$getAssociatedDistributor() {
        return this.simulated$distributor;
    }

    @Override
    public void simulated$setDistributor(final AugerDistributor distributor) {
        this.simulated$distributor = distributor;
    }
}
