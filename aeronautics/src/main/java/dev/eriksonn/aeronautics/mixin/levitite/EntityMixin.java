package dev.eriksonn.aeronautics.mixin.levitite;

import dev.eriksonn.aeronautics.index.AeroTags;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Registers the blend with vanilla fluid tracking, including eye height and current. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Shadow
    @Final
    private EntityFluidInteraction fluidInteraction;

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/EntityFluidInteraction;<init>(Ljava/util/Set;)V"), index = 0)
    private static Set<TagKey<Fluid>> aeronautics$trackBlend(final Set<TagKey<Fluid>> original) {
        final Set<TagKey<Fluid>> fluids = new LinkedHashSet<>(original);
        fluids.add(AeroTags.FluidTags.LEVITITE_BLEND);
        return fluids;
    }

    @Inject(method = "updateFluidInteraction", at = @At("RETURN"), cancellable = true)
    private void aeronautics$updateLevititeFluid(final CallbackInfoReturnable<Boolean> cir) {
        final Entity entity = (Entity) (Object) this;
        if (this.fluidInteraction.isInFluid(AeroTags.FluidTags.LEVITITE_BLEND)) {
            if (entity.isPushedByFluid()) {
                this.fluidInteraction.applyCurrentTo(AeroTags.FluidTags.LEVITITE_BLEND, entity, -7 / 3000f);
            }
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isEyeInFluid", at = @At("RETURN"), cancellable = true)
    private void aeronautics$eyeInLevitite(final TagKey<Fluid> fluidTag,
                                            final CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() || !FluidTags.WATER.equals(fluidTag)) {
            return;
        }

        if (this.fluidInteraction.isEyeInFluid(AeroTags.FluidTags.LEVITITE_BLEND)) {
            // Vanilla uses this query both for drowning and for the HUD air meter.
            cir.setReturnValue(true);
        }
    }
}
