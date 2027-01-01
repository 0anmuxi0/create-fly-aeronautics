package com.zurrtum.create.foundation.data;

import com.tterrag.registrate.builders.ItemBuilder;
import com.tterrag.registrate.providers.DataGenContext;
import com.tterrag.registrate.providers.RegistrateBlockstateProvider;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import com.tterrag.registrate.util.nullness.NonNullFunction;
import com.zurrtum.create.content.kinetics.base.DirectionalAxisKineticBlock;
import io.github.fabricators_of_create.porting_lib.models.generators.ConfiguredModel;
import io.github.fabricators_of_create.porting_lib.models.generators.ModelFile;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.function.BiFunction;
import java.util.function.Function;

public final class BlockStateGen {
    private BlockStateGen() {
    }

    public record XYHolder(int xRot, int yRot) {
    }

    /**
     * Six-way + axis blocks (e.g. the borehead bearing and aeronautics powered-axis blocks).
     * Rotation ground truth from the 1.21.1-generated {@code offroad:blockstates/borehead_bearing.json}:
     * up rotates 90 degrees about X, down 270 about X, horizontal facings rotate about Y only (via {@link Direction#toYRot()},
     * south=0 / west=90 / north=180 / east=270) with the vertical-facing y offset decided by
     * {@code axis_along_first}.
     *
     * @param models state-to-model map; the second entry flag selects the vertical model
     */
    public static <T extends Block> void directionalAxisBlock(DataGenContext<Block, T> ctx, RegistrateBlockstateProvider prov,
                                                               BiFunction<BlockState, Boolean, ModelFile> models) {
        prov.getVariantBuilder(ctx.getEntry()).forAllStates(state -> {
            final boolean alongFirst = state.getValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE);
            final Direction direction = state.getValue(DirectionalAxisKineticBlock.FACING);
            final ConfiguredModel model = new ConfiguredModel(models.apply(state, usesVerticalModel(alongFirst, direction)));
            model.x = direction == Direction.DOWN ? 270 : direction == Direction.UP ? 90 : 0;
            model.y = direction.getAxis().isVertical()
                    ? (alongFirst ? 0 : 90)
                    : (int) direction.toYRot();
            return new ConfiguredModel[]{model};
        });
    }

    /** Whether the state needs the vertical model: horizontal facing aligned with {@code axis_along_first}. */
    private static boolean usesVerticalModel(final boolean alongFirst, final Direction direction) {
        return direction.getAxis().isHorizontal()
                && (direction.getAxis() == Direction.Axis.X) == alongFirst;
    }

    /**
     * Y-axis-rotated blocks (e.g. the envelope encased shaft); rotations taken from the 1.21.1
     * {@code axis=x -> x90,y90 / axis=y -> no rotation / axis=z -> x90,y180} mapping.
     */
    public static <T extends Block> void axisBlock(DataGenContext<Block, T> ctx, RegistrateBlockstateProvider prov,
                                                   Function<BlockState, ModelFile> models) {
        prov.getVariantBuilder(ctx.getEntry()).forAllStates(state -> {
            final ConfiguredModel model = new ConfiguredModel(models.apply(state));
            switch (state.getValue(BlockStateProperties.AXIS)) {
                case X -> {
                    model.x = 90;
                    model.y = 90;
                }
                case Z -> {
                    model.x = 90;
                    model.y = 180;
                }
                case Y -> { }
            }
            return new ConfiguredModel[]{model};
        });
    }

    /** One model per state without rotation (e.g. the adjustable burner variant models). */
    public static <T extends Block> void simpleBlock(DataGenContext<Block, T> ctx, RegistrateBlockstateProvider prov,
                                                      Function<BlockState, ModelFile> models) {
        prov.getVariantBuilder(ctx.getEntry())
                .forAllStates(state -> new ConfiguredModel[]{new ConfiguredModel(models.apply(state))});
    }

    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrateBlockstateProvider> directionalBlockProvider(boolean customItem) {
        return (ctx, prov) -> prov.directionalBlock(ctx.getEntry(), model(ctx, prov, customItem));
    }

    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrateBlockstateProvider> horizontalAxisBlockProvider(boolean customItem) {
        return (ctx, prov) -> {
            final Function<BlockState, ModelFile> model = model(ctx, prov, customItem);

            prov.getVariantBuilder(ctx.getEntry()).forAllStates(state -> new ConfiguredModel[]{
                    ConfiguredModel.builder()
                            .modelFile(model.apply(state))
                            .rotationY(state.getValue(BlockStateProperties.HORIZONTAL_AXIS) == Direction.Axis.X ? 90 : 0)
                            .build()});
        };
    }

    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrateBlockstateProvider> directionalAxisBlockProvider() {
        return (ctx, prov) -> directionalAxisBlock(ctx, prov, (state, vertical) -> prov.models().getExistingFile(
                prov.modLoc("block/" + ctx.getName() + "/" + (vertical ? "vertical" : "horizontal"))));
    }

    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrateBlockstateProvider> horizontalBlockProvider(boolean customItem) {
        return (ctx, prov) -> prov.horizontalBlock(ctx.getEntry(), model(ctx, prov, customItem));
    }

    /**
     * Default blockstate: every state points at {@code block/<name>}.
     * There are no call sites in the repo (historically a no-op); this provides a fully usable
     * default so a future caller cannot silently emit empty files.
     */
    public static <T extends Block> NonNullBiConsumer<DataGenContext<Block, T>, RegistrateBlockstateProvider> generate() {
        return (ctx, prov) -> prov.getVariantBuilder(ctx.getEntry())
                .forAllStates(state -> new ConfiguredModel[]{
                        new ConfiguredModel(prov.models().getExistingFile(prov.modLoc("block/" + ctx.getName())))});
    }

    /**
     * Colored-block item models: extend {@code block/<name>} directly.
     * Also without call sites; filled in following Create's convention.
     */
    public static <I extends BlockItem, P> NonNullFunction<ItemBuilder<I, P>, P> coloredBlockItemModel() {
        return b -> b.model((ctx, prov) ->
                prov.withExistingParent(ctx.getName(), prov.modLoc("block/" + ctx.getName()))).build();
    }

    /** With {@code customItem} the model is {@code block/<name>/block}, otherwise {@code block/<name>}. */
    private static <T extends Block> Function<BlockState, ModelFile> model(final DataGenContext<Block, T> ctx,
                                                                           final RegistrateBlockstateProvider prov,
                                                                           final boolean customItem) {
        return customItem
                ? AssetLookup.partialBaseModel(ctx, prov)
                : state -> prov.models().getExistingFile(prov.modLoc("block/" + ctx.getName()));
    }
}
