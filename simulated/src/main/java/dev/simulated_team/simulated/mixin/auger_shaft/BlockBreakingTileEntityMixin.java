package dev.simulated_team.simulated.mixin.auger_shaft;

import com.zurrtum.create.content.kinetics.base.BlockBreakingKineticBlockEntity;
import dev.simulated_team.simulated.content.blocks.auger_shaft.BlockHarvester;
import dev.simulated_team.simulated.content.blocks.auger_shaft.HarvesterDebug;
import dev.simulated_team.simulated.content.blocks.auger_shaft.auger_groups.AugerDistributor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 钻井／锯木（{@link BlockBreakingKineticBlockEntity} 的所有子类，含钻头与锯）掉落物自动收集（A-1，对应 1.21.1 第 1 个 mixin）。
 *
 * <p>1.21.1 参照：{@code dev.simulated_team.simulated.neoforge.mixin.harvesters.BlockBreakingTileEntityMixin}，
 * 逻辑完全一致：先让本方块实体成为 {@link BlockHarvester}（带一个 {@link AugerDistributor} 引用），
 * 再在 Create 破坏方块后生成 {@code ItemEntity} 的私有 lambda 入口处拦截——若
 * {@link BlockHarvester#depositItemStack} 把掉落物吃掉了，就取消原版掉落。</p>
 *
 * <p>26.2 注入点（javap 核实于 create-fly-26.2）：
 * {@code private void lambda$onBlockBroken$0(net.minecraft.world.phys.Vec3, net.minecraft.world.item.ItemStack)}，
 * 方法体为「新建 ItemEntity 并在 breakingPos 处 addFreshEntity」。属于 Create 自己的方法，
 * 选择器只用方法名（不带描述符），避免被 remap 破坏。</p>
 */
@Mixin(BlockBreakingKineticBlockEntity.class)
public abstract class BlockBreakingTileEntityMixin implements BlockHarvester {

    @Unique
    private AugerDistributor simulated$attachedGroup;

    @Override
    public AugerDistributor simulated$getAssociatedDistributor() {
        return this.simulated$attachedGroup;
    }

    @Override
    public void simulated$setDistributor(final AugerDistributor distributor) {
        this.simulated$attachedGroup = distributor;
    }

    @Inject(method = "lambda$onBlockBroken$0", at = @At("HEAD"), cancellable = true)
    private void simulated$checkIfDepositable(final Vec3 vec, final ItemStack stack, final CallbackInfo ci) {
        final BlockEntity self = (BlockEntity) (Object) this;
        HarvesterDebug.reportInjection(self, stack);

        final ItemStack remainder = this.depositItemStack(self.getBlockPos(), stack);
        if (remainder.isEmpty()) {
            // 已被钻井轴系统全部收走：取消原版的地面掉落
            ci.cancel();
            return;
        }
        // 分发器只吃下了一部分时，用剩余的堆叠数继续走原版掉落，避免 1.21.1 里「部分接收后仍掉落整堆」的复制问题
        if (remainder.getCount() != stack.getCount()) {
            stack.setCount(remainder.getCount());
        }
    }
}
