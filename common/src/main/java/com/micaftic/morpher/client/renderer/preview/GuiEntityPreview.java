package com.micaftic.morpher.client.renderer.preview;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Renders a live entity inside a GUI panel.
 *
 * <p>26.4 removed {@code InventoryScreen#extractEntityInInventoryFollowsMouse} and dropped
 * {@code GuiGraphics}: GUI drawing is now submitted as render state. The replacement is
 * {@code GuiGraphicsExtractor#entity(EntityRenderState, scale, translation, rotation,
 * overrideCameraAngle, x0, y0, x1, y1)}, which feeds the same picture-in-picture renderer the
 * vanilla inventory uses. This helper keeps the old "doll follows the mouse" behaviour.</p>
 */
public final class GuiEntityPreview {

    private static final float DEG_TO_RAD = (float) Math.PI / 180.0f;

    private GuiEntityPreview() {
    }

    /**
     * @param followMouse when true the doll turns towards the cursor like the vanilla inventory
     */
    public static void render(GuiGraphicsExtractor graphics, Entity entity, float partialTick,
                              int left, int top, int right, int bottom, float scale,
                              int mouseX, int mouseY, boolean followMouse) {
        if (entity == null || right <= left || bottom <= top) {
            return;
        }
        EntityRenderState state = Minecraft.getInstance().getEntityRenderDispatcher()
                .extractEntity(entity, partialTick);
        if (state == null) {
            return;
        }
        Quaternionf rotation = followMouse ? rotationTowardsMouse(left, top, right, bottom, mouseX, mouseY)
                : new Quaternionf();
        graphics.entity(state, Math.max(1.0f, scale), new Vector3f(), rotation, null, left, top, right, bottom);
    }

    private static Quaternionf rotationTowardsMouse(int left, int top, int right, int bottom, int mouseX, int mouseY) {
        float centerX = (left + right) * 0.5f;
        float centerY = (top + bottom) * 0.5f;
        float yaw = (float) Math.atan((centerX - mouseX) / 40.0f) * 20.0f;
        float pitch = (float) Math.atan((centerY - mouseY) / 40.0f) * 20.0f;
        return new Quaternionf()
                .rotateZ((float) Math.PI)
                .rotateX(-pitch * DEG_TO_RAD)
                .rotateY(-yaw * DEG_TO_RAD);
    }
}
