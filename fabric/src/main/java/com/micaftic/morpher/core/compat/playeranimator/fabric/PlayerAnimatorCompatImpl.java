package com.micaftic.morpher.core.compat.playeranimator.fabric;

import net.minecraft.client.player.AbstractClientPlayer;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;

public final class PlayerAnimatorCompatImpl {
    private static final boolean HAS_LEGACY_PLAYER_ANIM = hasClass("dev.kosmx.playerAnim.api.IPlayer");
    private static final boolean HAS_MODERN_PLAYER_ANIM = hasClass("com.zigythebird.playeranim.api.PlayerAnimationAccess");
    private static final boolean HAS_BETTER_COMBAT_STACK = hasClass("net.bettercombat.client.animation.AttackAnimationStack");
    private static final boolean HAS_BETTER_COMBAT_SUBSTACK = hasClass("net.bettercombat.client.animation.AttackAnimationSubStack");
    private static final boolean PLAYER_ANIM_LOADED = HAS_LEGACY_PLAYER_ANIM || HAS_MODERN_PLAYER_ANIM;
    private static final boolean ANY_LOADED = HAS_BETTER_COMBAT_STACK || HAS_BETTER_COMBAT_SUBSTACK || PLAYER_ANIM_LOADED;

    private static final ClassValue<Optional<Method>> IS_ACTIVE_METHOD = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            try {
                return Optional.of(type.getMethod("isActive"));
            } catch (ReflectiveOperationException ignored) {
                return Optional.empty();
            }
        }
    };

    private static final ClassValue<Optional<Method>> PLAYER_ANIM_GETTER = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            for (String methodName : new String[] { "getAnimationStack", "playerAnimator_getAnimation", "getAnimation" }) {
                try {
                    return Optional.of(type.getMethod(methodName));
                } catch (ReflectiveOperationException ignored) {
                }
            }
            return Optional.empty();
        }
    };

    private static final ClassValue<Optional<Field>> LEGACY_ATTACK_FIELD = new ClassValue<>() {
        @Override
        protected Optional<Field> computeValue(Class<?> type) {
            return findAccessibleField(type, "attackAnimation");
        }
    };

    private static final ClassValue<Optional<Field>> LEGACY_BASE_FIELD = new ClassValue<>() {
        @Override
        protected Optional<Field> computeValue(Class<?> type) {
            return findAccessibleField(type, "base");
        }
    };

    private static final class BetterCombatHolder {
        static final Object ID;
        static final Method GET_LAYER;

        static {
            Object id = null;
            Method getLayer = null;
            try {
                ClassLoader loader = PlayerAnimatorCompatImpl.class.getClassLoader();
                Class<?> stackType = Class.forName("net.bettercombat.client.animation.AttackAnimationStack", false, loader);
                id = stackType.getField("ID").get(null);
                Class<?> accessType = Class.forName("com.zigythebird.playeranim.api.PlayerAnimationAccess", false, loader);
                for (Method method : accessType.getMethods()) {
                    if (method.getName().equals("getPlayerAnimationLayer") && method.getParameterCount() == 2
                            && method.getParameterTypes()[0].isAssignableFrom(AbstractClientPlayer.class)
                            && (id == null || method.getParameterTypes()[1].isInstance(id))) {
                        getLayer = method;
                        break;
                    }
                }
            } catch (Throwable ignored) {
            }
            ID = id;
            GET_LAYER = getLayer;
        }
    }

    private PlayerAnimatorCompatImpl() {
    }

    public static boolean isLoaded() {
        return PLAYER_ANIM_LOADED;
    }

    public static boolean isPlayerAnimated(AbstractClientPlayer abstractClientPlayer) {
        if (abstractClientPlayer == null || !ANY_LOADED) {
            return false;
        }
        if (HAS_BETTER_COMBAT_STACK) {
            return isBetterCombatAttackActive(abstractClientPlayer);
        }
        if (HAS_BETTER_COMBAT_SUBSTACK) {
            return isLegacyBetterCombatAttackActive(abstractClientPlayer);
        }
        if (!PLAYER_ANIM_LOADED) {
            return false;
        }
        Optional<Method> getter = PLAYER_ANIM_GETTER.get(abstractClientPlayer.getClass());
        if (getter.isEmpty()) {
            return false;
        }
        try {
            return isActive(getter.get().invoke(abstractClientPlayer));
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private static boolean isBetterCombatAttackActive(AbstractClientPlayer player) {
        Method getLayer = BetterCombatHolder.GET_LAYER;
        Object id = BetterCombatHolder.ID;
        if (getLayer == null || id == null) {
            return false;
        }
        try {
            return isActive(getLayer.invoke(null, player, id));
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private static boolean isLegacyBetterCombatAttackActive(AbstractClientPlayer player) {
        Optional<Field> attack = LEGACY_ATTACK_FIELD.get(player.getClass());
        if (attack.isEmpty()) {
            return false;
        }
        try {
            Object subStack = attack.get().get(player);
            if (subStack == null) {
                return false;
            }
            Optional<Field> base = LEGACY_BASE_FIELD.get(subStack.getClass());
            if (base.isEmpty()) {
                return false;
            }
            return isActive(base.get().get(subStack));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private static Optional<Field> findAccessibleField(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                if (field.trySetAccessible()) {
                    return Optional.of(field);
                }
                return Optional.empty();
            } catch (NoSuchFieldException ignored) {
            }
        }
        return Optional.empty();
    }

    private static boolean isActive(Object animation) throws ReflectiveOperationException {
        if (animation == null) {
            return false;
        }
        Optional<Method> method = IS_ACTIVE_METHOD.get(animation.getClass());
        return method.isPresent() && Boolean.TRUE.equals(method.get().invoke(animation));
    }

    private static boolean hasClass(String name) {
        try {
            Class.forName(name, false, PlayerAnimatorCompatImpl.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }
}
