package com.micaftic.morpher.event;

import com.micaftic.morpher.YesSteveModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;

public final class LivingEventBridge {
    private LivingEventBridge() {}

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(LivingEventBridge::onMobEffectAdded);
        MinecraftForge.EVENT_BUS.addListener(LivingEventBridge::onMobEffectRemoved);
        MinecraftForge.EVENT_BUS.addListener(LivingEventBridge::onLivingShieldBlock);
        MinecraftForge.EVENT_BUS.addListener(LivingEventBridge::onLivingTick);
    }

    private static void onMobEffectAdded(MobEffectEvent.Added event) {
        if (!YesSteveModel.isAvailable() || event.getEffectInstance() == null) {
            return;
        }
        ServerLivingEventHooks.onEffectAdded(event.getEntity(), event.getEffectInstance().getEffect(), event.getEffectInstance().getAmplifier());
    }

    private static void onMobEffectRemoved(MobEffectEvent.Remove event) {
        if (!YesSteveModel.isAvailable() || event.getEffect() == null) {
            return;
        }
        ServerLivingEventHooks.onEffectRemoved(event.getEntity(), event.getEffect());
    }

    private static void onLivingShieldBlock(ShieldBlockEvent event) {
        if (!YesSteveModel.isAvailable()) {
            return;
        }
        if (!event.isCanceled() && event.getBlockedDamage() > 0.0F) {
            ServerLivingEventHooks.onShieldBlock(event.getEntity());
        }
    }

    private static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!YesSteveModel.isAvailable()) {
            return;
        }
        LivingEntity livingEntity = event.getEntity();
        if (!livingEntity.level().isClientSide()) {
            ServerLivingEventHooks.onLivingTick(livingEntity);
        }
    }
}
