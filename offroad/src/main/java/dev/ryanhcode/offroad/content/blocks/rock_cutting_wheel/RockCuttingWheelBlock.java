package dev.ryanhcode.offroad.content.blocks.rock_cutting_wheel;

import com.zurrtum.create.api.contraption.BlockMovementChecks;
import com.zurrtum.create.foundation.block.IBE;
import com.zurrtum.create.impl.contraption.BlockMovementChecksImpl;
import dev.ryanhcode.offroad.index.OffroadBlockEntityTypes;
import dev.simulated_team.simulated.content.blocks.util.AbstractDirectionalAxisBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class RockCuttingWheelBlock extends AbstractDirectionalAxisBlock implements IBE<RockCuttingWheelBlockEntity> {

    // 26.2 回退补丁：26.2 的 Block 基类要求显式 codec()（26.3 起由注册框架自动处理）
    public static final com.mojang.serialization.MapCodec<RockCuttingWheelBlock> CODEC =
            net.minecraft.world.level.block.state.BlockBehaviour.simpleCodec(RockCuttingWheelBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.DirectionalBlock> codec() {
        return CODEC;
    }

    static {
        BlockMovementChecksImpl.registerAttachedCheck((state, world, pos, direction) -> {
            if (state.getBlock() instanceof RockCuttingWheelBlock) {
                if (direction != state.getValue(BlockStateProperties.FACING)) {
                    return BlockMovementChecks.CheckResult.SUCCESS;
                } else {
                    return BlockMovementChecks.CheckResult.FAIL;
                }
            }

            return BlockMovementChecks.CheckResult.PASS;
        });

        BlockMovementChecksImpl.registerNotSupportiveCheck(((state, direction) -> {
            if (state.getBlock() instanceof RockCuttingWheelBlock && direction.equals(state.getValue(BlockStateProperties.FACING))) {
                return BlockMovementChecks.CheckResult.FAIL;
            }

            return BlockMovementChecks.CheckResult.PASS;
        }));

    }

    public RockCuttingWheelBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public Class<RockCuttingWheelBlockEntity> getBlockEntityClass() {
        return RockCuttingWheelBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends RockCuttingWheelBlockEntity> getBlockEntityType() {
        return OffroadBlockEntityTypes.ROCKCUTTING_WHEEL_BLOCK_ENTITY.get();
    }
}
