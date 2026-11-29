package com.micaftic.morpher.client.event;

import net.minecraft.world.entity.LivingEntity;
import com.micaftic.morpher.core.api.entity.EntityDataBridge;

public class ShieldBlockCooldownEvent {

    public static final String TAG_KEY = "ysm$shield_block_cooldown";

    private ShieldBlockCooldownEvent() {
    }

    public static void onShieldBlock(LivingEntity entity) {
        EntityDataBridge.getPersistentData(entity).putInt(TAG_KEY, 5);
    }

    public static void onLivingTick(LivingEntity entity) {
        var data = EntityDataBridge.getPersistentDataOrNull(entity);
        if (data != null && data.contains(TAG_KEY)) {
            int i = data.getInt(TAG_KEY).orElse(0);
            if (i > 0) {
                data.putInt(TAG_KEY, i - 1);
            } else {
                data.remove(TAG_KEY);
            }
        }
    }

    public static boolean isOnCooldown(LivingEntity livingEntity) {
        var data = EntityDataBridge.getPersistentDataOrNull(livingEntity);
        return data != null && data.contains(TAG_KEY);
    }
}
