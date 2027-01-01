package dev.simulated_team.simulated.fabric;

import dev.simulated_team.simulated.Simulated;
import dev.simulated_team.simulated.fabric.data.PortableEngineDyeingRecipe;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;

public final class FabricSimRecipeTypes {
    private static final PortableEngineDyeingRecipe RECIPE = new PortableEngineDyeingRecipe();

    /**
     * 26.3 removed {@code CustomRecipe.Serializer}: field-less custom recipes wrap a singleton with
     * {@code MapCodec#unit} / {@code StreamCodec#unit}.
     */
    public static final RecipeSerializer<PortableEngineDyeingRecipe> PORTABLE_ENGINE_DYEING =
            new RecipeSerializer<>(MapCodec.unit(RECIPE), StreamCodec.unit(RECIPE));

    private FabricSimRecipeTypes() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER,
                Simulated.path("portable_engine_dyeing"), PORTABLE_ENGINE_DYEING);
    }
}
