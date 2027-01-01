package dev.eriksonn.aeronautics.plugin;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class AeroMixinPlugin implements IMixinConfigPlugin {
    private static final String SABLE_CREATE_FLYWHEEL_MIXIN =
            "dev/ryanhcode/sable/mixin/compatibility/create/FlywheelCompatBlockEntityStorageMixin.class";

    private boolean sodiumPresent;
    private boolean irisPresent;
    private boolean sableProvidesCreateFlywheel;

    @Override
    public void onLoad(final String mixinPackage) {
        final FabricLoader loader = FabricLoader.getInstance();
        this.sodiumPresent = loader.isModLoaded("sodium");
        this.irisPresent = loader.isModLoaded("iris");
        // Let the bundled Sable adapter own the embedding when it is available and enabled.
        this.sableProvidesCreateFlywheel = loader.isModLoaded("create")
                && Boolean.parseBoolean(System.getProperty("sable.flywheelCompat", "true"))
                && loader.getModContainer("sable")
                        .flatMap(sable -> sable.findPath(SABLE_CREATE_FLYWHEEL_MIXIN))
                        .isPresent();
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName) {
        if (mixinClassName.startsWith("dev.eriksonn.aeronautics.mixin.compat.flywheel.")) {
            return !this.sableProvidesCreateFlywheel
                    && Boolean.parseBoolean(System.getProperty("aeronautics.flywheelCompat", "true"));
        }
        if (mixinClassName.startsWith("dev.eriksonn.aeronautics.mixin.render.vanilla")) {
            return !this.sodiumPresent;
        }
        if (mixinClassName.startsWith("dev.eriksonn.aeronautics.mixin.render.sodium")) {
            return this.sodiumPresent;
        }
        if (mixinClassName.startsWith("dev.eriksonn.aeronautics.mixin.render.iris")) {
            return this.irisPresent;
        }
        return true;
    }

    @Override
    public void acceptTargets(final Set<String> myTargets, final Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(final String targetClassName, final ClassNode targetClass,
                         final String mixinClassName, final IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(final String targetClassName, final ClassNode targetClass,
                          final String mixinClassName, final IMixinInfo mixinInfo) {
    }
}
