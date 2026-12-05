package com.shadowstatic.mod;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class TvGuardianRenderer extends GeoEntityRenderer<TvGuardianEntity> {
    public TvGuardianRenderer(EntityRendererProvider.Context renderManager) {
        super(renderManager, new DefaultedEntityGeoModel<>(new ResourceLocation(ShadowStaticMod.MODID, "tv_guardian")));
        this.shadowRadius = 0.85f;
    }
}
