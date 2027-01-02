package dev.simulated_team.simulated.mixin.new_ponder;

import com.google.common.collect.Multimap;
import com.zurrtum.create.client.ponder.api.registration.StoryBoardEntry;
import com.zurrtum.create.client.ponder.foundation.PonderScene;
import com.zurrtum.create.client.ponder.foundation.registration.PonderSceneRegistry;
import dev.simulated_team.simulated.ponder.new_ponder_tooltip.NewPonderTooltipManager;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mixin(PonderSceneRegistry.class)
public class PonderSceneRegistryMixin {
    @Unique private static final Set<String> simulated$ASSETLESS_NAMESPACES = Set.of("aeronautics", "simulated", "offroad");
    @Shadow @Final private Multimap<Identifier, StoryBoardEntry> scenes;

    @Inject(method = "doScenesExistForId", at = @At("RETURN"), cancellable = true)
    private void simulated$requireSchematic(final Identifier id, final CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && this.scenes.get(id).stream().noneMatch(PonderSceneRegistryMixin::simulated$hasSchematic)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getRegisteredEntries", at = @At("RETURN"), cancellable = true)
    private void simulated$filterRegisteredScenes(final CallbackInfoReturnable<Collection<Map.Entry<Identifier, StoryBoardEntry>>> cir) {
        cir.setReturnValue(cir.getReturnValue().stream().filter(entry -> simulated$hasSchematic(entry.getValue())).toList());
    }

    @ModifyVariable(method = "compile(Ljava/util/Collection;)Ljava/util/List;", at = @At("HEAD"), argsOnly = true)
    private Collection<StoryBoardEntry> simulated$filterMissingSchematics(final Collection<StoryBoardEntry> entries) {
        return entries.stream().filter(PonderSceneRegistryMixin::simulated$hasSchematic).toList();
    }

    @Unique
    private static boolean simulated$hasSchematic(final StoryBoardEntry entry) {
        final Identifier id = entry.getSchematicLocation();
        if (!simulated$ASSETLESS_NAMESPACES.contains(id.getNamespace())) {
            return true;
        }
        final Minecraft client = Minecraft.getInstance();
        if (client == null || client.getResourceManager() == null) {
            return true;
        }
        // Query the live pack stack so the same scenes return after a resource reload.
        return client.getResourceManager().getResource(id.withPath(path -> "ponder/" + path + ".nbt")).isPresent();
    }

	@Inject(method = "compile(Lnet/minecraft/resources/Identifier;)Ljava/util/List;", at = @At("RETURN"))
	private void simulated$compile(final Identifier id, final CallbackInfoReturnable<List<PonderScene>> cir) {
		if (!cir.getReturnValue().isEmpty()) {
			NewPonderTooltipManager.setSceneWatched(cir.getReturnValue().getFirst().getId());
		}
	}
}
