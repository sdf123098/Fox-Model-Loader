package com.micaftic.morpher.client.model;

import com.micaftic.morpher.client.animation.condition.ConditionManager;
import com.micaftic.morpher.client.animation.condition.ArmorConditions;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import com.micaftic.morpher.geckolib3.core.controller.controllers.FirstPersonArmAnimationController;
import com.micaftic.morpher.geckolib3.core.controller.controllers.UnifiedPlayerActionController;
import com.micaftic.morpher.geckolib3.core.builder.AnimationController;
import com.micaftic.morpher.client.compat.touhoulittlemaid.TouhouLittleMaidClientCompat;
import com.micaftic.morpher.client.entity.CustomPlayerEntity;
import com.micaftic.morpher.client.entity.PlayerGeoEntity;
import com.micaftic.morpher.geckolib3.core.builder.Animation;
import com.micaftic.morpher.geckolib3.core.keyframe.BoneAnimation;
import com.micaftic.morpher.geckolib3.core.keyframe.bone.BoneKeyFrame;
import com.micaftic.morpher.geckolib3.geo.render.built.GeoBone;
import com.micaftic.morpher.util.data.OrderedStringMap;
import it.unimi.dsi.fastutil.objects.Object2ReferenceMap;
import net.minecraft.client.renderer.texture.AbstractTexture;

import java.util.function.Consumer;

public class PlayerModelBundle {

    /** 动画接管整机俯仰的判定阈值：根骨骼俯仰需接近原版平飞姿态（≈90°）。 */
    private static final float FALL_FLYING_PITCH_THRESHOLD_DEGREES = 45.0f;

    private final GeoModel mainModel;

    private final GeoModel armModel;

    private final Object2ReferenceMap<String, Animation> mainAnimations;

    private final Object2ReferenceMap<String, Animation> armAnimations;

    private final ConditionManager conditionManager;

    private final ArmorConditions modelProcessor;

    private final Object2ReferenceMap<String, AnimationController> animationEntries;

    private final OrderedStringMap<String, ? extends AbstractTexture> textures;

    private final String defaultTextureName;

    private final AbstractTexture defaultTexture;

    private final ModelSourceFormat sourceFormat;

    private final ModelActionProfile actionProfile;

    private final SemanticSkeleton semanticSkeleton;

    private final HandLocatorProfile handLocatorProfile;

    private final boolean fallFlyingPitchHandledByAnimation;

    private final Consumer<CustomPlayerEntity> playerControllerInstaller;

    private final Consumer<PlayerGeoEntity> armControllerInstaller;

    private final Object maidControllerInstaller;

    public PlayerModelBundle(GeoModel mainModel,
                             GeoModel armModel,
                             Object2ReferenceMap<String, Animation> mainAnimations,
                             Object2ReferenceMap<String, Animation> armAnimations,
                             ConditionManager conditionManager,
                             ArmorConditions modelProcessor,
                             Object2ReferenceMap<String, AnimationController> animationEntries,
                             OrderedStringMap<String, ? extends AbstractTexture> textures,
                             String defaultTextureName, AbstractTexture defaultTexture, ModelResourceBundle modelResourceBundle,
                             ModelSourceFormat sourceFormat, ModelActionProfile actionProfile,
                             SemanticSkeleton semanticSkeleton, HandLocatorProfile handLocatorProfile) {
        this.mainModel = mainModel;
        this.armModel = armModel;
        this.mainAnimations = mainAnimations;
        this.armAnimations = armAnimations;
        this.conditionManager = conditionManager;
        this.animationEntries = animationEntries;
        this.modelProcessor = modelProcessor;
        this.textures = textures;
        this.defaultTextureName = defaultTextureName;
        this.defaultTexture = defaultTexture;
        this.sourceFormat = sourceFormat;
        this.actionProfile = actionProfile;
        this.semanticSkeleton = semanticSkeleton;
        this.handLocatorProfile = handLocatorProfile;
        this.fallFlyingPitchHandledByAnimation = detectsFallFlyingRootRotation(mainModel, mainAnimations);
        this.playerControllerInstaller = UnifiedPlayerActionController.buildControllers(this, modelResourceBundle);
        this.armControllerInstaller = FirstPersonArmAnimationController.buildControllers(this, modelResourceBundle);
        this.maidControllerInstaller = actionProfile == ModelActionProfile.VANILLA_HUMANOID ? null : TouhouLittleMaidClientCompat.buildControllers(this, modelResourceBundle);
    }

    public GeoModel getMainModel() {
        return this.mainModel;
    }

    public GeoModel getArmModel() {
        return this.armModel;
    }

    public Object2ReferenceMap<String, Animation> getMainAnimations() {
        return this.mainAnimations;
    }

    public Object2ReferenceMap<String, Animation> getArmAnimations() {
        return this.armAnimations;
    }

    public ConditionManager getConditionManager() {
        return this.conditionManager;
    }

    public ArmorConditions getModelProcessor() {
        return this.modelProcessor;
    }

    public Object2ReferenceMap<String, AnimationController> getAnimationEntries() { // 动画控制器
        return this.animationEntries;
    }

    public OrderedStringMap<String, ? extends AbstractTexture> getTextures() {
        return this.textures;
    }

    public String getDefaultTextureName() {
        return this.defaultTextureName;
    }

    public AbstractTexture getDefaultTexture() {
        return this.defaultTexture;
    }

    public boolean isImportedPlayerModel() {
        return this.sourceFormat == ModelSourceFormat.BBMODEL || this.sourceFormat == ModelSourceFormat.FIGURA_BBMODEL;
    }

    public boolean hasVanillaPoseFallback() {
        // VANILLA_HUMANOID（bbmodel/figura）现在也装了 fallbackOnly 的 vanilla 姿态兜底控制器
        return this.actionProfile == ModelActionProfile.HYBRID_AUTHORED_WITH_VANILLA_FALLBACK
                || this.actionProfile == ModelActionProfile.VANILLA_HUMANOID;
    }

    public ModelSourceFormat getSourceFormat() {
        return this.sourceFormat;
    }

    public ModelActionProfile getActionProfile() {
        return this.actionProfile;
    }

    public SemanticSkeleton getSemanticSkeleton() {
        return this.semanticSkeleton;
    }

    public HandLocatorProfile getHandLocatorProfile() {
        return this.handLocatorProfile;
    }

    public boolean isFallFlyingPitchHandledByAnimation() {
        return this.fallFlyingPitchHandledByAnimation;
    }

    /**
     * 模型自带的 {@code elytra_fly} 是否真的接管了"整机飞行姿态"。
     *
     * <p>原实现只要根骨骼上有任意旋转关键帧就返回 true，于是"根骨骼轻微上仰 / 呼吸 / 摆动"的
     * 模型会被误判成"自己写好了 -90° 平飞姿态"，渲染层不再施放原版俯仰——结果就是直立飞行、
     * 角度诡异。现在要求根骨骼的旋转关键帧里确实出现接近 ±90° 的俯仰才交出控制权；
     * 动态 Molang 关键帧无法静态求值时保持历史行为（按接管处理）。</p>
     */
    static boolean detectsFallFlyingRootRotation(GeoModel model, Object2ReferenceMap<String, Animation> animations) {
        Animation animation = animations.get("elytra_fly");
        if (animation == null || animation.isEmpty()) {
            return false;
        }
        for (BoneAnimation boneAnimation : animation.boneAnimations) {
            if (boneAnimation.rotationKeyFrames.isEmpty()) {
                continue;
            }
            if (!isTopLevelBone(model, boneAnimation.boneName)) {
                continue;
            }
            if (reachesFallFlyingPitch(boneAnimation)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isTopLevelBone(GeoModel model, String boneName) {
        for (GeoBone bone : model.bones) {
            if (bone.getName().equals(boneName)) {
                return bone.parentIdx < 0 || bone.parentName == null || bone.parentName.isEmpty();
            }
        }
        return false;
    }

    private static boolean reachesFallFlyingPitch(BoneAnimation boneAnimation) {
        for (BoneKeyFrame frame : boneAnimation.rotationKeyFrames) {
            float pitch;
            try {
                pitch = frame.beginPoint.eval(null).x;
            } catch (RuntimeException dynamicKeyFrame) {
                return true;
            }
            if (Math.abs(pitch) >= FALL_FLYING_PITCH_THRESHOLD_DEGREES) {
                return true;
            }
        }
        return false;
    }

    public Consumer<CustomPlayerEntity> getPlayerControllerInstaller() {
        return this.playerControllerInstaller;
    }

    public Consumer<PlayerGeoEntity> getArmControllerInstaller() {
        return this.armControllerInstaller;
    }

    public Object getMaidControllerInstaller() {
        return this.maidControllerInstaller;
    }
}
