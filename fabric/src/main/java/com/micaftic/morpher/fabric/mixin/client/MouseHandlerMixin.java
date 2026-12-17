package com.micaftic.morpher.fabric.mixin.client;

import com.micaftic.morpher.core.architectury.event.EventResult;
import com.micaftic.morpher.core.architectury.event.events.client.ClientRawInputEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void ysm$fireMouseClickedPre(long window, int button, int action, int modifiers, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.getWindow() == null || window != client.getWindow().getWindow()) {
            return;
        }
        EventResult result = ClientRawInputEvent.MOUSE_CLICKED_PRE.fireEventResult(handler ->
                handler.mouseClickedPre(client, button, action, modifiers));
        if (result.isFalse()) {
            ci.cancel();
        }
    }
}
