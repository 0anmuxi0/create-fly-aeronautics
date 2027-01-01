package dev.simulated_team.simulated.fabric.service;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * Client-only server access entry point, letting {@link FabricSimItemService} fall back to the integrated
 * server when no logical server exists (e.g. Ponder scenes in the main menu).
 *
 * <p><b>Why a separate class:</b> {@code FabricSimItemService} is a resident class registered from the public entry point,
 * so dedicated servers load and <b>verify</b> it too. It used to inline
 * {@code Minecraft.getInstance().getSingleplayerServer()}; verifying that
 * {@code IntegratedServer <: MinecraftServer} forced loading of {@code net.minecraft.client.server.IntegratedServer},
 * which does not exist on the server - the link failed with
 * {@code NoClassDefFoundError}, crashing the SERVER_STARTED event and preventing dedicated servers from starting.
 *
 * <p>After moving the call into this standalone class, {@code FabricSimItemService}'s bytecode contains no client types,
 * servers link it fine, and this class only loads when the client branch actually reaches the {@code invokestatic},
 * so dedicated servers never touch it.
 */
final class ClientServerAccess {

    private ClientServerAccess() {}

    static @Nullable ServerLevel overworldOrNull() {
        final Minecraft minecraft = Minecraft.getInstance();
        final MinecraftServer integrated = minecraft == null ? null : minecraft.getSingleplayerServer();
        return integrated == null ? null : integrated.overworld();
    }
}
