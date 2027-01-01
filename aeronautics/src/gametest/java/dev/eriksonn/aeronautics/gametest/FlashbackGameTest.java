package dev.eriksonn.aeronautics.gametest;

import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.content.kinetics.belt.BeltBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.simulated_team.simulated.content.physics_staff.PhysicsStaffServerHandler;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3d;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Exercises the installed recorder and replay server without a compile-time Flashback dependency. */
final class FlashbackGameTest {
    private static final String MOD = "com.moulberry.flashback.Flashback";
    private static Recording pending;

    private record Recording(Path file, BlockPos belt, UUID id, double startX) {
        // The assembler occupies the block west of the controller. Stay in the loaded belt chunk.
        BlockPos marker() { return belt.above(); }

        boolean restored(Minecraft client, boolean updated) {
            if (client.level == null || client.player == null) return false;
            if (!(Sable.HELPER.getContaining(client.level, belt) instanceof ClientSubLevel plot)
                    || !plot.isFinalized() || !id.equals(plot.getUniqueId())) return false;
            var state = client.level.getBlockState(marker());
            double x = plot.logicalPose().position().x();
            return client.level.getBlockState(belt).is(AllBlocks.BELT)
                    && client.level.getBlockEntity(belt) instanceof BeltBlockEntity
                    && (updated ? x > startX + 2.0 : Math.abs(x - startX) < 0.5)
                    && (updated ? state.is(Blocks.GOLD_BLOCK) : state.isAir());
        }
    }

    static void record(ClientGameTestContext context, TestServerContext serverContext, BlockPos belt) {
        if (!FabricLoader.getInstance().isModLoaded("flashback")) {
            if (Boolean.getBoolean("aeronautics.test.flashback")) throw new AssertionError("Flashback is required");
            return;
        }
        var recording = context.computeOnClient(client -> {
            var plot = Sable.HELPER.getContaining(client.level, belt);
            if (plot == null) throw new AssertionError("Missing live belt plot");
            Path folder = (Path) invoke(MOD, "getReplayFolder");
            var sample = new Recording(folder.resolve("belt-test-" + UUID.randomUUID() + ".zip"),
                    belt.immutable(), plot.getUniqueId(), plot.logicalPose().position().x());
            if (!sample.restored(client, false)) throw new AssertionError("Invalid live belt fixture: " + sample
                    + ", finalized=" + (plot instanceof ClientSubLevel subLevel && subLevel.isFinalized())
                    + ", belt=" + client.level.getBlockState(belt) + ", entity=" + client.level.getBlockEntity(belt)
                    + ", marker=" + client.level.getBlockState(sample.marker()));
            if (recorder() != null) throw new AssertionError("Expected an idle Flashback recorder");
            invoke(MOD, "startRecordingReplay");
            if (recorder() == null) throw new AssertionError("Flashback declined recording: "
                    + invoke(MOD, "getRecordingIncompatibleMods"));
            return sample;
        });
        try {
            context.waitFor(client -> Boolean.TRUE.equals(invoke(recorder(), "readyToWrite")));
            context.waitTicks(12);
            serverContext.runOnServer(server -> {
                var level = server.overworld();
                if (!level.getBlockState(recording.marker()).isAir()
                        || !level.setBlockAndUpdate(recording.marker(), Blocks.GOLD_BLOCK.defaultBlockState())) {
                    throw new AssertionError("Could not set replay marker at " + recording.marker());
                }
                if (!(Sable.HELPER.getContaining(level, recording.belt()) instanceof ServerSubLevel plot)
                        || !recording.id().equals(plot.getUniqueId())) {
                    throw new AssertionError("Missing authoritative belt plot: " + recording);
                }
                var locks = PhysicsStaffServerHandler.get(level);
                if (locks.isLocked(plot)) locks.toggleLock(plot.getUniqueId());
                var body = RigidBodyHandle.of(plot);
                if (body == null || !body.isValid()) throw new AssertionError("Missing live belt rigid body");
                // Move the actual server body so Sable must deliver a recorded pose update.
                body.teleport(new Vector3d(plot.logicalPose().position()).add(4.0, 0.0, 0.0),
                        plot.logicalPose().orientation());
            });
            context.waitFor(client -> recording.restored(client, true));
            context.waitTicks(12);
            context.runOnClient(client -> {
                // Follow finishRecordingReplay but export directly instead of opening its save dialog.
                Object active = recorder();
                setRecorderNull();
                invoke(active, "endTickWithContext", true);
                Path source = (Path) invoke(active, "finish");
                invoke("com.moulberry.flashback.record.ReplayExporter", "export", source, recording.file(), "Belt test");
                if (!Files.isRegularFile(recording.file())) throw new AssertionError("No exported replay: " + recording.file());
            });
            pending = recording;
            System.out.println("Flashback recorded belt snapshot, block update and motion: " + recording);
        } finally {
            context.runOnClient(client -> {
                if (recorder() != null) invoke(MOD, "cancelRecordingReplay");
            });
        }
    }

    static void replay(ClientGameTestContext context) {
        Recording recording = pending;
        if (recording == null) {
            if (Boolean.getBoolean("aeronautics.test.flashback")) throw new AssertionError("No Flashback recording");
            return;
        }
        pending = null;
        // Fabric defers doWorldLoad inside runOnClient, losing Flashback's thread-local server factory.
        // Queue the whole open call on the normal Minecraft event loop instead.
        context.runOnClient(client -> client.schedule(() -> invoke(MOD, "openReplayWorld", recording.file())));
        try {
            context.waitFor(client -> {
                if (client.level == null || client.player == null) return false;
                if (invoke(MOD, "getReplayServer") == null) {
                    throw new AssertionError("Flashback opened a regular world: " + client.getSingleplayerServer());
                }
                return true;
            });
            int last = context.computeOnClient(client -> (int) invoke(invoke(MOD, "getReplayServer"), "getTotalReplayTicks") - 1);
            if (last < 15) throw new AssertionError("Replay too short: " + last);
            seek(context, recording, 1, false);
            seek(context, recording, last, true);
            context.takeScreenshot("flashback-restored-belt-and-update");
            seek(context, recording, 1, false);
            System.out.println("Flashback replay verified belt UUID, block entity, marker, motion and rewind: " + recording);
        } finally {
            // Follow Fabric singleplayer teardown, including its deferred two-argument disconnect.
            context.runOnClient(client -> {
                if (client.level != null) client.level.disconnect(Component.translatable("menu.savingLevel"));
                if (client.getSingleplayerServer() != null) {
                    client.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")), false);
                }
            });
            context.waitFor(client -> !ThreadingImpl.isServerRunning && client.level == null
                    && client.getSingleplayerServer() == null, 1200);
            context.waitTicks(2);
            context.setScreen(TitleScreen::new);
            System.out.println("Flashback replay server stopped and deregistered from Fabric client tests");
        }
    }

    private static void seek(ClientGameTestContext context, Recording recording, int tick, boolean updated) {
        context.runOnClient(client -> invoke(invoke(MOD, "getReplayServer"), "goToReplayTick", tick));
        context.waitFor(client -> {
            Object server = invoke(MOD, "getReplayServer");
            return server != null && (int) invoke(server, "getReplayTick") == tick && recording.restored(client, updated);
        });
        System.out.println("Flashback verified tick " + tick + ", marker=" + updated);
    }

    private static Object recorder() {
        try {
            return Class.forName(MOD).getField("RECORDER").get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot inspect Flashback recorder", e);
        }
    }

    private static void setRecorderNull() {
        try {
            Class.forName(MOD).getField("RECORDER").set(null, null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot detach Flashback recorder", e);
        }
    }

    private static Object invoke(Object target, String method, Object... args) {
        try {
            Class<?> type = target instanceof String name ? Class.forName(name) : target.getClass();
            Class<?>[] params = new Class<?>[args.length];
            for (int i = 0; i < args.length; i++) {
                params[i] = switch (args[i]) {
                    case Path path -> Path.class;
                    case Integer number -> int.class;
                    case Boolean flag -> boolean.class;
                    default -> args[i].getClass();
                };
            }
            return type.getMethod(method, params).invoke(target instanceof String ? null : target, args);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Flashback call failed: " + method, e);
        }
    }
}
