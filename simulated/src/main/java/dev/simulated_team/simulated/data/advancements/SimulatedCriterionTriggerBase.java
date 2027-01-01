package dev.simulated_team.simulated.data.advancements;

import net.minecraft.advancements.predicates.ContextAwarePredicate;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.resources.Identifier;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Optional;

/**
 * 26.3 reworked advancement triggers into a "codec + per-player registered conditions" model:
 * {@link net.minecraft.advancements.triggers.CriterionTrigger} only handles {@code codec()} and
 * {@code createCriterion(...)}; dispatch happens via {@link SimpleCriterionTrigger#trigger} using
 * {@code PlayerAdvancements#getTriggerMapForType}, so the manual {@code addPlayerListener}/
 * {@code removePlayerListeners} listener tables are gone.
 *
 * <p>Unlike the old design, the trigger condition ({@link Instance}) is decoded from JSON and evaluated
 * inside the {@link SimpleCriterionTrigger#trigger} predicate instead of runtime supplier lists.</p>
 */
@ParametersAreNonnullByDefault
public abstract class SimulatedCriterionTriggerBase<T extends SimulatedCriterionTriggerBase.Instance>
        extends SimpleCriterionTrigger<T> {

    private final Identifier id;

    protected SimulatedCriterionTriggerBase(final Identifier id) {
        this.id = id;
    }

    public Identifier getId() {
        return this.id;
    }

    /** The trigger condition itself: the carrier of {@code conditions} in the advancement JSON. */
    public static class Instance implements SimpleCriterionTrigger.SimpleInstance {
        private final Identifier id;

        public Instance(final Identifier id) {
            this.id = id;
        }

        public Identifier getId() {
            return this.id;
        }

        @Override
        public Optional<ContextAwarePredicate> player() {
            return Optional.empty();
        }
    }
}
