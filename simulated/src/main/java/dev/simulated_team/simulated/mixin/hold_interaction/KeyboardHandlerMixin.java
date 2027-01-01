package dev.simulated_team.simulated.mixin.hold_interaction;

import dev.simulated_team.simulated.events.SimulatedCommonClientEvents;
import dev.simulated_team.simulated.util.SimDistUtil;
import dev.simulated_team.simulated.util.click_interactions.InteractCallback;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
    @Shadow @Final private Minecraft minecraft;

    // 26.3: Minecraft has no screen field anymore; the current screen is read via minecraft.gui.screen().
    // The first occurrence of that call inside keyPress is where screen used to be read.
    @Inject(method = "keyPress", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;screen()Lnet/minecraft/client/gui/screens/Screen;", ordinal = 0),
            cancellable = true)
    private void simulated$preOnPress(final long windowPointer, final int action, final KeyEvent event, final CallbackInfo ci) {
        if (this.minecraft.gui.screen() == null) {
            if (SimDistUtil.getClientPlayer() != null && !SimDistUtil.getClientPlayer().isSpectator()) {
                final InteractCallback.Result status = SimulatedCommonClientEvents.onBeforeMouseInput(InteractCallback.Input.key(event.key(), event.scancode()), event.modifiers(), action);
                if (status.cancelled()) {
                    ci.cancel();
                }
            }
        }
    }

    // 26.3: keyPress has six returns in total. With no screen open:
    //  - PRESS/REPEAT falls through to the last return (1078, after KeyMapping.set(key, true))
    //  - RELEASE returns early at 870, after KeyMapping.set(key, false) (867)
    // so @At("TAIL") never sees RELEASE: the typewriter never sends the release packet (the server's
    // onKeyInteraction(pressed=false) never runs, the redstone signal stays lit forever), UNTAP never sounds,
    // and the key model never resets. RETURN#4 is the return at 870.
    @Inject(method = "keyPress", at = @At(value = "RETURN", ordinal = 4))
    private void simulated$postOnRelease(final long windowPointer, final int action, final KeyEvent event, final CallbackInfo ci) {
        SimulatedCommonClientEvents.onAfterKeyPress(event.key(), event.scancode(), action, event.modifiers());
    }

    @Inject(method = "keyPress", at = @At("TAIL"))
    private void simulated$postOnPress(final long windowPointer, final int action, final KeyEvent event, final CallbackInfo ci) {
        SimulatedCommonClientEvents.onAfterKeyPress(event.key(), event.scancode(), action, event.modifiers());
    }
}
