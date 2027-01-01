package dev.simulated_team.simulated.mixin.rope;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.client.rope.BaseRope;
import dev.simulated_team.simulated.content.blocks.rope.strand.client.ClientLevelRopeManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Sable ships its own client-side rope set (a static {@code RopeManager} table + {@code BaseRope}), and our
 * {@code ServerRopeStrand extends RopePhysicsObject} is exactly a Sable rope physics object, so
 * {@code SubLevelPhysicsSystem} syncs <b>our</b> ropes verbatim into Sable's table, with two consequences:
 *
 * <ol>
 *   <li>{@code RopeManager.renderAll -> BaseRope.render} draws our ropes again as blocks, overlapping
 *       the real ropes drawn by {@code RopeStrandRenderer};</li>
 *   <li>{@code MinecraftMixin.sable$attackRope} picks <b>our</b> ropes via {@code RopeManager.pick} by UUID, then
 *       sends Sable's own {@code ServerboundRemoveRopePacket} and
 *       consumes the left-click attack via {@code setReturnValue(false)} - the server deletes only the physics object and
 *       never clears the block state, so our own {@code RopeBreakPacket} can never be sent.</li>
 * </ol>
 *
 * <p>The surgery only targets ropes owned by us (ownership checked via {@code ClientLevelRopeManager}),
 * so ropes spawned by Sable itself still render/pick as before:
 * <ul>
 *   <li>{@code render} is cancelled outright - drawing is left entirely to {@code RopeStrandRenderer};</li>
 *   <li>{@code getPoints} returns empty - {@code pick}'s per-segment loop skips it naturally,
 *       so Sable can never select our ropes and its rope-hooking logic becomes a no-op.</li>
 * </ul>
 */
@Mixin(value = BaseRope.class, remap = false)
public abstract class BaseRopeMixin {

    @Shadow
    @Final
    protected UUID id;

    /**
     * IDs that were ever present in the client strand table. Sable's physics system keeps syncing a
     * removed strand as a raw BaseRope for a while (race between removeObject and the rope sync),
     * and after a break the strand is gone from the client table, so belongsToStrand() alone no
     * longer recognises it - leaving a brown debug-quad box floating where the rope was. Any rope
     * whose id ever belonged to one of our strands is ours forever: never render the sable shell
     * for it, even after the break.
     */
    @Unique
    private static final Set<UUID> simulated$seenStrandIds = new ObjectOpenHashSet<>();

    @Unique
    private boolean simulated$belongsToStrand() {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null) {
            return false;
        }
        return ClientLevelRopeManager.getOrCreate(minecraft.level).getStrand(this.id) != null;
    }

    @Unique
    private boolean simulated$isOurRope() {
        if (this.simulated$belongsToStrand()) {
            simulated$seenStrandIds.add(this.id);
            return true;
        }
        return simulated$seenStrandIds.contains(this.id);
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void simulated$skipOurRopeRender(final PoseStack poseStack, final SubmitNodeCollector collector,
                                             final Vec3 cameraPos, final CallbackInfo ci) {
        if (this.simulated$isOurRope()) {
            ci.cancel();
        }
    }

    @Inject(method = "getPoints", at = @At("HEAD"), cancellable = true)
    private void simulated$hideOurRopeFromPick(final CallbackInfoReturnable<List<Vec3>> cir) {
        if (this.simulated$isOurRope()) {
            cir.setReturnValue(List.of());
        }
    }
}
