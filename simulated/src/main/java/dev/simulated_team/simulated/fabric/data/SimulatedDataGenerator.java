package dev.simulated_team.simulated.fabric.data;

import dev.simulated_team.simulated.Simulated;
import dev.simulated_team.simulated.data.advancements.SimAdvancements;
import dev.simulated_team.simulated.index.SimSoundEvents;
import dev.simulated_team.simulated.index.SimTags;
import io.github.fabricators_of_create.porting_lib.data.ExistingFileHelper;
import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.List;
import java.util.Set;

public final class SimulatedDataGenerator implements DataGeneratorEntrypoint {
    @Override
    public void onInitializeDataGenerator(FabricDataGenerator generator) {
        // 26.3 moved default item data components out of the Item constructor into DataComponentInitializers;
        // they are applied to all holders only when ReloadableServerResources loads, via PendingComponents#apply.
        // Fabric datagen runs before that, when mod item holders have no bound components yet and any
        // new ItemStack(modItem) throws
        // "Components not bound yet" - so bind them manually once here.
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS
                .build(generator.getRegistries().join())
                .forEach(DataComponentInitializers.PendingComponents::apply);

        SimTags.addGenerators();
        final FabricDataGenerator.Pack pack = generator.createPack();
        Simulated.getRegistrate().setupDatagen(
                pack, new ExistingFileHelper(List.of(), Set.of(), false, null, null));
        pack.addProvider(SimAdvancements::new);
        pack.addProvider((output, registries) -> SimSoundEvents.REGISTRY.getProvider(output));
    }
}
