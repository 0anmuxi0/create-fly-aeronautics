package dev.simulated_team.simulated.fabric.mixin.flashback;

import dev.ryanhcode.sable.network.udp.AddressedSableUDPPacket;
import dev.ryanhcode.sable.network.udp.SableUDPPacket;
import dev.ryanhcode.sable.network.udp.SableUDPServer;
import dev.ryanhcode.sable.network.udp.handler.SableUDPChannelHandlerClient;
import dev.simulated_team.simulated.compat.flashback.FlashbackCompat;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Tap the decoded datagrams on the client event loop, not the TCP handlers shared with playback.
@Mixin(value = {SableUDPServer.class, SableUDPChannelHandlerClient.class}, remap = false)
abstract class SableUdpReplayMixin {
    @Inject(method = "lambda$sendUDPPacketLocal$0", at = @At("HEAD"), require = 0)
    private static void simulated$recordLocal(SableUDPPacket packet, CallbackInfo ci) {
        FlashbackCompat.recordDatagram(packet);
    }

    @Inject(method = "lambda$channelRead0$0", at = @At("HEAD"), require = 0)
    private static void simulated$recordRemote(AddressedSableUDPPacket message, Minecraft client, CallbackInfo ci) {
        FlashbackCompat.recordDatagram(message.packet());
    }
}
