package dev.simulated_team.simulated.fabric;

import com.tterrag.registrate.builders.ItemBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.registry.CompostableRegistry;
import net.fabricmc.fabric.api.registry.FuelValueEvents;

/**
 * 26.2 bridge: writes the furnace burn times and compost probabilities collected by the Registrate
 * ItemBuilder at build time back into vanilla registries.
 *
 * <p>26.3 carries this data in item data components (minecraft:cooking_fuel / minecraft:compostable),
 * while 26.2 keeps Fabric's {@link FuelValueEvents} and {@link CompostableRegistry} -
 * both removed only in 26.3. The ItemBuilder burnTime/compostable semantics (pre-26.3 rework) are
 * preserved here in full: burnTime goes into FuelValues, the 0..1 compostable probability into the compost table.</p>
 */
public final class RegistrateFuelCompostBridge implements ModInitializer {

    @Override
    public void onInitialize() {
        FuelValueEvents.BUILD.register((builder, context) -> {
            for (final ItemBuilder.PendingFuel pending : ItemBuilder.PENDING_FUEL) {
                builder.add(pending.item().get(), pending.tick());
            }
        });
        for (final ItemBuilder.PendingCompost pending : ItemBuilder.PENDING_COMPOST) {
            CompostableRegistry.INSTANCE.add(pending.item().get(), pending.chance());
        }
    }
}
