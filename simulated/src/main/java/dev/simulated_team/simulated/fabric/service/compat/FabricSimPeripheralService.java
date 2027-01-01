package dev.simulated_team.simulated.fabric.service.compat;

import dan200.computercraft.api.network.wired.WiredElement;
import dan200.computercraft.api.network.wired.WiredElementLookup;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.PeripheralLookup;
import dev.simulated_team.simulated.service.compat.SimPeripheralService;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.function.Supplier;

public final class FabricSimPeripheralService implements SimPeripheralService {
    @Override
    public <T extends BlockEntity> void addPeripheral(Supplier<BlockEntityType<T>> type,
                                                       CapabilityGetter<T, IPeripheral> getter) {
        PeripheralLookup.get().registerForBlockEntity(getter::get, type.get());
    }

    @Override
    public <T extends BlockEntity> void addWired(Supplier<BlockEntityType<T>> type,
                                                 CapabilityGetter<T, WiredElement> getter) {
        WiredElementLookup.get().registerForBlockEntity(getter::get, type.get());
    }
}
