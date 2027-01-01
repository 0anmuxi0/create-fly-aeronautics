package dev.simulated_team.simulated.fabric.mixin.flashback;

import dev.simulated_team.simulated.compat.flashback.FlashbackCompat;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Pseudo
@Mixin(targets = "com.moulberry.flashback.record.Recorder", remap = false)
abstract class FlashbackRecorderMixin implements FlashbackCompat.RecorderSink {

    @Inject(method = "writeCustomSnapshot(Ljava/util/function/Consumer;)V", at = @At("HEAD"), require = 0)
    private void simulated$writePlots(Consumer<Packet<? super ClientGamePacketListener>> packets, CallbackInfo ci) {
        FlashbackCompat.writeSnapshot(this, packets);
    }

    // The first List.add drains unpacked PLAY packets on the client thread.
    @WrapOperation(method = "flushPackets()Z", at = @At(value = "INVOKE",
            target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 0), require = 0)
    private boolean simulated$recordPlotPacket(List<?> packets, Object value, Operation<Boolean> add) {
        Packet<?> packet = FlashbackCompat.forRecording((Packet<?>) value);
        return packet != null && add.call(packets, packet);
    }
}
