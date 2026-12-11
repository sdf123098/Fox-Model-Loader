package com.micaftic.morpher.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the GUI render state that 26.4 keeps private on the extractor.
 *
 * <p>Custom picture-in-picture content must be submitted through
 * {@link GuiRenderState#addPicturesInPictureState}, and the extractor is the only per-frame
 * handle a screen gets.</p>
 */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsExtractorAccessor {

    @Accessor("guiRenderState")
    GuiRenderState ysm$guiRenderState();
}
