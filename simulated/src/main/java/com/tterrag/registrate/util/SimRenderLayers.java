package com.tterrag.registrate.util;

import com.tterrag.registrate.util.nullness.NonNullSupplier;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.level.block.Block;
import java.util.function.Supplier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In 26.3 Fabric removed {@code BlockRenderLayerMap}: chunk layers are no longer decided by runtime registration but
 * derived at bake time from the block model's texture transparency (see {@code FaceBakery#computeMaterialTransparency}):
 *
 * <ul>
 * <li>Fully opaque textures map to {@link com.mojang.blaze3d.platform.Transparency#NONE} / {@link ChunkSectionLayer#SOLID}</li>
 * <li>Alpha textures map to {@link com.mojang.blaze3d.platform.Transparency#TRANSPARENT} / {@link ChunkSectionLayer#CUTOUT}</li>
 * <li>Models declaring {@code force_translucent} map to {@link com.mojang.blaze3d.platform.Transparency#TRANSLUCENT} /
 * {@link ChunkSectionLayer#TRANSLUCENT}</li>
 * </ul>
 *
 * Therefore the layer requested by {@code BlockBuilder#addLayer} / {@code FluidBuilder#renderType} must now be persisted
 * onto the model JSON during <b>datagen</b>; this class carries the block-to-layer mapping from build time to
 * {@link com.tterrag.registrate.providers.RegistrateBlockstateProvider}。
 *
 * <p>Note: only {@link NonNullSupplier}s are stored here, so no {@code net.minecraft.client.*} classes load on the server.
 */
public final class SimRenderLayers {

    private static final Map<Block, NonNullSupplier<Supplier<?>>> LAYERS = new ConcurrentHashMap<>();

    private SimRenderLayers() {}

    public static void register(final Block block, final NonNullSupplier<Supplier<?>> layer) {
        if (block != null && layer != null) {
            LAYERS.put(block, layer);
        }
    }

    public static NonNullSupplier<Supplier<?>> get(final Block block) {
        return LAYERS.get(block);
    }

    /**
     * Translates the build-time layer descriptor ({@code RenderTypes.*MovingBlock()} or {@link ChunkSectionLayer})
     * into the 26.3 {@link ChunkSectionLayer}. Client/datagen environments only.
     */
    public static ChunkSectionLayer toChunkSectionLayer(final Object layer) {
        if (layer instanceof ChunkSectionLayer chunkLayer) {
            return chunkLayer;
        }
        if (layer == net.minecraft.client.renderer.rendertype.RenderTypes.solidMovingBlock()) {
            return ChunkSectionLayer.SOLID;
        }
        if (layer == net.minecraft.client.renderer.rendertype.RenderTypes.cutoutMovingBlock()) {
            return ChunkSectionLayer.CUTOUT;
        }
        if (layer == net.minecraft.client.renderer.rendertype.RenderTypes.translucentMovingBlock()) {
            return ChunkSectionLayer.TRANSLUCENT;
        }
        throw new IllegalArgumentException("Unsupported block render layer: " + layer);
    }

    /**
     * @return whether the block needs {@code force_translucent} declared in its model JSON
     */
    public static boolean requiresForceTranslucent(final Block block) {
        final NonNullSupplier<Supplier<?>> layer = get(block);
        if (layer == null) {
            return false;
        }
        try {
            return toChunkSectionLayer(layer.get().get()) == ChunkSectionLayer.TRANSLUCENT;
        } catch (final Throwable e) {
            // Silently degrade outside client environments (no net.minecraft.client.* classes)
            return false;
        }
    }
}
