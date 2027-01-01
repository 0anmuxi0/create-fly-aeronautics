// ============================================================================
// 【未编译 / 未注册 —— 死代码，请勿直接启用】
//
// 本文件被 gradle/fabric-module.gradle 的 sourceSets exclude 排除，且未列入任何
// *.mixins.json。它面向的注入点在当前 Minecraft 版本已不存在（详见下方各类注释）。
//
// 要重新启用它，必须依次完成：
//   1. 把注入点迁移到当前版本的等价 API（26.x 的 SubmitNodeCollector / RenderPipeline /
//      ShaderManager + UniformValue 体系，而非旧的 ShaderInstance / renderSectionLayer）；
//   2. 从 gradle exclude 清单中删除对应行；
//   3. 在 simulated.mixins.json 中注册；
//   4. 跑 runProductionClientSmoke 实机验证。
//
// 直接取消 exclude 而不做 1，会因 defaultRequire: 1 触发 InvalidInjectionException 并崩溃。
// ============================================================================
// AUDIT-B-M1: CompassItemPropertyFunction 已删除；迁移到 item component 的 compass angle 体系。
package dev.simulated_team.simulated.mixin.lodestone_compat;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.simulated_team.simulated.content.navigation_targets.lodestone_compass_compatability.ClientLodestonePositions;
import dev.simulated_team.simulated.index.SimDataComponents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.CompassItemPropertyFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.UUID;

@Mixin(CompassItemPropertyFunction.class)
public abstract class CompassItemPropertyFunctionMixin {

    @Shadow protected abstract float getRotationTowardsCompassTarget(Entity entity, long ticks, BlockPos pos);

	@Shadow
	protected abstract float getRandomlySpinningRotation(int seed, long ticks);

	@WrapMethod(method = "getCompassRotation")
    private float simulated$prioritizeID(final ItemStack stack, final ClientLevel level, final int seed, final Entity entity, final Operation<Float> original) {
        if (stack.has(SimDataComponents.LODESTONE_COMPASS_SUBLEVEL_TRACKER)) {
	        final UUID trackerID = stack.get(SimDataComponents.LODESTONE_COMPASS_SUBLEVEL_TRACKER);
	        final ClientLodestonePositions positions = ClientLodestonePositions.clientPositions.get(level);

	        final Vector3d pos = positions.CLIENT_LODESTONE_MAP.get(trackerID);
			if (pos != null) {
				return this.getRotationTowardsCompassTarget(entity, level.getGameTime(), BlockPos.containing(pos.x, pos.y, pos.z));
			} else {
				return this.getRandomlySpinningRotation(seed, level.getGameTime());
			}
        }

        return original.call(stack, level, seed, entity);
    }
}

/*
 * [Not registered - dead code kept as a 26.3-baseline reference]
 * This file is not registered in any mixins.json (excluded from compilation via gradle/fabric-module.gradle
 * sourceSets exclude) and references APIs removed in MC 26.2 (ShaderInstance / CompassItemPropertyFunction etc.);
 * re-enabling it requires migrating to the ShaderManager/UniformValue/CompassAngle system first.
 * Kept as 26.3-baseline code for reference when writing the 26.2-equivalent implementation.
 */
