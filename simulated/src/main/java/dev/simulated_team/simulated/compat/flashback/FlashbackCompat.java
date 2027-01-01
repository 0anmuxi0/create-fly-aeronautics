package dev.simulated_team.simulated.compat.flashback;

import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.network.client.ClientSableInterpolationState;
import dev.ryanhcode.sable.network.packets.ClientboundSableSnapshotDualPacket;
import dev.ryanhcode.sable.network.packets.ClientboundSableSnapshotInfoDualPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFinalizeSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundSableUDPActivationPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundStartTrackingSubLevelPacket;
import dev.ryanhcode.sable.network.udp.SableUDPPacket;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.simulated_team.simulated.Simulated;
import dev.simulated_team.simulated.fabric.mixin.flashback.ClientSubLevelContainerAccessor;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.ChunkPos;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.function.Consumer;

public final class FlashbackCompat {
    private FlashbackCompat() {}

    public static void initialize() {
        PayloadTypeRegistry.clientboundPlay().register(Reset.TYPE, StreamCodec.unit(new Reset()));
        PayloadTypeRegistry.clientboundPlay().register(PlotChunk.TYPE,
                StreamCodec.of(PlotChunk::encode, PlotChunk::decode));
        ClientPlayNetworking.registerGlobalReceiver(Reset.TYPE, (payload, context) -> {
            var container = replayContainer(context.client());
            if (container == null) return;
            // Seeking can reuse the same level. Old plot IDs would collide and the clock rejects older ticks.
            for (var subLevel : List.copyOf(container.getAllSubLevels())) {
                container.removeSubLevel(subLevel, SubLevelRemovalReason.REMOVED);
            }
            ((ClientSubLevelContainerAccessor) container).simulated$resetInterpolation(new ClientSableInterpolationState());
        });
        ClientPlayNetworking.registerGlobalReceiver(PlotChunk.TYPE, (payload, context) -> {
            var container = replayContainer(context.client());
            var listener = context.client().getConnection();
            var chunk = payload.chunk();
            if (container != null && listener != null && isPlotPacket(chunk, container)) {
                payload.apply(listener);
            }
        });
    }

    private static ClientSubLevelContainer replayContainer(Minecraft client) {
        var server = client.getSingleplayerServer();
        if (server == null || client.level == null
                || !server.getClass().getName().equals("com.moulberry.flashback.playback.ReplayServer")) return null;
        return SubLevelContainer.getContainer(client.level);
    }

    // ReplayServer streams vanilla chunks by viewer distance. Plot chunks live far outside that radius.
    public static Packet<?> forRecording(Packet<?> packet) {
        if (packet instanceof ClientboundCustomPayloadPacket custom) {
            // Never persist transport credentials or replay instructions from a remote server.
            if (custom.payload() instanceof ClientboundSableUDPActivationPacket
                    || custom.payload() instanceof Reset || custom.payload() instanceof PlotChunk) return null;
            return packet;
        }
        var level = Minecraft.getInstance().level;
        var container = level == null ? null : SubLevelContainer.getContainer(level);
        if (container != null && isPlotPacket(packet, container)) {
            return new ClientboundCustomPayloadPacket(new PlotChunk(packet));
        }
        return packet;
    }

    private static boolean isPlotPacket(Packet<?> packet, ClientSubLevelContainer container) {
        return switch (packet) {
            case ClientboundLevelChunkWithLightPacket p -> container.inBounds(p.getX(), p.getZ());
            case ClientboundLightUpdatePacket p -> container.inBounds(p.getX(), p.getZ());
            case ClientboundBlockEntityDataPacket p -> container.inBounds(p.getPos());
            case ClientboundBlockUpdatePacket p -> container.inBounds(p.getPos());
            case ClientboundBlockEventPacket p -> container.inBounds(p.getPos());
            case ClientboundForgetLevelChunkPacket p -> container.inBounds(p.pos());
            case ClientboundSectionBlocksUpdatePacket p -> {
                boolean[] inside = {false};
                p.runUpdates((pos, state) -> inside[0] = container.inBounds(pos));
                yield inside[0];
            }
            default -> false;
        };
    }

    public interface RecorderSink {
        void writePacketAsync(Packet<?> packet, ConnectionProtocol phase);
    }

    // Recorder owns its lifetime and checks paused/closed state before enqueueing.
    private static volatile WeakReference<RecorderSink> recorder = new WeakReference<>(null);

    public static void recordDatagram(SableUDPPacket packet) {
        var sink = recorder.get();
        if (sink != null && (packet instanceof ClientboundSableSnapshotDualPacket
                || packet instanceof ClientboundSableSnapshotInfoDualPacket)) {
            sink.writePacketAsync(new ClientboundCustomPayloadPacket((CustomPacketPayload) packet), ConnectionProtocol.PLAY);
        }
    }

    public static void writeSnapshot(RecorderSink sink, Consumer<Packet<? super ClientGamePacketListener>> packets) {
        recorder = new WeakReference<>(sink);
        var level = Minecraft.getInstance().level;
        var container = level == null ? null : SubLevelContainer.getContainer(level);
        if (container == null) return;
        packets.accept(new ClientboundCustomPayloadPacket(new Reset()));
        var origin = container.getOrigin();
        int tick = Math.max(0, (int) Math.floor(container.getInterpolation().getTickPointer()));
        boolean hasPlots = false;
        // Mirror Sable tracking order and detach mutable pose data before asynchronous encoding.
        for (var subLevel : container.getAllSubLevels()) {
            if (subLevel.isRemoved()) continue;
            hasPlots = true;
            var plot = subLevel.getPlot();
            long id = ChunkPos.pack(plot.plotPos.x() - origin.x(), plot.plotPos.z() - origin.y());
            // A replay snapshot is a cut. There is no preceding motion sample to interpolate from.
            var pose = new Pose3d(subLevel.logicalPose());
            packets.accept(new ClientboundCustomPayloadPacket(new ClientboundStartTrackingSubLevelPacket(
                    id, subLevel.getUniqueId(), pose, pose,
                    new BoundingBox3i(plot.getBoundingBox()), subLevel.getName(), tick)));
            for (var holder : plot.getLoadedChunks()) {
                var chunk = new ClientboundLevelChunkWithLightPacket(holder.getChunk(), plot.getLightEngine(), null, null);
                packets.accept(new ClientboundCustomPayloadPacket(new PlotChunk(chunk)));
            }
            if (subLevel.isFinalized()) {
                packets.accept(new ClientboundCustomPayloadPacket(new ClientboundFinalizeSubLevelPacket(id)));
            }
        }
        // Reset clears the client clock, and Sable may send no more clock packets once plots stop moving.
        if (hasPlots) {
            int tickMillis = Math.max(1, (int) (1000.0F / level.tickRateManager().tickrate()));
            packets.accept(new ClientboundCustomPayloadPacket(new ClientboundSableSnapshotInfoDualPacket(tickMillis, tick, true)));
        }
    }

    private record Reset() implements CustomPacketPayload {
        static final Type<Reset> TYPE = new Type<>(Simulated.path("flashback/reset"));
        public Type<Reset> type() { return TYPE; }
    }

    private record PlotChunk(Packet<?> chunk) implements CustomPacketPayload {
        // Only allow the fixed set of plot packet codecs, never arbitrary game packets.
        static void encode(RegistryFriendlyByteBuf buf, PlotChunk payload) {
            switch (payload.chunk) {
                case ClientboundLevelChunkWithLightPacket p -> { buf.writeByte(0); ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buf, p); }
                case ClientboundLightUpdatePacket p -> { buf.writeByte(1); ClientboundLightUpdatePacket.STREAM_CODEC.encode(buf, p); }
                case ClientboundBlockEntityDataPacket p -> { buf.writeByte(2); ClientboundBlockEntityDataPacket.STREAM_CODEC.encode(buf, p); }
                case ClientboundBlockUpdatePacket p -> { buf.writeByte(3); ClientboundBlockUpdatePacket.STREAM_CODEC.encode(buf, p); }
                case ClientboundBlockEventPacket p -> { buf.writeByte(4); ClientboundBlockEventPacket.STREAM_CODEC.encode(buf, p); }
                case ClientboundSectionBlocksUpdatePacket p -> { buf.writeByte(5); ClientboundSectionBlocksUpdatePacket.STREAM_CODEC.encode(buf, p); }
                case ClientboundForgetLevelChunkPacket p -> { buf.writeByte(6); ClientboundForgetLevelChunkPacket.STREAM_CODEC.encode(buf, p); }
                default -> throw new IllegalArgumentException("Unexpected plot packet");
            }
        }

        static PlotChunk decode(RegistryFriendlyByteBuf buf) {
            return new PlotChunk(switch (buf.readUnsignedByte()) {
                case 0 -> ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(buf);
                case 1 -> ClientboundLightUpdatePacket.STREAM_CODEC.decode(buf);
                case 2 -> ClientboundBlockEntityDataPacket.STREAM_CODEC.decode(buf);
                case 3 -> ClientboundBlockUpdatePacket.STREAM_CODEC.decode(buf);
                case 4 -> ClientboundBlockEventPacket.STREAM_CODEC.decode(buf);
                case 5 -> ClientboundSectionBlocksUpdatePacket.STREAM_CODEC.decode(buf);
                case 6 -> ClientboundForgetLevelChunkPacket.STREAM_CODEC.decode(buf);
                default -> throw new IllegalArgumentException("Unknown plot packet type");
            });
        }

        @SuppressWarnings("unchecked")
        void apply(ClientGamePacketListener listener) {
            ((Packet<ClientGamePacketListener>) chunk).handle(listener);
        }

        static final Type<PlotChunk> TYPE = new Type<>(Simulated.path("flashback/plot_chunk"));
        public Type<PlotChunk> type() { return TYPE; }
    }
}
