package dev.simulated_team.simulated.fabric.service;

import com.zurrtum.create.AllItemTags;
import dev.simulated_team.simulated.service.SimItemService;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.FuelValues;
import org.jetbrains.annotations.Nullable;

/**
 * 26.2: {@code FuelValues} and {@code MinecraftServer#fuelValues()} still exist
 * (the item data component minecraft:cooking_fuel only arrives in 26.3), so query the server's
 * FuelValues directly; on the client (Ponder scenes) fall back to the integrated server.
 */
public final class FabricSimItemService implements SimItemService {

    private static volatile @Nullable MinecraftServer server;

    // Must be a public no-arg constructor: ServiceLoader instantiates this class (private would throw ServiceConfigurationError)
    public FabricSimItemService() {}

    public static void setServer(final @Nullable MinecraftServer value) {
        server = value;
    }

    @Override
    public int getBurnTime(final ItemStack stack) {
        if (stack.isEmpty()) return 0;
        final MinecraftServer running = server;
        if (running == null) return 0;
        final FuelValues fuelValues = running.fuelValues();
        return fuelValues != null && fuelValues.isFuel(stack) ? fuelValues.burnDuration(stack) : 0;
    }

    @Override
    public int getSuperheatedBurnTime(final ItemStack stack) {
        return stack.typeHolder().is(AllItemTags.BLAZE_BURNER_FUEL_SPECIAL) ? 3200 : 0;
    }

    private static @Nullable ServerLevel resolveLevel() {
        final MinecraftServer running = server;
        if (running != null) return running.overworld();

        // This branch is client-only: all client types are confined to ClientServerAccess,
        // and this class's own bytecode must not reference any net.minecraft.client.* - otherwise a dedicated
        // server fails to link this class with NoClassDefFoundError (see that class's docs).
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            return ClientServerAccess.overworldOrNull();
        }
        return null;
    }
}
