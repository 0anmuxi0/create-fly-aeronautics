package dev.simulated_team.simulated.compat.create;

import com.tterrag.registrate.AbstractRegistrate;
import com.tterrag.registrate.util.entry.RegistryEntry;
import com.zurrtum.create.client.catnip.lang.FontHelper;
import com.zurrtum.create.client.foundation.item.ItemDescription;
import com.zurrtum.create.client.foundation.item.KineticStats;
import com.zurrtum.create.client.foundation.item.TooltipHelper;
import com.zurrtum.create.client.foundation.item.TooltipModifier;
import dev.simulated_team.simulated.util.SimColors;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

import java.util.List;

/**
 * Restores the item-tooltip registration formerly supplied by CreateRegistrate.
 */
public final class LegacyItemTooltips {
    private LegacyItemTooltips() {
    }

    public static void register(final AbstractRegistrate<?> registrate) {
        for (final RegistryEntry<Item, Item> entry : registrate.<Item, Item>getAll(Registries.ITEM)) {
            final Item item = entry.get();
            if (TooltipModifier.REGISTRY.get(item) != null) {
                continue;
            }

            TooltipModifier.REGISTRY.register(
                    item,
                    new LazyItemDescription(item)
                            .andThen(TooltipModifier.mapNull(KineticStats.create(item))));
        }
    }

    private static FontHelper.Palette paletteFor(final Item item) {
        final Rarity rarity = item.getDefaultInstance().getRarity();
        if (rarity == Rarity.EPIC) {
            return new FontHelper.Palette(
                    TooltipHelper.styleFromColor(SimColors.EPIC_OURPLE),
                    TooltipHelper.styleFromColor(rarity.color()));
        }
        return FontHelper.Palette.STANDARD_CREATE;
    }

    /**
     * 26.3 deferred default item component binding from {@code Bootstrap} to world load (integrated:
     * {@code ReloadableServerResources}; dedicated: {@code RegistryDataCollector} during configuration),
     * so {@code item.getDefaultInstance()} in the client entrypoint throws "Components not bound yet".
     *
     * <p>The {@link Rarity} used for coloring is such a component, so construct {@link ItemDescription.Modifier}
     * lazily at first tooltip display: {@code TooltipModifier#modify} receives a non-null {@link Player}
     * (Create's {@code ItemStackMixin} null-checks before calling), and a player implies a loaded world with bound components.</p>
     */
    private static final class LazyItemDescription implements TooltipModifier {
        private final Item item;
        private TooltipModifier delegate;

        private LazyItemDescription(final Item item) {
            this.item = item;
        }

        @Override
        public void modify(final List<Component> tooltip, final Player player) {
            if (this.delegate == null) {
                this.delegate = new ItemDescription.Modifier(this.item, paletteFor(this.item));
            }

            this.delegate.modify(tooltip, player);
        }
    }
}
