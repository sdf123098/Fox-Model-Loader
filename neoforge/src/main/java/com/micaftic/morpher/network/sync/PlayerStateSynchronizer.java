package com.micaftic.morpher.network.sync;

import com.micaftic.morpher.event.ServerLivingEventHooks;
import com.micaftic.morpher.geckolib3.core.molang.util.StringPool;
import com.micaftic.morpher.network.NetworkHandler;
import com.micaftic.morpher.network.message.S2CSyncPlayerStatePacket;
import com.micaftic.morpher.util.TickCounter;
import it.unimi.dsi.fastutil.objects.Object2ByteArrayMap;
import it.unimi.dsi.fastutil.objects.Object2ByteMap;
import it.unimi.dsi.fastutil.objects.Object2ByteMaps;
import it.unimi.dsi.fastutil.objects.Object2FloatMap;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.apache.commons.lang3.StringUtils;

import java.util.Collection;

public class PlayerStateSynchronizer {

    private static final double HORIZONTAL_MOVEMENT_EPSILON_SQR = 1.0E-8d;

    private TickCounter tickCounter;

    private boolean dirty;

    private boolean isFlying;

    private int experienceLevel = -1;

    private int health = -1;

    private int maxHealth = -1;

    private int foodLevel = -1;

    private float strafeInput = 0.0f;

    private float verticalInput = 0.0f;

    private float forwardInput = 0.0f;

    private boolean isShieldBlocking = false;

    /**
     * 远端是否仍处于"正在播放一段一次性动画"的状态。
     *
     * <p>只用于判断 stop 事件要不要真的下发；动画 key 本身不进 full sync 快照
     * （否则重连 / 换维度 / 新玩家进入会重放上一次动画）。</p>
     */
    private boolean animationPlaying;

    private S2CSyncPlayerStatePacket syncMessage = new S2CSyncPlayerStatePacket(-1);

    public PlayerStateSynchronizer() {
        setDirty(false);
    }

    public void setDirty(boolean isDirty) {
        if (isDirty != this.dirty || this.tickCounter == null) {
            this.dirty = isDirty;
            if (this.dirty) {
                this.tickCounter = new TickCounter(3, 3.0f);
            } else {
                this.tickCounter = new TickCounter(4, 7.0f);
            }
        }
    }

    private S2CSyncPlayerStatePacket getOrCreateSyncMessage(ServerPlayer serverPlayer, boolean sendNow) {
        if (!sendNow || this.syncMessage.entityId != serverPlayer.getId()) {
            this.syncMessage.reset(serverPlayer.getId());
        }
        return this.syncMessage;
    }

    private void trySendSync(ServerPlayer serverPlayer) {
        if (!this.syncMessage.isEmpty() && this.tickCounter.tryIncrement()) {
            NetworkHandler.sendToTrackingEntityAndSelf(this.syncMessage, serverPlayer);
            this.syncMessage = new S2CSyncPlayerStatePacket(serverPlayer.getId());
        }
    }

    public void updateAndSync(ServerPlayer serverPlayer, boolean sendNow, boolean isDirty) {
        setDirty(isDirty);
        S2CSyncPlayerStatePacket message = getOrCreateSyncMessage(serverPlayer, sendNow);
        boolean horizontalMoving = hasHorizontalMovement(serverPlayer);
        float syncedStrafeInput = horizontalMoving ? serverPlayer.xxa : 0.0f;
        float syncedForwardInput = horizontalMoving ? serverPlayer.zza : 0.0f;
        if (this.experienceLevel != serverPlayer.experienceLevel) {
            this.experienceLevel = serverPlayer.experienceLevel;
            if (sendNow) {
                message.setExperienceLevel(this.experienceLevel);
            }
        }
        if (this.isFlying != serverPlayer.getAbilities().flying) {
            this.isFlying = serverPlayer.getAbilities().flying;
            if (sendNow) {
                message.setFlying(this.isFlying);
            }
        }
        if (this.health != ((int) serverPlayer.getHealth())) {
            this.health = (int) serverPlayer.getHealth();
            if (sendNow) {
                message.setHealth(this.health);
            }
        }
        if (this.maxHealth != ((int) serverPlayer.getMaxHealth())) {
            this.maxHealth = (int) serverPlayer.getMaxHealth();
            if (sendNow) {
                message.setMaxHealth(this.maxHealth);
            }
        }
        if (this.foodLevel != serverPlayer.getFoodData().getFoodLevel()) {
            this.foodLevel = serverPlayer.getFoodData().getFoodLevel();
            if (sendNow) {
                message.setFoodLevel(this.foodLevel);
            }
        }
        if (this.strafeInput != syncedStrafeInput) {
            this.strafeInput = syncedStrafeInput;
            if (sendNow) {
                message.setStrafeInput(this.strafeInput);
            }
        }
        if (this.verticalInput != serverPlayer.yya) {
            this.verticalInput = serverPlayer.yya;
            if (sendNow) {
                message.setVerticalInput(this.verticalInput);
            }
        }
        if (this.forwardInput != syncedForwardInput) {
            this.forwardInput = syncedForwardInput;
            if (sendNow) {
                message.setForwardInput(this.forwardInput);
            }
        }
        boolean onCooldown = ServerLivingEventHooks.isShieldBlockOnCooldown(serverPlayer);
        if (this.isShieldBlocking != onCooldown) {
            this.isShieldBlocking = onCooldown;
            if (sendNow) {
                message.setShieldBlockCooldown(this.isShieldBlocking);
            }
        }
        if (sendNow) {
            trySendSync(serverPlayer);
        }
    }

    public void syncEffectAdded(ServerPlayer serverPlayer, Holder<MobEffect> effect, int amplifier) {
        getOrCreateSyncMessage(serverPlayer, true).addEffect(effect, amplifier);
    }

    public void syncEffectRemoved(ServerPlayer serverPlayer, Holder<MobEffect> effect) {
        getOrCreateSyncMessage(serverPlayer, true).removeEffect(effect);
    }

    /**
     * 一次性"播放指定动画"事件（沿用历史上的 modelSwitch 字段下发）。
     *
     * <p>关键约束：这是**事件**，不是状态。绝不能写进 full sync 快照，否则任何一次
     * 重连 / 换维度 / 新玩家进入 / 模型重发都会把上一次播放的动画再广播一遍，
     * 多人环境下表现为"我一个人放了动画，其他玩家的模型同时重放同一段动画"。</p>
     */
    public void syncModelSwitch(ServerPlayer serverPlayer, boolean sendNow, String modelId) {
        String animationKey = modelId == null ? StringPool.EMPTY : modelId;
        if (animationKey.isEmpty() && !this.animationPlaying) {
            return;
        }
        this.animationPlaying = !animationKey.isEmpty();
        getOrCreateSyncMessage(serverPlayer, sendNow).setModelSwitch(animationKey);
        if (sendNow) {
            trySendSync(serverPlayer);
        }
    }

    public void syncMolangVars(ServerPlayer serverPlayer, boolean sendNow, int hashId, Object2FloatMap<String> variables) {
        if (!this.dirty && sendNow) {
            getOrCreateSyncMessage(serverPlayer, true).setMolangVars(hashId, variables);
            trySendSync(serverPlayer);
        }
    }

    public S2CSyncPlayerStatePacket buildFullSyncMessage(ServerPlayer serverPlayer, boolean resetMessage) {
        if (resetMessage) {
            this.syncMessage.reset(serverPlayer.getId());
        }
        S2CSyncPlayerStatePacket message = new S2CSyncPlayerStatePacket(serverPlayer.getId());
        message.markFullSync();
        message.setFlying(serverPlayer.getAbilities().flying);
        message.setExperienceLevel(serverPlayer.experienceLevel);
        message.setFoodLevel(serverPlayer.getFoodData().getFoodLevel());
        Collection<MobEffectInstance> activeEffects = serverPlayer.getActiveEffects();
        if (activeEffects.isEmpty()) {
            message.setEffects(Object2ByteMaps.emptyMap());
        } else if (activeEffects.size() == 1) {
            MobEffectInstance instance = activeEffects.iterator().next();
            message.setEffects(Object2ByteMaps.singleton(instance.getEffect(), (byte) (instance.getAmplifier() + 1)));
        } else {
            Holder<MobEffect>[] effectIds = new Holder[activeEffects.size()];
            byte[] amplifiers = new byte[activeEffects.size()];
            int i = 0;
            for (MobEffectInstance instance : activeEffects) {
                effectIds[i] = instance.getEffect();
                amplifiers[i] = (byte) (instance.getAmplifier() + 1);
                i++;
            }
            message.setEffects(new Object2ByteArrayMap<>(effectIds, amplifiers));
        }
        message.setHealth((int) serverPlayer.getHealth());
        message.setMaxHealth((int) serverPlayer.getMaxHealth());
        boolean horizontalMoving = hasHorizontalMovement(serverPlayer);
        message.setStrafeInput(horizontalMoving ? serverPlayer.xxa : 0.0f);
        message.setVerticalInput(serverPlayer.yya);
        message.setForwardInput(horizontalMoving ? serverPlayer.zza : 0.0f);
        if (ServerLivingEventHooks.isShieldBlockOnCooldown(serverPlayer)) {
            message.setShieldBlockCooldown(true);
        }
        // full sync 是状态快照，不能携带一次性动画事件：显式下发空 key，
        // 顺带把接收端可能残留的"播放中/被禁用基础姿势"状态清掉，
        // 否则远端模型会卡在上一段动画里（看起来像所有玩家一起放攻击动画）。
        message.setModelSwitch(StringPool.EMPTY);
        return message;
    }

    private static boolean hasHorizontalMovement(ServerPlayer serverPlayer) {
        double dx = serverPlayer.getX() - serverPlayer.xo;
        double dz = serverPlayer.getZ() - serverPlayer.zo;
        return dx * dx + dz * dz > HORIZONTAL_MOVEMENT_EPSILON_SQR;
    }
}
