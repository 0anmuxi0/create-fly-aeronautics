package dev.simulated_team.simulated.data.advancements;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;

/**
 * Unconditional trigger: any player progress holding this criterion completes immediately.
 *
 * <p>In 26.3 the predicate receives the decoded {@link Instance} (the old design passed runtime supplier lists),
 * so this always returns {@code true}.</p>
 */
public class SimpleSimulatedTrigger extends SimulatedCriterionTriggerBase<SimulatedCriterionTriggerBase.Instance> {

    public SimpleSimulatedTrigger(final Identifier id) {
        super(id);
    }

    @Override
    public @NotNull Codec<SimulatedCriterionTriggerBase.Instance> codec() {
        return Identifier.CODEC.xmap(SimpleSimulatedTrigger.Instance::new,
                SimulatedCriterionTriggerBase.Instance::getId);
    }

    public void trigger(final ServerPlayer player) {
        super.trigger(player, instance -> true);
    }

    public Instance instance() {
        return new Instance(this.getId());
    }

    public static class Instance extends SimulatedCriterionTriggerBase.Instance {
        public Instance(final Identifier id) {
            super(id);
        }
    }
}
