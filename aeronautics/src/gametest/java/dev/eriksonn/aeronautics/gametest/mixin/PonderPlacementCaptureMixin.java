package dev.eriksonn.aeronautics.gametest.mixin;

import dev.eriksonn.aeronautics.gametest.PonderStructureGameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(GameTestInfo.class)
abstract class PonderPlacementCaptureMixin implements PonderStructureGameTest.PlacementCapture {
    @Unique private Identifier aeronautics$capturedStructure;
    @Unique private Map<Identifier, Integer> aeronautics$expectedEntities;
    @Unique private RuntimeException aeronautics$placementFailure;

    @Inject(method = "placeStructure", at = @At("TAIL"))
    private void aeronautics$capturePonderPlacement(final CallbackInfo ci) {
        final GameTestInfo info = (GameTestInfo) (Object) this;
        final Identifier testId = info.id();
        if (!testId.getNamespace().equals("aeronautics-gametest")
                || !testId.getPath().startsWith("generated_ponder_game_tests_ponder_")
                || info.getError() != null || aeronautics$capturedStructure != null) {
            return;
        }

        final Identifier structure = info.getStructure();
        if (!structure.getPath().startsWith("ponder/")) {
            return;
        }

        // The world can tick loaded block entities before the test clock starts.
        // Check the real placed template now and report through the normal test method.
        aeronautics$capturedStructure = structure;
        try {
            aeronautics$expectedEntities = PonderStructureGameTest.capturePlacement(new GameTestHelper(info), structure);
        } catch (final RuntimeException failure) {
            aeronautics$placementFailure = failure;
        }
    }

    @Override
    public Map<Identifier, Integer> aeronautics$getPonderPlacementEntities(
            final GameTestHelper helper, final Identifier templateId
    ) {
        if (!templateId.equals(aeronautics$capturedStructure)) {
            throw helper.assertionException("No placement result captured for Ponder fixture %s", templateId);
        }
        if (aeronautics$placementFailure != null) {
            throw aeronautics$placementFailure;
        }
        return aeronautics$expectedEntities;
    }
}
