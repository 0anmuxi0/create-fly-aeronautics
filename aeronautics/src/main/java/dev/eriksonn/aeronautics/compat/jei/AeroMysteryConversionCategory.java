package dev.eriksonn.aeronautics.compat.jei;

import com.zurrtum.create.client.compat.jei.CreateCategory;
import com.zurrtum.create.client.compat.jei.renderer.IconRenderer;
import com.zurrtum.create.client.foundation.gui.AllGuiTextures;
import com.zurrtum.create.client.foundation.utility.CreateLang;
import dev.eriksonn.aeronautics.Aeronautics;
import dev.eriksonn.aeronautics.index.AeroBlocks;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * JEI category for the aeronautics "mystery conversions".
 *
 * <p>Reuses Create's own conversion layout (same slot coordinates, same arrow + question mark
 * textures, same {@code create.recipe.mystery_conversion} title) but keeps its own
 * {@link IRecipeType}: Create's {@code MYSTERY_CONVERSION} type is bound to a display record whose
 * input is a single {@code Item}, which cannot express a tag, and one recipe type can only carry a
 * single JEI category. The icon is deliberately different from Create's category
 * ({@code peculiar_bell}) so the two pages are tellable apart at a glance.</p>
 */
public class AeroMysteryConversionCategory extends CreateCategory<AeroMysteryConversionDisplay> {
	public static final IRecipeType<AeroMysteryConversionDisplay> TYPE =
			IRecipeType.create(Aeronautics.path("mystery_conversion"), AeroMysteryConversionDisplay.class);

	@Override
	public Identifier getIdentifier(final AeroMysteryConversionDisplay display) {
		return display.id();
	}

	@Override
	public IRecipeType<AeroMysteryConversionDisplay> getRecipeType() {
		return TYPE;
	}

	@Override
	public Component getTitle() {
		// Same wording as Create's own mysterious conversion page, so the two read as one theme.
		return CreateLang.translateDirect("recipe.mystery_conversion");
	}

	@Override
	public IDrawable getIcon() {
		// Create's page uses the peculiar bell; levitite keeps the two icons distinct.
		return new IconRenderer(AeroBlocks.LEVITITE.asStack());
	}

	@Override
	public int getHeight() {
		return 50;
	}

	@Override
	public void setRecipe(final IRecipeLayoutBuilder builder, final AeroMysteryConversionDisplay display,
					  final IFocusGroup focuses) {
		// Ingredient in, so a tag input shows every matching stack instead of one stand-in item.
		builder.addInputSlot(27, 17).setBackground(SLOT, -1, -1).add(display.input());
		builder.addOutputSlot(132, 17).setBackground(SLOT, -1, -1).add(display.output());
	}

	@Override
	public void draw(final AeroMysteryConversionDisplay recipe, final IRecipeSlotsView recipeSlotsView,
					 final GuiGraphicsExtractor graphics, final double mouseX, final double mouseY) {
		AllGuiTextures.JEI_LONG_ARROW.render(graphics, 52, 20);
		AllGuiTextures.JEI_QUESTION_MARK.render(graphics, 77, 5);
	}
}
