package dev.simulated_team.simulated.mixin.auger_shaft;

import com.zurrtum.create.content.kinetics.saw.SawBlockEntity;
import dev.simulated_team.simulated.content.blocks.auger_shaft.BlockHarvester;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 方块版锯木（{@link SawBlockEntity}）掉落的树掉落物自动收集（A-1，对应 1.21.1 第 4 个 mixin）。
 *
 * <p>1.21.1 参照：{@code dev.simulated_team.simulated.neoforge.mixin.harvesters.SawTileEntityMixin}，
 * 同样是 {@code @Inject(dropItemFromCutTree, HEAD, cancellable)}：{@code depositItemStack} 返回空则取消原版掉落。</p>
 *
 * <p>26.2 事实（javap 核实于 create-fly-26.2）：
 * {@code public void dropItemFromCutTree(net.minecraft.core.BlockPos, net.minecraft.world.item.ItemStack)}
 * 是 {@code TreeCutter#destroyBlocks} 的回调，内部直接把物品掉成 {@code ItemEntity}。</p>
 *
 * <p>注意：{@link SawBlockEntity} 继承 {@code BlockBreakingKineticBlockEntity}，因此这里不再重复实现
 * {@link BlockHarvester}、也不再声明分发器字段——{@link BlockBreakingTileEntityMixin} 已经给父类加上了接口与字段，
 * 这里只做掉落拦截。</p>
 */
@Mixin(SawBlockEntity.class)
public abstract class SawTileEntityMixin {

    @Inject(method = "dropItemFromCutTree", at = @At("HEAD"), cancellable = true)
    private void simulated$checkDeposit(final BlockPos pos, final ItemStack stack, final CallbackInfo ci) {
        final ItemStack remainder =
                ((BlockHarvester) (Object) this).depositItemStack(((BlockEntity) (Object) this).getBlockPos(), stack);
        if (remainder.isEmpty()) {
            ci.cancel();
            return;
        }
        // 与 BlockBreakingTileEntityMixin 保持一致：部分接收时只让剩余数量落地，避免复制
        if (remainder.getCount() != stack.getCount()) {
            stack.setCount(remainder.getCount());
        }
    }
}
