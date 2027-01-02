package dev.eriksonn.aeronautics.fabric;

import com.zurrtum.create.client.catnip.placement.PlacementClient;
import dev.eriksonn.aeronautics.Aeronautics;
import dev.eriksonn.aeronautics.AeronauticsClient;
import dev.eriksonn.aeronautics.events.AeronauticsClientEvents;
import dev.eriksonn.aeronautics.index.AeroBlocks;
import foundry.veil.api.network.VeilPacketManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import com.tterrag.registrate.fabric.SimpleFluidRenderHandler;
import net.minecraft.resources.Identifier;

import java.util.concurrent.atomic.AtomicInteger;

public final class AeronauticsFabricClient implements ClientModInitializer {
    private static final int PRODUCTION_SMOKE_REQUIRED_TICKS = 20;
    private static final Identifier LEVITITE_BLEND_STILL = Aeronautics.path("fluid/levitite_blend_still");
    private static final Identifier LEVITITE_BLEND_FLOW = Aeronautics.path("fluid/levitite_blend_flow");
    private static final AtomicInteger PRODUCTION_SMOKE_TICKS = new AtomicInteger();

    @Override
    public void onInitializeClient() {
        VeilPacketManager.registerClientReceivers();
        FabricAeroParticleTypes.registerFactories();

        // Since 26.3, Fabric removed BlockRenderLayerMap: chunk render layers are derived
        // from model texture transparency.
        //  - Fluids: FluidModel.Unbaked's Material.forceTranslucent (set translucent here)
        //  - Blocks: force_translucent in the model JSON (see assets/aeronautics/models/block/levitite*.json)
        //  - Blocks with alpha textures land in ChunkSectionLayer.CUTOUT automatically (e.g. adjustable_burner)
        final SimpleFluidRenderHandler fluidRenderer = new SimpleFluidRenderHandler(
                LEVITITE_BLEND_STILL, LEVITITE_BLEND_FLOW, LEVITITE_BLEND_FLOW, -1, true);
        fluidRenderer.register(
                FabricAeroFluids.LEVITITE_BLEND.getSource(),
                FabricAeroFluids.LEVITITE_BLEND.get());

        AeronauticsClient.init();

        ClientTickEvents.START_CLIENT_TICK.register(client -> AeronauticsClientEvents.clientLevelTick(false));
        ClientTickEvents.END_CLIENT_TICK.register(client -> AeronauticsClientEvents.clientLevelTick(true));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (Boolean.getBoolean("aeronautics.productionSmokeTest")
                    && client.isGameLoadFinished()
                    && PRODUCTION_SMOKE_TICKS.incrementAndGet() == PRODUCTION_SMOKE_REQUIRED_TICKS) {
                // Create normally loads this only after joining a world. Exercise its mixins in production too.
                PlacementClient.tick(client);
                Aeronautics.LOGGER.info("AERONAUTICS_PRODUCTION_CLIENT_SMOKE_OK");
                client.stop();
            }
        });
    }
}
