package dev.simulated_team.simulated.compat.create;

import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 26.2 Sable has no {@code api.client.SubLevelBlockEntityRenderRegistry}; its
 * sub-level BER path reuses the vanilla renderer pipeline instead:
 * {@code LevelExtractorMixin} collects sub-level block entities into the main
 * {@code LevelRenderState} and {@code LevelRendererMixin} applies the moving
 * transform right before {@code BlockEntityRenderDispatcher#submit}.
 *
 * <p>Renderers therefore need an in-render guard: when a block entity lives
 * inside a sub level (a physical structure), the BER must draw its dynamic
 * parts even though the parent-world Flywheel manager owns the matching
 * visual &mdash; that visual is positioned in plot space (tens of millions of
 * blocks out) and is never visible on the physical structure. The
 * {@code supportsVisualization(be.getLevel())} checks used by Create-style
 * renderers cannot detect this, because a sub-level BE reports the parent
 * client level as its owner.</p>
 */
public final class SableSubLevelCompat {
    private SableSubLevelCompat() {
    }

    /**
     * True when the block entity currently lives inside a Sable sub level
     * (i.e. it is part of an assembled physical structure).
     */
    public static boolean isInSubLevel(final BlockEntity blockEntity) {
        if (blockEntity == null) {
            return false;
        }
        final SubLevel subLevel = dev.ryanhcode.sable.Sable.HELPER.getContaining(blockEntity);
        return subLevel != null;
    }
}
