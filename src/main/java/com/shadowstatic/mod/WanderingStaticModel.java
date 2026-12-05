package com.shadowstatic.mod;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class WanderingStaticModel extends GeoModel<WanderingStaticEntity> {

    private static final ResourceLocation MODEL =
            new ResourceLocation(ShadowStaticMod.MODID, "geo/entity/wandering_static.geo.json");
    private static final ResourceLocation ANIMATIONS =
            new ResourceLocation(ShadowStaticMod.MODID, "animations/wandering_static.animation.json");
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[8];

    static {
        for (int i = 0; i < 8; i++) {
            TEXTURES[i] = new ResourceLocation(
                    ShadowStaticMod.MODID,
                    String.format("textures/entity/static_%02d.png", i)
            );
        }
    }

    @Override
    public ResourceLocation getModelResource(WanderingStaticEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(WanderingStaticEntity animatable) {
        int frame = Math.floorMod(animatable.getScreenFrame(), TEXTURES.length);
        return TEXTURES[frame];
    }

    @Override
    public ResourceLocation getAnimationResource(WanderingStaticEntity animatable) {
        return ANIMATIONS;
    }
}
